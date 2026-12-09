# Rádio Online — fonte de dados e lista curada

Versão 1.4.45, bloco 3. A tela **Rádio Online** (menu lateral) lista estações
do Brasil, busca por nome, toca o stream no player existente (Media3 /
ExoPlayer) e guarda favoritas no aparelho (DataStore, sem conta).

## Fonte principal: Radio Browser

- **Diretório:** https://www.radio-browser.info — banco de dados comunitário
  de rádios online, mantido pela comunidade.
- **API:** gratuita, **sem chave e sem conta**. Documentação:
  https://api.radio-browser.info (e https://www.radio-browser.info).
- **Base:** `https://<servidor>/json` — todas as chamadas do app são HTTPS.
- **User-Agent:** o app se identifica como `GaplinMusic/1.4.44 (Android)`
  em todas as chamadas (o diretório pede um User-Agent identificável;
  sem ele, o servidor pode recusar a requisição).
- **Sem credencial:** nenhuma chave, token ou login é enviado ou guardado.

### Descoberta de servidores

A API roda em vários espelhos e **o servidor pode mudar**: o app não usa
um host fixo. O fluxo (em `RadioBrowserRepository`, `RadioBrowser.kt`) é:

1. `GET https://all.api.radio-browser.info/json/servers` → lista de
   espelhos ativos (`name`, ex.: `de1.api.radio-browser.info`). O resultado
   fica em cache em memória durante a sessão.
2. Se a descoberta falhar, usa a lista conhecida em código:
   `de1.api.radio-browser.info`, `de2.api.radio-browser.info`,
   `nl1.api.radio-browser.info`.
3. Cada busca tenta os servidores **em ordem** até um responder HTTP 2xx
   com JSON válido; os demais só entram se o anterior falhar (timeout de
   10 s para conectar e 15 s para ler).

### Endpoints usados

| Uso | Endpoint |
| --- | --- |
| Descobrir espelhos | `GET https://all.api.radio-browser.info/json/servers` |
| Top Brasil (lista inicial) | `GET https://<servidor>/json/stations/bycountrycodeexact/BR?order=votes&reverse=true&hidebroken=true&limit=100` |
| Busca por nome (só Brasil) | `GET https://<servidor>/json/stations/search?name=<termo>&countrycode=BR&order=clickcount&reverse=true&hidebroken=true&limit=50` |

Parâmetros: `order=votes` / `order=clickcount` com `reverse=true` trazem
as mais populares primeiro; `hidebroken=true` esconde estações que a
última verificação do diretório marcou como fora do ar.

### Campos usados de cada estação

`stationuuid` (identificador estável), `name`, `url_resolved` (URL do
stream já com redirects resolvidos — preferida; `url` é o fallback),
`homepage`, `favicon`, `country`, `state`, `language`, `tags` (gêneros),
`codec`, `bitrate`, `votes`. Entradas sem URL tocável (`http://`/`https://`)
são descartadas e a lista é deduplicada pela URL do stream.

## Fallback: lista curada

Se **nenhum** servidor responder, a tela não fica vazia: usa
`RadioBrowserRepository.CURATED_STATIONS` e mostra o aviso
“Lista de reserva” com botão **Tentar de novo**. Na busca por nome sem
conexão, a busca roda sobre a lista curada.

### Como a lista curada foi escolhida (verificado em 2026-12-09)

Critérios: rádios brasileiras conhecidas, stream público e estável, com
`lastcheckok=1` no diretório, e resposta **HTTP 200 com áudio**
(AAC/AAC+) verificada com `curl` na data acima. São 10 estações:

| Estação | Estado | Gênero | Stream (HTTPS) |
| --- | --- | --- | --- |
| 89 FM — A Rádio Rock | São Paulo, SP | rock | `playerservices.streamtheworld.com/.../RADIO_89FM_ADP.aac` (AAC+ 128) |
| CBN São Paulo | São Paulo, SP | jornalismo/esporte | `.../CBN_SPAAC.aac` (AAC+ 128) |
| Kiss FM 92.5 | São Paulo, SP | rock | `.../RADIO_KISSFM_ADP.aac` (AAC+ 128) |
| Alpha FM 101.7 | São Paulo, SP | adulto contemporâneo | `.../RADIO_ALPHAFM_ADP.aac` (AAC+ 128) |
| BandNews FM São Paulo | São Paulo, SP | jornalismo | `.../BANDNEWSFM_SPAAC_SC` (AAC+ 64) |
| Rádio Disney Brasil 91.3 | São Paulo, SP | pop | `.../DISNEY_BRA_SP_ADP.aac` (AAC+ 128) |
| Mix FM Porto Alegre | Rio Grande do Sul | pop-rock | `.../MIXFM_POAAAC.aac` (AAC+ 64) |
| Novabrasil FM Fortaleza | Fortaleza, CE | MPB | `.../NOVABRASIL_FORAAC.aac` (AAC+ 64) |
| Super Rádio Tupi 96.5 | Rio de Janeiro, RJ | jornalismo/variedades | `8923.brasilstream.com.br/stream` (AAC 32) |
| Rádio Itatiaia 95.7 FM | Belo Horizonte, MG | jornalismo/esporte | `8903.brasilstream.com.br/stream` (AAC 64) |

Os `stationUuid`s da lista curada são sintéticos e estáveis
(`curated-...`): o favorito usa a **URL do stream** como chave, então a
mesma estação favoritada na API e na lista curada é uma só.

Verificadas na mesma data e deixadas de fora da lista (reservas, caso
alguma acima caia): Rádio Metropolitana 98.5 FM
(`https://ice.fabricahost.com.br/metropolitana985sp`, AAC+ 64) e Rádio
Jovem Pan 100.9 FM (`https://stream.zeno.fm/c45wbq2us3buv`, AAC 128).

**Fora da lista de propósito:** a Antena 1 (estação mais votada do
Brasil no diretório) só tem stream **HTTP** — ela aparece normalmente
pela API (ver abaixo), mas não entrou na lista curada, que é só HTTPS.

### Como atualizar a lista curada

1. Busque a estação no diretório, ex.:
   `https://de1.api.radio-browser.info/json/stations/search?name=<nome>&countrycode=BR&hidebroken=true`.
2. Confira `lastcheckok=1` e copie a `url_resolved`.
3. Teste o stream com `curl` (tem que devolver HTTP 200 e áudio, ex.
   `Content-Type: audio/aac` ou `audio/aacp`):
   `curl -s -I -L "<url>"` e, se o HEAD não for conclusivo (alguns
   servidores Icecast devolvem a página de status no HEAD), baixe alguns
   segundos com `curl -s -o /dev/null -L -m 10 "<url>"` e confira que
   bytes de áudio chegam.
4. Adicione um `RadioStation(...)` em `CURATED_STATIONS`
   (`RadioBrowser.kt`), com `stationUuid = "curated-<apelido>"`, nome,
   estado, tags e bitrate vindos da resposta da API.
5. Se uma estação da lista parar de responder, remova-a da lista e, se
   houver, substitua por uma das reservas acima (mesmo processo).

## Por que streams HTTP funcionam: `network_security_config.xml`

A maioria dos streams brasileiros é **HTTP, sem TLS** (ex.: Antena 1).
O `AndroidManifest.xml` antigo proibia tráfego sem TLS
(`usesCleartextTraffic="false"`), o que faria o ExoPlayer falhar em
praticamente todas as estações do diretório. Por isso o app agora usa
`app/src/main/res/xml/network_security_config.xml` com
`cleartextTrafficPermitted="true"`, referenciado no `<application>` do
manifesto.

Isso **não** afeta a segurança do resto do app: o diretório Radio Browser
e os downloads continuam em HTTPS, e nenhum dado pessoal ou credencial
trafega nas conexões de rádio — são apenas fluxos de áudio públicos. A
lista curada continua toda em HTTPS.

## Reprodução e favoritas

- **Tocar:** a estação vira um `AudioTrack` (`RadioStation.toAudioTrack()`)
  com o `Uri` do stream e vai para o `playAudio` existente — mini player,
  player em tela cheia e serviço de fundo funcionam sem mudança. Duração
  `0` = ao vivo (o mini player mostra progresso 0). Tocar na estação que
  já está tocando pausa; tocar de novo retoma. Streams HLS (`.m3u8`)
  recebem o MIME `application/x-mpegURL`; os demais, o MIME do codec
  (MP3/AAC/OGG/Opus/FLAC) ou nenhum (o ExoPlayer descobre sozinho).
- **Favoritas:** `LibraryViewModel.toggleRadioFavorite()` guarda a estação
  inteira em JSON no DataStore (`GaplinPreferences.radioFavorites`,
  chave `radio_favorites_json`), então a seção **Favoritas** funciona
  offline. O coração no player em tela cheia também favorita a rádio
  quando ela está tocando (em vez do favorito de música local).
- **Limites conhecidos:** a capa da rádio não aparece (o app não baixa
  `favicon` — as capas locais vêm de arquivos do aparelho); o
  `MediaMetadataRetriever` tenta ler a capa do stream uma vez e desiste
  sem travar nada. Se um stream cair no meio da reprodução, o player
  mostra o erro padrão de reprodução do app.
