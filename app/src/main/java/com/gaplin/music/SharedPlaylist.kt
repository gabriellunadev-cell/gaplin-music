package com.gaplin.music

import org.json.JSONArray
import org.json.JSONObject

/**
 * Playlists compartilháveis (1.4.45, bloco 2): modelo de troca entre aparelhos.
 *
 * Uma playlist compartilhada é só dados — JSON puro, sem servidor. O mesmo
 * JSON viaja por intent do Android, área de transferência ou arquivo, e no
 * futuro pela VPS (ver `PlaylistShareService` e `docs/VPS-INTEGRATION.md`).
 *
 * Formato do JSON:
 * ```
 * {
 *   "format": "gaplin-shared-playlist",
 *   "version": 1,
 *   "id": "uuid-da-playlist",
 *   "name": "Treino",
 *   "description": "",
 *   "author": "Gabriel",
 *   "items": [
 *     {
 *       "title": "Música Um",
 *       "artist": "Artista A",
 *       "type": "audio",
 *       "downloadUrl": "https://www.youtube.com/watch?v=...",
 *       "coverUrl": "https://.../capa.jpg",
 *       "durationMs": 183000
 *     }
 *   ]
 * }
 * ```
 *
 * O `downloadUrl` é o link que o yt-dlp resolveu / a origem do download.
 * Itens antigos (ou faixas só locais) não têm link: ficam com string vazia
 * e a importação os lista como "sem link para baixar" em vez de quebrar.
 *
 * Código curto: `GAPLIN1:<base64url do JSON, sem padding>`, e o link
 * `gaplin://playlist?code=GAPLIN1:...`. O `parseShareInput` aceita os três
 * formatos (JSON cru, código ou link).
 *
 * Sem dependência nova: usa org.json (já presente no runtime do Android e
 * como `testImplementation`) e um codec Base64 URL-safe em Kotlin puro
 * (minSdk 24 não tem `java.util.Base64`, e `android.util.Base64` quebraria
 * os testes unitários na JVM).
 */

/** Áudio ou vídeo. Só existem estes dois tipos; o `when` que lê o JSON tem `else`. */
enum class SharedMediaType(val jsonValue: String) {
    AUDIO("audio"),
    VIDEO("video");

    companion object {
        fun fromJson(value: String?): SharedMediaType =
            entries.firstOrNull { it.jsonValue == value?.trim()?.lowercase() } ?: AUDIO
    }
}

/** Um item de playlist compartilhada: título, artista, tipo, link, capa e duração. */
data class SharedPlaylistItem(
    val title: String,
    val artist: String = "",
    val type: SharedMediaType = SharedMediaType.AUDIO,
    /** Link de download da música/vídeo (origem que o yt-dlp resolveu). Vazio = sem link. */
    val downloadUrl: String = "",
    val coverUrl: String = "",
    val durationMs: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject()
        .put("title", title)
        .put("artist", artist)
        .put("type", type.jsonValue)
        .put("downloadUrl", downloadUrl)
        .put("coverUrl", coverUrl)
        .put("durationMs", durationMs)

    companion object {
        fun fromJson(json: JSONObject): SharedPlaylistItem = SharedPlaylistItem(
            title = json.optString("title"),
            artist = json.optString("artist"),
            type = SharedMediaType.fromJson(json.optString("type")),
            downloadUrl = json.optString("downloadUrl"),
            coverUrl = json.optString("coverUrl"),
            durationMs = json.optLong("durationMs")
        )
    }
}

/** Playlist no formato de troca (exportar/importar/VPS). */
data class SharedPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val author: String = "",
    val items: List<SharedPlaylistItem> = emptyList()
) {
    fun toJson(): JSONObject {
        val itemsArray = JSONArray()
        items.forEach { itemsArray.put(it.toJson()) }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", FORMAT_VERSION)
            .put("id", id)
            .put("name", name)
            .put("description", description)
            .put("author", author)
            .put("items", itemsArray)
    }

    fun toJsonString(pretty: Boolean = false): String =
        if (pretty) toJson().toString(2) else toJson().toString()

    /** Código curto para colar/enviar: `GAPLIN1:<base64url do JSON>`. */
    fun toShareCode(): String =
        SHARE_CODE_PREFIX + Base64Url.encode(toJsonString().toByteArray(Charsets.UTF_8))

    /** Link identificador da playlist: `gaplin://playlist?code=GAPLIN1:...`. */
    fun toShareLink(): String = SHARE_LINK_SCHEME + toShareCode()

    companion object {
        const val FORMAT = "gaplin-shared-playlist"
        const val FORMAT_VERSION = 1
        const val SHARE_CODE_PREFIX = "GAPLIN1:"
        const val SHARE_LINK_SCHEME = "gaplin://playlist?code="

        fun fromJson(json: JSONObject): SharedPlaylist {
            val format = json.optString("format")
            require(format.isEmpty() || format == FORMAT) {
                "Formato de playlist não reconhecido: $format"
            }
            val name = json.optString("name").trim()
            require(name.isNotEmpty()) { "A playlist não tem nome." }
            val itemsArray = json.optJSONArray("items") ?: JSONArray()
            val items = buildList {
                for (index in 0 until itemsArray.length()) {
                    val itemJson = itemsArray.optJSONObject(index) ?: continue
                    val item = SharedPlaylistItem.fromJson(itemJson)
                    // Item sem título e sem link não carrega nada: descarta.
                    if (item.title.isBlank() && item.downloadUrl.isBlank()) continue
                    add(item.copy(title = item.title.ifBlank { "Sem título" }))
                }
            }
            return SharedPlaylist(
                id = json.optString("id"),
                name = name,
                description = json.optString("description"),
                author = json.optString("author"),
                items = items
            )
        }

        fun fromJsonString(raw: String): SharedPlaylist =
            runCatching { fromJson(JSONObject(raw)) }.getOrElse { error ->
                throw IllegalArgumentException(
                    "Não foi possível ler o JSON da playlist: ${error.message}", error
                )
            }

        /**
         * Aceita o que o usuário colar: JSON cru, código `GAPLIN1:...`, link
         * `gaplin://playlist?code=...`, link `https://...?code=...` (formato
         * futuro da VPS) ou o código base64 "nu" (sem o prefixo).
         */
        fun parseShareInput(raw: String): Result<SharedPlaylist> = runCatching {
            val input = raw.trim()
            require(input.isNotEmpty()) { "Cole o código, o link ou o JSON da playlist." }
            val jsonText = if (input.startsWith("{")) {
                input
            } else {
                val code = extractCode(input)
                    ?: throw IllegalArgumentException(
                        "Não reconheci este código ou link. Cole o código GAPLIN1:..., " +
                            "o link gaplin://playlist?code=... ou o JSON da playlist."
                    )
                String(
                    Base64Url.decode(code.removePrefix(SHARE_CODE_PREFIX)),
                    Charsets.UTF_8
                )
            }
            fromJsonString(jsonText)
        }

        private fun extractCode(input: String): String? {
            // "?code=..." (link gaplin:// ou https:// da VPS), até o próximo "&" ou espaço.
            val fromParam = input.substringAfter("code=", "")
                .substringBefore("&").substringBefore(" ").trim()
            if (fromParam.startsWith(SHARE_CODE_PREFIX)) return fromParam
            if (input.startsWith(SHARE_CODE_PREFIX)) return input.substringBefore(" ").trim()
            // Código base64 "nu": longo e só com caracteres base64url.
            val bare = input.substringBefore(" ").trim()
            if (bare.length >= 24 && bare.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == '=' }) {
                return bare
            }
            return null
        }
    }
}

/**
 * Base64 URL-safe sem padding, em Kotlin puro (sem `java.util.Base64`, que
 * só existe a partir da API 26, e sem `android.util.Base64`, que não roda
 * nos testes unitários da JVM).
 */
internal object Base64Url {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encode(bytes: ByteArray): String {
        val out = StringBuilder((bytes.size * 4 + 2) / 3)
        var index = 0
        while (index < bytes.size) {
            val b0 = bytes[index].toInt() and 0xFF
            val b1 = if (index + 1 < bytes.size) bytes[index + 1].toInt() and 0xFF else 0
            val b2 = if (index + 2 < bytes.size) bytes[index + 2].toInt() and 0xFF else 0
            val remaining = bytes.size - index
            out.append(ALPHABET[b0 ushr 2])
            out.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (remaining > 1) out.append(ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
            if (remaining > 2) out.append(ALPHABET[b2 and 0x3F])
            index += 3
        }
        return out.toString()
    }

    fun decode(text: String): ByteArray {
        val clean = text.trim().trimEnd('=')
        // Entrada vazia decodifica para vazio: encode de ByteArray(0) é "".
        if (clean.isEmpty()) return ByteArray(0)
        require(clean.length % 4 != 1) { "Código com tamanho inválido." }
        require(clean.all { it in ALPHABET }) { "Código com caracteres inválidos." }
        val result = ArrayList<Byte>(clean.length * 3 / 4 + 3)
        var index = 0
        while (index < clean.length) {
            val c0 = ALPHABET.indexOf(clean[index])
            val c1 = if (index + 1 < clean.length) ALPHABET.indexOf(clean[index + 1]) else 0
            val c2 = if (index + 2 < clean.length) ALPHABET.indexOf(clean[index + 2]) else 0
            val c3 = if (index + 3 < clean.length) ALPHABET.indexOf(clean[index + 3]) else 0
            val remaining = clean.length - index
            result.add(((c0 shl 2) or (c1 ushr 4)).toByte())
            if (remaining > 2) result.add((((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte())
            if (remaining > 3) result.add((((c2 and 0x03) shl 6) or c3).toByte())
            index += 4
        }
        return result.toByteArray()
    }
}
