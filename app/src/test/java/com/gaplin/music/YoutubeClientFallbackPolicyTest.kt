package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeClientFallbackPolicyTest {
    @Test
    fun firstAttemptKeepsThe1450Clients() {
        assertEquals("default,tv,android_vr", YoutubeClientFallbackPolicy.clientAttempts.first())
        assertTrue(YoutubeClientFallbackPolicy.clientAttempts.contains("android_vr"))
    }

    @Test
    fun botCheckAndPoTokenErrorsFallBack() {
        listOf(
            "ERROR: [youtube] g06J-Q08zH8: Sign in to confirm you're not a bot",
            "ERROR: unable to download video data: HTTP Error 403: Forbidden",
            "This format requires a GVS PO Token which was not provided",
            "Requested format is not available",
            "The page needs to be reloaded",
            "Please sign in"
        ).forEach {
            assertTrue("$it should fall back", YoutubeClientFallbackPolicy.shouldTryNextClient(it))
        }
    }

    @Test
    fun realAccountContentDoesNotFallBack() {
        listOf(
            "This video is available to this channel's members-only audience",
            "Sign in to confirm your age",
            "This is a private video",
            "HTTP Error 404: Not Found",
            "Video unavailable"
        ).forEach {
            assertFalse("$it should not fall back", YoutubeClientFallbackPolicy.shouldTryNextClient(it))
        }
    }
}
