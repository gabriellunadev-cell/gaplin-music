package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Testa o modelo de playlists compartilháveis (JSON, código e link) sem precisar do Android. */
class SharedPlaylistTest {

    private fun sample() = SharedPlaylist(
        id = "abc-123",
        name = "Treino",
        description = "Para correr",
        author = "Gabriel",
        items = listOf(
            SharedPlaylistItem(
                title = "Música Um",
                artist = "Artista A",
                type = SharedMediaType.AUDIO,
                downloadUrl = "https://example.com/video1",
                coverUrl = "https://example.com/capa.jpg",
                durationMs = 183_000
            ),
            SharedPlaylistItem(
                title = "Vídeo Dois",
                artist = "Artista B",
                type = SharedMediaType.VIDEO,
                downloadUrl = "https://example.com/video2",
                coverUrl = "",
                durationMs = 0
            ),
            SharedPlaylistItem(
                title = "Sem link",
                artist = "Artista C",
                type = SharedMediaType.AUDIO,
                downloadUrl = "",
                coverUrl = "",
                durationMs = 200_000
            )
        )
    )

    @Test
    fun jsonRoundTripPreservesAllFields() {
        val restored = SharedPlaylist.fromJsonString(sample().toJsonString())
        assertEquals(sample(), restored)
    }

    @Test
    fun shareCodeRoundTripPreservesPlaylist() {
        val code = sample().toShareCode()
        assertTrue(code.startsWith("GAPLIN1:"))
        val restored = SharedPlaylist.parseShareInput(code).getOrThrow()
        assertEquals(sample(), restored)
    }

    @Test
    fun shareLinkAndRawJsonAreAccepted() {
        val link = sample().toShareLink()
        assertTrue(link.startsWith("gaplin://playlist?code=GAPLIN1:"))
        assertEquals(sample(), SharedPlaylist.parseShareInput(link).getOrThrow())
        assertEquals(sample(), SharedPlaylist.parseShareInput(sample().toJsonString()).getOrThrow())
        // Código "nu" (sem o prefixo GAPLIN1:) também é aceito.
        val bare = sample().toShareCode().removePrefix("GAPLIN1:")
        assertEquals(sample(), SharedPlaylist.parseShareInput(bare).getOrThrow())
    }

    @Test
    fun invalidInputFailsWithoutThrowing() {
        assertTrue(SharedPlaylist.parseShareInput("").isFailure)
        assertTrue(SharedPlaylist.parseShareInput("olá, isto não é uma playlist").isFailure)
        assertTrue(SharedPlaylist.parseShareInput("GAPLIN1:!!!inválido!!!").isFailure)
        assertTrue(SharedPlaylist.parseShareInput("{\"format\":\"outro-formato\",\"name\":\"X\"}").isFailure)
    }

    @Test
    fun itemWithoutTitleAndLinkIsDiscarded() {
        val playlist = SharedPlaylist.fromJsonString(
            """{"format":"gaplin-shared-playlist","version":1,"id":"x","name":"Mista","items":[
                {"title":"","artist":"","type":"audio","downloadUrl":"","coverUrl":"","durationMs":0},
                {"title":"Boa","artist":"","type":"audio","downloadUrl":"https://example.com/v","coverUrl":"","durationMs":1000}
            ]}"""
        )
        assertEquals(listOf("Boa"), playlist.items.map { it.title })
    }

    @Test
    fun base64UrlCodecRoundTrip() {
        val bytes = "Gaplin Music — playlist de teste 🎵".toByteArray(Charsets.UTF_8)
        val encoded = Base64Url.encode(bytes)
        assertTrue(encoded.none { it == '+' || it == '/' || it == '=' })
        assertEquals(String(bytes, Charsets.UTF_8), String(Base64Url.decode(encoded), Charsets.UTF_8))
        // Vários tamanhos (restos 0, 1 e 2 bytes no último grupo).
        for (size in 0..9) {
            val data = ByteArray(size) { it.toByte() }
            assertEquals(size, Base64Url.decode(Base64Url.encode(data)).size)
        }
    }

    @Test
    fun playlistTrackJsonRoundTrip() {
        val track = PlaylistTrack(
            uri = "content://audio/1",
            title = "Música Um",
            artist = "Artista A",
            type = SharedMediaType.AUDIO,
            downloadUrl = "https://example.com/video1",
            coverUrl = "https://example.com/capa.jpg",
            durationMs = 183_000
        )
        val restored = parsePlaylistTracks(listOf(track).toJsonString())
        assertEquals(listOf(track), restored)
        assertTrue(parsePlaylistTracks("").isEmpty())
        assertTrue(parsePlaylistTracks("não é json").isEmpty())
    }
}
