# Gaplin Music 1.4.44 — Playlists na barra inferior e filtro na aba Música

## Navegação
- Nova aba **"Playlists"** na barra inferior (Música, Vídeo, Downloads, Playlists, Mais), abrindo direto a lista de playlists — a mesma lista da seção Playlists da aba Música e do cartão Playlists da tela Mais. Os rótulos da barra passaram para 10 sp para as 5 abas caberem sem cortar. O cartão "Playlists" da tela Mais continua existindo.
- Filtro no topo da aba **Música** (chips no estilo Aurora): **"Todas"** (a lista como antes, com as seções Músicas, Recentes, Mix, Playlists, Pastas, Artistas e Álbuns), **"Por categoria"** (cartões agrupados por gênero, usando o classificador de gêneros que o app já tem) e **"Por pasta"** (cartões agrupados por diretório, usando o agrupamento por pasta que o Explorador já tem). Tocar num cartão abre as faixas do grupo, e o botão voltar do sistema volta para a lista de grupos. A última escolha do filtro é lembrada enquanto o app está aberto. Abrir Playlists (pela aba ou pelo cartão do Mais) volta o filtro para "Todas".

## Correções incluídas (1.4.43, head 72ea927)
- Tela "Mais" com rolagem até o fim (antes o "Sobre e licenças" ficava cortado).
- Cartão "Playlists" na tela Mais, abrindo a lista de playlists.
- Botão voltar do sistema subindo de nível (pasta → lista de pastas, playlist → lista, Sobre → Mais), com o caminho completo da pasta como subtítulo no detalhe.

## Atenção
- O workflow de CI ainda espera `versionCode = 60` / `versionName = "1.4.43"` e vai falhar na verificação da toolchain até ser atualizado via editor web para 61 / 1.4.44, como nas versões anteriores.
- A atualização de dependências (item 18: Media3 1.11.1 e Coil 3.5.0) continua adiada, como registrado no `CHANGELOG_1.4.43.md`.
- Nada foi compilado ou testado em aparelho/emulador aqui: a validação foi por leitura do código e balanço de chaves/parênteses. Aguardar a CI da branch após os pushes e testar o APK no aparelho.

This build is a debug APK intended for installation testing.
