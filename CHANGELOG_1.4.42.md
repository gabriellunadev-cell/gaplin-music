# Gaplin Music 1.4.42 — Lote 1: profissionalizar a vitrine

## Visual Aurora aplicado
- Tokens Aurora que já existiam em `GaplinDesign.kt` agora são usados: `playerBackground()` no fundo do player em tela cheia, `heroCard()` no cartão da Home e no cartão de busca dos Downloads, `gaplinGlass()` no mini player e `GaplinGradientTitle()` no título da Home; a moldura da capa do player usa `auroraBrush()`.
- Corrigido o bug do `background` duplo no MiniPlayer (o segundo `.background` sobrescrevia o primeiro).
- Nova logo Aurora: anel em gradiente ciano → violeta → rosa com ▶ branco e brilho, fundo escuro com brilhos suaves, variante monocromática e logo in-app sobre disco escuro. Removido o asset morto `res/drawable-nodpi/ic_launcher_foreground.webp`. A logo do topo ganhou respiro (36 dp numa caixa de 48 dp) e usa o token `PrimarySoft`.

## Mini player
- Barra de progresso da faixa atual (atualizada a cada 500 ms).
- Botão de faixa anterior.
- Swipe horizontal troca de faixa (esquerda = próxima, direita = anterior); o gesto antigo que pausava o player, limpava a fila e anulava a faixa atual foi removido.

## Textos e tema
- Criado `res/values/` (`strings.xml`, `colors.xml`, `themes.xml`); os textos visíveis das telas principais (Início, Mais, mini player, player, Downloads e Gerenciador de arquivos) agora usam `stringResource()`.
- Tema do Manifest corrigido de `Theme.Material.Light.NoActionBar` para o tema escuro próprio `Theme.Gaplin` (DayNight).

## Sobre / Licenças
- Nova tela Sobre/Licenças (em Mais → Sobre e licenças): versão 1.4.42, link da política de privacidade e o conteúdo integral de `yt-dlp-runtime/THIRD-PARTY-NOTICES.txt` (FFmpeg GPLv3, LAME, yt-dlp, QuickJS-NG, Chaquopy, Python).
- A tela Mais agora exibe a versão do app.
- Atenção: o arquivo `PRIVACY.md` ainda precisa ser criado — o link na tela Sobre aponta para o endereço onde ele será publicado.

## Acessibilidade
- `contentDescription` em todos os ícones (eram 67 sem descrição).
- Textos mínimos de 11 sp (havia textos de 8, 9 e 10 sp).
- Contraste corrigido: botão "Músicas" da Home agora usa `PrimaryDeep` com texto branco (6,37:1, antes 3,25:1); `TextSubtle` clareado para 5,64:1 sobre a superfície.
- Alvos de toque de 48 dp nos botões da Home, "Selecionar / excluir", velocidade de reprodução e play sobre a capa do resultado.

This build is a debug APK intended for installation testing.
