# Gaplin Music 1.4.49 (versionCode 66)

## Correção: download falhava com `AttributeError: 'z4' object has no attribute 'onLog'`

### Causa raiz
O `ytdlp_runner.py` (Python via Chaquopy) chama os callbacks Java **por nome**:
`log_callback.onLog(...)`, `progress_callback.onProgressUpdate(...)` e
`progress_callback.isCancelled()`. Essas interfaces vivem no pacote
`dev.ffmpegkit_maintained.ytdlp` (módulo `yt-dlp-runtime`), mas o
`app/proguard-rules.pro` só tinha keep para `com.gaplin.music.**`.
No build de release (R8/minify), o `onLog` foi renomeado (a classe virou
`z4`) e o Python não encontrava o atributo — **todo download falhava** na
1.4.48 instalada. O debug não minifica, por isso funcionava nos testes.
Prova: no dex do AAB 1.4.48, `onLog` e `LogCallback` estão ausentes.

### Correções
- `app/proguard-rules.pro`: keep de `dev.ffmpegkit_maintained.ytdlp.**` e
  dos membros `onLog` / `onProgressUpdate` / `isCancelled` nas classes que
  implementam os callbacks.
- `yt-dlp-runtime/consumer-rules.pro` (novo) + `consumerProguardFiles` no
  `yt-dlp-runtime/build.gradle`: a regra viaja com o módulo, não depende
  de quem consome lembrar.
- `ytdlp_runner.py`: logger e hook de progresso defensivos — log/progresso
  nunca mais derrubam o download, mesmo se um nome voltar a ser renomeado.
  Cancelamento continua funcionando.
- Testes Python de regressão simulando o callback obfuscado (`z4` sem
  `onLog`): 19 testes, todos verdes.
- CI: `android-build.yml` confere os keeps; `release-aab.yml` falha se
  `onLog`/`onProgressUpdate`/`isCancelled` não estiverem no dex minificado
  do AAB, e passa a rodar em push que toque proguard/yt-dlp-runtime.

### Validação pendente
- CI debug (APK) e CI release (AAB minificado com a trava do dex).
- Teste final no aparelho do Gabriel com a 1.4.49 assinada/instalada:
  baixar uma música (ex.: as do Jason Upton que falharam) até concluir.
  Não declarar corrigido no aparelho antes desse teste.
