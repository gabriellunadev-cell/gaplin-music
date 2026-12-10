# Gaplin Music 1.4.43 — Lotes 2, 3 e 4

## Desempenho e busca/download (Lote 2)
- Tela de Downloads com `LazyColumn` e chaves estáveis (a lista de vídeos dentro do detalhe continua `Column`, pois vive dentro de um `item()`).
- Cancelamento com estado "Cancelado" (antes aparecia "Pausado") e "Retomar" sem duplicar a linha. `cancelWorkById` não foi usado: a fila é uma cadeia de unique work (`APPEND_OR_REPLACE`) e cancelar um WorkRequest cancelaria toda a fila atrás dele — o motivo está documentado em comentário no `requestCancel()`.
- Paginação da busca ("Carregar mais resultados") via `youtubei/v1/search`; falha de busca mantém os resultados antigos com banner e "Tentar novamente"; busca preservada ao trocar de aba via `DownloadsSearchMemory` em memória.
- Checagem prévia de espaço em disco (`StatFs`) antes de baixar, cache de validação com TTL de 10 min e notificação do download com progresso real e aviso de conclusão/falha.
- Filtros e ordenações da biblioteca memorizados (`remember`/`derivedStateOf`) e capas do Coil com placeholder, erro e cache explícitos.

## Publicação (Lote 3)
- Build de release com R8 (`buildTypes.release` com `minifyEnabled` e `shrinkResources`, `app/proguard-rules.pro`). **Sem assinatura no repositório**: o AAB é assinado fora do repo. O job de AAB na CI ainda precisa ser adicionado ao workflow via editor web.
- Rascunho do formulário de Data Safety (`docs/DATA-SAFETY.md`) e decisão documentada sobre o downloader de YouTube com plano B (`docs/DOWNLOADER-DECISION.md`).
- Observabilidade mínima: `GaplinLog` central e guia de crash reporting (`docs/OBSERVABILITY.md`) — nenhum provedor de crash reporting foi ativado (sem conta criada).
- PR draft #7 aberta da branch para a `main` (não mesclada), ficha da loja (`docs/store-listing.md`), verificação de páginas de 16 KB (`docs/16KB.md`) e seção de publicação no README.

## Fundação (Lote 4)
- Estado da biblioteca extraído para `LibraryViewModel` (AndroidViewModel) com Room (favoritos e playlists) e DataStore (contagens de reprodução), com migração única dos dados antigos do SharedPreferences (`docs/ARCHITECTURE.md`).
- Testes do fluxo principal: parsing da migração (`LibraryViewModelParsingTest`), preferências (`GaplinPreferencesTest`) e Room instrumentado (`LibraryDatabaseInstrumentedTest`).

## Visual avançado (item 19)
- Cor dinâmica extraída da capa tingindo o fundo do player (`extractCoverColors`, sem dependência externa), com transição animada ao trocar de faixa.
- Capa desfocada em tela cheia atrás do visualizador do player.
- Blur real no vidro do mini player (cópia desfocada e ampliada da capa por trás do vidro).
- Transições de aba com física de mola (`AnimatedContent` com `spring`).
- Controles de vídeo Aurora: barra de progresso violeta/ciano, moldura em gradiente no painel de vídeo e vidro na barra superior do vídeo em tela cheia.
- **Pulados:** fonte própria (precisa de arquivos binários, que não entram pela API de texto) e letras no player (não há fonte de dados para as letras).

## Dependências (item 18) — adiadas para a 1.4.44
- Media3 1.8.0 → 1.11.1 e Coil 2.7.0 → 3.5.0 **não foram aplicados**: os cartões de aprovação do GitHub expiraram duas vezes seguidas e a versão não deve travar por uma atualização opcional. Os arquivos preparados estão em `~/workspace/.push18a/` (Media3, pronto para repetir o push) e a migração Coil está documentada no relatório da 1.4.43.
- Kotlin/AGP, FFmpeg 8.0 e split por ABI também ficaram para depois, pelos motivos documentados no relatório da 1.4.43 (o workflow fixa o FFmpeg via variável e não pode ser editado pela API; o split quebraria a verificação do APK universal na CI).

## Atenção
- O workflow de CI ainda espera `versionCode = 59` / `versionName = "1.4.42"` e vai falhar na verificação da toolchain até ser atualizado via editor web para 60 / 1.4.43, como nas versões anteriores.
- Nada foi compilado ou testado em aparelho/emulador aqui: a validação foi por leitura do código e balanço de chaves/parênteses. Aguardar a CI da branch após os pushes e testar o APK no aparelho.

This build is a debug APK intended for installation testing.
