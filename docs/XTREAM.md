# Canais de TV — Xtream Codes

Versão 1.4.45, bloco 4. A tela **Canais de TV** (menu lateral) conecta no
painel Xtream Codes do próprio usuário e lista os canais ao vivo e o VOD
(filmes/séries) desse painel, tocando tudo no player de vídeo existente
(Media3/ExoPlayer, com os controles Aurora).

O Gaplin **não vende nem fornece canais** — ele só reproduz o conteúdo do
painel que o usuário já assina. Sem os dados do painel, a tela não tem o
que mostrar: não há servidor de teste nem credenciais no código.

## Como conectar (passo a passo)

1. Abra o menu lateral (☰) e toque em **Canais de TV**.
2. Preencha os três campos com os dados do seu painel Xtream Codes:
   - **Endereço do servidor** — ex.: `http://provedor.com:8080`. É o
     endereço do painel, com a porta quando houver. Se você digitar só
     `provedor.com:8080`, o app completa com `http://`. Se colar a URL
     inteira com `/player_api.php` no fim, o app tira esse final sozinho.
   - **Usuário** e **Senha** — os mesmos do painel.
3. Toque em **Conectar**. O app valida a conta e carrega as categorias e
   os canais. Se der erro, a mensagem diz o que conferir (endereço,
   usuário/senha, conexão ou assinatura expirada).
4. Toque num canal para assistir em tela cheia. Tocar de novo no canal
   que está tocando pausa/retoma. Na aba **Filmes e séries** funciona do
   mesmo jeito, com o arquivo do painel.
5. Para sair, toque em **Sair e esquecer**: as credenciais guardadas no
   aparelho são apagadas.

### Onde consigo esses dados?

Eles vêm do seu provedor de IPTV — no e-mail, no WhatsApp ou no aplicativo
onde você contratou o serviço. Normalmente chegam como um link ou como
três informações separadas: endereço do servidor (às vezes chamado de
"host" ou "portal"), usuário e senha. Se o provedor passou um link M3U
(`.../get.php?username=...&password=...`), o endereço do servidor é a
parte antes de `/get.php`, e o usuário e a senha são os mesmos da URL.

## Privacidade

- As credenciais ficam **só no aparelho**, em DataStore
  (`GaplinPreferences.xtreamCredentials`, chave
  `xtream_credentials_json`), e nunca vão para o código, para logs nem
  para nenhum servidor do Gaplin — não existe servidor do Gaplin.
- O app só fala com o servidor do painel do usuário, e só com os dados
  que ele digitou. Nenhuma credencial aparece em mensagens de erro.
- Os streams podem ser HTTP (sem TLS): a maioria dos painéis Xtream roda
  em HTTP com porta. Isso já é permitido pelo
  `network_security_config.xml` (bloco 3, criado para os streams de
  rádio) — nenhuma credencial ou dado pessoal trafega nessas conexões
  além do necessário para pedir o canal ao painel do usuário.

## Endpoints usados

Base: `{servidor}/player_api.php?username={usuário}&password={senha}`.
Todas as chamadas são `GET` com `HttpURLConnection` + `org.json`, sem
dependência nova (mesmo padrão do `RadioBrowserRepository`, bloco 3).
Timeout de 10 s para conectar e 20 s para ler.

| Uso | Endpoint |
| --- | --- |
| Validar conta e ver expiração | `GET {servidor}/player_api.php?username={u}&password={s}` (sem `action`) — lê `user_info.status` (`Active`/`Trial`) e `user_info.exp_date` |
| Categorias ao vivo | `GET ...&action=get_live_categories` |
| Canais ao vivo | `GET ...&action=get_live_streams[&category_id={id}]` |
| Categorias do VOD | `GET ...&action=get_vod_categories` |
| Filmes/séries (VOD) | `GET ...&action=get_vod_streams[&category_id={id}]` |
| Grade do canal (EPG, opcional) | `GET ...&action=get_short_epg&stream_id={id}&limit=3` |

Sem `category_id`, o painel devolve **todos** os itens da lista (pode ser
uma lista grande); com categoria, só os dela. A tela carrega tudo de uma
vez ao conectar e filtra por categoria e por busca localmente, sem nova
chamada ao servidor.

### Campos usados de cada item

- **Categoria:** `category_id`, `category_name`, `parent_id`.
- **Canal ao vivo:** `stream_id`, `name`, `stream_icon` (logo),
  `category_id`, `epg_channel_id`, `tv_archive`.
- **VOD:** `stream_id`, `name`, `stream_icon`, `cover` (capa),
  `rating`, `plot` (sinopse), `category_id`, `container_extension`.
- **Conta:** `user_info.status`, `user_info.exp_date` (epoch em segundos;
  `0`/vazio = sem expiração), `user_info.max_connections`.
- **EPG:** `epg_listings[]` com `title`, `start`/`stop` (texto
  `"AAAA-MM-DD HH:MM:SS"` ou `start_timestamp`/`stop_timestamp` em epoch)
  e `description`. **Atenção (1.4.48):** o painel devolve título e
  descrição em **base64** (ex.: `Q2Fzb3MgQXJxdWl2YWRvcw==` = "Casos
  Arquivados") — o app decodifica em `decodeXtreamBase64` e só mostra o
  texto decodificado; se a decodificação falhar, mostra o original. O
  mesmo vale para nomes de categorias/streams e sinopses do VOD, quando
  vierem codificados.

Entradas sem nome ou sem `stream_id` válido são descartadas; a lista é
deduplicada por `stream_id`.

## Formato das URLs de stream

O app monta as URLs no padrão Xtream (implementação em
`XtreamCodesRepository`, `XtreamCodes.kt`):

- **Ao vivo:** `{servidor}/live/{usuário}/{senha}/{stream_id}.ts`
- **VOD:** `{servidor}/movie/{usuário}/{senha}/{stream_id}.{extensão}`
  (extensão de `container_extension`, ex.: `mp4`, `mkv`; sem extensão,
  assume `mp4`)

O ao vivo é reproduzido com MIME `video/mp2t` (MPEG-TS). O VOD usa o MIME
pela extensão (`mp4` → `video/mp4`, `mkv` → `video/x-matroska`,
`avi` → `video/x-msvideo`, `webm` → `video/webm`,
`mov` → `video/quicktime`); sem MIME conhecido, o ExoPlayer descobre
sozinho. Alguns painéis aceitam `.m3u8` no lugar de `.ts` no ao vivo —
o ExoPlayer toca os dois, mas o app usa `.ts` por ser o padrão.

## Limites conhecidos

- **Só funciona com os dados do usuário.** Sem painel Xtream Codes não
  há canais, e o app não pode testar o fluxo sozinho.
- **A conta precisa estar ativa.** Assinatura expirada, bloqueada ou com
  usuário/senha errados devolve erro em linguagem simples na tela, sem
  travar o app. `max_connections` estourado (muitos aparelhos ao mesmo
  tempo) também pode recusar o stream — nesse caso, feche o canal em
  outro aparelho.
- **O EPG é opcional.** Se o painel não devolver grade
  (`get_short_epg` vazio ou com erro), a faixa "Agora:" some e cada linha
  de canal mostra "Sem programação no momento" — a reprodução não é
  afetada. Quando há grade, a linha mostra o programa atual e o próximo,
  com horário local (`10:00–11:00`); a grade é buscada só dos canais
  visíveis na tela, com cache por canal.
- **Listas grandes.** Painéis com milhares de canais devolvem tudo de
  uma vez; a tela usa `LazyColumn` e busca local, mas a primeira carga
  pode demorar alguns segundos em painéis muito grandes.
- **Sem `category_id`, sem filtro no servidor.** A busca por nome é local
  (filtra o que já foi carregado) e não faz nova chamada.
- **Sem renovação automática.** Se a assinatura expirar depois de
  conectado, o próximo acesso à aba mostra o erro e pede para reconectar
  após renovar com o provedor.
- **Nem todo painel é igual.** Alguns painéis Xtream antigos ou
  personalizados podem não implementar `get_vod_categories`,
  `get_vod_streams` ou `get_short_epg` — nesse caso a aba correspondente
  fica vazia e a tela informa, sem erro.
