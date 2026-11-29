# Gaplin Music

Reprodutor multimídia Android nativo da Gaplin Tecnologia.

**Versão desta branch: 1.4.29 (versionCode 46, targetSdk 36).**

## Recursos implementados

- Player de áudio e vídeo com AndroidX Media3 / ExoPlayer.
- Reprodução em segundo plano com MediaSessionService e controles de mídia do Android.
- Biblioteca local de música e vídeo, pastas selecionadas pelo Storage Access Framework e downloads do Gaplin.
- Playlists, favoritos, fila de reprodução, reprodução aleatória, repetição, velocidade e temporizador de sono.
- Equalizador com presets e ajuste individual de bandas.
- Visualizador de espectro de áudio, com permissão de microfone solicitada separadamente.
- Capas de áudio e miniaturas de vídeo; cache limitado para reduzir leituras repetidas e pressão de memória.
- Central de downloads com pesquisa, prévia na plataforma de origem, escolha de qualidade/formato, fila persistente, pausa, retomada, repetição e reprodução dos arquivos concluídos.
- yt-dlp + QuickJS-NG + FFmpeg/FFprobe integrados; MP3 e M4A para áudio.
- Preferência por vídeo H.264/AVC e áudio AAC nos downloads para ampliar compatibilidade com players Android; formatos alternativos permanecem como fallback.
- Gerenciador de arquivos com filtros por tipo, busca, seleção múltipla, cópia/movimentação autorizada, exclusão com confirmação do Android e identificação de duplicados por SHA-256.
- Interface híbrida para celular/tablet e entrada Leanback para Android TV.
- Identidade Gaplin renovada no cabeçalho do app e nos ícones adaptativos do launcher, incluindo versão monocromática.

## Validação automatizada

O workflow Android executa:
- Testes unitários Kotlin.
- Testes Python do adaptador yt-dlp.
- Build do APK Debug.
- Verificação dos runtimes nativos QuickJS, FFmpeg e FFprobe para ARM64 e x86_64.
- Teste instrumentado do runtime de downloads em emulador Android.

## Pontos que ainda exigem validação em dispositivo

- Navegação completa por controle remoto em Android TV físico, incluindo foco e retorno.
- Reprodução de amostras reais de MP4/H.264/AAC, WebM/VP9 e arquivos de diferentes resoluções em aparelhos distintos; codecs disponíveis variam por fabricante e versão do Android.
- Downloads dependem da disponibilidade, permissões e regras da plataforma de origem. A prévia da origem não substitui o player de arquivos locais.
- O visualizador de espectro depende da permissão de gravação de áudio e da disponibilidade da sessão de áudio.

## Tecnologias

- Kotlin, Jetpack Compose e Material 3
- AndroidX Media3 / ExoPlayer
- yt-dlp 2026.11.23 + yt-dlp-ejs 0.8.0 + QuickJS-NG
- FFmpeg / FFprobe / LAME
- WorkManager para fila persistente
- Storage Access Framework e MediaStore

## Requisitos de build

- JDK 17
- Gradle 8.13
- Android SDK Platform 36 e Build Tools 36.0.0
- Android NDK 27.2.12479018
- CMake 3.22.1
- Python 3.13

O projeto ainda não versiona o Gradle Wrapper. No Ubuntu, com o Gradle 8.13 instalado e os componentes Android acima disponíveis, execute:

```bash
gradle --no-daemon :app:testDebugUnitTest :app:assembleDebug
```
