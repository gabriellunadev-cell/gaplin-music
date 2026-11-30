package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadBatchPolicyTest {
    private fun media(
        id: String,
        url: String = "https://example.com/$id",
        kind: RemoteMediaKind = RemoteMediaKind.VIDEO
    ) = RemoteMediaResult(
        id = id,
        title = id,
        author = "Canal de teste",
        duration = "",
        thumbnailUrl = null,
        url = url,
        kind = kind
    )

    @Test
    fun keepsTheSelectionOrderAndRemovesDuplicateUrls() {
        val first = media("first")
        val second = media("second")
        val duplicate = media("copy", url = first.url)

        assertEquals(
            listOf(first, second),
            DownloadBatchPolicy.orderedUnique(listOf(first, second, duplicate))
        )
    }

    @Test
    fun channelContainersAreNotQueuedAsIndividualDownloads() {
        val video = media("video")
        val channel = media("channel", kind = RemoteMediaKind.CHANNEL)

        assertEquals(listOf(video), DownloadBatchPolicy.orderedUnique(listOf(channel, video)))
    }

    @Test
    fun playlistItemsRemainEligibleForTheQueue() {
        val playlist = media("playlist", kind = RemoteMediaKind.PLAYLIST)

        assertEquals(listOf(playlist), DownloadBatchPolicy.orderedUnique(listOf(playlist)))
    }
}
