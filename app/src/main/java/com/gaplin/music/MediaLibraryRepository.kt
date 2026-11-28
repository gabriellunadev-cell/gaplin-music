package com.gaplin.music

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Owns library I/O so Compose screens only receive immutable media snapshots.
 * MediaStore and SAF queries always execute off the main thread.
 */
internal class MediaLibraryRepository(context: Context) {
    private val appContext = context.applicationContext

    suspend fun scan(
        includeAudio: Boolean,
        includeVideo: Boolean,
        selectedTreeUri: Uri?
    ): MediaSnapshot = withContext(Dispatchers.IO) {
        val indexed = MediaCatalog.scan(
            appContext,
            includeAudio = includeAudio,
            includeVideo = includeVideo
        )
        val selected = selectedTreeUri?.let {
            MediaCatalog.scanSelectedTree(appContext, it)
        } ?: return@withContext indexed

        MediaSnapshot(
            audio = (indexed.audio + selected.audio).distinctBy { it.uri.toString() },
            videos = (indexed.videos + selected.videos).distinctBy { it.uri.toString() }
        )
    }
}
