package com.gaplin.music

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Rádio Online (1.4.45, bloco 3): diretório público Radio Browser
 * (https://www.radio-browser.info — API gratuita, sem chave).
 *
 * Como funciona (detalhes em `docs/RADIO.md`):
 * - Os servidores da API são descobertos em
 *   `https://all.api.radio-browser.info/json/servers`; se a descoberta
 *   falhar, usa-se a lista conhecida [KNOWN_SERVERS]. Cada busca tenta os
 *   servidores em ordem até um responder HTTP 2xx.
 * - Lista inicial: `/json/stations/bycountrycodeexact/BR` ordenada por votos.
 * - Busca por nome: `/json/stations/search?name=...&countrycode=BR`.
 * - Se nenhum servidor responder, a tela usa [CURATED_STATIONS] (lista curada
 *   de rádios brasileiras com stream público verificado) e avisa o usuário.
 * - Sem dependência nova: só [HttpURLConnection] + `org.json`, como o
 *   [YouTubeSearchRepository] já faz. Sem chave, sem conta, sem credencial.
 */
enum class RadioSource { API, CURATED }

data class RadioStationsResult(
    val stations: List<RadioStation>,
    val source: RadioSource,
    /** Mensagem de erro quando a API falhou (a lista então é a curada). */
    val errorMessage: String? = null
)

data class RadioStation(
    val stationUuid: String,
    val name: String,
    val streamUrl: String,
    val homepage: String = "",
    val favicon: String = "",
    val country: String = "Brasil",
    val state: String = "",
    val language: String = "",
    val tags: String = "",
    val codec: String = "",
    val bitrate: Int = 0,
    val votes: Int = 0
) {
    /** "São Paulo · Brasil" (ou só o que existir). */
    val locationLabel: String
        get() = listOf(state, country).filter { it.isNotBlank() }.joinToString(" · ")

    /** Até 3 gêneros/tags, ex.: "rock · pop". */
    val genreLabel: String
        get() = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(3)
            .joinToString(" · ")

    val bitrateLabel: String
        get() = if (bitrate > 0) "$bitrate kbps" else ""

    /**
     * Faixa para o player existente: o [playAudio] da MainActivity recebe um
     * [AudioTrack] com o [Uri] do stream e o Media3/ExoPlayer toca ao vivo.
     * Duração 0 = ao vivo (o mini player mostra progresso 0, sem quebrar).
     */
    fun toAudioTrack(): AudioTrack = AudioTrack(
        title = name,
        artist = locationLabel.ifBlank { "Rádio Online" },
        uri = Uri.parse(streamUrl),
        folderPath = "Rádio Online",
        durationMs = 0L,
        album = "Rádio Online",
        mimeType = mimeTypeFor(streamUrl, codec)
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("stationUuid", stationUuid)
        put("name", name)
        put("streamUrl", streamUrl)
        put("homepage", homepage)
        put("favicon", favicon)
        put("country", country)
        put("state", state)
        put("language", language)
        put("tags", tags)
        put("codec", codec)
        put("bitrate", bitrate)
        put("votes", votes)
    }

    companion object {
        /** Reconstrói uma estação salva (favoritos em DataStore). */
        fun fromJson(json: JSONObject): RadioStation? = runCatching {
            val streamUrl = json.optString("streamUrl").trim()
            if (streamUrl.isBlank()) return null
            RadioStation(
                stationUuid = json.optString("stationUuid").ifBlank { "radio-$streamUrl" },
                name = json.optString("name").ifBlank { "Rádio" },
                streamUrl = streamUrl,
                homepage = json.optString("homepage"),
                favicon = json.optString("favicon"),
                country = json.optString("country").ifBlank { "Brasil" },
                state = json.optString("state"),
                language = json.optString("language"),
                tags = json.optString("tags"),
                codec = json.optString("codec"),
                bitrate = json.optInt("bitrate", 0),
                votes = json.optInt("votes", 0)
            )
        }.getOrNull()

        /**
         * Estação vinda da API: prefere `url_resolved` (já segue redirects) e
         * descarta entradas sem URL tocável.
         */
        fun fromApiJson(json: JSONObject): RadioStation? = runCatching {
            val streamUrl = json.optString("url_resolved").trim()
                .ifBlank { json.optString("url").trim() }
            if (streamUrl.isBlank() ||
                (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://"))
            ) return null
            RadioStation(
                stationUuid = json.optString("stationuuid")
                    .ifBlank { "radio-$streamUrl" },
                name = json.optString("name").trim().ifBlank { "Rádio" },
                streamUrl = streamUrl,
                homepage = json.optString("homepage"),
                favicon = json.optString("favicon"),
                country = json.optString("country").ifBlank { "Brasil" },
                state = json.optString("state"),
                language = json.optString("language"),
                tags = json.optString("tags"),
                codec = json.optString("codec"),
                bitrate = json.optInt("bitrate", 0),
                votes = json.optInt("votes", 0)
            )
        }.getOrNull()

        /** HLS precisa do MIME certo; o resto o ExoPlayer descobre sozinho. */
        fun mimeTypeFor(streamUrl: String, codec: String): String? {
            if (".m3u8" in streamUrl.lowercase()) return "application/x-mpegURL"
            return when (codec.trim().uppercase()) {
                "MP3" -> "audio/mpeg"
                "AAC", "AAC+" -> "audio/aac"
                "OGG" -> "audio/ogg"
                "OPUS" -> "audio/opus"
                "FLAC" -> "audio/flac"
                else -> null
            }
        }
    }
}

object RadioBrowserRepository {
    private const val USER_AGENT = "GaplinMusic/1.4.44 (Android)"
    private const val DISCOVERY_URL = "https://all.api.radio-browser.info/json/servers"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    /**
     * Servidores conhecidos (espelhos oficiais). A descoberta via
     * [DISCOVERY_URL] tem prioridade; esta lista é o fallback quando ela
     * falha. Fonte: https://api.radio-browser.info (ver `docs/RADIO.md`).
     */
    private val KNOWN_SERVERS = listOf(
        "de1.api.radio-browser.info",
        "de2.api.radio-browser.info",
        "nl1.api.radio-browser.info"
    )

    @Volatile
    private var cachedServers: List<String>? = null

    /**
     * Lista curada de reserva (verificada em 2026-12-09: todas responderam
     * HTTP 200 com áudio — AAC/AAC+ — via `curl`): rádios brasileiras
     * conhecidas, com stream público estável em HTTPS. Usada quando a API
     * não responde; os `stationUuid`s são sintéticos e estáveis
     * ("curated-...") porque o favorito usa a URL do stream como chave.
     * Como atualizar: ver `docs/RADIO.md`.
     */
    val CURATED_STATIONS: List<RadioStation> = listOf(
        RadioStation(
            stationUuid = "curated-89fm",
            name = "89 FM — A Rádio Rock",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_89FM_ADP.aac",
            homepage = "https://www.89fm.com.br/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "rock,classic rock",
            codec = "AAC+", bitrate = 128
        ),
        RadioStation(
            stationUuid = "curated-cbn-sp",
            name = "CBN São Paulo",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/CBN_SPAAC.aac",
            homepage = "https://cbn.globo.com/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "news,sports",
            codec = "AAC+", bitrate = 128
        ),
        RadioStation(
            stationUuid = "curated-kissfm",
            name = "Kiss FM 92.5",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_KISSFM_ADP.aac",
            homepage = "https://www.kissfm.com.br/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "rock,classic rock",
            codec = "AAC+", bitrate = 128
        ),
        RadioStation(
            stationUuid = "curated-alphafm",
            name = "Alpha FM 101.7",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIO_ALPHAFM_ADP.aac",
            homepage = "https://www.alphafm.com.br/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "adult contemporary,pop",
            codec = "AAC+", bitrate = 128
        ),
        RadioStation(
            stationUuid = "curated-bandnews-sp",
            name = "BandNews FM São Paulo",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/BANDNEWSFM_SPAAC_SC",
            homepage = "https://www.band.uol.com.br/radio/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "news,news talk",
            codec = "AAC+", bitrate = 64
        ),
        RadioStation(
            stationUuid = "curated-disney-br",
            name = "Rádio Disney Brasil 91.3",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/DISNEY_BRA_SP_ADP.aac",
            homepage = "https://radiodisney.disney.com.br/",
            country = "Brasil", state = "São Paulo, SP",
            tags = "pop,jovem",
            codec = "AAC+", bitrate = 128
        ),
        RadioStation(
            stationUuid = "curated-mixfm-poa",
            name = "Mix FM Porto Alegre",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/MIXFM_POAAAC.aac",
            homepage = "https://www.mixfm.com.br/",
            country = "Brasil", state = "Rio Grande do Sul",
            tags = "pop-rock,jovem",
            codec = "AAC+", bitrate = 64
        ),
        RadioStation(
            stationUuid = "curated-novabrasil-for",
            name = "Novabrasil FM Fortaleza",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/NOVABRASIL_FORAAC.aac",
            homepage = "https://www.novabrasilfm.com.br/",
            country = "Brasil", state = "Fortaleza, CE",
            tags = "mpb,brazilian music",
            codec = "AAC+", bitrate = 64
        ),
        RadioStation(
            stationUuid = "curated-tupi",
            name = "Super Rádio Tupi 96.5",
            streamUrl = "https://8923.brasilstream.com.br/stream",
            homepage = "https://www.tupi.fm/",
            country = "Brasil", state = "Rio de Janeiro, RJ",
            tags = "news talk,variety",
            codec = "AAC", bitrate = 32
        ),
        RadioStation(
            stationUuid = "curated-itatiaia",
            name = "Rádio Itatiaia 95.7 FM",
            streamUrl = "https://8903.brasilstream.com.br/stream",
            homepage = "https://www.itatiaia.com.br/",
            country = "Brasil", state = "Belo Horizonte, MG",
            tags = "news,soccer,sports",
            codec = "AAC", bitrate = 64
        )
    )

    /** Estações do Brasil mais votadas (lista inicial da tela). */
    suspend fun loadBrazilianStations(limit: Int = 100): RadioStationsResult =
        withContext(Dispatchers.IO) {
            val path = "/json/stations/bycountrycodeexact/BR" +
                "?order=votes&reverse=true&hidebroken=true&limit=$limit"
            fetchStations(path)?.let { stations ->
                RadioStationsResult(stations, RadioSource.API)
            } ?: RadioStationsResult(
                CURATED_STATIONS,
                RadioSource.CURATED,
                "Não foi possível falar com o diretório de rádios. Mostrando a lista de reserva."
            )
        }

    /** Busca por nome dentro do Brasil. Sem resultado na API, não há fallback. */
    suspend fun searchStations(query: String, limit: Int = 50): RadioStationsResult =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext loadBrazilianStations()
            val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
            val path = "/json/stations/search?name=$encoded&countrycode=BR" +
                "&order=clickcount&reverse=true&hidebroken=true&limit=$limit"
            val apiStations = fetchStations(path)
            if (apiStations != null) {
                RadioStationsResult(apiStations, RadioSource.API)
            } else {
                // API fora do ar: busca na lista curada para não deixar a tela vazia.
                val curated = CURATED_STATIONS.filter {
                    it.name.contains(trimmed, ignoreCase = true) ||
                        it.tags.contains(trimmed, ignoreCase = true) ||
                        it.state.contains(trimmed, ignoreCase = true)
                }
                RadioStationsResult(
                    curated,
                    RadioSource.CURATED,
                    "Busca sem conexão com o diretório — resultados só da lista de reserva."
                )
            }
        }

    /**
     * Tenta cada servidor até um responder HTTP 2xx com JSON válido.
     * Devolve `null` só quando nenhum servidor respondeu (aí quem chama usa
     * a lista curada); lista vazia válida é devolvida como vazia.
     */
    private suspend fun fetchStations(path: String): List<RadioStation>? {
        val servers = discoverServers()
        for (host in servers) {
            val body = get("https://$host$path") ?: continue
            val stations = runCatching {
                val array = JSONArray(body)
                buildList {
                    for (i in 0 until array.length()) {
                        RadioStation.fromApiJson(array.optJSONObject(i) ?: continue)
                            ?.let { add(it) }
                    }
                }.distinctBy { it.streamUrl }
            }.getOrNull() ?: continue
            return stations
        }
        return null
    }

    /** Descobre os espelhos da API; em falha, usa [KNOWN_SERVERS]. */
    private suspend fun discoverServers(): List<String> {
        cachedServers?.let { return it }
        val discovered = runCatching {
            val body = get(DISCOVERY_URL) ?: return@runCatching null
            val array = JSONArray(body)
            buildList {
                for (i in 0 until array.length()) {
                    val name = array.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.isNotBlank()) add(name)
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
        return (discovered ?: KNOWN_SERVERS).also { cachedServers = it }
    }

    /** GET simples com timeout; `null` em qualquer falha de rede/HTTP. */
    private fun get(url: String): String? {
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
            if (connection.responseCode !in 200..299) return null
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            return null
        } finally {
            connection?.disconnect()
        }
    }
}
