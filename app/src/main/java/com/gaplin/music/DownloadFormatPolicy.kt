package com.gaplin.music

/**
 * yt-dlp format selectors backed by the packaged FFmpeg executable.
 * Audio prefers an audio-only stream but falls back to the best progressive
 * stream: the YouTube tv/android_vr clients (which do not demand sign-in or a
 * PO token) only offer progressive formats, and FFmpeg extracts the audio.
 * A video height is an upper bound; yt-dlp picks the best available stream
 * not exceeding it, then FFmpeg muxes video and audio into one playable file.
 */
internal object DownloadFormatPolicy {
    val videoHeights = listOf(2160, 1080, 720, 480)
    const val videoMergeContainer = "mp4"

    val audioFormats = listOf(
        "mp3" to "MP3",
        "m4a" to "M4A (AAC)"
    )

    fun selector(audioOnly: Boolean, videoHeight: Int = 1080): String {
        return if (audioOnly) {
            "bestaudio/best"
        } else {
            val height = videoHeight.coerceIn(144, 4320)
            "bestvideo[height<=${height}][vcodec^=avc1]+bestaudio[acodec^=mp4a]/best[height<=${height}][vcodec^=avc1]/best[height<=${height}][ext=mp4]/best[height<=${height}]"
        }
    }

    fun validateAudioFormat(format: String): String {
        require(audioFormats.any { it.first == format }) {
            "Formato de áudio não suportado: $format"
        }
        return format
    }
}
