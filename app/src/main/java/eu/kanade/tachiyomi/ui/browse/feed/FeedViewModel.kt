package eu.kanade.tachiyomi.ui.browse.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.kanade.domain.feed.FeedPreferences
import eu.kanade.domain.feed.FeedSection
import eu.kanade.domain.feed.FeedSectionKind
import eu.kanade.domain.source.interactor.GetEnabledAnimeSources
import eu.kanade.domain.source.interactor.GetEnabledNovelSources
import eu.kanade.domain.source.interactor.GetEnabledSources
import eu.kanade.tachiyomi.animesource.AnimeCatalogueSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import mihon.domain.manga.model.toDomainManga
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.model.Source
import tachiyomi.domain.source.service.SourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.UUID

/**
 * Komikku-style discovery feed. The user explicitly chooses which sources/listings appear, in
 * which order, and can pin saved searches. Configuration lives in [FeedPreferences] as a small
 * JSON document, so add/remove/reorder is atomic and needs no database migration.
 *
 * The rows are streamed as soon as each source answers instead of waiting for the slowest one,
 * which is what used to make the feed look stuck on a blank skeleton.
 */
class FeedViewModel(
    private val getEnabledSources: GetEnabledSources = Injekt.get(),
    private val getEnabledAnimeSources: GetEnabledAnimeSources = Injekt.get(),
    private val getEnabledNovelSources: GetEnabledNovelSources = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
    private val networkToLocalManga: NetworkToLocalManga = Injekt.get(),
    private val feedPreferences: FeedPreferences = Injekt.get(),
) : ViewModel() {

    data class Row(
        val section: FeedSection,
        val entries: List<Manga>,
    )

    data class AvailableSource(
        val id: Long,
        val name: String,
        val media: String,
        val supportsLatest: Boolean,
    )

    sealed interface State {
        data object Loading : State
        data class Success(
            val rows: List<Row>,
            val isConfigured: Boolean,
        ) : State
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _sections = MutableStateFlow<List<FeedSection>>(emptyList())
    val sections: StateFlow<List<FeedSection>> = _sections.asStateFlow()

    private val _availableSources = MutableStateFlow<List<AvailableSource>>(emptyList())
    val availableSources: StateFlow<List<AvailableSource>> = _availableSources.asStateFlow()

    private var job: Job? = null
    private var loadedMedia: String? = null

    fun load(media: String, force: Boolean = false) {
        if (!force && loadedMedia == media && _state.value is State.Success) return
        loadedMedia = media
        job?.cancel()
        job = viewModelScope.launchIO {
            _state.value = State.Loading

            val configured = runCatching { feedPreferences.sections() }
                .getOrDefault(emptyList())
                .filter { it.media == media }
            _sections.value = configured

            if (configured.isEmpty()) {
                _state.value = State.Success(emptyList(), isConfigured = false)
                refreshAvailableSources(media)
                return@launchIO
            }

            val rows = mutableListOf<Row>()
            try {
                loadRowsConcurrently(configured) { row ->
                    rows.add(row)
                    _state.value = State.Success(rows.toList(), isConfigured = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // A single dead source must never blank the whole dashboard.
            }

            if (!isJobActive()) return@launchIO
            _state.value = State.Success(rows.toList(), isConfigured = true)
            refreshAvailableSources(media)
        }
    }

    /**
     * Runs the configured listings in parallel but bounded: without the semaphore a user with
     * thirty extensions fired thirty simultaneous HTTP requests, extension hosts rate limited the
     * burst and every row died at once. The timeout keeps one hanging source from pinning the tab.
     */
    private suspend fun loadRowsConcurrently(
        sections: List<FeedSection>,
        onRow: (Row) -> Unit,
    ) = supervisorScope {
        val gate = Semaphore(MAX_PARALLEL_SECTIONS)
        val channel = Channel<Row>(Channel.UNLIMITED)
        sections.forEach { section ->
            launch {
                val row = gate.withPermit {
                    withTimeoutOrNull(SECTION_TIMEOUT_MS) {
                        runCatching { loadSection(section) }.getOrNull()
                    }
                }
                if (row != null) channel.send(row)
            }
        }
        repeat(sections.size) {
            val row = channel.receive()
            if (isJobActive()) onRow(row)
        }
        channel.close()
    }

    private fun isJobActive(): Boolean = job?.isActive != false

    private suspend fun refreshAvailableSources(media: String) {
        val sources = runCatching {
            when (media) {
                "Anime" -> getEnabledAnimeSources.subscribe().first()
                "Novel" -> getEnabledNovelSources.subscribe().first()
                else -> getEnabledSources.subscribe().first()
            }
        }.getOrDefault(emptyList())

        _availableSources.value = sources
            .distinctBy { it.id }
            .mapNotNull { source -> source.toAvailable(media) }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    private fun Source.toAvailable(media: String): AvailableSource? {
        val extension = sourceManager.get(id) ?: return null
        val supportsLatest = when (extension) {
            is AnimeCatalogueSource -> extension.supportsLatest
            is CatalogueSource -> extension.supportsLatest
            else -> false
        }
        return AvailableSource(id = id, name = name, media = media, supportsLatest = supportsLatest)
    }

    private suspend fun loadSection(section: FeedSection): Row? {
        val extension = sourceManager.get(section.sourceId) ?: return null
        val entries = when (extension) {
            is AnimeCatalogueSource -> loadAnime(extension, section)
            is CatalogueSource -> loadManga(extension, section)
            else -> return null
        }.take(ENTRIES_PER_ROW)

        if (entries.isEmpty()) return null
        // Covers are resolved later by the card, so only metadata has to be persisted here.
        val local = networkToLocalManga(entries.map { it.toDomainManga(section.sourceId) })
            .distinctBy { it.id }
        if (local.isEmpty()) return null
        return Row(section, local)
    }

    private suspend fun loadAnime(source: AnimeCatalogueSource, section: FeedSection): List<SAnime> =
        when (section.kind) {
            FeedSectionKind.POPULAR -> source.getPopularAnime(1).animes
            FeedSectionKind.LATEST -> source.getLatestUpdates(1).animes
            FeedSectionKind.SEARCH -> source.getSearchAnime(1, section.query, source.getFilterList()).animes
        }

    private suspend fun loadManga(source: CatalogueSource, section: FeedSection): List<SManga> =
        when (section.kind) {
            FeedSectionKind.POPULAR -> source.getPopularManga(1).mangas
            FeedSectionKind.LATEST -> source.getLatestUpdates(1).mangas
            FeedSectionKind.SEARCH -> source.getSearchManga(1, section.query, source.getFilterList()).mangas
        }

    fun addSection(source: AvailableSource, kind: FeedSectionKind, query: String = "") {
        feedPreferences.add(
            FeedSection(
                id = UUID.randomUUID().toString(),
                sourceId = source.id,
                sourceName = source.name,
                media = source.media,
                kind = kind,
                query = query,
            ),
        )
        localRefresh(source.media)
    }

    fun removeSection(sectionId: String, media: String) {
        feedPreferences.remove(sectionId)
        localRefresh(media)
    }

    fun moveSection(sectionId: String, delta: Int, media: String) {
        feedPreferences.move(sectionId, delta, media)
        localRefresh(media)
    }

    /** Applies a drag-and-drop order for the whole media group in one atomic save. */
    fun reorderSections(media: String, ordered: List<FeedSection>) {
        feedPreferences.reorder(media, ordered.map { it.id })
        localRefresh(media)
    }

    /**
     * Seeds one row per enabled source with no upper bound: every enabled extension becomes a
     * shelf, in alphabetical order. Sources that already have a row are skipped so tapping twice
     * never duplicates them. Loading stays batched (see [MAX_PARALLEL_SECTIONS]); the number of
     * rows itself is not capped.
     */
    fun useEnabledSources(media: String) {
        viewModelScope.launchIO {
            refreshAvailableSources(media)

            val existing = runCatching { feedPreferences.sections() }.getOrDefault(emptyList())
            val usedIds = existing.filter { it.media == media }.map { it.sourceId }.toSet()

            val additions = _availableSources.value
                .filterNot { it.id in usedIds }
                .sortedBy { it.name.lowercase() }
                .map { source ->
                    FeedSection(
                        id = UUID.randomUUID().toString(),
                        sourceId = source.id,
                        sourceName = source.name,
                        media = media,
                        kind = if (source.supportsLatest) FeedSectionKind.LATEST else FeedSectionKind.POPULAR,
                        query = "",
                    )
                }
            if (additions.isNotEmpty()) {
                feedPreferences.save(existing + additions)
            }
            localRefresh(media)
        }
    }

    fun sectionsFor(media: String): List<FeedSection> = feedPreferences.sections().filter { it.media == media }

    /** Reloads without wiping the current rows, so the tab never flashes an empty skeleton. */
    private fun localRefresh(media: String) {
        loadedMedia = null
        load(media, force = true)
    }

    private companion object {
        const val ENTRIES_PER_ROW = 12
        const val MAX_PARALLEL_SECTIONS = 6
        const val SECTION_TIMEOUT_MS = 12_000L
    }
}
