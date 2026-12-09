package com.gaplin.music

import org.json.JSONArray
import org.json.JSONObject

/**
 * Metadados de uma faixa dentro de uma playlist criada no Gaplin
 * (1.4.45, bloco 2 — playlists compartilháveis).
 *
 * Antes a playlist guardava só o URI local (`trackUris`); agora cada item
 * guarda também título, artista, tipo (áudio/vídeo), o LINK DE DOWNLOAD da
 * música/vídeo (a URL que o yt-dlp resolveu / origem do download), capa e
 * duração. O `uri` continua sendo a chave para tocar o arquivo local; o
 * `downloadUrl` é o que permite baixar a faixa de novo em outro aparelho.
 *
 * Itens antigos não têm metadados: `tracks` fica vazio e a exportação usa
 * os dados do catálogo (título/artista/duração/capa) com `downloadUrl`
 * vazio — o app trata isso na importação ("sem link para baixar").
 */
data class PlaylistTrack(
    /** URI local do arquivo (`content://...`); vazio em itens importados ainda não baixados. */
    val uri: String,
    val title: String = "",
    val artist: String = "",
    val type: SharedMediaType = SharedMediaType.AUDIO,
    /** Link de download (origem do yt-dlp). Vazio = faixa só local, sem link conhecido. */
    val downloadUrl: String = "",
    val coverUrl: String = "",
    val durationMs: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject()
        .put("uri", uri)
        .put("title", title)
        .put("artist", artist)
        .put("type", type.jsonValue)
        .put("downloadUrl", downloadUrl)
        .put("coverUrl", coverUrl)
        .put("durationMs", durationMs)

    companion object {
        fun fromJson(json: JSONObject): PlaylistTrack = PlaylistTrack(
            uri = json.optString("uri"),
            title = json.optString("title"),
            artist = json.optString("artist"),
            type = SharedMediaType.fromJson(json.optString("type")),
            downloadUrl = json.optString("downloadUrl"),
            coverUrl = json.optString("coverUrl"),
            durationMs = json.optLong("durationMs")
        )
    }
}

/** Playlist criada pelo usuário (antes era uma classe privada da MainActivity). */
data class LocalPlaylist(
    val id: String,
    val name: String,
    val trackUris: List<String>,
    /** Metadados das faixas, alinhados por [PlaylistTrack.uri]. Vazio = playlist antiga. */
    val tracks: List<PlaylistTrack> = emptyList()
)

/** Serializa os metadados das faixas para a coluna `trackSourcesJson` do Room. */
internal fun List<PlaylistTrack>.toJsonString(): String {
    val array = JSONArray()
    forEach { array.put(it.toJson()) }
    return array.toString()
}

/** Lê os metadados das faixas; JSON vazio ou inválido vira lista vazia (playlist antiga). */
internal fun parsePlaylistTracks(json: String): List<PlaylistTrack> =
    runCatching {
        val array = JSONArray(json)
        buildList {
            for (index in 0 until array.length()) {
                add(PlaylistTrack.fromJson(array.optJSONObject(index) ?: continue))
            }
        }
    }.getOrDefault(emptyList())
