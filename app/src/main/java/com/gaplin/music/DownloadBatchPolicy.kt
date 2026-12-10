package com.gaplin.music

/**
 * Produces a stable first-occurrence queue from a multi-selection.
 * Channels are navigation containers, not downloadable media items.
 */
internal object DownloadBatchPolicy {
    fun orderedUnique(items: List<RemoteMediaResult>): List<RemoteMediaResult> =
        items.asSequence()
            .filter { it.kind != RemoteMediaKind.CHANNEL && it.url.isNotBlank() }
            .distinctBy { it.url }
            .toList()
}
