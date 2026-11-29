# Gaplin Music

Reprodutor multimídia Android nativo da Gaplin Tecnologia.

**Versão atual desta branch: 1.4.15 (versionCode 32, targetSdk 36).**

## Recursos

- Player de áudio e vídeo baseado em AndroidX Media3 / ExoPlayer.
- Reprodução em segundo plano com MediaSessionService.
- Biblioteca local de música e vídeo, pastas SAF e downloads do Gaplin.
- Playlists, favoritos, histórico de adição e capas/metadados incorporados.
- Equalizador e visualizador de espectro.
- Central de downloads com seleção de qualidade, fila persistente com WorkManager, cancelamento, repetição e integração yt-dlp/FFmpeg.
- Gerenciador de arquivos com filtros, análise SHA-256 de duplicados, cópia e exclusão autorizada pelo Android.
- Interface híbrida renovada, com identidade visual consistente e entrada de launcher para Android TV.\n- Dados de cada tarefa de download reconstruídos diretamente do WorkManager; compatibilidade mantida com metadados legados.\n- Retomada de transferências parciais após falhas transitórias ou cancelamento manual, com arquivos temporários separados por URL, qualidade e formato.\n- Pausa do download com opção de retomada na fila.\n- Política de repetição limitada a falhas transitórias, coberta por testes unitários.\n- Navegação Android TV com grupos de foco para controle direcional e reprodução em orientação horizontal.\n- Testes unitários cobrindo persistência dos parâmetros de download e bloqueio de links HTTP inseguros.

## Compatibilidade de plataformas\n\n- Android para celulares e tablets, mantendo a experiência de toque.\n- Android TV: manifesto com entrada Leanback e banner de inicialização; a validação de navegação por controle remoto em dispositivo físico ainda é necessária antes de declarar suporte final.\n\n## Tecnologias

- Kotlin, Jetpack Compose e Material 3
- AndroidX Media3
- yt-dlp 2026.11.23 + yt-dlp-ejs 0.8.0 + QuickJS-NG
- FFmpeg / FFprobe / LAME
- Chaquopy para o runtime Python

## Requisitos de build

- JDK 17
- Gradle 8.13
- Android SDK Platform 36 e Build Tools 36.0.0
- Android NDK 27.2.12479018
- CMake 3.22.1
- Python 3.13 no ambiente de build

O projeto ainda não versiona o Gradle Wrapper. No Ubuntu, com o Gradle 8.13 instalado e Android SDK/NDK configurados, execute:

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

O APK de depuração será gerado em:

```
app/build/outputs/apk/debug/app-debug.apk
```

Para validar também o runtime nativo no emulador Android:

```bash
gradle --no-daemon :app:connectedDebugAndroidTest
```

## Build automatizado

O workflow `.github/workflows/android-build.yml` prepara os binários nativos para ARM64 e x86_64, executa os testes Python/Kotlin, compila o APK, verifica as bibliotecas nativas e publica o instalador como artefato do GitHub Actions.

## Notas de armazenamento e downloads

- Arquivos escolhidos via seletor de pastas usam permissões persistentes concedidas pelo Android.
- Downloads públicos e autorizados são publicados em `Downloads/Gaplin Music` quando suportado.
- A fila é persistida pelo WorkManager e executada em primeiro plano com notificação; tarefas canceladas ou interrompidas pelo sistema podem ser reagendadas conforme as políticas do Android e o estado da origem.
- Baixe somente conteúdo que você possui ou tem autorização para salvar. O aplicativo não remove DRM nem contorna controles de acesso.

## Licenças

Consulte `yt-dlp-runtime/README.md`, `yt-dlp-runtime/THIRD-PARTY-NOTICES.txt` e os arquivos em `yt-dlp-runtime/licenses/` para os componentes de terceiros e seus respectivos termos.


## Gaplin Music 1.4.20

- Detecta playlists de áudio e vídeo nos formatos M3U, M3U8, PLS e WPL nas pastas autorizadas.
- Preserva a ordem dos itens e permite reproduzir playlists de vídeo em sequência.
