package com.gaplin.music

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Camada de integração com a VPS (1.4.45, bloco 2) — PRONTA, MAS DESATIVADA.
 *
 * A importação/exportação local (JSON por intent, área de transferência ou
 * arquivo) funciona sem nenhum servidor. Esta camada só existe para o dia em
 * que Gabriel tiver a VPS no ar: ela define o contrato que a VPS precisa
 * cumprir (ver `docs/VPS-INTEGRATION.md`) e já traz o cliente HTTP.
 *
 * NENHUMA chamada real acontece em tempo de execução por padrão:
 * [PlaylistShareServiceFactory.create] devolve [DisabledPlaylistShareService]
 * enquanto [PlaylistShareConfig.enabled] for `false` ou a URL base ainda for
 * o placeholder. Não há URL real nem credencial neste arquivo.
 */

/** Resumo de uma playlist pública listada pela VPS. */
data class SharedPlaylistSummary(
    val code: String,
    val name: String,
    val author: String,
    val itemCount: Int
)

/** Contrato da integração: publicar, buscar por código e listar públicas. */
interface PlaylistShareService {
    /** Publica a playlist na VPS e devolve o código (`GAPLIN1:...`). */
    suspend fun publish(playlist: SharedPlaylist): Result<String>

    /** Busca uma playlist publicada pelo código (ou pelo link). */
    suspend fun fetchByCode(code: String): Result<SharedPlaylist>

    /** Lista as playlists públicas da VPS (resumos, sem os itens). */
    suspend fun listPublic(): Result<List<SharedPlaylistSummary>>
}

/**
 * Configuração manual da integração. Para ligar, Gabriel (ou um próximo
 * bloco) troca [baseUrl] pela URL real da VPS e [enabled] para `true` —
 * nada mais no app precisa mudar.
 */
object PlaylistShareConfig {
    /** Placeholder: troque pela URL base real da VPS, sem barra no fim. */
    const val PLACEHOLDER_BASE_URL = "https://SUA-VPS/exemplo"

    var baseUrl: String = PLACEHOLDER_BASE_URL

    /** `false` por padrão: sem VPS, o serviço fica desativado. */
    var enabled: Boolean = false
}

class PlaylistShareNotConfiguredException :
    IllegalStateException(
        "Integração com a VPS não configurada. Veja docs/VPS-INTEGRATION.md: " +
            "troque PlaylistShareConfig.baseUrl pela URL da sua VPS e enabled = true."
    )

/** Implementação desativada: todos os métodos falham com "não configurado". */
object DisabledPlaylistShareService : PlaylistShareService {
    override suspend fun publish(playlist: SharedPlaylist): Result<String> =
        Result.failure(PlaylistShareNotConfiguredException())

    override suspend fun fetchByCode(code: String): Result<SharedPlaylist> =
        Result.failure(PlaylistShareNotConfiguredException())

    override suspend fun listPublic(): Result<List<SharedPlaylistSummary>> =
        Result.failure(PlaylistShareNotConfiguredException())
}

/**
 * Cliente HTTP real (HttpURLConnection, sem dependência nova e sem
 * credencial). Chame SEMPRE com `Dispatchers.IO` — ele faz rede na thread
 * de quem chama. Os endpoints estão documentados em
 * `docs/VPS-INTEGRATION.md`.
 */
class HttpPlaylistShareService(private val baseUrl: String) : PlaylistShareService {

    private fun apiUrl(path: String): URL = URL(baseUrl.trimEnd('/') + path)

    override suspend fun publish(playlist: SharedPlaylist): Result<String> = runCatching {
        val connection = (apiUrl("/api/v1/playlists").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        connection.outputStream.use { it.write(playlist.toJsonString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val body = readBody(connection, status)
        require(status in 200..299) { "A VPS respondeu HTTP $status." }
        JSONObject(body).optString("code").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("A VPS não devolveu o código da playlist.")
    }

    override suspend fun fetchByCode(code: String): Result<SharedPlaylist> = runCatching {
        // Aceita o código direto ou o link inteiro; só o código viaja na URL.
        val cleanCode = code.substringAfter("code=", code).substringBefore("&").trim()
        val encoded = URLEncoder.encode(cleanCode, "UTF-8")
        val connection = (apiUrl("/api/v1/playlists/$encoded").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        val status = connection.responseCode
        val body = readBody(connection, status)
        require(status in 200..299) { "A VPS respondeu HTTP $status." }
        SharedPlaylist.fromJsonString(body)
    }

    override suspend fun listPublic(): Result<List<SharedPlaylistSummary>> = runCatching {
        val connection = (apiUrl("/api/v1/playlists?public=true").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
        }
        val status = connection.responseCode
        val body = readBody(connection, status)
        require(status in 200..299) { "A VPS respondeu HTTP $status." }
        val array = JSONObject(body).optJSONArray("playlists") ?: JSONArray()
        buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val summaryCode = item.optString("code")
                val summaryName = item.optString("name")
                if (summaryCode.isBlank() || summaryName.isBlank()) continue
                add(
                    SharedPlaylistSummary(
                        code = summaryCode,
                        name = summaryName,
                        author = item.optString("author"),
                        itemCount = item.optInt("itemCount")
                    )
                )
            }
        }
    }

    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    }
}

/** Devolve o cliente HTTP quando a integração está ligada, ou o desativado. */
object PlaylistShareServiceFactory {
    fun create(): PlaylistShareService =
        if (PlaylistShareConfig.enabled && PlaylistShareConfig.baseUrl != PlaylistShareConfig.PLACEHOLDER_BASE_URL) {
            HttpPlaylistShareService(PlaylistShareConfig.baseUrl)
        } else {
            DisabledPlaylistShareService
        }
}
