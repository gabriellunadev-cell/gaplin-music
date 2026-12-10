# Gaplin Music

Reprodutor multimídia Android nativo da Gaplin Tecnologia.

**Versão desta branch: 1.4.48 (versionCode 65, targetSdk 36, minSdk 24).**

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
- Publicação (1.4.43, Lote 3): build de release com R8 (`buildTypes.release`, sem assinatura no repositório), formulário de Data Safety, decisão documentada sobre o downloader de YouTube com plano B, ficha da loja, verificação de páginas de 16 KB e observabilidade mínima (`GaplinLog` + guia de crash reporting).
- Fundação (1.4.43, Lote 4): estado da biblioteca extraído para `LibraryViewModel` com Room (favoritos e playlists) e DataStore (contagens), com migração única dos dados antigos; testes do fluxo principal (parsing da migração, preferências e Room instrumentado).
- Visual avançado (1.4.43, item 19): cor dinâmica extraída da capa tingindo o fundo do player (com transição animada ao trocar de faixa), capa desfocada em tela cheia atrás do visualizador, blur real no vidro do mini player, transições de aba com física de mola e controles de vídeo Aurora (barra de progresso violeta/ciano e moldura em gradiente). Fonte própria e letras no player ficam para depois (a fonte precisa de binários e as letras não têm fonte de dados).
- Navegação (1.4.44): aba "Playlists" na barra inferior (ao lado de Música, Vídeo, Downloads e Mais) e filtro na aba Música — "Todas", "Por categoria" (agrupada por gênero) e "Por pasta" (agrupada por diretório) — lembrando a última escolha enquanto o app está aberto.
- Dependências (1.4.43, item 18): atualizadas na 1.4.47 — Media3 1.11.1 e Coil 3.5.0 (ver `CHANGELOG_1.4.47.md`).
- Reforma geral (1.4.45): menu lateral (drawer) com 17 itens e tela Início com hero, atalhos, Em alta, Playlists em destaque e Novos lançamentos; navegação inferior Início/Explorar/Downloads/Perfil; playlists compartilháveis por código, link ou JSON, com download dos itens importados e camada VPS pronta sem servidor (`docs/VPS-INTEGRATION.md`); Rádio Online com estações do Brasil via Radio Browser, lista curada e favoritas (`docs/RADIO.md`); Canais de TV com conexão Xtream Codes e credenciais só no aparelho (`docs/XTREAM.md`).
- Refinamento visual (1.4.46): drawer, tela Início/hero, seções e lista de faixas idênticos às imagens de referência.
- Dependências (1.4.47, item 18): Media3 1.8.0 → 1.11.1 e Coil 2.7.0 → 3.5.0 (com `coil-network-okhttp`), com imports migrados para `coil3.*` nas telas de Downloads e de TV.
- Canais de TV (1.4.48): EPG do Xtream decodificado de base64 (título e descrição — antes a faixa "Agora:" mostrava o texto cru, ex.: `Q2Fzb3MgQXJxdWl2YWRvcw==`); cada linha de canal mostra o programa atual e o próximo, com horário local, e "Sem programação no momento" quando não há grade; chips de categoria com rolagem até o fim sem cortar o último chip (ver `CHANGELOG_1.4.48.md`).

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
