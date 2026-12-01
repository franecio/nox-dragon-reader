package eu.kanade.domain.feed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

@Serializable
enum class FeedSectionKind {
    LATEST,
    POPULAR,
    SEARCH,
}

/**
 * One configurable row of the discovery feed. The row is bound to a single source, mirroring
 * Komikku's feed management: the user picks the source, the kind of listing and, for saved
 * searches, the query.
 */
@Serializable
data class FeedSection(
    val id: String,
    val sourceId: Long,
    val sourceName: String,
    val media: String,
    val kind: FeedSectionKind,
    val query: String = "",
)

/**
 * Persists the feed dashboard as a small JSON document. Keeping it in a single preference makes
 * add/remove/reorder atomic and avoids a schema migration for a purely user-interface feature.
 */
class FeedPreferences(
    private val preferenceStore: PreferenceStore,
) {

    val rawSections: Preference<String> = preferenceStore.getString(KEY, "")

    fun sections(): List<FeedSection> {
        val raw = rawSections.get()
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<FeedSection>>(raw) }
            .getOrDefault(emptyList())
            .distinctBy { it.id }
    }

    fun save(sections: List<FeedSection>) {
        rawSections.set(json.encodeToString(sections.distinctBy { it.id }))
    }

    fun add(section: FeedSection) {
        save(sections() + section)
    }

    fun remove(sectionId: String) {
        save(sections().filterNot { it.id == sectionId })
    }

    /**
     * Reorders a row inside its own media group. Moving against the global list used to swap the
     * row with a section that belonged to another tab, so the manga feed looked shuffled after a
     * single arrow tap.
     */
    fun move(sectionId: String, delta: Int, media: String? = null) {
        val current = sections()
        val section = current.firstOrNull { it.id == sectionId } ?: return
        val scope = section.media
        val group = current.filter { scope == null || it.media == scope }.toMutableList()
        val index = group.indexOfFirst { it.id == sectionId }
        if (index < 0) return
        val target = (index + delta).coerceIn(0, group.lastIndex)
        if (target == index) return
        val item = group.removeAt(index)
        group.add(target, item)

        // Rebuild the full list by walking the original order and substituting the group slots.
        val reordered = ArrayDeque(group)
        save(
            current.map { candidate ->
                if (scope == null || candidate.media == scope) reordered.removeFirst() else candidate
            },
        )
    }

    /**
     * Persists an explicit order for a single media group (drag-and-drop), leaving the rows of the
     * other media untouched. Unknown ids are ignored and any row missing from [orderedIds] keeps
     * its previous relative position, so a partial drag list can never drop a configured row.
     */
    fun reorder(media: String, orderedIds: List<String>) {
        val current = sections()
        val byId = current.associateBy { it.id }
        val reorderedGroup = orderedIds.mapNotNull { byId[it] }.filter { it.media == media }
        val remainingGroup = current.filter { it.media == media && it.id !in orderedIds }
        val finalGroup = reorderedGroup + remainingGroup
        if (finalGroup.isEmpty()) return
        val queue = ArrayDeque(finalGroup)
        save(current.map { candidate -> if (candidate.media == media) queue.removeFirst() else candidate })
    }

    fun replace(section: FeedSection) {
        save(sections().map { if (it.id == section.id) section else it })
    }

    companion object {
        private const val KEY = "pref_feed_sections"

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
