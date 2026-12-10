# Gaplin Music 1.4.47 — Atualização de dependências (item 18)

## Media3 1.8.0 → 1.11.1
- ExoPlayer, UI e Session atualizados para 1.11.1.
- Nenhuma API removida usada pelo app: `setExperimentalEnableHagcPlayback` não existe no código.

## Coil 2.7.0 → 3.5.0
- `coil-compose` e `coil-network-okhttp` 3.5.0 (o Coil 3 não carrega imagens de rede sozinho).
- Imports migrados de `coil.*` para `coil3.*` em `DownloadsScreen.kt` e `TvScreen.kt`.
- APIs usadas (`AsyncImage`, `ImageRequest.Builder`, `CachePolicy`) são idênticas no Coil 3.

## Não atualizado
- Kotlin 2.2.20, AGP 8.13.2 e Gradle 8.13 mantidos (Kotlin 2.5.0 exige Gradle ≥ 8.14; AGP 9.x exige Gradle 9.x).
- FFmpeg 7.1.1 mantido (o workflow fixa `FFMPEG_TAG: n7.1.1`).
- Sem split por ABI: a CI verifica e faz upload de um único APK universal.

## Atenção
- O workflow de CI ainda espera `versionCode = 63` / `versionName = "1.4.46"` e vai falhar na verificação da toolchain até ser atualizado via editor web para 64 / 1.4.47, como nas versões anteriores.
- Nada foi compilado ou testado em aparelho/emulador aqui: a validação foi por leitura do código. Aguardar a CI da branch após o push e testar o APK no aparelho.

This build is a debug APK intended for installation testing.
