# Gaplin Music

Reprodutor multimídia Android nativo da Gaplin Tecnologia.

**Versão desta branch: 1.4.42 (versionCode 59, targetSdk 36, minSdk 24).**

## Recursos implementados

- Player de áudio e vídeo com AndroidX Media3 / ExoPlayer.
- Reprodução em segundo plano com MediaSessionService e controles de mídia do Android; na 1.4.40 a reprodução remota continua ativa na MediaSession compartilhada enquanto downloads estão na fila, com controles compactos de reprodução em segundo plano fora da tela de Downloads.
- Biblioteca local de música e vídeo, pastas selecionadas pelo Storage Access Framework e downloads do Gaplin.
- Playlists, favoritos, fila de reprodução, reprodução aleatória, repetição, velocidade e temporizador de sono.
- Equalizador com presets e ajuste individual de bandas.
- Visualizador de espectro de áudio, com permissão de microfone solicitada separadamente.
- Capas de áudio e miniaturas de vídeo; cache limitado para reduzir leituras repetidas e pressão de memória.
- Central de downloads com pesquisa, prévia nativa com o player Media3 (sem WebView), escolha de qualidade/formato, fila persistente com WorkManager, pausa, retomada, repetição e reprodução dos arquivos concluídos.
- Downloads em lote de coleções: seleção múltipla de vídeos de canais e playlists, com ordem preservada e sem URLs duplicadas, em fila FIFO persistente.
- yt-dlp + QuickJS-NG + FFmpeg/FFprobe integrados; MP3 e M4A para áudio.
- Preferência por vídeo H.264/AVC e áudio AAC nos downloads para ampliar compatibilidade com players Android; formatos alternativos permanecem como fallback.
- Gerenciador de arquivos com filtros por tipo, busca, seleção múltipla, cópia/movimentação autorizada, exclusão com confirmação do Android e identificação de duplicados por SHA-256.
- Interface híbrida para celular/tablet e entrada Leanback para Android TV.
- Identidade Gaplin renovada no cabeçalho do app e nos ícones adaptativos do launcher, incluindo versão monocromática.
- Identidade visual "Aurora" (1.4.41): vidro fosco na navegação e no mini player, gradiente aurora ciano → violeta → rosa e fundo do player com brilho aurora.
- Busca e download mais robustos (1.4.41): busca antiga não sobrescreve busca nova, download já baixado não duplica arquivo, mensagem clara de disco cheio, retry de conexões abortadas e mapeamento de tarefas memorizado para abas mais leves.
- Vitrine profissional (1.4.42, Lote 1): tokens Aurora aplicados nas telas (fundo do player, cartão hero, cartão de busca, vidro do mini player e título em gradiente), nova logo Aurora, mini player com barra de progresso, botão de faixa anterior e swipe para trocar de faixa (o gesto que parava tudo foi removido), tela Sobre/Licenças com versão e avisos de terceiros, textos principais em `res/values/` com tema escuro, e acessibilidade (descrição em todos os ícones, textos mínimos de 11 sp, contraste corrigido e alvos de toque de 48 dp).
- Desempenho e busca/download (1.4.43, Lote 2): tela de Downloads com `LazyColumn` e chaves estáveis, cancelamento com estado "Cancelado" e "Retomar" sem duplicar, paginação da busca com "Carregar mais" e retry sem perder resultados, busca preservada ao trocar de aba, checagem prévia de espaço em disco, cache de validação e notificações com progresso real e conclusão/falha, filtros e ordenações da biblioteca memorizados e capas do Coil com placeholder, erro e cache explícitos.

## Publicação na Play Store

- Política de privacidade: [PRIVACY.md](PRIVACY.md) (PT-BR, versão 1.4.42).
- Rascunho do formulário de Data Safety: [docs/DATA-SAFETY.md](docs/DATA-SAFETY.md).
- Decisão documentada sobre o downloader de YouTube e plano B: [docs/DOWNLOADER-DECISION.md](docs/DOWNLOADER-DECISION.md).
- Ficha da loja (descrições PT-BR/EN e checklist de capturas): [docs/store-listing.md](docs/store-listing.md).
- Observabilidade e crash reporting: [docs/OBSERVABILITY.md](docs/OBSERVABILITY.md).
- Verificação de páginas de 16 KB: [docs/16KB.md](docs/16KB.md).
- Build de release com R8: `app/build.gradle.kts` tem `buildTypes.release` com `minifyEnabled` e `shrinkResources` (sem assinatura no repositório — o AAB é assinado fora do repo). O job de AAB na CI ainda precisa ser adicionado ao workflow (via editor web, pois a API não edita `.github/workflows/`).

## Validação automatizada

O workflow Android (`.github/workflows/android-build.yml`) executa:
- Testes unitários Kotlin.
- Testes Python do adaptador yt-dlp.
- Build do APK Debug.
- Verificação dos runtimes nativos QuickJS, FFmpeg e FFprobe para ARM64 e x86_64.
- Teste instrumentado do runtime de downloads em emulador Android (API 36).
- Lint do Android (`:app:lintDebug`, não-bloqueante, com relatório publicado como artefato).

## Pontos que ainda exigem validação em dispositivo

- Navegação completa por controle remoto em Android TV físico, incluindo foco e retorno.
- Reprodução de amostras reais de MP4/H.264/AAC, WebM/VP9 e arquivos de diferentes resoluções em aparelhos distintos; codecs disponíveis variam por fabricante e versão do Android.
- Downloads dependem da disponibilidade, permissões e regras da plataforma de origem. A prévia da origem não substitui o player de arquivos locais.
- O visualizador de espectro depende da permissão de gravação de áudio e da disponibilidade da sessão de áudio.

## Tecnologias

- Kotlin, Jetpack Compose e Material 3
- AndroidX Media3 / ExoPlayer 1.8.0
- yt-dlp 2026.11.23 + yt-dlp-ejs 0.8.0 + QuickJS-NG
- FFmpeg / FFprobe / LAME
- WorkManager 2.12.0 para fila persistente de downloads
- Coil 2.7.0 para capas e miniaturas
- Storage Access Framework e MediaStore

## Requisitos de build

- JDK 17
- Gradle 8.13 (via Gradle Wrapper: `./gradlew`)
- Android SDK Platform 36 e Build Tools 36.0.0
- Android NDK 27.2.12479018
- CMake 3.22.1
- Python 3.13

Guia completo de build no Ubuntu 24.04: [docs/UBUNTU_BUILD.md](docs/UBUNTU_BUILD.md).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

O APK Debug gerado fica em `app/build/outputs/apk/debug/app-debug.apk`.

## Licença

Este projeto é licenciado sob a **GNU General Public License v3.0** — veja o arquivo [LICENSE](LICENSE).

O APK distribuído contém o FFmpeg compilado com componentes GPL e o codificador LAME linkado estaticamente (LGPLv2). Os avisos de terceiros correspondentes estão em [yt-dlp-runtime/THIRD-PARTY-NOTICES.txt](yt-dlp-runtime/THIRD-PARTY-NOTICES.txt).
