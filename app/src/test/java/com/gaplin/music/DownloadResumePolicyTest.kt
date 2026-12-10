package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadResumePolicyTest {
    @Test
    fun sameTransferUsesSameWorkspaceAcrossRetriesAndRestarts() {
        val first = DownloadResumePolicy.transferKey(
            "https://example.com/watch?id=42", false, 1080, "mp3"
        )
        val retry = DownloadResumePolicy.transferKey(
            "https://example.com/watch?id=42", false, 1080, "mp3"
        )
        assertEquals(first, retry)
        assertEquals(64, first.length)
    }

    @Test
    fun qualityAndAudioSettingsDoNotSharePartialFiles() {
        val fullHd = DownloadResumePolicy.transferKey("https://example.com/watch?id=42", false, 1080, "mp3")
        val fourK = DownloadResumePolicy.transferKey("https://example.com/watch?id=42", false, 2160, "mp3")
        val audio = DownloadResumePolicy.transferKey("https://example.com/watch?id=42", true, 1080, "mp3")
        val m4a = DownloadResumePolicy.transferKey("https://example.com/watch?id=42", true, 1080, "m4a")

        assertNotEquals(fullHd, fourK)
        assertNotEquals(fullHd, audio)
        assertNotEquals(audio, m4a)
    }

    @Test
    fun workspaceKeyIsSafeForFilesystemUse() {
        val key = DownloadResumePolicy.transferKey("https://example.com/a?b=1", true, 1080, "mp3")
        assertTrue(key.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
