# Decisão sobre o downloader de YouTube — Gaplin Music

Data da decisão: 7 de dezembro de 2026
Decidido por: Gabriel (dono do app)
Versão: 1.4.43

## Decisão

**Manter o downloader de YouTube no app**, aceitando o risco de rejeição na
Play Store. A busca e o download são a função central do Gaplin Music: a
pessoa pesquisa uma música ou vídeo de que gosta e baixa.

## Por que é um risco

- A busca usa scraping da página de resultados do YouTube (sem API oficial)
  e o download usa yt-dlp dentro do aparelho.
- Baixar conteúdo do YouTube pode violar os Termos de Serviço do YouTube e é
  motivo clássico de rejeição na revisão da Play Store.
- O próprio `yt-dlp-runtime/THIRD-PARTY-NOTICES.txt` transfere a
  responsabilidade ao desenvolvedor: *"The developer integrating this
  library is solely responsible for ensuring that their application's use
  complies with the Terms of Service of any third-party platform accessed."*
- Importar cookies de sessão do Google (`importYoutubeCookies`) é o ponto
  mais sensível para a revisão.

## Plano B (se a Play Store rejeitar)

Criar um **flavor de build sem o downloader** (`playstore`), mantendo a
versão completa fora da loja:

1. Novo flavor `playstore` em `app/build.gradle.kts`, sem o módulo
   `yt-dlp-runtime` e sem a dependência do yt-dlp.
2. Na variante `playstore`, a aba Downloads mostra só os arquivos já
   baixados localmente (sem busca e sem download de conteúdo online).
3. A versão completa continua sendo distribuída fora da Play Store
   (APK direto).
4. Se a rejeição citar só os cookies, o primeiro passo menor é remover a
   importação de cookies e manter o download anônimo, antes de cortar o
   downloader inteiro.

## O que NÃO fazer

- Não esconder o downloader da revisão (ex.: ativar por flag remota depois
  da aprovação): isso pode levar à suspensão da conta de desenvolvedor.
- Não enviar cookies de sessão do usuário a nenhum servidor da Gaplin
  (eles ficam só no aparelho, em pasta sem backup).
