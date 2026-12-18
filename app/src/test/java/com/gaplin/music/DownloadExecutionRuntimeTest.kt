package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadExecutionRuntimeTest {
    private fun media(url: String = "https://example.com/video") = RemoteMediaResult(
        id = "media-42",
        title = "Faixa de teste",
        author = "Artista",
        duration = "03:21",
        thumbnailUrl = "https://example.com/cover.jpg",
        url = url,
        kind = RemoteMediaKind.VIDEO,
        subtitle = "Origem de teste"
    )

    @Test
    fun queuedTaskInputContainsEverythingNeededToRebuildTheDownloadCard() {
        val input = DownloadExecutionRuntime.buildInputData(
            item = media(),
            audioOnly = true,
            videoHeight = 2160,
            audioFormat = "m4a"
        )

        assertEquals("https://example.com/video", input.getString("url"))
        assertEquals("media-42", input.getString("media_id"))
        assertEquals("Faixa de teste", input.getString("title"))
        assertEquals("Artista", input.getString("author"))
        assertEquals("03:21", input.getString("duration"))
        assertEquals(RemoteMediaKind.VIDEO.name, input.getString("kind"))
        assertTrue(input.getBoolean("audio_only", false))
        assertEquals(2160, input.getInt("video_height", 0))
        assertEquals("m4a", input.getString("audio_format"))
        assertEquals("https://example.com/cover.jpg", input.getString("thumbnail"))
        assertEquals("Origem de teste", input.getString("subtitle"))
    }

    @Test
    fun videoTaskPreservesSelectedVideoMode() {
        val input = DownloadExecutionRuntime.buildInputData(
            item = media(),
            audioOnly = false,
            videoHeight = 720,
            audioFormat = "mp3"
        )

        assertFalse(input.getBoolean("audio_only", true))
        assertEquals(720, input.getInt("video_height", 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun insecureHttpLinksCannotEnterThePersistentQueue() {
        DownloadExecutionRuntime.buildInputData(
            item = media("http://example.com/video"),
            audioOnly = false,
            videoHeight = 1080,
            audioFormat = "mp3"
        )
    }
}
