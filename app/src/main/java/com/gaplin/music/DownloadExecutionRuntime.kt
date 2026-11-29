package com.gaplin.music

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal data class DownloadUiTask(
    val id: String,
    val title: String,
    val source: RemoteMediaResult,
    val audioOnly: Boolean,
    val videoHeight: Int,
    val audioFormat: String,
    val progress: Float = 0f,
    val etaSeconds: Long = 0L,
    val status: String = "Na fila",
    val error: String? = null
)

/**
 * WorkManager is the source of truth for queued task input and execution state.
 * SharedPreferences is read only as a migration fallback for tasks created by older
 * versions that stored their display metadata separately.
 */
internal object DownloadExecutionRuntime {
    const val WORK_TAG = "gaplin-download"
    const val UNIQUE_QUEUE = "gaplin-download-queue"
    private const val PREFS = "gaplin_download_queue"
    private const val TASK_PREFIX = "task_"

    private const val KEY_URL = "url"
    private const val KEY_ID = "media_id"
    private const val KEY_TITLE = "title"
    private const val KEY_AUTHOR = "author"
    private const val KEY_DURATION = "duration"
    private const val KEY_KIND = "kind"
    private const val KEY_AUDIO_ONLY = "audio_only"
    private const val KEY_VIDEO_HEIGHT = "video_height"
    private const val KEY_AUDIO_FORMAT = "audio_format"
    private const val KEY_THUMBNAIL = "thumbnail"
    private const val KEY_SUBTITLE = "subtitle"
    private const val KEY_CANCELLED = "cancelled"

    fun enqueue(
        context: Context,
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int,
        audioFormat: String
    ): java.util.UUID {
        val data = buildInputData(item, audioOnly, videoHeight, audioFormat)
