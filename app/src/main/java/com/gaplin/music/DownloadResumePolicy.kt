package com.gaplin.music

/**
 * Stable identity for a transfer's temporary workspace. yt-dlp can then reuse
 * partial fragments for the same URL and output settings after retry/restart.
 */
internal object DownloadResumePolicy {
    fun transferKey(
        url: String,
        audioOnly: Boolean,
        videoHeight: Int,
        audioFormat: String
    ): String {
        val identity = listOf(url, audioOnly.toString(), videoHeight.toString(), audioFormat)
            .joinToString("|")
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}
