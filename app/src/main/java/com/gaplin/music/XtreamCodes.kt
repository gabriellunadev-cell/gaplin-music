package com.gaplin.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Canais de TV com Xtream Codes (1.4.45, bloco 4): o usuário informa os
 * dados do próprio painel Xtream Codes (servidor, usuário e senha) e o app
 * lista os canais ao vivo e o VOD (filmes/séries) desse painel, tocando
 * tudo no player de vídeo existente (Media3/ExoPlayer).
 *
 * Sem dependência nova: só [HttpURLConnection] + `org.json`, no mesmo
 * padrão do [RadioBrowserRepository] (bloco 3). Sem servidor de teste e
 * sem credenciais no código — o fluxo só funciona com os dados do usuário.
 *
 * Privacidade: as credenciais ficam SÓ no aparelho, em DataStore (ver
 * [GaplinPreferences.xtreamCredentials]), e nunca vão para logs — nenhuma
 * mensagem de erro inclui servidor, usuário ou senha. Detalhes em
 * `docs/XTREAM.md`.
 *
 * 1.4.48: o `get_short_epg` devolve título e descrição em base64, e alguns
 * painéis codificam também nomes de categorias/streams — tudo é decodificado
 * em [XtreamCodesRepository.decodeXtreamBase64], com fallback seguro para o
 * texto original quando a decodificação falha.
 */

/** Credenciais do painel Xtream Codes do usuário. */
data class XtreamCredentials(
    val server: String,
    val username: String,
    val password: String
) {
    /** Servidor normalizado (sem `player_api.php`, sem barra no fim). */
    val normalizedServer: String get() = XtreamCodesRepository.normalizeServer(server)

    /** Só o endereço, para exibir na tela ("provedor.com:8080"). */
    val hostLabel: String
        get() = normalizedServer
            .substringAfter("://", normalizedServer)
            .substringBefore("/")

    fun toJson(): JSONObject = JSONObject().apply {
        put("server", server)
        put("username", username)
        put("password", password)
    }

    companion object {
        fun fromJson(json: JSONObject): XtreamCredentials? = runCatching {
            val server = json.optString("server").trim()
            val username = json.optString("username").trim()
            val password = json.optString("password")
            if (server.isBlank() || username.isBlank() || password.isBlank()) return null
            XtreamCredentials(server, username, password)
        }.getOrNull()
    }
}

/** Resultado de uma chamada: dado, ou mensagem de erro em linguagem simples. */
sealed class XtreamResult<out T> {
    data class Success<T>(val data: T) : XtreamResult<T>()
    data class Failure(val message: String) : XtreamResult<Nothing>()
}

data class XtreamCategory(
    val categoryId: String,
    val name: String,
    val parentId: Int = 0
)

data class XtreamLiveStream(
    val streamId: Int,
    val name: String,
    val icon: String,
    val categoryId: String,
    val epgChannelId: String,
    val tvArchive: Boolean
)

data class XtreamVodStream(
    val streamId: Int,
    val name: String,
    val icon: String,
    /** Capa do filme/série (quando o painel informa; senão, igual a [icon]). */
    val cover: String,
    val rating: Double,
    val plot: String,
    val categoryId: String,
    /** Ex.: "mp4", "mkv" — define a extensão da URL do stream. */
    val containerExtension: String
) {
    val ratingLabel: String
        get() = if (rating > 0.0) "★ %.1f".format(Locale.US, rating) else ""
}

data class XtreamAccountInfo(
    val status: String,
    /** Expiração em segundos (epoch); 0 = sem data (vitalícia). */
    val expiresEpoch: Long,
    val maxConnections: String
) {
    val isExpired: Boolean
        get() = expiresEpoch > 0 && expiresEpoch * 1000L < System.currentTimeMillis()

    /** "Ativa até 12/03/2027" / "Ativa (sem data de expiração)". */
    val statusLabel: String
        get() {
            if (status.equals("Trial", ignoreCase = true)) return "Teste grátis"
            if (expiresEpoch <= 0) return "Ativa (sem data de expiração)"
            val date = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))
                .format(Date(expiresEpoch * 1000L))
            return "Ativa até $date"
        }
}

/** Um programa da grade (EPG curto): título + início/fim. */
data class XtreamEpgEntry(
    val title: String,
    val startEpoch: Long,
    val stopEpoch: Long,
    val description: String
) {
    /**
     * "10:00–11:00" no horário local do aparelho; vazio quando o painel não
     * informou início/fim válidos.
     */
    val timeRangeLabel: String
        get() {
            if (startEpoch <= 0 || stopEpoch <= 0) return ""
            val format = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
            return "${format.format(Date(startEpoch * 1000L))}–${format.format(Date(stopEpoch * 1000L))}"
        }
}

object XtreamCodesRepository {
    private const val USER_AGENT = "GaplinMusic/1.4.48 (Android)"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    /**
     * Normaliza o endereço digitado: remove espaços e barra final, tira um
     * eventual `/player_api.php` colado pelo usuário e, sem esquema,
     * assume `http://` — a maioria dos painéis Xtream roda em HTTP com
     * porta (ex.: `http://provedor.com:8080`).
     */
    fun normalizeServer(raw: String): String {
        var server = raw.trim().removeSuffix("/")
        if (server.endsWith("/player_api.php", ignoreCase = true)) {
            server = server.dropLast("/player_api.php".length)
        }
        if ("://" !in server) server = "http://$server"
        return server.removeSuffix("/")
    }

    /** Autentica no painel e devolve o estado da conta (ativa/expirada). */
    suspend fun authenticate(credentials: XtreamCredentials): XtreamResult<XtreamAccountInfo> =
        withContext(Dispatchers.IO) {
            val url = playerApiUrl(credentials, null)
            val (code, body) = get(url)
            if (code == 401 || code == 403) {
                return@withContext XtreamResult.Failure(
                    "Usuário ou senha inválidos. Confira os dados do seu painel Xtream Codes."
                )
            }
            if (body == null) {
                return@withContext XtreamResult.Failure(friendlyError(code, null))
            }
            val info = parseAccountInfo(body)
                ?: return@withContext XtreamResult.Failure(
                    "O servidor respondeu de um jeito inesperado. Confira o endereço e tente de novo."
                )
            if (info.isExpired) {
                return@withContext XtreamResult.Failure(
                    "Sua assinatura expirou. Fale com o seu provedor para renovar."
                )
            }
            if (!info.status.equals("Active", ignoreCase = true) &&
                !info.status.equals("Trial", ignoreCase = true)
            ) {
                return@withContext XtreamResult.Failure(
                    "O acesso está bloqueado no painel do provedor. Fale com o seu provedor."
                )
            }
            XtreamResult.Success(info)
        }

    /** Categorias dos canais ao vivo. */
    suspend fun getLiveCategories(credentials: XtreamCredentials): XtreamResult<List<XtreamCategory>> =
        fetchCategories(credentials, "get_live_categories")

    /** Categorias do VOD (filmes/séries). */
    suspend fun getVodCategories(credentials: XtreamCredentials): XtreamResult<List<XtreamCategory>> =
        fetchCategories(credentials, "get_vod_categories")

    /**
     * Canais ao vivo. Sem [categoryId] o painel devolve TODOS os canais
     * (pode ser uma lista grande); com categoria, só os dela.
     */
    suspend fun getLiveStreams(
        credentials: XtreamCredentials,
        categoryId: String? = null
    ): XtreamResult<List<XtreamLiveStream>> = withContext(Dispatchers.IO) {
        val params: Map<String, String> = if (categoryId.isNullOrBlank()) emptyMap()
        else mapOf("category_id" to categoryId.orEmpty())
        val (code, body) = get(playerApiUrl(credentials, "get_live_streams", params))
        if (body == null) return@withContext XtreamResult.Failure(friendlyError(code, null))
        val streams = parseLiveStreams(body)
            ?: return@withContext XtreamResult.Failure(
                "O servidor respondeu de um jeito inesperado. Tente de novo."
            )
        XtreamResult.Success(streams)
    }

    /** Filmes/séries do VOD. Sem [categoryId], o painel devolve todos. */
    suspend fun getVodStreams(
        credentials: XtreamCredentials,
        categoryId: String? = null
    ): XtreamResult<List<XtreamVodStream>> = withContext(Dispatchers.IO) {
        val params: Map<String, String> = if (categoryId.isNullOrBlank()) emptyMap()
        else mapOf("category_id" to categoryId.orEmpty())
        val (code, body) = get(playerApiUrl(credentials, "get_vod_streams", params))
        if (body == null) return@withContext XtreamResult.Failure(friendlyError(code, null))
        val streams = parseVodStreams(body)
            ?: return@withContext XtreamResult.Failure(
                "O servidor respondeu de um jeito inesperado. Tente de novo."
            )
        XtreamResult.Success(streams)
    }

    /**
     * Grade curta do canal (EPG): os próximos programas, quando o painel
     * informa. Opcional — qualquer falha devolve lista vazia, sem erro,
     * para nunca atrapalhar a reprodução. Título e descrição vêm em base64
     * do painel e são decodificados em [parseShortEpg] (1.4.48).
     */
    suspend fun getShortEpg(
        credentials: XtreamCredentials,
        streamId: Int,
        limit: Int = 3
    ): List<XtreamEpgEntry> = withContext(Dispatchers.IO) {
        val (_, body) = get(
            playerApiUrl(
                credentials, "get_short_epg",
                mapOf("stream_id" to streamId.toString(), "limit" to limit.toString())
            )
        )
        if (body == null) return@withContext emptyList()
        parseShortEpg(body) ?: emptyList()
    }

    /**
     * URL do canal ao vivo, padrão Xtream:
     * `{servidor}/live/{usuário}/{senha}/{stream_id}.ts`. Alguns painéis
     * aceitam `.m3u8` no lugar de `.ts`; o ExoPlayer toca os dois.
     */
    fun liveStreamUrl(credentials: XtreamCredentials, streamId: Int): String =
        "${credentials.normalizedServer}/live/${encode(credentials.username)}/" +
            "${encode(credentials.password)}/$streamId.ts"

    /**
     * URL do VOD, padrão Xtream:
     * `{servidor}/movie/{usuário}/{senha}/{stream_id}.{extensão}`.
     */
    fun vodStreamUrl(credentials: XtreamCredentials, stream: XtreamVodStream): String {
        val extension = stream.containerExtension.trim().lowercase(Locale.US)
            .ifBlank { "mp4" }
        return "${credentials.normalizedServer}/movie/${encode(credentials.username)}/" +
            "${encode(credentials.password)}/${stream.streamId}.$extension"
    }

    /** MIME do VOD pela extensão (o ao vivo é sempre `video/mp2t`). */
    fun vodMimeType(stream: XtreamVodStream): String? =
        when (stream.containerExtension.trim().lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "avi" -> "video/x-msvideo"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            else -> null
        }

    private suspend fun fetchCategories(
        credentials: XtreamCredentials,
        action: String
    ): XtreamResult<List<XtreamCategory>> = withContext(Dispatchers.IO) {
        val (code, body) = get(playerApiUrl(credentials, action))
        if (body == null) return@withContext XtreamResult.Failure(friendlyError(code, null))
        val categories = parseCategories(body)
            ?: return@withContext XtreamResult.Failure(
                "O servidor respondeu de um jeito inesperado. Tente de novo."
            )
        XtreamResult.Success(categories)
    }

    /** Monta `{servidor}/player_api.php?username=…&password=…[&action=…]`. */
    internal fun playerApiUrl(
        credentials: XtreamCredentials,
        action: String?,
        extraParams: Map<String, String> = emptyMap()
    ): String {
        val query = StringBuilder()
            .append("username=").append(encode(credentials.username))
            .append("&password=").append(encode(credentials.password))
        if (!action.isNullOrBlank()) query.append("&action=").append(encode(action))
        extraParams.forEach { (key, value) ->
            query.append("&").append(encode(key)).append("=").append(encode(value))
        }
        return "${credentials.normalizedServer}/player_api.php?$query"
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    /**
     * GET com timeout; devolve (código HTTP, corpo ou `null`). `null` em
     * qualquer falha de rede — quem chama traduz para linguagem simples.
     * O corpo de erro nunca é exposto (pode conter dados do painel).
     */
    private fun get(url: String): Pair<Int, String?> {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) return code to null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return code to body
        } catch (e: Exception) {
            return -1 to null
        } finally {
            connection?.disconnect()
        }
    }

    /** Erro de rede/HTTP em linguagem simples, sem expor dados do usuário. */
    internal fun friendlyError(httpCode: Int, error: Exception?): String {
        if (httpCode == 401 || httpCode == 403) {
            return "Usuário ou senha inválidos. Confira os dados do seu painel Xtream Codes."
        }
        if (httpCode in 500..599) {
            return "O servidor do provedor está com problema no momento. Tente de novo mais tarde."
        }
        return when (error) {
            is UnknownHostException ->
                "Não foi possível encontrar o servidor. Confira o endereço e a conexão com a internet."
            is SocketTimeoutException ->
                "O servidor demorou demais para responder. Tente de novo em alguns instantes."
            is ConnectException ->
                "Não foi possível conectar ao servidor. Confira o endereço e a porta."
            is SSLException ->
                "A conexão segura com o servidor falhou. Confira o endereço (http ou https)."
            is IOException ->
                "Não foi possível falar com o servidor. Verifique a conexão com a internet."
            else -> "Não foi possível falar com o servidor. Verifique a conexão e tente de novo."
        }
    }

    // ---- Parsing (funções separadas para poder testar na JVM, sem rede) ----

    internal fun parseAccountInfo(body: String): XtreamAccountInfo? = runCatching {
        val userInfo = JSONObject(body).optJSONObject("user_info") ?: return null
        if (!userInfo.has("status")) return null
        XtreamAccountInfo(
            status = userInfo.optString("status"),
            expiresEpoch = userInfo.optString("exp_date").toLongOrNull() ?: 0L,
            maxConnections = userInfo.optString("max_connections")
        )
    }.getOrNull()

    internal fun parseCategories(body: String): List<XtreamCategory>? = runCatching {
        val array = JSONArray(body)
        buildList {
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val id = json.optString("category_id").trim()
                val name = decodeXtreamBase64(json.optString("category_name").trim(), minLength = 8)
                if (id.isBlank() || name.isBlank()) continue
                add(XtreamCategory(id, name, json.optInt("parent_id", 0)))
            }
        }
    }.getOrNull()

    internal fun parseLiveStreams(body: String): List<XtreamLiveStream>? = runCatching {
        val array = JSONArray(body)
        buildList {
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val name = decodeXtreamBase64(json.optString("name").trim(), minLength = 8)
                if (name.isBlank()) continue
                add(
                    XtreamLiveStream(
                        streamId = json.optInt("stream_id", -1).takeIf { it >= 0 } ?: continue,
                        name = name,
                        icon = json.optString("stream_icon"),
                        categoryId = json.optString("category_id"),
                        epgChannelId = json.optString("epg_channel_id"),
                        tvArchive = json.optInt("tv_archive", 0) == 1
                    )
                )
            }
        }.distinctBy { it.streamId }
    }.getOrNull()

    internal fun parseVodStreams(body: String): List<XtreamVodStream>? = runCatching {
        val array = JSONArray(body)
        buildList {
            for (i in 0 until array.length()) {
                val json = array.optJSONObject(i) ?: continue
                val name = decodeXtreamBase64(json.optString("name").trim(), minLength = 8)
                if (name.isBlank()) continue
                val cover = json.optString("cover").trim()
                val icon = json.optString("stream_icon").trim()
                add(
                    XtreamVodStream(
                        streamId = json.optInt("stream_id", -1).takeIf { it >= 0 } ?: continue,
                        name = name,
                        icon = icon.ifBlank { cover },
                        cover = cover.ifBlank { icon },
                        rating = parseDouble(json.opt("rating")),
                        plot = decodeXtreamBase64(json.optString("plot"), minLength = 8),
                        categoryId = json.optString("category_id"),
                        containerExtension = json.optString("container_extension")
                    )
                )
            }
        }.distinctBy { it.streamId }
    }.getOrNull()

    internal fun parseShortEpg(body: String): List<XtreamEpgEntry>? = runCatching {
        val listings = JSONObject(body).optJSONArray("epg_listings") ?: return emptyList()
        buildList {
            for (i in 0 until listings.length()) {
                val json = listings.optJSONObject(i) ?: continue
                val title = decodeXtreamBase64(json.optString("title").trim())
                if (title.isBlank()) continue
                add(
                    XtreamEpgEntry(
                        title = title,
                        startEpoch = parseEpgTime(json, "start"),
                        stopEpoch = parseEpgTime(json, "stop"),
                        description = decodeXtreamBase64(json.optString("description"))
                    )
                )
            }
        }
    }.getOrNull()

    /**
     * Decodifica um campo Xtream em base64 (1.4.48): o `get_short_epg`
     * devolve título e descrição codificados — sem decodificar, a tela
     * mostra o texto cru (ex.: "Q2Fzb3MgQXJxdWl2YWRvcw==" em vez de
     * "Casos Arquivados") — e alguns painéis codificam também nomes de
     * categorias/streams e sinopses do VOD.
     *
     * Seguro: só tenta decodificar quando o texto parece base64 (só
     * caracteres do alfabeto base64, tamanho múltiplo de 4) E decodifica
     * para texto UTF-8 legível, sem caracteres de controle, que recodifica
     * igual ao original. Qualquer falha devolve o texto original, sem
     * quebrar — um título em texto puro ("Jornal", "AMC HD") passa intacto.
     * Nomes e sinopses usam [minLength] = 8 para não confundir um nome
     * curto com base64; títulos/descrições do EPG usam o padrão 4.
     */
    internal fun decodeXtreamBase64(raw: String, minLength: Int = 4): String {
        val clean = raw.trim().replace("\\s".toRegex(), "")
        if (clean.length < minLength || clean.length % 4 != 0) return raw
        if (!clean.all {
                it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' ||
                    it == '+' || it == '/' || it == '=' || it == '-' || it == '_'
            }
        ) return raw
        val bytes = runCatching { Base64.getDecoder().decode(clean) }.getOrNull()
            ?: runCatching { Base64.getUrlDecoder().decode(clean) }.getOrNull()
            ?: return raw
        val text = runCatching { String(bytes, Charsets.UTF_8) }.getOrNull() ?: return raw
        if (text.isBlank()) return raw
        // Texto legível: sem caracteres de controle (exceto quebra de linha
        // e tab) e sem U+FFFD (sinal de UTF-8 inválido).
        if (text.any { (it < ' ' && it != '\n' && it != '\r' && it != '\t') || it == '\uFFFD' }) return raw
        // Recodificar tem que devolver o original: evita trocar um nome
        // comum por lixo que por acaso decodifica.
        val roundTrip = runCatching {
            if ('-' in clean || '_' in clean) Base64.getUrlEncoder().encodeToString(bytes)
            else Base64.getEncoder().encodeToString(bytes)
        }.getOrNull() ?: return raw
        if (roundTrip.trimEnd('=') != clean.trimEnd('=')) return raw
        return text.trim()
    }

    /**
     * Programa atual + próximo da grade (1.4.48): o atual é o que cobre
     * [nowEpochSeconds]; sem atual, o próximo é o primeiro que ainda vai
     * começar (ou terminar). Sem grade válida, `(null, null)` — quem chama
     * mostra "Sem programação no momento" em vez de lixo.
     */
    internal fun pickCurrentAndNextEpg(
        entries: List<XtreamEpgEntry>,
        nowEpochSeconds: Long = System.currentTimeMillis() / 1000L
    ): Pair<XtreamEpgEntry?, XtreamEpgEntry?> {
        if (entries.isEmpty()) return null to null
        val ordered = entries.sortedBy { if (it.startEpoch > 0) it.startEpoch else Long.MAX_VALUE }
        val current = ordered.firstOrNull {
            it.startEpoch in 1..nowEpochSeconds && nowEpochSeconds < it.stopEpoch
        }
        if (current != null) {
            val next = ordered.firstOrNull {
                it !== current && it.startEpoch > 0 && it.startEpoch >= current.stopEpoch
            } ?: ordered.firstOrNull { it !== current && it.stopEpoch > nowEpochSeconds }
            return current to next
        }
        val next = ordered.firstOrNull { it.startEpoch > nowEpochSeconds }
            ?: ordered.firstOrNull { it.stopEpoch > nowEpochSeconds }
        return null to next
    }

    /**
     * Início/fim do EPG: o painel pode mandar epoch (`start_timestamp`),
     * `"2026-12-09 10:00:00"` ou número. Sem valor válido, 0 (desconhecido).
     */
    private fun parseEpgTime(json: JSONObject, field: String): Long {
        json.optString("${field}_timestamp").toLongOrNull()?.let { return it }
        val raw = json.opt(field)?.toString()?.trim().orEmpty()
        raw.toLongOrNull()?.let { return it }
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).parse(raw)?.time?.div(1000L)
        }.getOrNull() ?: 0L
    }

    private fun parseDouble(value: Any?): Double =
        when (value) {
            is Number -> value.toDouble()
            is String -> value.toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
}
