package com.gaplin.music

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Owns MediaStore/SAF I/O so Compose screens only receive immutable snapshots.
 * A short cache avoids repeating full scans during rapid foreground transitions.
 */
internal class MediaLibraryRepository(context: Context) {
    private val appContext = context.applicationContext
    private var cachedSnapshot: MediaSnapshot? = null
    private var cachedKey: String? = null
    private var cachedAtElapsedMs: Long = 0L

    suspend fun scan(
        includeAudio: Boolean,
        includeVideo: Boolean,
        selectedTreeUri: Uri?,
        forceRefresh: Boolean = false
    ): MediaSnapshot = withContext(Dispatchers.IO) {
        val key = "$includeAudio|$includeVideo|$selectedTreeUri"
        val now = SystemClock.elapsedRealtime()
        val previous = cachedSnapshot
        if (
            !forceRefresh &&
            previous != null &&
            cachedKey == key &&
            now - cachedAtElapsedMs < CACHE_TTL_MS
        ) {
            return@withContext previous
        }

        val indexed = MediaCatalog.scan(
            appContext,
            includeAudio = includeAudio,
            includeVideo = includeVideo
        )
        val selected = selectedTreeUri?.let {
            MediaCatalog.scanSelectedTree(appContext, it)
        } ?: indexed

        val snapshot = if (selected === indexed) indexed else MediaSnapshot(
            audio = (indexed.audio + selected.audio).distinctBy { it.uri.toString() },
            videos = (indexed.videos + selected.videos).distinctBy { it.uri.toString() },
            playlists = (indexed.playlists + selected.playlists).distinctBy { it.id },
            videoPlaylists = (indexed.videoPlaylists + selected.videoPlaylists).distinctBy { it.id }
        )
        cachedSnapshot = snapshot
        cachedKey = key
        cachedAtElapsedMs = now
        snapshot
    }

    fun invalidate() {
        cachedSnapshot = null
        cachedKey = null
        cachedAtElapsedMs = 0L
    }

    private companion object {
        const val CACHE_TTL_MS = 30_000L
    }
}
