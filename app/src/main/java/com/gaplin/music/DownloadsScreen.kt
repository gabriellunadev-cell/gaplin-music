package com.gaplin.music

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import android.content.ComponentName
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.Bundle
import android.view.LayoutInflater
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.work.WorkInfo
import androidx.work.WorkManager

private val DownloadAccent = GaplinPalette.PrimarySoft
private val DownloadAccentDeep = GaplinPalette.PrimaryDeep
private val DownloadCard = GaplinPalette.Surface
private val DownloadCardRaised = GaplinPalette.SurfaceRaised
private val DownloadMuted = GaplinPalette.TextSecondary
private val DownloadGreen = GaplinPalette.Positive
private val DownloadPink = GaplinPalette.Danger

private data class PendingDownloadChoice(
    val item: RemoteMediaResult,
    val audioOnly: Boolean,
    val batchItems: List<RemoteMediaResult> = emptyList()
)

/** Confirmação de baixar de novo algo que já está no aparelho (Gabriel, 2026-12-23). */
private data class PendingRedownload(
    val item: RemoteMediaResult,
    val audioOnly: Boolean,
    val videoHeight: Int,
    val audioFormat: String
)

private data class PendingBatchRedownload(
    val items: List<RemoteMediaResult>,
    val alreadyDownloaded: List<RemoteMediaResult>,
    val audioOnly: Boolean,
    val videoHeight: Int,
    val audioFormat: String
)

/**
 * Memoria em processo da busca de Downloads. A troca de aba tira esta tela da
 * composicao (a MainActivity troca de tela com `when`), entao `remember` e
 * `rememberSaveable` nao sobrevivem a ela; este objeto guarda a busca para a
 * tela voltar exatamente como estava. Vive so na memoria do processo, como o
 * `DownloadManagerProvider` logo abaixo, e nao vai para disco.
 */
private object DownloadsSearchMemory {
    var query: String = ""
    var source: String = "Pesquisar"
    var section: String = "Pesquisar"
    var results: List<RemoteMediaResult> = emptyList()
    var continuationToken: String? = null
    var searchError: String? = null
    var selectedResult: RemoteMediaResult? = null
    var collectionParent: RemoteMediaResult? = null
    var collectionItems: List<RemoteMediaResult> = emptyList()

    fun save(snapshot: DownloadsSearchSnapshot) {
        query = snapshot.query
        source = snapshot.source
        section = snapshot.section
        results = snapshot.results
        continuationToken = snapshot.continuationToken
        searchError = snapshot.searchError
        selectedResult = snapshot.selectedResult
        collectionParent = snapshot.collectionParent
        collectionItems = snapshot.collectionItems
    }
}

private data class DownloadsSearchSnapshot(
    val query: String,
    val source: String,
    val section: String,
    val results: List<RemoteMediaResult>,
    val continuationToken: String?,
    val searchError: String?,
    val selectedResult: RemoteMediaResult?,
    val collectionParent: RemoteMediaResult?,
    val collectionItems: List<RemoteMediaResult>
)

@Composable
fun DownloadsScreen(
    onLibraryRefresh: () -> Unit,
    onPlayDownloaded: (DownloadedMedia) -> Unit
) {
    val context = LocalContext.current
    val manager = remember { DownloadManagerProvider.get(context) }
    val workManager = remember { WorkManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    val controllerFuture = remember(context) {
        MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, com.gaplin.music.playback.PlaybackService::class.java))
        ).buildAsync()
    }
    var playbackController by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(controllerFuture) {
        var disposed = false
        controllerFuture.addListener({
            val resolved = runCatching { controllerFuture.get() }.getOrNull()
            if (!disposed) playbackController = resolved
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            MediaController.releaseFuture(controllerFuture)
            playbackController = null
        }
    }
    val workInfos by workManager.getWorkInfosByTagFlow(DownloadExecutionRuntime.WORK_TAG)
        .collectAsState(initial = emptyList())

    var engineReady by remember { mutableStateOf(false) }
    var engineInitializing by remember { mutableStateOf(false) }
    var engineVersion by remember { mutableStateOf("verificando...") }
    var engineError by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf(DownloadsSearchMemory.query) }
    var selectedSource by rememberSaveable { mutableStateOf(DownloadsSearchMemory.source) }
    var selectedSection by rememberSaveable { mutableStateOf(DownloadsSearchMemory.section) }
    var selectedResult by remember { mutableStateOf(DownloadsSearchMemory.selectedResult) }
    var collectionParent by remember { mutableStateOf(DownloadsSearchMemory.collectionParent) }
    var collectionItems by remember { mutableStateOf(DownloadsSearchMemory.collectionItems) }
    var collectionLoading by remember { mutableStateOf(false) }
    var collectionError by remember { mutableStateOf<String?>(null) }
    var selectionMode by rememberSaveable { mutableStateOf(false) }
    var selectedDownloadItems by remember { mutableStateOf<Map<String, RemoteMediaResult>>(emptyMap()) }
    var previewPlaying by rememberSaveable { mutableStateOf(false) }
    var remotePlaybackPlaying by remember { mutableStateOf(false) }
    var pendingDownloadChoice by remember { mutableStateOf<PendingDownloadChoice?>(null) }
    var pendingRedownload by remember { mutableStateOf<PendingRedownload?>(null) }
    var pendingBatchRedownload by remember { mutableStateOf<PendingBatchRedownload?>(null) }
    var selectedVideoHeight by rememberSaveable { mutableIntStateOf(1080) }
    var selectedAudioFormat by rememberSaveable { mutableStateOf("mp3") }
    var results by remember { mutableStateOf(DownloadsSearchMemory.results) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf(DownloadsSearchMemory.searchError) }
    // Cancels a previous search so a slow answer can never overwrite a newer query.
    val searchJob = remember { mutableStateOf<Job?>(null) }
    var searchRequestId by remember { mutableIntStateOf(0) }
    var searchContinuationToken by remember { mutableStateOf(DownloadsSearchMemory.continuationToken) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        snapshotFlow {
            DownloadsSearchSnapshot(
                searchQuery, selectedSource, selectedSection, results,
                searchContinuationToken, searchError, selectedResult,
                collectionParent, collectionItems
            )
        }.collect { snapshot -> DownloadsSearchMemory.save(snapshot) }
    }
    val downloadInProgress = workInfos.any {
        it.state == WorkInfo.State.ENQUEUED ||
            it.state == WorkInfo.State.BLOCKED ||
            it.state == WorkInfo.State.RUNNING
    }
    val completedCount = workInfos.count {
        it.state == WorkInfo.State.SUCCEEDED &&
            !it.outputData.getBoolean("failed", false) &&
            !it.outputData.getBoolean("cancelled", false)
    }
    var downloadMessage by remember { mutableStateOf<String?>(null) }
    var downloaded by remember { mutableStateOf<List<DownloadedMedia>>(emptyList()) }
    var completedQuery by rememberSaveable { mutableStateOf("") }
    var completedFilter by rememberSaveable { mutableStateOf(DownloadListPolicy.CompletedFilter.TODOS) }
    // The source of truth is WorkManager's persistent database, not Compose memory.
    val tasks = remember(workInfos) { workInfos.map { DownloadExecutionRuntime.toUiTask(it, context) } }
    var cookiesConfigured by remember { mutableStateOf(manager.hasYoutubeCookies()) }
    var cookieMessage by remember { mutableStateOf<String?>(null) }
    var showYoutubeConfirmation by remember { mutableStateOf(false) }
    DisposableEffect(playbackController) {
        val controller = playbackController
        if (controller == null) return@DisposableEffect onDispose { }
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                remotePlaybackPlaying = isPlaying
            }
        }
        controller.addListener(listener)
        remotePlaybackPlaying = controller.isPlaying
        onDispose { controller.removeListener(listener) }
    }

    val cookiesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val count = manager.importYoutubeCookies(uri)
                    cookiesConfigured = true
                    cookieMessage = "$count cookies do YouTube importados com segurança."
                } catch (error: Exception) {
                    cookieMessage = error.message ?: "Não foi possível importar os cookies."
                }
            }
        }
    }

    fun initializeEngine() {
        if (engineInitializing) return
        scope.launch {
            engineInitializing = true
            engineError = null
            engineReady = false
            try {
                manager.initialize()
                engineVersion = manager.engineVersion()
                engineReady = true
                downloaded = manager.listDownloaded()
            } catch (error: Exception) {
                engineError = error.message ?: "Não foi possível iniciar o motor de downloads."
            } finally {
                engineInitializing = false
            }
        }
    }

    LaunchedEffect(manager) {
        initializeEngine()
    }

    LaunchedEffect(manager, engineReady, completedCount) {
        if (engineReady) {
            runCatching { manager.listDownloaded() }
                .onSuccess {
                    downloaded = it
                    if (completedCount > 0) onLibraryRefresh()
                }
        }
    }

    LaunchedEffect(selectedResult?.url) {
        val collection = selectedResult?.takeIf {
            it.kind == RemoteMediaKind.CHANNEL || it.kind == RemoteMediaKind.PLAYLIST
        }
        collectionItems = emptyList()
        collectionError = null
        collectionLoading = collection != null
        if (collection != null) {
            try {
                collectionItems = YouTubeSearchRepository.loadCollectionItems(collection)
                if (collectionItems.isEmpty()) {
                    collectionError = "Nenhum vídeo foi encontrado nesta página. A fonte pode exigir login ou carregar os itens dinamicamente."
                }
            } catch (error: Exception) {
                collectionError = error.message ?: "Não foi possível carregar os vídeos deste canal ou playlist."
            } finally {
                collectionLoading = false
            }
        }
    }

    fun toggleDownloadSelection(item: RemoteMediaResult) {
        if (item.kind == RemoteMediaKind.CHANNEL) return
        selectedDownloadItems = if (item.url in selectedDownloadItems) {
            selectedDownloadItems - item.url
        } else {
            selectedDownloadItems + (item.url to item)
        }
    }

    fun requestBatchDownload(audioOnly: Boolean) {
        val items = selectedDownloadItems.values.toList()
        if (items.isEmpty()) {
            downloadMessage = "Selecione pelo menos um vídeo ou playlist."
            return
        }
        pendingDownloadChoice = PendingDownloadChoice(items.first(), audioOnly, items)
    }

    fun startBatchDownload(
        items: List<RemoteMediaResult>,
        audioOnly: Boolean,
        videoHeight: Int = selectedVideoHeight,
        audioFormat: String = selectedAudioFormat,
        forceRedownload: Boolean = false
    ) {
        if (!engineReady) {
            downloadMessage = engineError ?: "O motor de downloads ainda está iniciando."
            return
        }
        val uniqueItems = DownloadBatchPolicy.orderedUnique(items)
        // Já baixados no lote: avisa e pede confirmação antes de baixar de
        // novo (Gabriel, 2026-12-23), em vez de ignorar em silêncio.
        if (!forceRedownload) {
            val already = DownloadDuplicatePolicy.alreadyDownloadedItems(
                downloaded.map { it.fileName }, uniqueItems
            )
            if (already.isNotEmpty()) {
                pendingBatchRedownload = PendingBatchRedownload(
                    items = uniqueItems,
                    alreadyDownloaded = already,
                    audioOnly = audioOnly,
                    videoHeight = videoHeight,
                    audioFormat = audioFormat
                )
                return
            }
        }
        var queued = 0
        var skipped = 0
        uniqueItems.forEach { item ->
            val duplicate = tasks.any { task ->
                task.source.url == item.url &&
                    task.audioOnly == audioOnly &&
                    (audioOnly && task.audioFormat == audioFormat || !audioOnly && task.videoHeight == videoHeight) &&
                    task.status in setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando", "Concluído")
            }
            val alreadyDownloaded = !forceRedownload &&
                DownloadDuplicatePolicy.isAlreadyDownloaded(
                    downloaded.map { it.fileName }, item.id, item.url
                )
            if (duplicate || alreadyDownloaded) {
                skipped += 1
            } else {
                runCatching {
                    DownloadExecutionRuntime.enqueue(
                        context = context,
                        item = item,
                        audioOnly = audioOnly,
                        videoHeight = videoHeight,
                        audioFormat = audioFormat
                    )
                }.onSuccess { queued += 1 }
                    .onFailure { skipped += 1 }
            }
        }
        selectedDownloadItems = emptyMap()
        selectionMode = false
        // Gabriel (2026-12-24): baixar nao muda de tela. Fica na pesquisa/
        // detalhe onde estava, para baixar varios seguidos; o feedback e a
        // faixa leve com acao opcional "Ver downloads".
        selectedSection = DownloadNavigationPolicy.sectionAfterDownloadStart(selectedSection)
        downloadMessage = when {
            queued == 0 -> "Nenhum conteúdo novo foi adicionado. Confira duplicados e falhas."
            skipped > 0 -> "$queued conteúdo(s) adicionado(s) à fila; $skipped ignorado(s) por duplicidade ou falha."
            else -> "$queued conteúdo(s) adicionado(s) à fila, na ordem selecionada."
        }
    }

    fun performSearch() {
        val value = searchQuery.trim()
        if (value.isEmpty()) {
            searchError = "Digite o nome de uma música, artista ou cole um link."
            return
        }
        if (value.startsWith("https://", true)) {
            val playlist = value.contains("list=", true) && !value.contains("watch?v=", true)
            selectedResult = RemoteMediaResult(
                id = value.hashCode().toString(),
                title = "Conteúdo do link",
                author = runCatching { android.net.Uri.parse(value).host ?: "Link externo" }.getOrDefault("Link externo"),
                duration = "",
                thumbnailUrl = null,
                url = value,
                kind = if (playlist) RemoteMediaKind.PLAYLIST else RemoteMediaKind.VIDEO,
                subtitle = "Link informado"
            )
            searchError = null
            searchContinuationToken = null
            return
        }
        val query = when (selectedSource) {
            "Música" -> value + " música"
            "Mais" -> value + " playlist"
            else -> value
        }
        val requestId = ++searchRequestId
        searchJob.value?.cancel()
        searchJob.value = scope.launch {
            searching = true
            searchError = null
            loadMoreError = null
            // Os resultados anteriores ficam na tela ate a nova busca responder:
            // se ela falhar, o usuario continua vendo a lista antiga com o botao
            // "Tentar novamente" em vez de uma tela vazia.
            try {
                val page = YouTubeSearchRepository.searchPage(query)
                if (requestId == searchRequestId) {
                    results = page.results
                    searchContinuationToken = page.continuationToken
                    if (page.results.isEmpty()) searchError = "Nenhum resultado encontrado. Tente outro termo."
                }
            } catch (error: Exception) {
                if (requestId == searchRequestId) {
                    searchError = error.message ?: "Não foi possível pesquisar no YouTube."
                }
            } finally {
                if (requestId == searchRequestId) searching = false
            }
        }
    }

    fun loadMoreResults() {
        val token = searchContinuationToken ?: return
        if (loadingMore) return
        scope.launch {
            loadingMore = true
            loadMoreError = null
            try {
                val page = YouTubeSearchRepository.searchMore(token)
                val knownUrls = results.map { it.url }.toHashSet()
                results = results + page.results.filter { it.url !in knownUrls }
                searchContinuationToken = page.continuationToken
            } catch (error: Exception) {
                loadMoreError = error.message ?: "Não foi possível carregar mais resultados."
            } finally {
                loadingMore = false
            }
        }
    }

    fun startDownload(
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int = selectedVideoHeight,
        audioFormat: String = selectedAudioFormat,
        forceRedownload: Boolean = false
    ) {
        if (!engineReady) {
            downloadMessage = engineError ?: "O motor de downloads ainda está iniciando."
            return
        }
        if (item.kind == RemoteMediaKind.CHANNEL) {
            downloadMessage = "Abra um vídeo ou uma playlist do canal para baixar."
            return
        }

        // O arquivo baixado segue no MediaStore mesmo depois de "Limpar histórico",
        // que apaga só os metadados das tarefas. Se já está no aparelho,
        // avisa e pede confirmação antes de baixar de novo (Gabriel,
        // 2026-12-23): cancelar mantém o arquivo, confirmar baixa outra vez.
        val alreadyDownloaded = DownloadDuplicatePolicy.isAlreadyDownloaded(
            downloaded.map { it.fileName }, item.id, item.url
        )
        if (alreadyDownloaded && !forceRedownload) {
            pendingRedownload = PendingRedownload(item, audioOnly, videoHeight, audioFormat)
            return
        }

        val duplicate = tasks.any { task ->
            task.source.url == item.url &&
                task.audioOnly == audioOnly &&
                (audioOnly && task.audioFormat == audioFormat || !audioOnly && task.videoHeight == videoHeight) &&
                task.status in if (forceRedownload) {
                    // Baixar de novo confirmado: só barra se já estiver
                    // baixando agora; tarefa concluída antiga não bloqueia.
                    setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando")
                } else {
                    setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando", "Concluído")
                }
        }
        if (duplicate) {
            downloadMessage = "Este conteúdo já está na fila ou foi baixado."
            return
        }

        runCatching {
            DownloadExecutionRuntime.enqueue(
                context = context,
                item = item,
                audioOnly = audioOnly,
                videoHeight = videoHeight,
                audioFormat = audioFormat
            )
        }.onSuccess {
            // Gabriel (2026-12-24): continua na tela de pesquisa/conteudo
            // onde estava; so o feedback leve aparece, sem trocar de tela.
            selectedSection = DownloadNavigationPolicy.sectionAfterDownloadStart(selectedSection)
            downloadMessage = DownloadNavigationPolicy.startedMessage(item.title)
        }.onFailure { error ->
            downloadMessage = error.message ?: "Não foi possível adicionar à fila."
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 116.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    GaplinEyebrow("Central de mídia")
                    Text(stringResource(R.string.downloads_title), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp)
                    Text(
                        if (downloadInProgress) "Sua transferência está ativa"
                        else downloaded.size.toString() + " arquivos disponíveis • " + engineVersion,
                        color = DownloadMuted,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    GaplinStatusPill(
                        if (engineReady) "Motor pronto" else if (engineInitializing) "Iniciando" else "Offline",
                        if (engineReady) DownloadGreen else if (engineInitializing) GaplinPalette.Warning else DownloadPink
                    )
                    IconButton(onClick = {
                        scope.launch { downloaded = manager.listDownloaded() }
                        if (!engineReady) initializeEngine()
                    }) {
                        Icon(Icons.Default.Refresh, "Atualizar downloads e tentar reconectar o motor", tint = DownloadAccent)
                    }
                }
            }
        }
        val remoteItem = playbackController?.currentMediaItem?.takeIf { it.mediaId.startsWith("remote:") }
        item(key = "remote-playback") {
            if (remoteItem != null) {
                Row(
                    Modifier.fillMaxWidth().clip(GaplinCorners.Card)
                        .background(DownloadCardRaised)
                        .border(1.dp, DownloadAccent.copy(alpha = .35f), GaplinCorners.Card)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayArrow, "Reproduzir", tint = DownloadGreen)
                    Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                        Text(stringResource(R.string.downloads_background), color = DownloadGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            remoteItem.mediaMetadata.title?.toString().orEmpty().ifBlank { "Conteúdo online" },
                            color = Color.White,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = {
                        val controller = playbackController ?: return@IconButton
                        if (controller.isPlaying) controller.pause() else controller.play()
                    }) {
                        Icon(
                            if (remotePlaybackPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            if (remotePlaybackPlaying) "Pausar" else "Continuar",
                            tint = DownloadAccent
                        )
                    }
                    IconButton(onClick = {
                        playbackController?.stop()
                        playbackController?.clearMediaItems()
                    }) {
                        Icon(Icons.Default.Close, "Encerrar reprodução", tint = DownloadMuted)
                    }
                }
            }
        }
        item(key = "summary") {
            if (tasks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DownloadSummaryCard(
                        label = "EM ANDAMENTO",
                        value = tasks.count { it.status in setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando") }.toString(),
                        modifier = Modifier.weight(1f),
                        tint = GaplinPalette.Secondary
                    )
                    DownloadSummaryCard(
                        label = "CONCLUÍDOS",
                        value = completedCount.toString(),
                        modifier = Modifier.weight(1f),
                        tint = DownloadGreen
                    )
                    DownloadSummaryCard(
                        label = "ARQUIVOS",
                        value = downloaded.size.toString(),
                        modifier = Modifier.weight(1f),
                        tint = DownloadAccent
                    )
                }
            }
        }

        item(key = "sections") {
            if (selectedResult == null) {
                Row(
                    Modifier.fillMaxWidth().focusGroup().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Pesquisar", "Fila", "Concluídos").forEach { section ->
                        FilterChip(
                            selected = selectedSection == section,
                            onClick = { selectedSection = section },
                            label = {
                                Text(
                                    when (section) {
                                        "Fila" -> {
                                            val active = tasks.count { it.status in DownloadListPolicy.activeStatuses }
                                            if (active > 0) "Fila • $active" else "Fila"
                                        }
                                        "Concluídos" ->
                                            if (downloaded.isNotEmpty()) "Concluídos • ${downloaded.size}" else "Concluídos"
                                        else -> section
                                    }
                                )
                            },
                            leadingIcon = {
                                if (section == "Fila") Icon(Icons.Default.History, "Histórico", Modifier.size(16.dp))
                                if (section == "Concluídos") Icon(Icons.Default.CheckCircle, "Concluído", Modifier.size(16.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DownloadAccentDeep.copy(alpha = .38f),
                                selectedLabelColor = Color.White,
                                labelColor = DownloadMuted,
                                selectedLeadingIconColor = DownloadAccent
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedSection == section,
                                borderColor = GaplinPalette.Outline,
                                selectedBorderColor = DownloadAccent.copy(alpha = .75f)
                            )
                        )
                    }
                }
            }
        }

        when {
            selectedResult != null -> {
                val detailItem = selectedResult!!
                item(key = "detail") {
                    DownloadDetail(
                        item = detailItem,
                        manager = manager,
                        engineReady = engineReady,
                        downloading = downloadInProgress,
                        collectionItems = collectionItems,
                        collectionLoading = collectionLoading,
                        collectionError = collectionError,
                        selectionMode = selectionMode,
                        selectedUrls = selectedDownloadItems.keys,
                        playbackController = playbackController,
                        onBack = {
                            if (collectionParent != null) {
                                selectedResult = collectionParent
                                collectionParent = null
                            } else {
                                selectedResult = null
                            }
                            previewPlaying = false
                        },
                        onDownloadAudio = { pendingDownloadChoice = PendingDownloadChoice(detailItem, true) },
                        onDownloadVideo = { pendingDownloadChoice = PendingDownloadChoice(detailItem, false) },
                        onDownloadChildAudio = { child -> pendingDownloadChoice = PendingDownloadChoice(child, true) },
                        onDownloadChildVideo = { child -> pendingDownloadChoice = PendingDownloadChoice(child, false) },
                        onOpenCollectionItem = { child ->
                            collectionParent = detailItem
                            selectedResult = child
                            previewPlaying = false
                        },
                        onToggleSelectionMode = { selectionMode = !selectionMode },
                        onToggleItemSelection = ::toggleDownloadSelection,
                        onRequestBatchAudio = { requestBatchDownload(true) },
                        onRequestBatchVideo = { requestBatchDownload(false) },
                        previewPlaying = previewPlaying,
                        onPreview = { previewPlaying = true },
                        onStopPreview = { previewPlaying = false }
                    )
                }
            }
            selectedSection == "Pesquisar" -> {
                item(key = "search-card") {
                    Column(
                        Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                            .background(GaplinGradients.heroCard())
                            .border(1.dp, Color(0xFF344766), GaplinCorners.CardLarge)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GaplinEyebrow(stringResource(R.string.downloads_eyebrow))
                        Text(stringResource(R.string.downloads_search_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.downloads_search_sub), color = DownloadMuted, fontSize = 12.sp, lineHeight = 17.sp)
                        Row(
                            Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                                .background(Color(0xFF0B1427))
                                .border(1.dp, GaplinPalette.Outline, GaplinCorners.Control)
                                .padding(start = 12.dp, end = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Link, "Link", tint = DownloadAccent, modifier = Modifier.size(21.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it; searchError = null },
                                modifier = Modifier.weight(1f),
                                placeholder = { Text(stringResource(R.string.downloads_search_hint), color = DownloadMuted) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { performSearch() }),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    cursorColor = DownloadAccent
                                )
                            )
                            IconButton(
                                onClick = { performSearch() },
                                enabled = !searching
                            ) {
                                Icon(Icons.Default.Search, "Pesquisar", tint = DownloadAccent, modifier = Modifier.size(27.dp))
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf("Pesquisar", "YouTube", "Música", "Mais").forEach { source ->
                                val selected = selectedSource == source
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedSource = source },
                                    label = { Text(source, fontSize = 11.sp) },
                                    shape = RoundedCornerShape(13.dp),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DownloadAccentDeep.copy(alpha = .32f),
                                        selectedLabelColor = Color.White,
                                        labelColor = DownloadMuted
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = GaplinPalette.Outline,
                                        selectedBorderColor = DownloadAccent.copy(alpha = .7f)
                                    )
                                )
                            }
                        }
                        if (!engineReady) {
                            Text(
                                engineError ?: if (engineInitializing) "Preparando o motor de downloads..." else "Motor indisponível. Toque em atualizar para tentar novamente.",
                                color = if (engineError == null) DownloadMuted else DownloadPink,
                                fontSize = 11.sp
                            )
                        } else {
                            Text(stringResource(R.string.downloads_legal_note), color = DownloadMuted, fontSize = 11.sp)
                        }
                        Row(
                            Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                                .background(Color(0xFF0B1427))
                                .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
                                .padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    if (cookiesConfigured) "Sessão do YouTube configurada" else "Conteúdo que exige sua conta",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (cookiesConfigured)
                                        "Cookies guardados somente no armazenamento privado do app."
                                    else
                                        "Opcional: importe seu arquivo Netscape .txt, exportado da sua própria conta.",
                                    color = DownloadMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (cookiesConfigured) {
                                IconButton(onClick = {
                                    scope.launch {
                                        try {
                                            manager.clearYoutubeCookies()
                                            cookiesConfigured = false
                                            cookieMessage = "Sessão removida do armazenamento do Gaplin."
                                        } catch (error: Exception) {
                                            cookieMessage = error.message ?: "Não foi possível remover a sessão."
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Refresh, "Remover sessão", tint = DownloadPink)
                                }
                            }
                            OutlinedButton(
                                onClick = { showYoutubeConfirmation = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                            ) {
                                Text("Confirmar no YouTube", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { cookiesPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                            ) {
                                Text(if (cookiesConfigured) "Trocar" else "Importar", fontSize = 11.sp)
                            }
                        }
                        if (cookieMessage != null) {
                            Text(cookieMessage!!, color = DownloadMuted, fontSize = 11.sp)
                        }
                    }
                }

                if (searching) {
                    item(key = "searching") {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 25.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = DownloadAccent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.downloads_searching), color = DownloadMuted, fontSize = 13.sp)
                        }
                    }
                } else if (results.isNotEmpty()) {
                    item(key = "results-header") {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.downloads_results, results.size), color = DownloadAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedDownloadItems = emptyMap()
                            }) {
                                Text(if (selectionMode) "Cancelar seleção" else "Selecionar vários", color = DownloadAccent, fontSize = 11.sp)
                            }
                        }
                    }
                    if (searchError != null) {
                        item(key = "search-error-banner") {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(DownloadCardRaised).padding(11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(searchError!!, color = DownloadPink, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                TextButton(onClick = { performSearch() }) {
                                    Text(stringResource(R.string.downloads_retry), color = DownloadAccent, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    val visibleResults = when (selectedSource) {
                        "YouTube" -> results.filter { it.kind == RemoteMediaKind.VIDEO }
                        "Música" -> results.filter { it.kind == RemoteMediaKind.VIDEO }
                        "Mais" -> results.filter { it.kind != RemoteMediaKind.VIDEO }
                        else -> results
                    }
                    items(visibleResults, key = { it.url }) { item ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectionMode && item.kind != RemoteMediaKind.CHANNEL) {
                                Checkbox(
                                    checked = item.url in selectedDownloadItems,
                                    onCheckedChange = { toggleDownloadSelection(item) },
                                    colors = CheckboxDefaults.colors(checkedColor = DownloadAccent, uncheckedColor = DownloadMuted)
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                DownloadResultCard(
                                    item = item,
                                    onOpen = { selectedResult = item },
                                    onPreview = {
                                        selectedResult = item
                                        previewPlaying = true
                                    },
                                    onQuickAudio = {
                                        if (item.kind != RemoteMediaKind.CHANNEL) {
                                            pendingDownloadChoice = PendingDownloadChoice(item, true)
                                        } else selectedResult = item
                                    },
                                    onQuickDownload = {
                                        if (item.kind != RemoteMediaKind.CHANNEL) {
                                            pendingDownloadChoice = PendingDownloadChoice(item, false)
                                        } else selectedResult = item
                                    }
                                )
                            }
                        }
                    }
                    item(key = "batch-actions") {
                        if (selectionMode && selectedDownloadItems.isNotEmpty()) {
                            DownloadBatchActions(
                                count = selectedDownloadItems.size,
                                onAudio = { requestBatchDownload(true) },
                                onVideo = { requestBatchDownload(false) },
                                onClear = { selectedDownloadItems = emptyMap() }
                            )
                        }
                    }
                    item(key = "results-empty") {
                        if (visibleResults.isEmpty()) {
                            Text(stringResource(R.string.downloads_no_results), color = DownloadMuted, fontSize = 12.sp)
                        }
                    }
                    if (searchContinuationToken != null) {
                        item(key = "load-more") {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (loadingMore) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(color = DownloadAccent, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text(stringResource(R.string.downloads_loading_more), color = DownloadMuted, fontSize = 12.sp)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { loadMoreResults() },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, DownloadAccent.copy(alpha = .55f))
                                    ) {
                                        Text(stringResource(R.string.downloads_load_more), fontSize = 12.sp)
                                    }
                                }
                                if (loadMoreError != null) {
                                    Text(loadMoreError!!, color = DownloadPink, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                } else if (searchError != null) {
                    item(key = "search-error") {
                        EmptyDownloadState(
                            title = "Pesquisa não concluída",
                            message = searchError!!,
                            icon = Icons.Default.Info,
                            onRetry = { performSearch() }
                        )
                    }
                } else {
                    item(key = "search-empty") {
                        EmptyDownloadState(
                            title = "Sua próxima mídia começa aqui",
                            message = "Digite uma música, artista ou vídeo para encontrar resultados no YouTube.",
                            icon = Icons.Default.Search
                        )
                    }
                }
            }
            selectedSection == "Fila" -> {
                if (tasks.isEmpty()) {
                    item(key = "queue-empty") {
                        EmptyDownloadState(
                            title = if (downloadInProgress) "Download em andamento" else "Sua fila está vazia",
                            message = if (downloadInProgress)
                                "A transferência continua ativa enquanto você navega pelo aplicativo. O arquivo aparecerá em Concluídos ao terminar."
                            else
                                "Quando iniciar um download, o progresso aparecerá nesta tela.",
                            icon = Icons.Default.CloudDownload
                        )
                    }
                } else {
                    item(key = "queue-header") {
                        val activeTasks = tasks.filter { it.status in DownloadListPolicy.activeStatuses }
                        val failedTasks = tasks.filter { it.status in DownloadListPolicy.attentionStatuses }
                        val finishedTasks = tasks.filter { it.status in DownloadListPolicy.finishedStatuses }
                        val overall = DownloadListPolicy.overallProgress(tasks)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    if (activeTasks.isNotEmpty())
                                        "${activeTasks.size} em andamento" +
                                            (overall?.let { " • ${it.toInt()}% no total" } ?: "")
                                    else "Nenhum download em andamento",
                                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Até 2 downloads ao mesmo tempo. Cancelar para só o item escolhido.",
                                    color = DownloadMuted, fontSize = 11.sp
                                )
                            }
                            if (overall != null) {
                                LinearProgressIndicator(
                                    progress = { (overall / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                    color = DownloadAccent,
                                    trackColor = DownloadCardRaised
                                )
                            }
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (activeTasks.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            activeTasks.forEach { task ->
                                                DownloadExecutionRuntime.requestCancel(context, task.id)
                                                if (task.status in setOf("Verificando", "Preparando", "Baixando")) {
                                                    manager.cancelDownload(task.id)
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadPink),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, DownloadPink.copy(alpha = .55f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) { Text("Cancelar ativos (${activeTasks.size})", fontSize = 11.sp) }
                                }
                                val antiRobotTasks = failedTasks.filter {
                                    YoutubeManualConfirmationPolicy.isAntiRobotFailure(it.error)
                                }
                                if (antiRobotTasks.isNotEmpty()) {
                                    Button(
                                        onClick = { showYoutubeConfirmation = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text("Confirmar no YouTube (${antiRobotTasks.size})", fontSize = 11.sp)
                                    }
                                }
                                if (failedTasks.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            failedTasks.forEach { task ->
                                                DownloadExecutionRuntime.removeFinishedTask(context, task.id)
                                                startDownload(task.source, task.audioOnly, task.videoHeight, task.audioFormat)
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, DownloadAccent.copy(alpha = .55f)),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Tentar falhas de novo (${failedTasks.size})", fontSize = 11.sp)
                                    }
                                }
                                if (finishedTasks.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            DownloadExecutionRuntime.clearFinishedHistory(
                                                context, finishedTasks.map { it.id }
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.downloads_clear_history),
                                            color = DownloadAccent, fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val sortedTasks = DownloadListPolicy.sortTasks(tasks)
                    var lastGroup = -1
                    sortedTasks.forEach { task ->
                        val group = DownloadListPolicy.groupOf(task.status)
                        if (group != lastGroup) {
                            lastGroup = group
                            item(key = "queue-group-$group") {
                                Text(
                                    DownloadListPolicy.groupLabel(group).uppercase(),
                                    color = DownloadAccent, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                                )
                            }
                        }
                        item(key = task.id) {
                            DownloadTaskCard(
                                task = task,
                                onPlay = downloaded.firstOrNull { file ->
                                    file.title.contains(task.title, ignoreCase = true) ||
                                        task.title.contains(file.title, ignoreCase = true)
                                }?.let { file -> { onPlayDownloaded(file) } },
                                onRetry = {
                                    DownloadExecutionRuntime.removeFinishedTask(context, task.id)
                                    startDownload(task.source, task.audioOnly, task.videoHeight, task.audioFormat)
                                },
                                onCancel = {
                                    DownloadExecutionRuntime.requestCancel(context, task.id)
                                    if (task.status in setOf("Verificando", "Preparando", "Baixando")) {
                                        manager.cancelDownload(task.id)
                                    }
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                if (downloaded.isEmpty()) {
                    item(key = "completed-empty") {
                        EmptyDownloadState(
                            title = "Nenhum arquivo concluído",
                            message = "Os arquivos baixados aparecerão aqui e também na pasta Downloads/Gaplin Music.",
                            icon = Icons.Default.VideoLibrary,
                            actionLabel = "Pesquisar para baixar",
                            onRetry = { selectedSection = "Pesquisar" }
                        )
                    }
                } else {
                    val visibleFiles = DownloadListPolicy.filterCompleted(
                        downloaded, completedQuery, completedFilter
                    )
                    item(key = "completed-tools") {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                                    .background(Color(0xFF0B1427))
                                    .border(1.dp, GaplinPalette.Outline, GaplinCorners.Control)
                                    .padding(start = 12.dp, end = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Search, "Buscar nos concluídos", tint = DownloadAccent, modifier = Modifier.size(20.dp))
                                OutlinedTextField(
                                    value = completedQuery,
                                    onValueChange = { completedQuery = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { Text("Buscar nos ${downloaded.size} arquivos", color = DownloadMuted, fontSize = 12.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        cursorColor = DownloadAccent
                                    )
                                )
                                if (completedQuery.isNotEmpty()) {
                                    IconButton(onClick = { completedQuery = "" }) {
                                        Icon(Icons.Default.Close, "Limpar busca", tint = DownloadMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf(
                                    DownloadListPolicy.CompletedFilter.TODOS to "Todos",
                                    DownloadListPolicy.CompletedFilter.AUDIO to "Áudio",
                                    DownloadListPolicy.CompletedFilter.VIDEO to "Vídeo"
                                ).forEach { (filter, label) ->
                                    val selected = completedFilter == filter
                                    FilterChip(
                                        selected = selected,
                                        onClick = { completedFilter = filter },
                                        label = { Text(label, fontSize = 11.sp) },
                                        shape = RoundedCornerShape(13.dp),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = DownloadAccentDeep.copy(alpha = .32f),
                                            selectedLabelColor = Color.White,
                                            labelColor = DownloadMuted
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = GaplinPalette.Outline,
                                            selectedBorderColor = DownloadAccent.copy(alpha = .7f)
                                        )
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "${visibleFiles.size} de ${downloaded.size}",
                                    color = DownloadMuted, fontSize = 11.sp
                                )
                            }
                        }
                    }
                    if (visibleFiles.isEmpty()) {
                        item(key = "completed-filter-empty") {
                            EmptyDownloadState(
                                title = "Nada encontrado",
                                message = "Nenhum arquivo bate com essa busca e filtro. Limpe a busca para ver todos.",
                                icon = Icons.Default.Search,
                                actionLabel = "Limpar busca e filtro",
                                onRetry = {
                                    completedQuery = ""
                                    completedFilter = DownloadListPolicy.CompletedFilter.TODOS
                                }
                            )
                        }
                    } else {
                        items(visibleFiles, key = { it.uri.toString() }) { file ->
                            DownloadedFileCard(file, onPlay = { onPlayDownloaded(file) })
                        }
                    }
                }
            }
        }

    }

    if (showYoutubeConfirmation) {
        Dialog(onDismissRequest = { showYoutubeConfirmation = false }) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.92f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(DownloadCardRaised)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Confirmação manual no YouTube",
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Text(
                    "Conclua a verificação na página oficial abaixo. O Gaplin nunca pede sua senha: se o Google pedir login, é na página dele. Depois toque em Já confirmei e a fila de downloads retoma sozinha.",
                    color = DownloadMuted, fontSize = 12.sp
                )
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = WebViewClient()
                            loadUrl(YoutubeManualConfirmationPolicy.CONFIRMATION_URL)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showYoutubeConfirmation = false },
                        modifier = Modifier.weight(1f)
                    ) { Text("Cancelar", fontSize = 12.sp) }
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    CookieManager.getInstance().flush()
                                    val headers = YoutubeManualConfirmationPolicy.cookieOrigins
                                        .associateWith { origin ->
                                            CookieManager.getInstance().getCookie(origin)
                                        }
                                    manager.saveYoutubeSessionFromConfirmation(headers)
                                    cookiesConfigured = true
                                    showYoutubeConfirmation = false
                                    val resume = tasks.filter {
                                        it.status in DownloadListPolicy.attentionStatuses &&
                                            YoutubeManualConfirmationPolicy.isAntiRobotFailure(it.error)
                                    }
                                    resume.forEach { task ->
                                        DownloadExecutionRuntime.removeFinishedTask(context, task.id)
                                        startDownload(task.source, task.audioOnly, task.videoHeight, task.audioFormat)
                                    }
                                    cookieMessage = if (resume.isEmpty())
                                        "Confirmação salva. Novos downloads já usam sua sessão."
                                    else
                                        "Confirmação salva. Retomando ${resume.size} download(s) automaticamente."
                                    downloadMessage = cookieMessage
                                } catch (error: Exception) {
                                    cookieMessage = error.message
                                        ?: "Não foi possível salvar a confirmação."
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Já confirmei — retomar", fontSize = 12.sp) }
                }
                if (cookieMessage != null) {
                    Text(cookieMessage!!, color = DownloadPink, fontSize = 11.sp)
                }
            }
        }
    }

    // Feedback leve do download (Gabriel, 2026-12-24): faixa fixa embaixo,
    // sobre a tela atual, sem tirar o usuario da pesquisa/conteudo.
    // Some sozinha; "Ver downloads" e opcional, so vai quem tocar.
    downloadMessage?.let { message ->
        LaunchedEffect(message) {
            kotlinx.coroutines.delay(4_000)
            if (downloadMessage == message) downloadMessage = null
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(DownloadCardRaised)
                    .border(1.dp, DownloadAccent.copy(alpha = .45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val success = message.contains("concluído", true) ||
                    message.contains("adicionado", true) ||
                    message.contains("iniciado", true)
                Icon(
                    if (success) Icons.Default.CheckCircle else Icons.Default.Info,
                    if (success) "Download iniciado" else "Informações",
                    tint = if (success) DownloadGreen else DownloadAccent
                )
                Spacer(Modifier.width(8.dp))
                Text(message, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    downloadMessage = null
                    selectedResult = null
                    collectionParent = null
                    previewPlaying = false
                    selectedSection = "Fila"
                }) { Text("Ver downloads", color = DownloadAccent, fontSize = 11.sp) }
                IconButton(onClick = { downloadMessage = null }) {
                    Icon(Icons.Default.Close, "Fechar aviso", tint = DownloadMuted, modifier = Modifier.size(16.dp))
                }
            }
        }
    }

    pendingDownloadChoice?.let { choice ->
        AlertDialog(
            onDismissRequest = { pendingDownloadChoice = null },
            containerColor = DownloadCard,
            titleContentColor = Color.White,
            textContentColor = DownloadMuted,
            title = {
                Text(
                    when {
                        choice.batchItems.isNotEmpty() && choice.audioOnly -> "Formato para ${choice.batchItems.size} conteúdos"
                        choice.batchItems.isNotEmpty() -> "Qualidade para ${choice.batchItems.size} conteúdos"
                        choice.audioOnly -> "Formato e qualidade do áudio"
                        else -> "Qualidade do vídeo"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (choice.audioOnly) {
                        Text(stringResource(R.string.downloads_audio_format), color = DownloadAccent, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                        Text(stringResource(R.string.downloads_audio_note), fontSize = 11.sp)
                        listOf(
                            "mp3" to "MP3 • alta qualidade V0",
                            "m4a" to "M4A • áudio AAC original"
                        ).forEach { (format, label) ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedAudioFormat = format }
                                    .background(if (selectedAudioFormat == format) DownloadAccentDeep.copy(alpha = .26f) else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedAudioFormat == format,
                                    onClick = { selectedAudioFormat = format },
                                    colors = RadioButtonDefaults.colors(selectedColor = DownloadAccent)
                                )
                                Text(label, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    } else {
                        Text(stringResource(R.string.downloads_video_format), color = DownloadAccent, fontSize = 11.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                        Text(stringResource(R.string.downloads_video_note),
                            fontSize = 11.sp)
                        listOf(
                            2160 to "4K • até 2160p",
                            1080 to "Full HD • até 1080p",
                            720 to "HD • até 720p",
                            480 to "SD • até 480p"
                        ).forEach { (height, label) ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedVideoHeight = height }
                                    .background(if (selectedVideoHeight == height) DownloadAccentDeep.copy(alpha = .26f) else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedVideoHeight == height,
                                    onClick = { selectedVideoHeight = height },
                                    colors = RadioButtonDefaults.colors(selectedColor = DownloadAccent)
                                )
                                Text(label, color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDownloadChoice = null
                        if (choice.batchItems.isNotEmpty()) {
                            startBatchDownload(
                                items = choice.batchItems,
                                audioOnly = choice.audioOnly,
                                videoHeight = selectedVideoHeight,
                                audioFormat = selectedAudioFormat
                            )
                        } else {
                            startDownload(
                                item = choice.item,
                                audioOnly = choice.audioOnly,
                                videoHeight = selectedVideoHeight,
                                audioFormat = selectedAudioFormat
                            )
                        }
                    },
                    enabled = engineReady,
                    colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep)
                ) { Text(if (choice.batchItems.isNotEmpty()) "Adicionar ${choice.batchItems.size} à fila" else "Iniciar download") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadChoice = null }) {
                    Text(stringResource(R.string.downloads_cancel), color = DownloadMuted)
                }
            }
        )
    }

    pendingRedownload?.let { pending ->
        AlertDialog(
            onDismissRequest = { pendingRedownload = null },
            containerColor = DownloadCard,
            titleContentColor = Color.White,
            textContentColor = DownloadMuted,
            title = { Text("Já baixado", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${pending.item.title}\" já está baixado neste aparelho. " +
                        "Tem certeza de que quer baixar novamente?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRedownload = null
                        startDownload(
                            item = pending.item,
                            audioOnly = pending.audioOnly,
                            videoHeight = pending.videoHeight,
                            audioFormat = pending.audioFormat,
                            forceRedownload = true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep)
                ) { Text("Baixar novamente") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRedownload = null }) {
                    Text("Cancelar", color = DownloadMuted)
                }
            }
        )
    }

    pendingBatchRedownload?.let { pending ->
        val newItems = pending.items - pending.alreadyDownloaded.toSet()
        AlertDialog(
            onDismissRequest = { pendingBatchRedownload = null },
            containerColor = DownloadCard,
            titleContentColor = Color.White,
            textContentColor = DownloadMuted,
            title = { Text("Alguns já estão baixados", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${pending.alreadyDownloaded.size} de ${pending.items.size} conteúdos " +
                        "já estão baixados neste aparelho. Tem certeza de que quer " +
                        "baixar esses novamente, ou prefere baixar só os novos?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingBatchRedownload = null
                        startBatchDownload(
                            items = pending.items,
                            audioOnly = pending.audioOnly,
                            videoHeight = pending.videoHeight,
                            audioFormat = pending.audioFormat,
                            forceRedownload = true
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep)
                ) { Text("Baixar todos novamente") }
            },
            dismissButton = {
                Row {
                    if (newItems.isNotEmpty()) {
                        TextButton(onClick = {
                            pendingBatchRedownload = null
                            startBatchDownload(
                                items = newItems,
                                audioOnly = pending.audioOnly,
                                videoHeight = pending.videoHeight,
                                audioFormat = pending.audioFormat
                            )
                        }) { Text("Só os novos", color = DownloadAccent) }
                    }
                    TextButton(onClick = { pendingBatchRedownload = null }) {
                        Text("Cancelar", color = DownloadMuted)
                    }
                }
            }
        )
    }
}

@Composable
private fun DownloadSummaryCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    tint: Color
) {
    Column(
        modifier.clip(GaplinCorners.Small)
            .background(DownloadCard)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Small)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Text(label, color = tint, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .45.sp, maxLines = 1)
    }
}

@Composable
private fun DownloadResultCard(
    item: RemoteMediaResult,
    onOpen: () -> Unit,
    onPreview: () -> Unit,
    onQuickAudio: () -> Unit,
    onQuickDownload: () -> Unit
) {
    val kindLabel = when (item.kind) {
        RemoteMediaKind.VIDEO -> "VÍDEO"
        RemoteMediaKind.PLAYLIST -> "PLAYLIST"
        RemoteMediaKind.CHANNEL -> "CANAL"
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(GaplinCorners.Card)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF17243A), DownloadCard, Color(0xFF111A2B))
                )
            )
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Card)
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(106.dp).height(76.dp)
                .clip(GaplinCorners.Small)
                .background(DownloadCardRaised)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.thumbnailUrl)
                    .crossfade(true)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build(),
                placeholder = painterResource(R.drawable.ic_gaplin_logo),
                error = painterResource(R.drawable.ic_gaplin_logo),
                contentDescription = "Capa de " + item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                Modifier.align(Alignment.BottomStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xD9000000))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(kindLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
            }
            if (item.kind != RemoteMediaKind.CHANNEL) {
                Box(
                    Modifier.align(Alignment.Center).size(48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xD9000000))
                        .border(1.dp, Color.White.copy(alpha = .65f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, "Reproduzir", tint = Color.White, modifier = Modifier.size(21.dp))
                }
            }
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                item.title,
                color = Color.White,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(item.author, color = DownloadMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = when (item.kind) {
                RemoteMediaKind.VIDEO -> listOf(item.duration, item.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
                RemoteMediaKind.PLAYLIST -> item.subtitle.ifBlank { "Playlist de vídeos" }
                RemoteMediaKind.CHANNEL -> item.subtitle.ifBlank { "Canal do YouTube" }
            }
            if (meta.isNotBlank()) {
                Text(meta, color = DownloadMuted.copy(alpha = .8f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (item.kind != RemoteMediaKind.CHANNEL) {
                FilledTonalIconButton(
                    onClick = onQuickAudio,
                    modifier = Modifier.size(34.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = DownloadAccentDeep.copy(alpha = .22f),
                        contentColor = DownloadAccent
                    )
                ) {
                    Icon(Icons.Default.Headphones, "Baixar áudio MP3", modifier = Modifier.size(18.dp))
                }
                if (item.kind == RemoteMediaKind.VIDEO) FilledTonalIconButton(
                    onClick = onPreview,
                    modifier = Modifier.size(36.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = DownloadGreen.copy(alpha = .15f),
                        contentColor = DownloadGreen
                    )
                ) {
                    Icon(Icons.Default.PlayArrow, "Reproduzir prévia", modifier = Modifier.size(21.dp))
                }
            }
            FilledTonalIconButton(
                onClick = onQuickDownload,
                modifier = Modifier.size(36.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = DownloadAccent.copy(alpha = .15f),
                    contentColor = DownloadAccent
                )
            ) {
                Icon(
                    if (item.kind == RemoteMediaKind.CHANNEL) Icons.Default.ArrowBack else Icons.Default.Download,
                    if (item.kind == RemoteMediaKind.CHANNEL) "Abrir canal" else "Baixar conteúdo",
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun DownloadDetail(
    item: RemoteMediaResult,
    manager: YtDlpDownloadManager,
    engineReady: Boolean,
    downloading: Boolean,
    collectionItems: List<RemoteMediaResult>,
    collectionLoading: Boolean,
    collectionError: String?,
    selectionMode: Boolean,
    selectedUrls: Set<String>,
    playbackController: MediaController?,
    onBack: () -> Unit,
    onDownloadAudio: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadChildAudio: (RemoteMediaResult) -> Unit,
    onDownloadChildVideo: (RemoteMediaResult) -> Unit,
    onOpenCollectionItem: (RemoteMediaResult) -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleItemSelection: (RemoteMediaResult) -> Unit,
    onRequestBatchAudio: () -> Unit,
    onRequestBatchVideo: () -> Unit,
    previewPlaying: Boolean,
    onPreview: () -> Unit,
    onStopPreview: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Voltar", tint = DownloadAccent)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    when (item.kind) {
                        RemoteMediaKind.VIDEO -> "Detalhes do conteúdo"
                        RemoteMediaKind.PLAYLIST -> "Conteúdos da playlist"
                        RemoteMediaKind.CHANNEL -> "Vídeos do canal"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Text(stringResource(R.string.downloads_check_hint), color = DownloadMuted, fontSize = 11.sp)
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                .background(Brush.linearGradient(listOf(Color(0xFF1B2A43), Color(0xFF111A2B))))
                .border(1.dp, GaplinPalette.Outline, GaplinCorners.CardLarge)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().height(194.dp)
                    .clip(GaplinCorners.Card)
                    .background(Color.Black)
            ) {
                if (previewPlaying && item.kind == RemoteMediaKind.VIDEO) {
                    InlineRemoteMediaPreview(
                        item = item,
                        manager = manager,
                        playbackController = playbackController,
                        onClose = onStopPreview
                    )
                } else {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(item.thumbnailUrl)
                            .crossfade(true)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        placeholder = painterResource(R.drawable.ic_gaplin_logo),
                        error = painterResource(R.drawable.ic_gaplin_logo),
                        contentDescription = "Capa de " + item.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))
                        )
                    )
                    if (item.kind == RemoteMediaKind.VIDEO) {
                        FilledTonalIconButton(
                            onClick = onPreview,
                            modifier = Modifier.align(Alignment.Center).size(54.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xE61A2540),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.PlayArrow, "Assistir prévia", modifier = Modifier.size(32.dp))
                        }
                    }
                }
                Box(
                    Modifier.align(Alignment.BottomStart).padding(10.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xD9000000))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text(
                        when (item.kind) {
                            RemoteMediaKind.VIDEO -> "VÍDEO"
                            RemoteMediaKind.PLAYLIST -> "PLAYLIST"
                            RemoteMediaKind.CHANNEL -> "CANAL"
                        },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = .7.sp
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, color = Color.White, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                Text(item.author, color = DownloadMuted, fontSize = 12.sp)
                val metadata = listOf(item.duration, item.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
                if (metadata.isNotBlank()) Text(metadata, color = DownloadAccent, fontSize = 11.sp)
            }
        }

        if (item.kind == RemoteMediaKind.VIDEO) {
            OutlinedButton(
                onClick = onPreview,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadGreen),
                border = androidx.compose.foundation.BorderStroke(1.dp, DownloadGreen.copy(alpha = .55f))
            ) {
                Icon(Icons.Default.PlayArrow, "Reproduzir")
                Spacer(Modifier.width(8.dp))
                Text(if (previewPlaying) "Reprodução no quadro acima" else "Assistir antes de baixar", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onDownloadVideo,
                enabled = engineReady,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep, contentColor = Color.White)
            ) {
                Icon(Icons.Default.Download, "Baixar")
                Spacer(Modifier.width(8.dp))
                Text(if (downloading) "Adicionar à fila" else "Escolher qualidade do vídeo", fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onDownloadAudio,
                enabled = engineReady,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
            ) {
                Icon(Icons.Default.Headphones, "Áudio")
                Spacer(Modifier.width(8.dp))
                Text(if (downloading) "Adicionar áudio à fila" else "Escolher MP3 ou M4A")
            }
        } else {
            if (item.kind == RemoteMediaKind.PLAYLIST) {
                Button(
                    onClick = onDownloadVideo,
                    enabled = engineReady,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = GaplinCorners.Control,
                    colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Download, "Baixar")
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.downloads_add_playlist))
                }
                OutlinedButton(
                    onClick = onDownloadAudio,
                    enabled = engineReady,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = GaplinCorners.Control,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                ) {
                    Icon(Icons.Default.Headphones, "Áudio")
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.downloads_playlist_audio))
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (item.kind == RemoteMediaKind.CHANNEL) "VÍDEOS DO CANAL" else "VÍDEOS DA PLAYLIST",
                        color = DownloadAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = .8.sp
                    )
                    Text(
                        when {
                            collectionLoading -> "Carregando conteúdos..."
                            collectionError != null -> "Não foi possível montar a lista"
                            else -> "${collectionItems.size} vídeo(s) encontrados"
                        },
                        color = DownloadMuted,
                        fontSize = 11.sp
                    )
                }
                TextButton(onClick = onToggleSelectionMode) {
                    Text(if (selectionMode) "Concluir seleção" else "Selecionar vários", color = DownloadAccent, fontSize = 11.sp)
                }
            }
            when {
                collectionLoading -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(color = DownloadAccent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.downloads_loading_videos), color = DownloadMuted, fontSize = 12.sp)
                }
                collectionError != null -> EmptyDownloadState(
                    title = "Lista indisponível",
                    message = collectionError,
                    icon = Icons.Default.VideoLibrary
                )
                collectionItems.isEmpty() -> EmptyDownloadState(
                    title = "Nenhum vídeo encontrado",
                    message = "A fonte não disponibilizou vídeos nesta página.",
                    icon = Icons.Default.VideoLibrary
                )
                else -> Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    collectionItems.forEach { child ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectionMode) {
                                Checkbox(
                                    checked = child.url in selectedUrls,
                                    onCheckedChange = { onToggleItemSelection(child) },
                                    colors = CheckboxDefaults.colors(checkedColor = DownloadAccent, uncheckedColor = DownloadMuted)
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                DownloadResultCard(
                                    item = child,
                                    onOpen = { onOpenCollectionItem(child) },
                                    onPreview = {
                                        onOpenCollectionItem(child)
                                        onPreview()
                                    },
                                    onQuickAudio = { onDownloadChildAudio(child) },
                                    onQuickDownload = { onDownloadChildVideo(child) }
                                )
                            }
                        }
                    }
                }
            }
            if (selectionMode && selectedUrls.isNotEmpty()) {
                DownloadBatchActions(
                    count = selectedUrls.size,
                    onAudio = onRequestBatchAudio,
                    onVideo = onRequestBatchVideo,
                    onClear = onToggleSelectionMode
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                .background(DownloadCard).border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Info, "Informações", tint = DownloadAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Baixe somente conteúdos que você criou, possui ou tem autorização para salvar. O Gaplin não remove DRM nem contorna controles de acesso.",
                color = DownloadMuted,
                fontSize = 11.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun InlineRemoteMediaPreview(
    item: RemoteMediaResult,
    manager: YtDlpDownloadManager,
    playbackController: MediaController?,
    onClose: () -> Unit
) {
    var previewLoading by remember(item) { mutableStateOf(true) }
    var previewError by remember(item) { mutableStateOf<String?>(null) }
    var retryKey by remember(item) { mutableIntStateOf(0) }

    LaunchedEffect(item, retryKey, playbackController) {
        val controller = playbackController
        if (controller == null) {
            previewLoading = true
            return@LaunchedEffect
        }
        previewLoading = true
        previewError = null
        try {
            val stream = manager.resolvePreviewStream(item)
            val headerNames = ArrayList<String>()
            val headerValues = ArrayList<String>()
            stream.headers.forEach { (name, value) ->
                if (name.isNotBlank() && value.isNotBlank()) {
                    headerNames += name
                    headerValues += value
                }
            }
            val requestExtras = Bundle().apply {
                putStringArrayList(RemotePlaybackKeys.HEADER_NAMES, headerNames)
                putStringArrayList(RemotePlaybackKeys.HEADER_VALUES, headerValues)
            }
            val requestMetadata = MediaItem.RequestMetadata.Builder()
                .setMediaUri(Uri.parse(stream.url))
                .setExtras(requestExtras)
                .build()
            val mediaItem = MediaItem.Builder()
                .setMediaId("remote:${item.id}")
                .setUri(stream.url)
                .setMimeType(stream.mimeType ?: "video/mp4")
                .setRequestMetadata(requestMetadata)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(stream.title)
                        .setArtist(item.author)
                        .build()
                )
                .build()
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
            previewLoading = false
        } catch (error: Exception) {
            previewError = error.cause?.message ?: error.message
                ?: "Não foi possível preparar a reprodução deste conteúdo."
            previewLoading = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (playbackController != null) {
            AndroidView(
                factory = { viewContext ->
                    LayoutInflater.from(viewContext)
                        .inflate(R.layout.gaplin_video_player, null, false) as PlayerView
                },
                update = { playerView ->
                    playerView.player = playbackController
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (previewLoading) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CircularProgressIndicator(color = DownloadAccent, modifier = Modifier.size(30.dp))
                Text(stringResource(R.string.downloads_connecting), color = Color.White, fontSize = 11.sp)
            }
        }

        if (previewLoading && previewError == null && playbackController != null) {
            CircularProgressIndicator(
                color = DownloadAccent,
                modifier = Modifier.align(Alignment.Center).size(30.dp)
            )
        }

        if (previewError != null) {
            Column(
                Modifier.align(Alignment.Center).fillMaxWidth()
                    .padding(10.dp)
                    .background(Color(0xEE101827), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    previewError!!,
                    color = Color.White,
                    fontSize = 11.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                TextButton(onClick = { retryKey++ }) {
                    Text(stringResource(R.string.downloads_retry), color = DownloadAccent)
                }
            }
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                .size(32.dp).background(Color.Black.copy(alpha = .65f), RoundedCornerShape(50))
        ) {
            Icon(Icons.Default.Close, "Ocultar player; a reprodução continua em segundo plano", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DownloadBatchActions(
    count: Int,
    onAudio: () -> Unit,
    onVideo: () -> Unit,
    onClear: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(GaplinCorners.Card)
            .background(DownloadCardRaised)
            .border(1.dp, DownloadAccent.copy(alpha = .35f), GaplinCorners.Card)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.downloads_selected, count), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.downloads_clear_selection), color = DownloadMuted, fontSize = 11.sp)
            }
            OutlinedButton(
                onClick = onAudio,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp)
            ) {
                Icon(Icons.Default.Headphones, "Áudio", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.downloads_audio), fontSize = 11.sp)
            }
            Button(
                onClick = onVideo,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep),
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 7.dp)
            ) {
                Icon(Icons.Default.Download, "Baixar", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.downloads_videos), fontSize = 11.sp)
            }
        }
        Text(
            "Os itens serão adicionados à fila na ordem selecionada. Apenas um download será executado por vez.",
            color = DownloadMuted,
            fontSize = 11.sp,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadUiTask,
    onPlay: (() -> Unit)?,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(GaplinCorners.Card).background(DownloadCard)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Card).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(64.dp).height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(DownloadCardRaised),
                contentAlignment = Alignment.Center
            ) {
                if (!task.source.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(task.source.thumbnailUrl)
                            .crossfade(true)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .build(),
                        placeholder = painterResource(R.drawable.ic_gaplin_logo),
                        error = painterResource(R.drawable.ic_gaplin_logo),
                        contentDescription = "Capa de " + task.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        when (task.status) {
                            "Concluído" -> Icons.Default.CheckCircle
                            "Falhou" -> Icons.Default.Info
                            "Cancelado" -> Icons.Default.History
                            else -> Icons.Default.CloudDownload
                        },
                        null,
                        tint = when (task.status) {
                            "Concluído" -> DownloadGreen
                            "Falhou" -> DownloadPink
                            "Cancelado" -> DownloadMuted
                            else -> DownloadAccent
                        }
                    )
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(task.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        task.audioOnly && task.audioFormat == "mp3" -> "Áudio • MP3 V0"
                        task.audioOnly -> "Áudio • M4A"
                        else -> "Vídeo • até ${task.videoHeight}p"
                    },
                    color = DownloadMuted,
                    fontSize = 11.sp
                )
            }
            if (task.status == "Concluído" && onPlay != null) {
                IconButton(onClick = onPlay, modifier = Modifier.size(38.dp)) {
                    Icon(
                        Icons.Default.PlayArrow,
                        "Reproduzir conteúdo baixado",
                        tint = DownloadGreen,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            val statusColor = when (task.status) {
                "Falhou" -> DownloadPink
                "Concluído" -> DownloadGreen
                "Cancelado" -> DownloadMuted
                "Cancelando" -> GaplinPalette.Warning
                else -> DownloadAccent
            }
            Text(
                task.status,
                color = statusColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(statusColor.copy(alpha = .14f))
                    .border(1.dp, statusColor.copy(alpha = .4f), RoundedCornerShape(50))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        if (task.status in DownloadListPolicy.activeStatuses) {
            if (task.status == "Baixando") {
                val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = (task.progress / 100f).coerceIn(0f, 1f),
                    animationSpec = androidx.compose.animation.core.tween(450),
                    label = "download-progress"
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = DownloadAccent,
                    trackColor = DownloadCardRaised
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                    color = DownloadAccent,
                    trackColor = DownloadCardRaised
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (task.status) {
                        "Verificando" -> "Verificando se a fonte disponibiliza este conteúdo..."
                        "Preparando" -> "Preparando o arquivo..."
                        "Na fila" -> "Aguardando uma vaga na fila (2 por vez)"
                        "Cancelando" -> "Cancelando..."
                        else -> DownloadListPolicy.etaLabel(task.etaSeconds)
                            ?.let { "Faltam aprox. $it" } ?: "Calculando o tempo restante..."
                    },
                    color = DownloadMuted, fontSize = 11.sp, modifier = Modifier.weight(1f)
                )
                if (task.status == "Baixando") {
                    Text(
                        "${task.progress.toInt()}%",
                        color = DownloadAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        if (task.status in setOf("Na fila", "Verificando", "Preparando", "Baixando")) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.End),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text(stringResource(R.string.downloads_cancel_keep), color = DownloadPink, fontSize = 11.sp)
            }
        }
        if (task.error != null) {
            Text(task.error, color = DownloadPink, fontSize = 11.sp)
        }
        if (task.status in setOf("Falhou", "Cancelado")) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.align(Alignment.End),
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                ) {
                    Icon(Icons.Default.Refresh, "Atualizar", modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (task.status == "Cancelado" && task.progress > 0f) "Retomar download" else "Tentar novamente", fontSize = 11.sp)
                }
            }
    }
}

@Composable
private fun DownloadedFileCard(file: DownloadedMedia, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(DownloadCard)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .clickable(onClick = onPlay)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(DownloadAccentDeep.copy(alpha = .25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (file.audioOnly) Icons.Default.LibraryMusic else Icons.Default.Movie, if (file.audioOnly) "Áudio" else "Vídeo", tint = DownloadAccent)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(file.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    DownloadListPolicy.formatBadge(file.fileName),
                    color = DownloadAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                        .background(DownloadAccent.copy(alpha = .14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Text(
                    if (file.audioOnly) "Áudio" else "Vídeo",
                    color = DownloadMuted, fontSize = 11.sp
                )
                Text(stringResource(R.string.downloads_done), color = DownloadGreen, fontSize = 11.sp)
            }
        }
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(50))
                .background(DownloadGreen.copy(alpha = .15f))
                .border(1.dp, DownloadGreen.copy(alpha = .4f), RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, "Reproduzir", tint = DownloadGreen, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun EmptyDownloadState(
    title: String,
    message: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onRetry: (() -> Unit)? = null,
    actionLabel: String? = null
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Box(
            Modifier.size(62.dp).clip(RoundedCornerShape(20.dp))
                .background(DownloadAccentDeep.copy(alpha = .20f))
                .border(1.dp, DownloadAccent.copy(alpha = .22f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = DownloadAccent, modifier = Modifier.size(27.dp))
        }
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(message, color = DownloadMuted, fontSize = 11.sp, lineHeight = 16.sp)
        if (onRetry != null) {
            OutlinedButton(
                onClick = onRetry,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent),
                border = androidx.compose.foundation.BorderStroke(1.dp, DownloadAccent.copy(alpha = .55f))
            ) {
                Text(actionLabel ?: stringResource(R.string.downloads_retry), fontSize = 12.sp)
            }
        }
    }
}
