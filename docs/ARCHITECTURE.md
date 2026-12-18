# Arquitetura — Gaplin Music

Versão: 1.4.43 — branch `release/1.4.40-background-playback-queue`
Data: 8 de dezembro de 2026

## Camadas (1.4.43)

```
UI (Compose, MainActivity / DownloadsScreen)
  └─ LibraryViewModel (estado da biblioteca, StateFlow)
       ├─ LibraryDatabase (Room: favoritos + playlists)
       └─ GaplinPreferences (DataStore: contagens de reprodução)
```

## O que foi extraído da MainActivity (item 16)

Antes, favoritos, playlists e contagens de reprodução viviam em
`remember { mutableStateOf(...) }` dentro do `setContent`, com persistência
manual em SharedPreferences (JSON) — estado perdido quando o processo
morria e sem esquema.

Agora:

| Estado | Antes | Agora |
|---|---|---|
| Favoritos | `SharedPreferences` (`favorites`, StringSet) | Room `favorites` (`FavoriteEntity`) |
| Playlists | `SharedPreferences` (`playlists`, JSON) | Room `playlists` (`PlaylistEntity`) |
| Contagens de reprodução | `SharedPreferences` (`play_counts`, JSON) | DataStore `gaplin_prefs` (`play_counts_json`) |

- `LibraryViewModel` (AndroidViewModel) expõe `favoriteUris`, `playlists` e
  `playCounts` como `StateFlow`; a MainActivity observa com
  `collectAsState()` e delega `toggleFavorite`, `updatePlaylists`,
  `recordPlay` e `refreshFavorites`.
- `LocalPlaylist` saiu da MainActivity (era `private`) para arquivo próprio.
- **Migração única**: na primeira abertura após a 1.4.43, o ViewModel lê o
  SharedPreferences antigo, grava no Room/DataStore e apaga as chaves
  antigas. Nada é perdido.

## O que ainda está na MainActivity

O catálogo (varredura da biblioteca), o estado do player, a navegação e as
demais telas continuam na MainActivity (2.884 linhas). A extração completa
(ViewModel do player, telas em arquivos separados, Navigation) é o próximo
passo de fundação — ver o relatório da varredura total (Lote 4, item 16).

## Dependências novas (1.4.43)

- `androidx.lifecycle:lifecycle-viewmodel-compose` (e `viewmodel-ktx`)
- `androidx.room:room-runtime` + `room-ktx` + `room-compiler` (via KSP)
- `androidx.datastore:datastore-preferences`
- Plugin KSP `2.2.20-1.0.29` (Kotlin 2.2.20)
