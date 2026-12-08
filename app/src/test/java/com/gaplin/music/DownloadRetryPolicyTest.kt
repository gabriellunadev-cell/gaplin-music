package com.gaplin.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRetryPolicyTest {
    @Test
    fun networkAndServerErrorsAreRetried() {
        listOf("Socket timeout", "Connection reset by peer", "HTTP 429", "HTTP 503",
            "Connection aborted", "Broken pipe", "Remote end closed").forEach {
            assertTrue("$it should be retryable", DownloadRetryPolicy.shouldRetry(it, 0))
        }
    }

    @Test
    fun permanentMediaErrorsAreNotRetried() {
        listOf("Private video", "Requested format is not available", "HTTP 404").forEach {
            assertFalse("$it should not be retried", DownloadRetryPolicy.shouldRetry(it, 0))
        }
    }

    @Test
    fun retryCountIsBounded() {
        assertTrue(DownloadRetryPolicy.shouldRetry("timeout", 1, maxRetries = 2))
        assertFalse(DownloadRetryPolicy.shouldRetry("timeout", 2, maxRetries = 2))
    }
}
