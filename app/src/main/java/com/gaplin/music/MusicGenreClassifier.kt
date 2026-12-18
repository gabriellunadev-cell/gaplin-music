package com.gaplin.music

import java.text.Normalizer
import java.util.Locale

/**
 * Offline genre classifier. Embedded ID3/container genre tags have priority;
 * title, artist, album and folder names are used as a transparent fallback.
 */
object MusicGenreClassifier {
    data class Genre(val name: String, val emoji: String, val description: String)

    val genres = listOf(
        Genre("Gospel", "✝️", "Louvor e adoração"),
        Genre("Rock", "🎸", "Rock e suas vertentes"),
        Genre("Internacional", "🌎", "Músicas internacionais"),
        Genre("MPB", "🎙️", "Música popular brasileira"),
        Genre("Bossa nova", "🌴", "Bossa nova e samba-canção"),
        Genre("Pagode", "🥁", "Pagode e partido-alto"),
        Genre("Samba", "🪘", "Samba brasileiro"),
        Genre("Sertanejo", "🤠", "Sertanejo e modão"),
        Genre("Funk", "🔊", "Funk brasileiro"),
        Genre("Pop", "✨", "Pop nacional e internacional"),
        Genre("Hip-hop / Rap", "🎤", "Rap, trap e hip-hop"),
        Genre("Eletrônica", "🎛️", "Eletrônica e dance"),
        Genre("Forró", "🪗", "Forró e piseiro"),
        Genre("Jazz", "🎷", "Jazz e blues"),
        Genre("Clássica", "🎻", "Música clássica e instrumental")
    )

    private val rules = linkedMapOf(
        "Gospel" to listOf("gospel", "louvor", "adoracao", "adorar", "jesus", "cristo", "evangelico", "evangelica", "hino", "hinos", " worship ", "worship", " praise "),
        "Rock" to listOf("rock", "metal", "punk", "grunge", "hardcore", "alternativo", "alternative rock"),
        "Internacional" to listOf("international", "internacional", "english hits", "world hits", "global hits"),
        "MPB" to listOf("mpb", "musica popular brasileira", "nova mpb", "tropicalia", "tropicalia"),
        "Bossa nova" to listOf("bossa nova", "bossa", "samba cancao", "joao gilberto", "tom jobim", "antonio carlos jobim"),
        "Pagode" to listOf("pagode", "partido alto", "sorriso maroto", "grupo revelacao", "fundo de quintal", "exaltasamba", "menor"),
        "Samba" to listOf("samba", "roda de samba", "samba enredo", "samba-enredo"),
        "Sertanejo" to listOf("sertanejo", "modao", "modão", "sofrencia", "sofrência", "universitario", "universitario"),
        "Funk" to listOf("funk", "funk carioca", "baile funk", "mandelao", "mandelão", "150 bpm"),
        "Pop" to listOf("pop", "top 40", "radio hits", "pop rock"),
        "Hip-hop / Rap" to listOf("hip hop", "hip-hop", "rap", "trap", "drill", "r&b", "rnb"),
        "Eletrônica" to listOf("eletronica", "eletrônica", "electronic", "edm", "house", "techno", "trance", "dance"),
        "Forró" to listOf("forro", "forró", "piseiro", "xote", "baião", "baiao", "arrasta pe", "arrasta-pé"),
        "Jazz" to listOf("jazz", "blues", "smooth jazz", "bebop", "swing"),
        "Clássica" to listOf("classica", "clássica", "classical", "orquestra", "sinfonia", "instrumental", "piano solo")
    )

    fun classify(track: AudioTrack): String {
        val tagged = normalize(track.embeddedGenre.orEmpty())
        if (tagged.isNotBlank()) {
            rules.entries.firstOrNull { (_, terms) ->
                terms.any { term -> tagged.contains(normalize(term).trim()) }
            }?.let { return it.key }
            genres.firstOrNull { normalize(it.name) == tagged }?.let { return it.name }
        }

        val source = normalize(listOf(track.title, track.artist, track.album, track.folderPath).joinToString(" "))
        if (source.isBlank()) return "Não identificado"
        val scores = rules.mapValues { (_, terms) ->
            terms.sumOf { term ->
                val normalizedTerm = normalize(term).trim()
                if (normalizedTerm.isNotEmpty() && source.contains(normalizedTerm)) {
                    if (normalizedTerm.length <= 3) 1 else 2
                } else 0
            }
        }
        val best = scores.maxByOrNull { it.value } ?: return "Não identificado"
        return if (best.value >= 2) best.key else "Não identificado"
    }

    fun tracksByGenre(tracks: List<AudioTrack>): Map<String, List<AudioTrack>> =
        tracks.groupBy(::classify)

    private fun normalize(value: String): String =
        Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9&+ -]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
