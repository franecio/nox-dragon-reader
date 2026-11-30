# Dragon Reader (fork nativo)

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
| Ícone | Dragão branco sobre círculo vermelho, fundo preto |
| Cores do ícone | `#100A0E` (fundo) / `#E50914` (vermelho) |
| Identificador Android | `org.dragonreader.app` — coexiste com o Nox oficial |
| Assinatura | `dragon-reader.jks` versionada no repo, senha `android` |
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

## Instalar

Baixe o APK da sua ABI (ou o universal) na aba Releases, permita fontes desconhecidas e
instale. Se houver uma versão anterior com outra chave, desinstale antes.

## Licença

Apache-2.0, herdada do Project Nox. Veja `LICENSE`.
