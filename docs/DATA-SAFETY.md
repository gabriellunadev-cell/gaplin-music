# Data Safety — rascunho do formulário (Google Play Console)

Versão do app: 1.4.43 — branch `release/1.4.40-background-playback-queue`
Data: 8 de dezembro de 2026

> Este arquivo é o **rascunho** das respostas do formulário de segurança de
> dados da Play Store, para copiar no Play Console. Ele descreve o
> comportamento real do app conforme o código; se o comportamento mudar,
> atualize este arquivo junto. A política completa está em `PRIVACY.md`.

## O app coleta ou compartilha dados?

**O Gaplin não coleta, não armazena em servidor próprio e não vende nenhum
dado.** Não há conta, login, analytics nem relatório de crashes, e nenhum
dado é enviado a servidores da Gaplin.

Dados que **saem do aparelho para o provedor do conteúdo** (YouTube/Google)
quando o usuário pesquisa ou baixa — necessários para a função funcionar:

| Dado | Para quem vai | Por quê |
|---|---|---|
| Termo pesquisado, endereço do vídeo/playlist | Google/YouTube | Executar a busca e o download |
| Endereço IP | Google/YouTube | Conexão com o provedor (como em qualquer acesso à internet) |
| Cookies do YouTube (só se o usuário importar) | Google/YouTube | Acessar conteúdos restritos, a pedido do usuário |

Esses dados são regidos pela política de privacidade do Google
(https://policies.google.com/privacy). O Gaplin não os recebe, não os
registra e não os compartilha com mais ninguém.

## Respostas do formulário (para o Play Console)

- **O app coleta dados?** Sim — apenas os dados acima, transmitidos ao
  provedor do conteúdo durante busca/download. Nenhum dado é coletado para
  os servidores da Gaplin.
- **Os dados são compartilhados com terceiros?** Sim — com o Google/YouTube,
  somente para executar a busca/download. Não há compartilhamento para
  publicidade, venda de dados ou análise.
- **Os dados são criptografados em trânsito?** Sim — as conexões usam HTTPS.
- **O usuário pode pedir a exclusão dos dados?** Sim — não há dados do
  usuário com a Gaplin; tudo o que o app guarda fica no aparelho e é apagado
  ao limpar os dados do app ou desinstalá-lo.
- **Dados de crianças?** Não — o app não é direcionado a menores de 13 anos
  e não coleta dados de crianças.

## Permissões declaradas no formulário

| Permissão | Uso declarado |
|---|---|
| Áudio e vídeo (`READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`) | Biblioteca local |
| Mídias selecionadas (`READ_MEDIA_VISUAL_USER_SELECTED`) | Escolha de pastas/arquivos |
| Microfone (`RECORD_AUDIO`) | Visualizador de áudio — sem gravação, sem envio |
| Internet / estado da rede | Busca e download |
| Notificações | Reprodução e downloads |
| Serviço em primeiro plano | Reprodução e downloads em segundo plano |
| Iniciar após reiniciar / manter acordado | Retomar downloads pendentes |

> **Pendente:** a permissão `READ_MEDIA_IMAGES` está declarada no Manifest
> mas nunca é usada nem pedida pelo app. Ela deve ser removida antes da
> submissão à Play Store (ver relatório da varredura total, 1.4.41).
