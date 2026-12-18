# Integração com a VPS — playlists compartilháveis (Gaplin Music 1.4.45, bloco 2)

Este documento explica o que a VPS precisa expor para as playlists
compartilháveis funcionarem pela internet, qual é o formato da playlist e
como ligar a integração. **Nada aqui está ligado**: hoje a exportação e a
importação funcionam só no aparelho (JSON por intent, área de transferência
ou arquivo), e o serviço da VPS fica desativado por padrão.

## 1. O formato da playlist compartilhada

O mesmo JSON viaja por intent, área de transferência, arquivo e, no futuro,
pela VPS. Exemplo:

```json
{
  "format": "gaplin-shared-playlist",
  "version": 1,
  "id": "uuid-da-playlist",
  "name": "Treino",
  "description": "",
  "author": "Gabriel",
  "items": [
    {
      "title": "Música Um",
      "artist": "Artista A",
      "type": "audio",
      "downloadUrl": "https://www.youtube.com/watch?v=...",
      "coverUrl": "https://.../capa.jpg",
      "durationMs": 183000
    }
  ]
}
```

- `format` é sempre `"gaplin-shared-playlist"` e `version` é `1`.
- `type` é `"audio"` ou `"video"`.
- `downloadUrl` é o link que o yt-dlp resolveu / a origem do download. Pode
  ser `""` (faixa só local, sem link conhecido): na importação esse item
  aparece como "sem link para baixar" e não quebra nada.
- `durationMs` é a duração em milissegundos (`0` quando desconhecida).

### Código curto e link

- **Código:** `GAPLIN1:<base64url do JSON, sem padding>`.
  Gerado por `SharedPlaylist.toShareCode()` e lido por
  `SharedPlaylist.parseShareInput()`.
- **Link:** `gaplin://playlist?code=GAPLIN1:...`.
  Gerado por `SharedPlaylist.toShareLink()`. É um identificador, não uma
  página: abrir esse link fora do app não mostra nada até a VPS existir.
- O app aceita colar qualquer um dos três: JSON cru, código ou link (e, no
  futuro, o link `https://SUA-VPS/p/<código>` com `?code=`).

## 2. O que a VPS precisa expor

Base: a URL que Gabriel colocar em `PlaylistShareConfig.baseUrl`
(hoje o placeholder `https://SUA-VPS/exemplo`). Todos os endpoints usam
JSON (`Content-Type: application/json; charset=utf-8`). Não há autenticação
nesta versão — se a VPS pedir login/token no futuro, isso é mudança no
servidor e no `HttpPlaylistShareService`, nunca credencial fixa no app.

### `POST /api/v1/playlists` — publicar uma playlist

Request — corpo é o JSON da playlist (seção 1), sem nada além dele.

Response `201`:

```json
{
  "code": "GAPLIN1:...",
  "link": "gaplin://playlist?code=GAPLIN1:..."
}
```

- `code` é obrigatório: é o que o app mostra para compartilhar. O servidor
  pode devolver o mesmo código que veio no JSON ou gerar um novo curto.
- Erros: `400` (JSON inválido ou sem `name`) ou `413` (playlist grande
  demais) com corpo `{"error": "mensagem curta"}`.

### `GET /api/v1/playlists/{code}` — buscar uma playlist pelo código

- `{code}` vai URL-encoded no caminho (`GAPLIN1%3A...` — o `:` vira `%3A`).
  O app envia o código que veio de `toShareCode()` (com o prefixo).
- Response `200`: o JSON da playlist (seção 1), exatamente como publicado.
- `404` quando o código não existe: corpo `{"error": "playlist não encontrada"}`.

### `GET /api/v1/playlists?public=true` — listar playlists públicas

Response `200`:

```json
{
  "playlists": [
    {
      "code": "GAPLIN1:...",
      "name": "Treino",
      "author": "Gabriel",
      "itemCount": 12
    }
  ]
}
```

- Só resumos, sem os itens: o app baixa os itens com o `GET` por código.
- A lista pode ser paginada pelo servidor depois; o app lê o array
  `playlists` e ignora o resto.

### Formato de erro (todos os endpoints)

```json
{ "error": "mensagem curta" }
```

## 3. Como ligar a integração (manual, quando a VPS existir)

1. Subir a VPS com os três endpoints da seção 2.
2. No código, em `PlaylistShareService.kt`, trocar a configuração:
   ```kotlin
   PlaylistShareConfig.baseUrl = "https://sua-vps.exemplo"  // sem barra no fim
   PlaylistShareConfig.enabled = true
   ```
   O ideal é fazer isso num só lugar na inicialização do app (ou numa tela
   de configurações futura) — hoje não há tela para isso de propósito, para
   ninguém ligar sem querer.
3. Usar o serviço com `Dispatchers.IO` (ele faz rede na thread de quem
   chama):
   ```kotlin
   val service = PlaylistShareServiceFactory.create()
   val code = service.publish(minhaPlaylist)          // Result<String>
   val playlist = service.fetchByCode(codigoColado)   // Result<SharedPlaylist>
   val publicas = service.listPublic()                // Result<List<SharedPlaylistSummary>>
   ```
   Enquanto `enabled` for `false` (ou a URL ainda for o placeholder), a
   factory devolve `DisabledPlaylistShareService` e todos os métodos falham
   com `PlaylistShareNotConfiguredException` — sem nenhuma tentativa de rede.

## 4. Limites e cuidados

- **Tamanho:** o código `GAPLIN1:...` carrega o JSON inteiro em base64.
  Playlists muito grandes geram códigos enormes — para compartilhar por
  mensagem, o caminho da VPS (código curto no servidor) é melhor que o
  código embutido. Sugestão para o servidor: limitar o JSON aceito
  (ex.: 256 KB) e devolver `413` acima disso.
- **Validação no servidor:** aceitar só `downloadUrl` com `https://`,
  limitar `items` (ex.: 500) e nunca executar nada que venha no JSON —
  a VPS só guarda e devolve o documento.
- **Conteúdo:** a playlist carrega só links e metadados, nunca o áudio ou
  o vídeo. O download continua sendo feito no aparelho, pelo yt-dlp, com
  as mesmas regras de conteúdo autorizado do app.
- **Sem credencial no app:** nenhuma senha, token ou URL real está no
  código. Se a VPS precisar de autenticação, ela deve ser configurada
  fora do repositório (e documentada aqui).
