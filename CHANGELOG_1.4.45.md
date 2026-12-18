# Gaplin Music 1.4.45 — Reforma geral: Início, playlists compartilháveis, Rádio Online e Canais de TV

## Visual e navegação
- Menu lateral (drawer) com 17 itens, reunindo as seções do app em um só lugar.
- Nova tela **Início**: hero em destaque, atalhos rápidos, seção Em alta, Playlists em destaque e Novos lançamentos.
- Navegação inferior reorganizada: **Início / Explorar / Downloads / Perfil**.

## Playlists compartilháveis
- Exportar playlist por **código**, **link** ou **JSON**, e importar por qualquer um dos três.
- Cada item da playlist compartilhada guarda o link de download da música ou do vídeo, para que quem recebe possa baixar os itens importados.
- Camada VPS pronta sem servidor: a integração está preparada no código e documentada em `docs/VPS-INTEGRATION.md`, bastando conectar o VPS manualmente — nenhum servidor foi conectado aqui.

## Rádio Online
- Nova aba Rádio Online com estações do Brasil via **Radio Browser**.
- Lista curada de estações brasileiras e favoritas que tocam no player.
- Detalhes da fonte, endpoints e lista curada em `docs/RADIO.md`.

## Canais de TV
- Nova tela Canais de TV com conexão **Xtream Codes** (servidor, usuário e senha), tocando no player existente: ao vivo (.ts) e filmes/séries (VOD).
- Credenciais guardadas **só no aparelho** (DataStore), nunca em logs; "Sair e esquecer" apaga os dados guardados.
- Guia de conexão, privacidade e limites em `docs/XTREAM.md`.

## Atenção
- O workflow de CI ainda espera `versionCode = 61` / `versionName = "1.4.44"` e vai falhar na verificação da toolchain até ser atualizado via editor web para 62 / 1.4.45, como nas versões anteriores.
- Nada foi compilado ou testado em aparelho/emulador aqui: a validação foi por leitura do código. Aguardar a CI da branch após o push e testar o APK no aparelho.

This build is a debug APK intended for installation testing.
