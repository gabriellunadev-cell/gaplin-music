package com.gaplin.music

/** Distinguishes temporary transport/service failures from permanent media/access errors. */
internal object DownloadRetryPolicy {
    private val transientMarkers = listOf(
        "timeout", "timed out", "connection reset", "connection refused",
        "temporary failure", "network is unreachable", "http 408", "http 425",
        "http 429", "http 500", "http 502", "http 503", "http 504",
        "temporarily unavailable", "unexpected eof",
        "connection aborted", "broken pipe", "remote end closed"
    )

    fun shouldRetry(message: String, runAttemptCount: Int, maxRetries: Int = 2): Boolean {
        if (runAttemptCount >= maxRetries) return false
        val lower = message.lowercase()
        return transientMarkers.any(lower::contains)
    }
}

