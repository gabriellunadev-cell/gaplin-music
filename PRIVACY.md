# Política de Privacidade — Gaplin Music

**Última atualização:** 8 de dezembro de 2026
**Versão do app:** 1.4.42
**Desenvolvedor:** Gaplin Tecnologia
**Repositório:** https://github.com/gabriellunadev-cell/gaplin-music

O Gaplin Music é um reprodutor de música para Android. Esta política explica
quais dados o app acessa, o que fica só no seu aparelho e o que é enviado a
terceiros quando você usa a busca e o download.

## Resumo

- O Gaplin Music **não tem conta, login ou cadastro**.
- **Não coletamos, não armazenamos em servidor próprio e não vendemos
  nenhum dado seu.** Não há servidor da Gaplin: o app não envia dados
  para nós.
- O app **não tem analytics nem relatório de crashes**. Se algo falhar
  no seu aparelho, não ficamos sabendo automaticamente.
- Suas playlists, favoritos, fila de downloads e músicas baixadas ficam
  **só no seu aparelho**.
- Quando você pesquisa ou baixa uma música ou vídeo, a busca e o download
  são feitos na internet, e a sua pesquisa e o seu endereço IP chegam ao
  provedor desse conteúdo (veja "Busca e download" abaixo).

## Dados que ficam só no seu aparelho

O app guarda localmente, e não transmite a ninguém:

- **Sua biblioteca local:** títulos, artistas, álbuns, capas e durações
  das músicas e vídeos que já estão no aparelho, lidos pela permissão
  de mídia (veja a tabela abaixo).
- **Playlists e favoritos** criados por você no app.
- **Fila e histórico de downloads:** o que você pediu para baixar,
  o progresso e o resultado.
- **Arquivos baixados:** as músicas e vídeos baixados ficam no
  armazenamento do aparelho, na pasta de downloads do app.
- **Preferências:** volume, equalizador, temporizador, tema e outras
  configurações.

Esses dados podem entrar no backup automático do Google do seu aparelho,
conforme as configurações de backup do Android. O app não faz backup
próprio.

## Busca e download

Para pesquisar e baixar músicas e vídeos, o app se conecta à internet
usando o motor yt-dlp, que roda dentro do próprio aparelho:

- **O que é enviado ao provedor do conteúdo:** o termo pesquisado, o
  endereço do vídeo/playlist e o seu endereço IP — o necessário para
  a busca e o download funcionarem. Esses dados são regidos pela
  política de privacidade do provedor (Google/YouTube:
  https://policies.google.com/privacy).
- **Cookies do YouTube (opcional):** se você importar cookies da sua
  conta do YouTube para acessar conteúdos restritos, eles ficam
  guardados só no seu aparelho, numa pasta excluída de backup, e
  **nunca são enviados à Gaplin**. Você pode apagá-los a qualquer
  momento limpando os dados do app.
- **O que a Gaplin recebe:** nada. A busca e o download acontecem
  entre o seu aparelho e o provedor do conteúdo.

## Permissões e para que servem

| Permissão | Para que serve |
|---|---|
| Ler áudio e vídeo do aparelho (`READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`) | Montar sua biblioteca local com as músicas e vídeos que já estão no aparelho. |
| Acesso a mídias selecionadas (`READ_MEDIA_VISUAL_USER_SELECTED`) | Permitir que você escolha pastas/arquivos específicos para o app ler. |
| Microfone (`RECORD_AUDIO`) | Alimentar o visualizador de áudio (o espectro que dança com a música). O áudio **não é gravado, não é armazenado e não é enviado** a lugar nenhum — é usado só na hora, dentro do aparelho. |
| Internet (`INTERNET`) e estado da rede (`ACCESS_NETWORK_STATE`) | Buscar e baixar músicas e vídeos, e verificar se há conexão. |
| Notificações (`POST_NOTIFICATIONS`) | Avisar sobre reprodução e downloads. |
| Serviço em primeiro plano (`FOREGROUND_SERVICE_*`) | Manter a música tocando e os downloads andando com o app em segundo plano. |
| Iniciar após reiniciar (`RECEIVE_BOOT_COMPLETED`) e manter acordado (`WAKE_LOCK`) | Retomar downloads pendentes após reiniciar o aparelho. |

O app **não acessa suas fotos**: nenhuma imagem da galeria é lida,
mesmo que uma permissão de imagens apareça na ficha do app — ela será
removida numa próxima versão.

## Componentes de terceiros

O app usa componentes de código aberto, listados com suas licenças na
tela **Mais → Sobre e licenças** dentro do app e no arquivo
`yt-dlp-runtime/THIRD-PARTY-NOTICES.txt` do repositório, incluindo
FFmpeg (GPLv3), LAME, yt-dlp, QuickJS-NG, Chaquopy e Python. Esses
componentes seguem as políticas dos seus próprios projetos.

## Crianças

O Gaplin Music não é direcionado a crianças menores de 13 anos e não
coleta dados de crianças, porque não coleta dados de ninguém.

## Seus direitos e como apagar seus dados

Como nada é enviado a servidores da Gaplin, não há dados seus conosco
para apagar. Para apagar tudo o que o app guardou no aparelho, basta
desinstalar o app ou ir em **Ajustes do Android → Apps → Gaplin Music →
Armazenamento → Limpar dados**. Isso apaga playlists, favoritos, fila de
downloads e configurações — os arquivos de música baixados na pasta de
downloads permanecem, e podem ser apagados pelo gerenciador de arquivos.

## Mudanças nesta política

Se esta política mudar, a nova versão será publicada neste mesmo
endereço, com a data de atualização no topo. Mudanças relevantes
também serão informadas nas notas da versão do app.

## Contato

Dúvidas sobre privacidade ou sobre o app:

- **Issues do repositório:** https://github.com/gabriellunadev-cell/gaplin-music/issues
- **E-mail de contato:** gabriellunadev@gmail.com

---

*Documento preparado para a versão 1.4.42 do Gaplin Music. Esta política
descreve o comportamento do app conforme o código da branch
`release/1.4.40-background-playback-queue`; se o comportamento mudar,
a política será atualizada junto.*
