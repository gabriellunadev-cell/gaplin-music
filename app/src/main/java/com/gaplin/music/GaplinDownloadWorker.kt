package com.gaplin.music

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.concurrent.atomic.AtomicLong

/**
 * Executes one queued transfer in a foreground worker. WorkManager persists its input,
 * progress, result and cancellation state so the Downloads screen can be recreated safely.
 */
class GaplinDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val WORK_TAG = DownloadExecutionRuntime.WORK_TAG
        const val KEY_STAGE = "stage"
        const val KEY_PROGRESS = "progress"
        const val KEY_ETA = "eta_seconds"
        const val KEY_ERROR = "error"
        const val KEY_CANCELLED = "cancelled"

        private const val CHANNEL_ID = "gaplin_downloads"
        // Base da notificacao de progresso; cada download soma o hash do
        // seu id para os 2 simultaneos nao sobrescreverem um ao outro.
        private const val NOTIFICATION_ID = 7412
        private const val KEY_URL = "url"
        private const val KEY_ID = "media_id"
        private const val KEY_TITLE = "title"
        private const val KEY_AUTHOR = "author"
        private const val KEY_DURATION = "duration"
        private const val KEY_KIND = "kind"
        private const val KEY_AUDIO_ONLY = "audio_only"
        private const val KEY_VIDEO_HEIGHT = "video_height"
        private const val KEY_AUDIO_FORMAT = "audio_format"
        private const val KEY_SUBTITLE = "subtitle"
    }

    private val manager by lazy { DownloadManagerProvider.get(applicationContext) }
    private val lastProgressWrite = AtomicLong(0L)

    override suspend fun doWork(): Result {
        if (DownloadExecutionRuntime.isCancellationRequested(applicationContext, id.toString())) {
            return cancelledResult()
        }
        val url = inputData.getString(KEY_URL).orEmpty()
        if (!url.startsWith("https://")) {
            return failureResult("O link do download é inválido ou inseguro.")
        }

        val kind = runCatching {
            RemoteMediaKind.valueOf(inputData.getString(KEY_KIND) ?: RemoteMediaKind.VIDEO.name)
        }.getOrDefault(RemoteMediaKind.VIDEO)
        if (kind == RemoteMediaKind.CHANNEL) {
            return failureResult("Escolha um vídeo ou playlist, não um canal inteiro.")
        }

        val item = RemoteMediaResult(
            id = inputData.getString(KEY_ID).orEmpty(),
            title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "Mídia" },
            author = inputData.getString(KEY_AUTHOR).orEmpty(),
            duration = inputData.getString(KEY_DURATION).orEmpty(),
            thumbnailUrl = null,
            url = url,
            kind = kind,
            subtitle = inputData.getString(KEY_SUBTITLE).orEmpty()
        )
        val audioOnly = inputData.getBoolean(KEY_AUDIO_ONLY, false)
        val videoHeight = inputData.getInt(KEY_VIDEO_HEIGHT, 1080)
        val audioFormat = inputData.getString(KEY_AUDIO_FORMAT).orEmpty().ifBlank { "mp3" }

        return try {
            setForeground(createForegroundInfo("Preparando download", 0))
            setProgress(workDataOf(KEY_STAGE to "Verificando", KEY_PROGRESS to 0f, KEY_ETA to 0L))
            manager.initialize()

            val files = manager.download(
                executionId = id.toString(),
                item = item,
                audioOnly = audioOnly,
                videoHeight = videoHeight,
                audioFormat = audioFormat,
                onStage = { stage ->
                    persistProgress(stage, 0f, 0L)
                },
                onProgress = { progress, eta ->
                    persistProgress("Baixando", progress, eta)
                }
            )

            setProgress(workDataOf(KEY_STAGE to "Concluído", KEY_PROGRESS to 100f, KEY_ETA to 0L))
            DownloadExecutionRuntime.clearCancellationRequest(applicationContext, id.toString())
            val summary = if (files.size == 1) {
                "Download concluído: " + files.first().fileName
            } else {
                files.size.toString() + " arquivos adicionados à pasta Downloads/Gaplin Music."
            }
            notifyFinished(summary, isError = false)
            GaplinLog.i("Download", "download concluído: ${files.size} arquivo(s)")
            Result.success(workDataOf("message" to summary, KEY_CANCELLED to false, "failed" to false))
        } catch (cancelled: CancellationException) {
            manager.cancelDownload(id.toString())
            if (isStopped) throw cancelled
            cancelledResult()
        } catch (error: Exception) {
            if (isStopped) {
                manager.cancelDownload(id.toString())
                throw CancellationException("Download cancelado.")
            }
            val message = error.message ?: "Falha ao baixar esta mídia."
            GaplinLog.e("Download", "download falhou (tentativa $runAttemptCount): $message", error)
            if (DownloadRetryPolicy.shouldRetry(message, runAttemptCount)) {
                Result.retry()
            } else {
                failureResult(message)
            }
        }
    }

    private fun failureResult(message: String): Result {
        DownloadExecutionRuntime.clearCancellationRequest(applicationContext, id.toString())
        notifyFinished(message, isError = true)
        return Result.success(
            workDataOf(
                "failed" to true,
                KEY_ERROR to message.take(1800),
                KEY_CANCELLED to false
            )
        )
    }

    private fun cancelledResult(): Result {
        DownloadExecutionRuntime.clearCancellationRequest(applicationContext, id.toString())
        return Result.success(workDataOf(KEY_CANCELLED to true))
    }

    /**
     * Notificacao terminal (conclusao/falha). A notificacao de progresso do
     * foreground some quando o Worker termina; sem esta, o usuario so saberia
     * do resultado abrindo a tela de Downloads. Um id por trabalho evita
     * sobrescrever a notificacao de outro download. So aparece se a permissao
     * de notificacao estiver concedida (o app ja a pede em runtime).
     */
    private fun notifyFinished(text: String, isError: Boolean) {
        runCatching {
            ensureNotificationChannel()
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (isError) "Falha no download" else "Download concluído")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(id.hashCode(), notification)
        }
    }

    private fun persistProgress(stage: String, progress: Float, eta: Long) {
        val now = System.currentTimeMillis()
        if (stage == "Baixando" && now - lastProgressWrite.get() < 900L) return
        lastProgressWrite.set(now)
        runCatching {
            runBlocking(Dispatchers.IO) {
                setProgress(
                    workDataOf(
                        KEY_STAGE to stageLabel(stage),
                        KEY_PROGRESS to progress.coerceIn(0f, 100f),
                        KEY_ETA to eta.coerceAtLeast(0L)
                    )
                )
                // A notificacao do foreground era criada uma vez com progresso 0
                // e nunca atualizada; agora ela acompanha o progresso real.
                val label = stageLabel(stage)
                val percent = progress.coerceIn(0f, 100f).toInt()
                val message = if (stage == "Baixando" && percent > 0) "$label • $percent%" else label
                setForeground(createForegroundInfo(message, percent))
            }
        }
    }

    private fun stageLabel(stage: String): String = when (stage) {
        "Validando disponibilidade" -> "Verificando"
        "Iniciando transferência" -> "Preparando"
        "Baixando" -> "Baixando"
        else -> "Preparando"
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        createForegroundInfo("Download em andamento", 0)


    private fun createForegroundInfo(message: String, progress: Int): ForegroundInfo {
        ensureNotificationChannel()
        val notification: Notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Gaplin Music")
            .setContentText(message)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID + (id.hashCode() and 0x3FF),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID + (id.hashCode() and 0x3FF), notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Downloads do Gaplin Music",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progresso dos downloads iniciados no Gaplin Music"
                }
            )
        }
    }
}
