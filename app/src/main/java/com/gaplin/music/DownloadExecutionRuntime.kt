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
 * WorkManager owns durable execution state. Since WorkInfo does not expose inputData,
 * the small display metadata record is persisted by request UUID in app preferences.
 * It is committed before enqueue and removed if enqueue fails.
 */
internal object DownloadExecutionRuntime {
    const val WORK_TAG = "gaplin-download"
    const val UNIQUE_QUEUE = "gaplin-download-queue"
    private const val PREFS = "gaplin_download_queue"
    private const val TASK_PREFIX = "task_"
    private const val KEY_LANE_SEQUENCE = "lane_sequence"
    private val enqueueLock = Any()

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
        val request = OneTimeWorkRequestBuilder<GaplinDownloadWorker>()
            .setInputData(buildInputData(item, audioOnly, videoHeight, audioFormat))
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag(WORK_TAG)
            .build()

        val metadata = JSONObject()
            .put(KEY_URL, item.url)
            .put(KEY_ID, item.id)
            .put(KEY_TITLE, item.title)
            .put(KEY_AUTHOR, item.author)
            .put(KEY_DURATION, item.duration)
            .put(KEY_KIND, item.kind.name)
            .put(KEY_AUDIO_ONLY, audioOnly)
            .put(KEY_VIDEO_HEIGHT, videoHeight)
            .put(KEY_AUDIO_FORMAT, audioFormat)
            .put(KEY_THUMBNAIL, item.thumbnailUrl)
            .put(KEY_SUBTITLE, item.subtitle)

        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val metadataKey = taskKey(request.id.toString())
        check(prefs.edit().putString(metadataKey, metadata.toString()).commit()) {
            "Não foi possível salvar os detalhes da tarefa de download."
        }

        try {
            // 2 vias paralelas (DownloadQueuePolicy): alterna a via a cada
            // item novo com um contador persistido, para a distribuicao
            // sobreviver ao processo. Itens antigos na cadeia unica
            // terminam nela; os novos ja entram nas vias.
            val sequence = synchronized(enqueueLock) {
                val next = prefs.getLong(KEY_LANE_SEQUENCE, 0L)
                prefs.edit().putLong(KEY_LANE_SEQUENCE, next + 1).apply()
                next
            }
            WorkManager.getInstance(appContext)
                .beginUniqueWork(
                    DownloadQueuePolicy.queueName(sequence),
                    ExistingWorkPolicy.APPEND_OR_REPLACE,
                    request
                )
                .enqueue()
        } catch (error: Exception) {
            prefs.edit().remove(metadataKey).apply()
            throw error
        }
        return request.id
    }

    internal fun buildInputData(
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int,
        audioFormat: String
    ): Data {
        require(item.url.startsWith("https://")) {
            "Somente links HTTPS podem ser enfileirados."
        }
        return Data.Builder()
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
    }

    fun toUiTask(info: WorkInfo, context: Context): DownloadUiTask {
        val workId = info.id.toString()
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = runCatching {
            prefs.getString(taskKey(workId), null)?.let(::JSONObject)
        }.getOrNull()

        fun string(key: String): String =
            data?.optString(key).orEmpty().takeUnless { it == "null" }.orEmpty()

        val kind = runCatching {
            RemoteMediaKind.valueOf(string(KEY_KIND).ifBlank { RemoteMediaKind.VIDEO.name })
        }.getOrDefault(RemoteMediaKind.VIDEO)

        val source = RemoteMediaResult(
            id = string(KEY_ID),
            title = string(KEY_TITLE).ifBlank { "Download" },
            author = string(KEY_AUTHOR),
            duration = string(KEY_DURATION),
            thumbnailUrl = string(KEY_THUMBNAIL).takeIf(String::isNotBlank),
            url = string(KEY_URL),
            kind = kind,
            subtitle = string(KEY_SUBTITLE)
        )

        val cancellationRequested = isCancellationRequested(context, workId)
        val stage = info.progress.getString(GaplinDownloadWorker.KEY_STAGE)
        val status = when {
            // O cancelamento nao e uma pausa: nao existe retomada do mesmo
            // WorkRequest, e um novo enqueue comeca outra linha da fila.
            cancellationRequested && info.state == WorkInfo.State.RUNNING -> "Cancelando"
            // Na fila, o trabalho nunca vai rodar: o Worker devolve o resultado
            // de cancelado assim que chega a vez dele, entao o estado final ja
            // pode ser mostrado sem esperar a cadeia avancar.
            cancellationRequested && (
                info.state == WorkInfo.State.ENQUEUED ||
                    info.state == WorkInfo.State.BLOCKED
            ) -> "Cancelado"
            info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED -> "Na fila"
            info.state == WorkInfo.State.RUNNING -> stage ?: "Preparando"
            info.state == WorkInfo.State.SUCCEEDED -> when {
                info.outputData.getBoolean("failed", false) -> "Falhou"
                info.outputData.getBoolean(KEY_CANCELLED, false) -> "Cancelado"
                else -> "Concluído"
            }
            info.state == WorkInfo.State.FAILED -> "Falhou"
            else -> "Cancelado"
        }

        return DownloadUiTask(
            id = workId,
            title = source.title,
            source = source,
            audioOnly = data?.optBoolean(KEY_AUDIO_ONLY, false) ?: false,
            videoHeight = data?.optInt(KEY_VIDEO_HEIGHT, 1080) ?: 1080,
            audioFormat = string(KEY_AUDIO_FORMAT).ifBlank { "mp3" },
            progress = info.progress.getFloat(GaplinDownloadWorker.KEY_PROGRESS, 0f),
            etaSeconds = info.progress.getLong(GaplinDownloadWorker.KEY_ETA, 0L),
            status = status,
            error = info.outputData.getString(GaplinDownloadWorker.KEY_ERROR)
        )
    }

    /**
     * Pede o cancelamento de um download. A fila e uma cadeia de unique work
     * ([UNIQUE_QUEUE] com `APPEND_OR_REPLACE`), e o WorkManager cancela tambem
     * todos os WorkRequests dependentes de um cancelado: chamar
     * `cancelWorkById` aqui cancelaria toda a fila atras deste item, e devolver
     * `Result.cancelled()` no Worker teria o mesmo efeito na cadeia. Por isso o
     * cancelamento continua sendo esta flag, que o Worker verifica no inicio do
     * `doWork`, depois da validacao, durante a transferencia (hook de progresso)
     * e depois dela; um item na fila devolve o resultado de cancelado assim que
     * chega a vez dele, sem afetar os demais. Desde a 1.4.52 sao 2 cadeias
     * (vias) em paralelo, com a mesma mecanica de cancelamento por via.
     */
    fun requestCancel(context: Context, workId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(cancelKey(workId), true).apply()
    }

    /**
     * Remove os metadados de uma tarefa terminada (falhou/cancelada/concluida)
     * para que um novo enqueue do mesmo conteudo ("Retomar"/"Tentar novamente")
     * nao deixe a linha antiga na tela ao lado da nova.
     */
    fun removeFinishedTask(context: Context, workId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(taskKey(workId))
            .remove(cancelKey(workId))
            .apply()
        WorkManager.getInstance(context.applicationContext).pruneWork()
    }

    fun isCancellationRequested(context: Context, workId: String): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(cancelKey(workId), false)

    fun clearCancellationRequest(context: Context, workId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(cancelKey(workId)).apply()
    }

    fun clearFinishedHistory(context: Context, workIds: List<String>) {
        val editor = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
        workIds.forEach { id ->
            editor.remove(taskKey(id))
            editor.remove(cancelKey(id))
        }
        editor.apply()
        WorkManager.getInstance(context.applicationContext).pruneWork()
    }

    private fun taskKey(workId: String): String = TASK_PREFIX + workId
    private fun cancelKey(workId: String): String = "cancel_" + workId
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
