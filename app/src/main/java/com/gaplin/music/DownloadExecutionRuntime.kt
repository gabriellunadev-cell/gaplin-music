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
 * WorkManager stores the queue and task state in its own database. A unique appended
 * chain guarantees that only one yt-dlp/FFmpeg request runs at a time.
 */
internal object DownloadExecutionRuntime {
    const val WORK_TAG = "gaplin-download"
    const val UNIQUE_QUEUE = "gaplin-download-queue"
    private const val CANCELLATION_PREFS = "gaplin_download_queue"
    private const val KEY_CANCELLED = "cancelled"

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

    fun enqueue(
        context: Context,
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int,
        audioFormat: String
    ): java.util.UUID {
        require(item.url.startsWith("https://")) { "Somente links HTTPS podem ser enfileirados." }
        val data = Data.Builder()
            .putString(KEY_URL, item.url)
            .putString(KEY_ID, item.id)
            .putString(KEY_TITLE, item.title)
            .putString(KEY_AUTHOR, item.author)
            .putString(KEY_DURATION, item.duration)
            .putString(KEY_KIND, item.kind.name)
            .putBoolean(KEY_AUDIO_ONLY, audioOnly)
            .putInt(KEY_VIDEO_HEIGHT, videoHeight)
            .putString(KEY_AUDIO_FORMAT, audioFormat)
            .putString(KEY_THUMBNAIL, item.thumbnailUrl)
            .putString(KEY_SUBTITLE, item.subtitle)
            .build()

        val request = OneTimeWorkRequestBuilder<GaplinDownloadWorker>()
            .setInputData(data)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(context.applicationContext)
            .beginUniqueWork(UNIQUE_QUEUE, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
            .enqueue()
        return request.id
    }

    fun toUiTask(info: WorkInfo, context: Context): DownloadUiTask {
        val data = info.inputData
        val cancellationRequested = isCancellationRequested(context, info.id.toString())
        val kind = runCatching {
            RemoteMediaKind.valueOf(data.getString(KEY_KIND) ?: RemoteMediaKind.VIDEO.name)
        }.getOrDefault(RemoteMediaKind.VIDEO)
        val source = RemoteMediaResult(
            id = data.getString(KEY_ID).orEmpty(),
            title = data.getString(KEY_TITLE).orEmpty().ifBlank { "Mídia" },
            author = data.getString(KEY_AUTHOR).orEmpty(),
            duration = data.getString(KEY_DURATION).orEmpty(),
            thumbnailUrl = data.getString(KEY_THUMBNAIL),
            url = data.getString(KEY_URL).orEmpty(),
            kind = kind,
            subtitle = data.getString(KEY_SUBTITLE).orEmpty()
        )
        val stage = info.progress.getString(GaplinDownloadWorker.KEY_STAGE)
        val status = when {
            cancellationRequested && (
                info.state == WorkInfo.State.ENQUEUED ||
                    info.state == WorkInfo.State.BLOCKED ||
                    info.state == WorkInfo.State.RUNNING
            ) -> "Cancelando"
            info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED -> "Na fila"
            info.state == WorkInfo.State.RUNNING -> stage ?: "Preparando"
            info.state == WorkInfo.State.SUCCEEDED -> when {
                info.outputData.getBoolean(KEY_CANCELLED, false) -> "Cancelado"
                info.outputData.getBoolean("failed", false) -> "Falhou"
                else -> "Concluído"
            }
            info.state == WorkInfo.State.FAILED -> "Falhou"
            else -> "Cancelado"
        }
        return DownloadUiTask(
            id = info.id.toString(),
            title = source.title,
            source = source,
            audioOnly = data.getBoolean(KEY_AUDIO_ONLY, false),
            videoHeight = data.getInt(KEY_VIDEO_HEIGHT, 1080),
            audioFormat = data.getString(KEY_AUDIO_FORMAT).orEmpty().ifBlank { "mp3" },
            progress = info.progress.getFloat(GaplinDownloadWorker.KEY_PROGRESS, 0f),
            etaSeconds = info.progress.getLong(GaplinDownloadWorker.KEY_ETA, 0L),
            status = status,
            error = info.outputData.getString(GaplinDownloadWorker.KEY_ERROR)
        )
    }

    fun requestCancel(context: Context, workId: String) {
        context.applicationContext.getSharedPreferences(CANCELLATION_PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(cancelKey(workId), true).apply()
    }

    fun isCancellationRequested(context: Context, workId: String): Boolean =
        context.applicationContext.getSharedPreferences(CANCELLATION_PREFS, Context.MODE_PRIVATE)
            .getBoolean(cancelKey(workId), false)

    fun clearCancellationRequest(context: Context, workId: String) {
        context.applicationContext.getSharedPreferences(CANCELLATION_PREFS, Context.MODE_PRIVATE)
            .edit().remove(cancelKey(workId)).apply()
    }

    private fun cancelKey(workId: String): String = "cancel_" + workId

    fun clearFinishedHistory(context: Context) {
        WorkManager.getInstance(context.applicationContext).pruneWork()
    }
}

/** Shares the Python/FFmpeg runtime so navigating between Compose destinations never reinitializes it. */
internal object DownloadManagerProvider {
    @Volatile
    private var instance: YtDlpDownloadManager? = null

    fun get(context: Context): YtDlpDownloadManager {
        return instance ?: synchronized(this) {
            instance ?: YtDlpDownloadManager(context.applicationContext).also { instance = it }
        }
    }
}
