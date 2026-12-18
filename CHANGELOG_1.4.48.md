# Gaplin Music 1.4.48 — Canais de TV: EPG legível e programa por canal

## O que estava errado

- A faixa "Agora:" da aba Canais de TV mostrava o título do programa em
  **base64 cru** (ex.: `Q2Fzb3MgQXJxdWl2YWRvcw==` em vez de "Casos
  Arquivados"). O Xtream Codes devolve título e descrição do
  `get_short_epg` codificados em base64 e o app exibia o texto sem
  decodificar.
- Cada linha de canal mostrava só nome e categoria — sem dizer o que está
  passando agora nem o que vem a seguir.
- Os chips de categoria ("Todas", "JOGOS DO DIA", "ÁREA DO CLIENTE"...)
  eram cortados na borda direita: a rolagem parava no meio do último chip.

## Correção do EPG em base64

- `XtreamCodes.kt`: novo `decodeXtreamBase64` (com `java.util.Base64`,
  mesmo padrão `java.*` do arquivo) aplicado a título e descrição do EPG,
  nomes de categorias e streams ao vivo/VOD e sinopses do VOD.
- Decodificação segura: só tenta quando o texto parece base64 (alfabeto
  base64, tamanho múltiplo de 4) E decodifica para texto UTF-8 legível,
  sem caracteres de controle, que recodifica igual ao original. Qualquer
  falha devolve o texto original sem quebrar — títulos em texto puro
  ("Jornal", "AMC HD") passam intactos. Nomes usam tamanho mínimo 8 para
  não confundir um nome curto com base64.
- `XtreamEpgEntry.timeRangeLabel`: "10:00–11:00" no horário local do
  aparelho; vazio quando o painel não informa início/fim.
- `pickCurrentAndNextEpg`: escolhe o programa atual (o que cobre o
  horário de agora) e o próximo da grade.
- A faixa "Agora:" agora só aparece com programa válido decodificado, com
  horário local quando houver (`Casos Arquivados • 10:00–11:00`); sem
  grade, a faixa some em vez de mostrar lixo.
- `User-Agent` atualizado para `GaplinMusic/1.4.48 (Android)`.

## Melhorias da aba Canais de TV

- Cada linha de canal mostra o programa atual e o próximo abaixo do
  nome/categoria (`Agora: … • 10:00–11:00` / `A seguir: …`); sem grade
  no canal, mostra **"Sem programação no momento"**.
- A grade é buscada só dos canais visíveis na tela (`get_short_epg`,
  limite 3), com cache por canal — sem travar a lista nem a reprodução.
  Falha de rede ou grade vazia não quebra nada.
- Chips de categoria com `PaddingValues(end = 16.dp)` no `LazyRow`: o
  último chip rola até o fim sem ser cortado.
- Mantidos: busca local, abas Ao vivo / Filmes e séries, logos via Coil,
  reprodução no player existente (Media3/ExoPlayer) e reconexão automática
  com as credenciais guardadas. Nada é inventado: só aparece o que o
  painel Xtream devolver.
- `docs/XTREAM.md` atualizado com o formato base64 do EPG e o
  comportamento da grade por canal.

## Atenção

- O workflow de CI ainda espera `versionCode = 64` / `versionName = "1.4.47"`
  e vai falhar na verificação da toolchain até ser atualizado via editor web
  para 65 / 1.4.48, como nas versões anteriores.
- Nada foi compilado ou testado em aparelho/emulador aqui: a validação foi
  por leitura do código. Aguardar a CI da branch após o push e testar o APK
  no aparelho.

This build is a debug APK intended for installation testing.
