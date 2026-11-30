# Dragon Reader (fork nativo)

<p align="center">
  <img src="docs/icon-preview.png" alt="Emblema Dragon Reader" width="720">
</p>

Leitor unificado de **mangá, anime e light novel** para Android, baseado no
[**Project Nox**](https://github.com/ProjectNox-org/nox-app) — que por sua vez é construído
sobre [Yomotsu](https://github.com/kiritsuguxs/yomotsu), [Mihon](https://github.com/mihonapp/mihon),
[Aniyomi](https://github.com/aniyomiorg/aniyomi) e o leitor de novels.

Este fork mantém todo o motor nativo do Nox (Kotlin, player MPV, extensões Mihon/Aniyomi e
plugins de novel) e troca apenas a identidade visual: **ícone do dragão**, fundo preto com
vermelho e nome **Dragon Reader**.

## O que é igual ao Nox

- Mangá: extensões formato Mihon/Tachiyomi, leitor paginado/webtoon, downloads.
- Anime: extensões Aniyomi/Yūzōnō, player MPV nativo, qualidade/faixas, downloads e Cast.
- Light novel: plugins LNReader, leitor dedicado, TTS, EPUB.
- Biblioteca com categorias, busca, histórico, atualizações, backup e sincronização WebDAV.

## O que mudou

| Item | Dragon Reader |
|---|---|
| Nome exibido | Dragon Reader |
| Ícone | Cabeça de dragão em vermelho sobre preto, com chifre, espinhos e presas |
| Cores do ícone | `#100A0E` (fundo) / `#E50914` (vermelho) |
| Identificador Android | `org.dragonreader.app` — coexiste com o Nox oficial |
| Assinatura | `dragon-reader.jks` versionada no repo, senha `android` |
| Splash / logo interno | Emblema do dragão (splash, cabeçalho "Mais" e ícones de notificação) |
| Workflows | nomes de artefatos e Release trocados para DragonReader |

> O `applicationId` é `org.dragonreader.app`, próprio do Dragon Reader, então ele instala ao lado do Nox sem substituí-lo. O nome que
> aparece no launcher é Dragon Reader. Não é distribuição oficial do Mihon, Yomotsu ou Nox;
> marcas pertencem aos respectivos projetos.

## Compilar

```bash
# JDK 17 (ver .github/.java-version), Android SDK 35/36, NDK e CMake
./gradlew assembleRelease -Penable-updater
```

APKs gerados em `app/build/outputs/apk/release/` para `arm64-v8a`, `armeabi-v7a`, `x86`,
`x86_64` e universal. O workflow `.github/workflows/build.yml` compila e verifica as bibliotecas
nativas em todas as ABIs. Para publicar, crie uma tag `v<versionName>` — o workflow
`release.yml` gera a Release com os cinco APKs.

## Feed de descoberta

A aba **Feed** monta prateleiras por fonte. Correções desta versão:

- Cada mídia (mangá, anime, novel) tem seu próprio estado — trocar de aba não zera mais o feed.
- As prateleiras aparecem assim que cada fonte responde, em vez de esperar a mais lenta.
- No máximo 4 fontes em paralelo, com timeout de 12 s por prateleira.
- "Usar fontes ativadas" cria no máximo 12 prateleiras e não duplica as já existentes.
- Reordenar uma prateleira mexe só dentro da mídia atual.

## Instalar

Baixe o APK da sua ABI (ou o universal) na aba Releases, permita fontes desconhecidas e
instale. A versão mais recente fica sempre em
[Releases](https://github.com/franecio/nox-dragon-reader/releases/latest).

## Licença

Apache-2.0, herdada do Project Nox. Veja `LICENSE`.
