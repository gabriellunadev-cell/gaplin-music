package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadDuplicatePolicyTest {
    private val downloaded = listOf(
        "Pollo - Vagalumes [kszkoFI84JU].mp3",
        "CARTA PRA MIM MESMO [g06J-Q08zH8].mp3"
    )

    @Test
    fun detectsDownloadedBySearchItemId() {
        assertTrue(
            DownloadDuplicatePolicy.isAlreadyDownloaded(
                downloaded, "g06J-Q08zH8", "https://www.youtube.com/watch?v=g06J-Q08zH8"
            )
        )
    }

    @Test
    fun detectsDownloadedByUrlWhenItemIdIsSynthetic() {
        // Link colado e playlist compartilhada usam id interno sintético;
        // o casamento tem que ser pelo id real extraído da URL.
        assertTrue(
            DownloadDuplicatePolicy.isAlreadyDownloaded(
                downloaded, "shared-12345", "https://youtu.be/kszkoFI84JU?si=abc"
            )
        )
        assertTrue(
            DownloadDuplicatePolicy.isAlreadyDownloaded(
                downloaded, "hash", "https://www.youtube.com/shorts/g06J-Q08zH8"
            )
        )
    }

    @Test
    fun newContentIsNotFlagged() {
        assertFalse(
            DownloadDuplicatePolicy.isAlreadyDownloaded(
                downloaded, "Ch9uEaBsyCo", "https://www.youtube.com/watch?v=Ch9uEaBsyCo"
            )
        )
        assertFalse(DownloadDuplicatePolicy.isAlreadyDownloaded(emptyList(), "x", "https://example.com/x"))
    }

    @Test
    fun extractsYoutubeIdFromCommonUrls() {
        assertEquals(
            "g06J-Q08zH8",
            DownloadDuplicatePolicy.youtubeVideoId("https://www.youtube.com/watch?v=g06J-Q08zH8&list=PL1")
        )
        assertEquals(
            "g06J-Q08zH8",
            DownloadDuplicatePolicy.youtubeVideoId("https://music.youtube.com/watch?v=g06J-Q08zH8")
        )
        assertNull(DownloadDuplicatePolicy.youtubeVideoId("https://example.com/video"))
    }

    @Test
    fun batchPartitionKeepsOnlyAlreadyDownloaded() {
        fun media(id: String) = RemoteMediaResult(
            id = id, title = id, author = "Canal", duration = "",
            thumbnailUrl = null, url = "https://www.youtube.com/watch?v=$id"
        )
        val items = listOf(media("g06J-Q08zH8"), media("Ch9uEaBsyCo"), media("kszkoFI84JU"))
        assertEquals(
            listOf("g06J-Q08zH8", "kszkoFI84JU"),
            DownloadDuplicatePolicy.alreadyDownloadedItems(downloaded, items).map { it.id }
        )
    }
}
