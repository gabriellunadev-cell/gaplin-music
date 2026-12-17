# Gaplin Music

Reprodutor multimídia Android nativo da Gaplin Tecnologia.

Versão atual: **1.4.10** (versionCode 27) — branch de desenvolvimento da PR #4.
Reproduz músicas e vídeos locais, agrupa séries por temporada/episódio
(S01E01), tem playlists e favoritos locais, equalizador com presets, espectro
FFT ao vivo com visualizador de partículas, temporizador de sono, gerenciador
de arquivos com detecção de duplicados por SHA-256 e aba **Downloads** com
downloader embutido (yt-dlp + FFmpeg + QuickJS-NG) e metadados/capas via
Mutagen.

## Stack

- Kotlin 2.2.20
- Jetpack Compose / Material 3
- AndroidX Media3 (ExoPlayer) e MediaSessionService
- Coil (capas com cache)
- yt-dlp + FFmpeg + QuickJS-NG embutidos (módulo `yt-dlp-runtime`, Chaquopy/Python 3.13)

## Requisitos

- JDK 17
- Android SDK com `platforms;android-36` e `build-tools;36.0.0`
- NDK 27.2.12479018 e CMake 3.22.1 (para compilar FFmpeg e QuickJS-NG)
- Gradle 8.13 (via `./gradlew`, veja abaixo)
- `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`; somente ABIs 64 bits
  (`arm64-v8a`, `x86_64`)

## Build

```bash
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
```

O APK debug fica em `app/build/outputs/apk/debug/app-debug.apk`.
Para rodar também o teste instrumentado no emulador:

```bash
./gradlew connectedDebugAndroidTest
```

Consulte [`docs/UBUNTU_BUILD.md`](docs/UBUNTU_BUILD.md) para preparar o
ambiente no Ubuntu, incluindo a compilação do FFmpeg.

A CI (`.github/workflows/android-build.yml`) executa testes Python do
adaptador yt-dlp, testes unitários, build do APK, verificação das bibliotecas
nativas, lint (não bloqueante) e o teste instrumentado no emulador, e publica
o APK debug como artefato (retenção de 14 dias).

## Licença

Este projeto é distribuído sob a **GNU General Public License v3.0** (veja
[`LICENSE`](LICENSE)). O APK inclui FFmpeg (build com componentes GPL) e o
encoder LAME (LGPLv2, linkado estaticamente); os avisos e as licenças de
terceiros estão em `yt-dlp-runtime/THIRD-PARTY-NOTICES.txt` e
`yt-dlp-runtime/licenses/`. Ao distribuir o app, respeite as obrigações da
GPLv3 — em especial disponibilizar o código-fonte correspondente, que inclui
o script `scripts/build-ffmpeg-android.sh` e o código deste repositório.
