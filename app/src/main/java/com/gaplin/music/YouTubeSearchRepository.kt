package com.gaplin.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class RemoteMediaKind { VIDEO, PLAYLIST, CHANNEL }

data class SearchPage(
    val results: List<RemoteMediaResult>,
    /** Token da proxima pagina (`continuationItemRenderer`); nulo quando acabou. */
    val continuationToken: String?
)

internal interface MediaSearchProvider {
    val id: String
    suspend fun search(query: String): List<RemoteMediaResult>
    suspend fun searchPage(query: String): SearchPage = SearchPage(search(query), null)
}

private class YouTubeHtmlSearchProvider : MediaSearchProvider {
    override val id: String = "youtube"
    override suspend fun search(query: String): List<RemoteMediaResult> =
        YouTubeSearchRepository.searchYouTubeHtml(query).results
    override suspend fun searchPage(query: String): SearchPage =
        YouTubeSearchRepository.searchYouTubeHtml(query)
}

data class RemoteMediaResult(
    val id: String,
    val title: String,
    val author: String,
    val duration: String,
    val thumbnailUrl: String?,
    val url: String,
    val kind: RemoteMediaKind = RemoteMediaKind.VIDEO,
    val subtitle: String = ""
)

object YouTubeSearchRepository {
    private val providers = java.util.concurrent.ConcurrentHashMap<String, MediaSearchProvider>().apply {
        put("youtube", YouTubeHtmlSearchProvider())
    }

    internal fun registerProvider(provider: MediaSearchProvider) {
        val id = provider.id.trim().lowercase()
        require(id.isNotEmpty()) { "O provedor precisa ter um identificador." }
        providers[id] = provider
    }

    internal fun unregisterProvider(providerId: String) {
        val id = providerId.trim().lowercase()
        if (id != "youtube") providers.remove(id)
    }

    suspend fun search(query: String): List<RemoteMediaResult> =
        search(query, providerId = "youtube")

    suspend fun search(query: String, providerId: String): List<RemoteMediaResult> {
        val provider = providers[providerId.lowercase()]
            ?: throw IllegalArgumentException("Provedor de pesquisa não reconhecido: $providerId")
        return provider.search(query)
    }

    /** Primeira pagina da busca, com o token da proxima pagina quando houver. */
    suspend fun searchPage(query: String): SearchPage =
        searchPage(query, providerId = "youtube")

    suspend fun searchPage(query: String, providerId: String): SearchPage {
        val provider = providers[providerId.lowercase()]
            ?: throw IllegalArgumentException("Provedor de pesquisa não reconhecido: $providerId")
        return provider.searchPage(query)
    }

    /**
     * Proxima pagina de uma busca, via `youtubei/v1/search` com o token de
     * continuacao da pagina anterior. Mecanismo validado fora do app (a resposta
     * traz `appendContinuationItemsAction` com ~20 `videoRenderer` novos e outro
     * token); no aparelho, uma falha aqui so afeta o botao "Carregar mais".
     */
    suspend fun searchMore(continuationToken: String): SearchPage = withContext(Dispatchers.IO) {
        require(continuationToken.isNotBlank()) { "Não há mais resultados para carregar." }
        val body = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB")
                    put("clientVersion", innertubeClientVersion)
                    put("hl", "pt-BR")
                    put("gl", "BR")
                })
            })
            put("continuation", continuationToken)
        }
        val connection = (URL(
            "https://www.youtube.com/youtubei/v1/search?key=$innertubeApiKey&prettyPrint=false"
        ).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.7")
            setRequestProperty("Referer", "https://www.youtube.com/")
            doOutput = true
        }
        try {
            connection.outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(body.toString()) }
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("O YouTube não respondeu à continuação da lista (HTTP $status). Tente novamente.")
            }
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(json)
            val results = mutableListOf<RemoteMediaResult>()
            val seen = hashSetOf<String>()
            root.optJSONArray("onResponseReceivedCommands")?.let { commands ->
                for (index in 0 until commands.length()) {
                    val items = commands.optJSONObject(index)
                        ?.optJSONObject("appendContinuationItemsAction")
                        ?.optJSONArray("continuationItems")
                    if (items != null) collectRenderers(items, results, seen)
                }
            }
            if (results.isEmpty()) {
                // Formato inesperado: tenta a varredura geral antes de desistir.
                collectRenderers(root, results, seen)
            }
            SearchPage(results, findContinuationToken(root))
        } catch (error: Exception) {
            if (error is IllegalStateException) throw error
            GaplinLog.w("Search", "carregar mais resultados falhou: ${error.message}")
            throw IllegalStateException("Não foi possível carregar mais resultados: ${error.message ?: "erro de rede"}.")
        } finally {
            connection.disconnect()
        }
    }

    internal suspend fun searchYouTubeHtml(query: String): SearchPage = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        require(cleanQuery.isNotEmpty()) { "Digite o nome de uma música, artista ou vídeo." }
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val initialData = fetchInitialData("https://www.youtube.com/results?search_query=$encoded&hl=pt-BR&gl=BR")
        val results = mutableListOf<RemoteMediaResult>()
        val seen = hashSetOf<String>()
        collectRenderers(initialData, results, seen)
        SearchPage(results, findContinuationToken(initialData))
    }

    /**
     * Loads playable entries from a channel's Videos page or a playlist page.
     * Channel cards and playlistVideoRenderer entries are normalized into the same
     * RemoteMediaResult shape used by search and the durable download queue.
     */
    suspend fun loadCollectionItems(collection: RemoteMediaResult): List<RemoteMediaResult> = withContext(Dispatchers.IO) {
        require(collection.kind == RemoteMediaKind.CHANNEL || collection.kind == RemoteMediaKind.PLAYLIST) {
            "Selecione um canal ou uma playlist para listar os vídeos."
        }
        val pageUrl = when (collection.kind) {
            RemoteMediaKind.CHANNEL -> collection.url.trimEnd('/') + "/videos?view=0&sort=dd&shelf_id=0"
            RemoteMediaKind.PLAYLIST -> collection.url
            RemoteMediaKind.VIDEO -> error("Vídeo individual não possui uma lista de conteúdos.")
        }
        val initialData = fetchInitialData(pageUrl)
        val entries = mutableListOf<RemoteMediaResult>()
        val seen = hashSetOf<String>()
        collectRenderers(initialData, entries, seen)
        entries.filter { it.kind == RemoteMediaKind.VIDEO }
    }

    // Cliente web do YouTube usado pela continuacao: a chave e a versao sao
    // lidas da propria pagina de busca a cada pesquisa. Os valores iniciais sao
    // a chave publica do cliente web (embutida em toda pagina do youtube.com,
    // nao e credencial do usuario nem segredo do app) e uma versao conhecida.
    @Volatile
    private var innertubeApiKey: String = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    @Volatile
    private var innertubeClientVersion: String = "2.20240111.09.00"

    private fun rememberInnertubeClient(html: String) {
        Regex("""INNERTUBE_API_KEY":"([^"]+)""").find(html)?.groupValues?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }?.let { innertubeApiKey = it }
        Regex("""INNERTUBE_CONTEXT_CLIENT_VERSION":"([^"]+)""").find(html)?.groupValues?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }?.let { innertubeClientVersion = it }
    }

    /**
     * Token da proxima pagina dentro de um `continuationItemRenderer`. Prefere o
     * da lista de resultados (`CONTINUATION_TRIGGER_ON_ITEM_SHOWN`) aos tokens
     * dos filtros do cabecalho, que devolveriam so uma categoria.
     */
    private fun findContinuationToken(value: Any?): String? {
        val candidates = mutableListOf<Pair<String?, String>>()
        collectContinuationTokens(value, candidates)
        return candidates.firstOrNull { it.first == "CONTINUATION_TRIGGER_ON_ITEM_SHOWN" }?.second
            ?: candidates.firstOrNull()?.second
    }

    private fun collectContinuationTokens(value: Any?, output: MutableList<Pair<String?, String>>) {
        when (value) {
            is JSONObject -> {
                value.optJSONObject("continuationItemRenderer")?.let { renderer ->
                    val token = renderer.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")?.optString("token").orEmpty()
                    if (token.isNotBlank()) {
                        output += renderer.optString("trigger").takeIf { it.isNotBlank() } to token
                    }
                }
                val keys = value.keys()
                while (keys.hasNext()) collectContinuationTokens(value.opt(keys.next()), output)
            }
            is JSONArray -> for (index in 0 until value.length()) collectContinuationTokens(value.opt(index), output)
        }
    }

    private fun fetchInitialData(pageUrl: String): JSONObject {
        val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36")
            setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.7")
            setRequestProperty("Referer", "https://www.youtube.com/")
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("O YouTube não respondeu à lista (HTTP $status). Tente novamente.")
            }
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            rememberInnertubeClient(html)
            return extractInitialData(html)
        } catch (error: Exception) {
            if (error is IllegalStateException) throw error
            GaplinLog.w("Search", "carregar canal/playlist falhou: ${error.message}")
            throw IllegalStateException("Não foi possível carregar os vídeos deste canal ou playlist: ${error.message ?: "erro de rede"}.")
        } finally {
            connection.disconnect()
        }
    }

    private fun extractInitialData(html: String): JSONObject {
        // Parse only JSON that immediately follows a real ytInitialData assignment.
        // Other inline scripts can contain unrelated JavaScript objects.
        val assignment = Regex(
            """(?:var\s+ytInitialData|let\s+ytInitialData|const\s+ytInitialData|window\["ytInitialData"\]|window\['ytInitialData'\]|ytInitialData)\s*="""
        )
        val matches = assignment.findAll(html).toList()
        for (match in matches) {
            var jsonStart = match.range.last + 1
            while (jsonStart < html.length && html[jsonStart].isWhitespace()) jsonStart++
            if (jsonStart >= html.length || html[jsonStart] != '{') continue

            var depth = 0
            var inString = false
            var escaped = false
            for (index in jsonStart until html.length) {
                val char = html[index]
                if (inString) {
                    when {
                        escaped -> escaped = false
                        char == '\\' -> escaped = true
                        char == '"' -> inString = false
                    }
                } else {
                    when (char) {
                        '"' -> inString = true
                        '{' -> depth++
                        '}' -> {
                            depth--
                            if (depth == 0) {
                                val parsed = runCatching {
                                    JSONObject(html.substring(jsonStart, index + 1))
                                }.getOrNull()
                                if (parsed != null) return parsed
                                break
                            }
                        }
                    }
                }
            }
        }

        val lower = html.lowercase()
        when {
            "consent.youtube.com" in lower || "before you continue to youtube" in lower ->
                throw IllegalStateException("O YouTube pediu confirmação de consentimento. Tente novamente mais tarde.")
            "unusual traffic" in lower || "automated requests" in lower ->
                throw IllegalStateException("O YouTube limitou temporariamente esta pesquisa. Aguarde um pouco e tente novamente.")
            "sign in to confirm" in lower ->
                throw IllegalStateException("O YouTube exige uma verificação para mostrar estes resultados.")
            else ->
                throw IllegalStateException("O YouTube não entregou resultados em um formato reconhecido. Tente novamente.")
        }
    }

    private fun collectRenderers(
        value: Any?,
        output: MutableList<RemoteMediaResult>,
        seen: MutableSet<String>
    ) {
        when (value) {
            is JSONObject -> {
                listOf("videoRenderer", "gridVideoRenderer", "playlistVideoRenderer").forEach { rendererKey ->
                    value.optJSONObject(rendererKey)?.let { renderer ->
                        parseVideo(renderer)?.let { item ->
                            if (seen.add("video:${item.id}")) output += item
                        }
                    }
                }
                value.optJSONObject("playlistRenderer")?.let { renderer ->
                    parsePlaylist(renderer)?.let { item ->
                        if (seen.add("playlist:${item.id}")) output += item
                    }
                }
                value.optJSONObject("channelRenderer")?.let { renderer ->
                    parseChannel(renderer)?.let { item ->
                        if (seen.add("channel:${item.id}")) output += item
                    }
                }
                val keys = value.keys()
                while (keys.hasNext()) collectRenderers(value.opt(keys.next()), output, seen)
            }
            is JSONArray -> {
                for (index in 0 until value.length()) collectRenderers(value.opt(index), output, seen)
            }
        }
    }

    private fun parseVideo(renderer: JSONObject): RemoteMediaResult? {
        val id = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = text(renderer.optJSONObject("title")).ifBlank { "Vídeo do YouTube" }
        val author = text(renderer.optJSONObject("ownerText"))
            .ifBlank { text(renderer.optJSONObject("shortBylineText")) }
            .ifBlank { text(renderer.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube" }
        val duration = text(renderer.optJSONObject("lengthText"))
            .ifBlank { renderer.optJSONObject("thumbnailOverlays")
                ?.let { findTextWithKey(it, "text") }.orEmpty() }
        return RemoteMediaResult(
            id = id,
            title = title,
            author = author,
            duration = duration,
            thumbnailUrl = thumbnail(renderer),
            url = "https://www.youtube.com/watch?v=$id",
            kind = RemoteMediaKind.VIDEO,
            subtitle = text(renderer.optJSONObject("viewCountText"))
        )
    }

    private fun parsePlaylist(renderer: JSONObject): RemoteMediaResult? {
        val id = renderer.optString("playlistId").takeIf { it.isNotBlank() } ?: return null
        val title = text(renderer.optJSONObject("title")).ifBlank { "Playlist do YouTube" }
        val author = text(renderer.optJSONObject("shortBylineText"))
            .ifBlank { text(renderer.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube" }
        val count = text(renderer.optJSONObject("videoCountText"))
        return RemoteMediaResult(
            id = id,
            title = title,
            author = author,
            duration = "",
            thumbnailUrl = thumbnail(renderer),
            url = "https://www.youtube.com/playlist?list=$id",
            kind = RemoteMediaKind.PLAYLIST,
            subtitle = count
        )
    }

    private fun parseChannel(renderer: JSONObject): RemoteMediaResult? {
        val id = renderer.optString("channelId").takeIf { it.isNotBlank() } ?: return null
        val title = text(renderer.optJSONObject("title")).ifBlank { return null }
        return RemoteMediaResult(
            id = id,
            title = title,
            author = "Canal do YouTube",
            duration = "",
            thumbnailUrl = thumbnail(renderer),
            url = "https://www.youtube.com/channel/$id",
            kind = RemoteMediaKind.CHANNEL,
            subtitle = text(renderer.optJSONObject("videoCountText"))
        )
    }

    private fun text(value: JSONObject?): String {
        if (value == null) return ""
        value.optString("simpleText").takeIf { it.isNotBlank() }?.let { return it }
        val runs = value.optJSONArray("runs") ?: return ""
        return buildString {
            for (index in 0 until runs.length()) {
                append(runs.optJSONObject(index)?.optString("text").orEmpty())
            }
        }.trim()
    }

    private fun thumbnail(renderer: JSONObject): String? {
        val thumbnails = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: return null
        for (index in thumbnails.length() - 1 downTo 0) {
            val url = thumbnails.optJSONObject(index)?.optString("url").orEmpty()
            if (url.isNotBlank()) return url.replace("&amp;", "&").let {
                if (it.startsWith("//")) "https:$it" else it
            }
        }
        return null
    }

    private fun findTextWithKey(value: JSONObject, key: String): String {
        val direct = value.optString(key)
        if (direct.isNotBlank()) return direct
        val keys = value.keys()
        while (keys.hasNext()) {
            val child = value.opt(keys.next())
            when (child) {
                is JSONObject -> findTextWithKey(child, key).takeIf { it.isNotBlank() }?.let { return it }
                is JSONArray -> for (index in 0 until child.length()) {
                    val item = child.optJSONObject(index) ?: continue
                    findTextWithKey(item, key).takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return ""
    }
}
