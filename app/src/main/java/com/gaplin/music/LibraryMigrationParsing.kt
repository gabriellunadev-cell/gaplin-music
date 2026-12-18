package com.gaplin.music

import org.json.JSONArray

/**
 * Parsing puro (sem Android) do formato antigo de persistência, usado pela
 * migração única do LibraryViewModel e coberto por testes unitários.
 */
internal object LibraryMigrationParsing {

    /** URIs de faixas guardados como JSON (Room) ou no formato antigo. */
    fun parseTrackUris(json: String): List<String> =
        runCatching {
            val array = JSONArray(json)
            (0 until array.length()).map { array.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

    /** Playlists do SharedPreferences antigo (`playlists`, array JSON). */
    fun parseLegacyPlaylists(raw: String): List<LocalPlaylist> =
        runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val tracks = item.optJSONArray("tracks") ?: JSONArray()
                    val uris = (0 until tracks.length())
                        .map { tracks.optString(it) }
                        .filter { it.isNotBlank() }
                    val id = item.optString("id")
                    val name = item.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) add(LocalPlaylist(id, name, uris))
                }
            }
        }.getOrDefault(emptyList())
}
