package com.gaplin.music

import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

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
 * Keeps queued downloads and their visible status while the user navigates between
 * Compose tabs. This is intentionally process-local: it does not guarantee resumption
 * after Android kills the application process.
 */
internal object DownloadExecutionRuntime {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val mutex = Mutex()
    val active = MutableStateFlow(false)
    val completionVersion = MutableStateFlow(0)
    val tasks = mutableStateListOf<DownloadUiTask>()

    private enum class RequestState { ACTIVE, COMPLETED }
    private val requests = java.util.concurrent.ConcurrentHashMap<String, RequestState>()

    fun reserveRequest(key: String): Boolean =
        requests.putIfAbsent(key, RequestState.ACTIVE) == null

    fun isCompletedRequest(key: String): Boolean =
        requests[key] == RequestState.COMPLETED

    fun completeRequest(key: String) {
        requests[key] = RequestState.COMPLETED
    }

    fun releaseRequest(key: String) {
        requests.remove(key, RequestState.ACTIVE)
    }
}
