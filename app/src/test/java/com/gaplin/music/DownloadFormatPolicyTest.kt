package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFormatPolicyTest {
    @Test
    fun videoMergeUsesARealSingleContainerName() {
        assertEquals("mp4", DownloadFormatPolicy.videoMergeContainer)
        assertTrue(!DownloadFormatPolicy.videoMergeContainer.contains("/"))
    }

    @Test
    fun audioSelectionUsesAudioOnlyStreams() {
        assertEquals("bestaudio/best", DownloadFormatPolicy.selector(audioOnly = true))
    }

    @Test
    fun m4aPrefersNativeAacSourceToAvoidTranscoding() {
        assertEquals(
            "bestaudio[ext=m4a]/bestaudio/best",
            DownloadFormatPolicy.selector(audioOnly = true, audioFormat = "m4a")
        )
        assertEquals(
            "bestaudio/best",
            DownloadFormatPolicy.selector(audioOnly = true, audioFormat = "mp3")
        )
    }

    @Test
    fun speedSettingsUseParallelFragmentsAndLargeChunks() {
        assertEquals(4, DownloadFormatPolicy.concurrentFragments)
        assertEquals("10M", DownloadFormatPolicy.httpChunkSize)
        assertEquals("64K", DownloadFormatPolicy.bufferSize)
    }

    @Test
    fun videoSelectionMergesBestStreamsUpToFourK() {
        assertEquals(
            "bestvideo[height<=2160][vcodec^=avc1]+bestaudio[acodec^=mp4a]/best[height<=2160][vcodec^=avc1]/best[height<=2160][ext=mp4]/best[height<=2160]",
            DownloadFormatPolicy.selector(audioOnly = false, videoHeight = 2160)
        )
    }

    @Test
    fun fullHdAndHdPresetsSetTheRequestedMaximumHeight() {
        assertTrue(DownloadFormatPolicy.selector(false, 1080).contains("height<=1080"))
        assertTrue(DownloadFormatPolicy.selector(false, 720).contains("height<=720"))
        assertTrue(DownloadFormatPolicy.selector(false, 480).contains("height<=480"))
    }

    @Test
    fun audioFormatIsRestrictedToSupportedContainers() {
        assertEquals("mp3", DownloadFormatPolicy.validateAudioFormat("mp3"))
        assertEquals("m4a", DownloadFormatPolicy.validateAudioFormat("m4a"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedAudioFormatIsRejected() {
        DownloadFormatPolicy.validateAudioFormat("exe")
    }
}
