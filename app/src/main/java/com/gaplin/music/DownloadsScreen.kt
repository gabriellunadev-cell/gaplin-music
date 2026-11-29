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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import coil.compose.AsyncImage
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
    val audioOnly: Boolean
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
    val workInfos by workManager.getWorkInfosByTagFlow(DownloadExecutionRuntime.WORK_TAG)
        .collectAsState(initial = emptyList())

    var engineReady by remember { mutableStateOf(false) }
    var engineInitializing by remember { mutableStateOf(false) }
    var engineVersion by remember { mutableStateOf("verificando...") }
    var engineError by remember { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSource by rememberSaveable { mutableStateOf("Pesquisar") }
    var selectedSection by rememberSaveable { mutableStateOf("Pesquisar") }
    var selectedResult by remember { mutableStateOf<RemoteMediaResult?>(null) }
    var previewItem by remember { mutableStateOf<RemoteMediaResult?>(null) }
    var pendingDownloadChoice by remember { mutableStateOf<PendingDownloadChoice?>(null) }
    var selectedVideoHeight by rememberSaveable { mutableIntStateOf(1080) }
    var selectedAudioFormat by rememberSaveable { mutableStateOf("mp3") }
    var results by remember { mutableStateOf<List<RemoteMediaResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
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
    // The source of truth is WorkManager's persistent database, not Compose memory.
    val tasks = workInfos.map { DownloadExecutionRuntime.toUiTask(it, context) }
    var cookiesConfigured by remember { mutableStateOf(manager.hasYoutubeCookies()) }
    var cookieMessage by remember { mutableStateOf<String?>(null) }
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
            return
        }
        val query = when (selectedSource) {
            "Música" -> value + " música"
            "Mais" -> value + " playlist"
            else -> value
        }
        scope.launch {
            searching = true
            searchError = null
            results = emptyList()
            try {
                results = YouTubeSearchRepository.search(query)
                if (results.isEmpty()) searchError = "Nenhum resultado encontrado. Tente outro termo."
            } catch (error: Exception) {
                searchError = error.message ?: "Não foi possível pesquisar no YouTube."
            } finally {
                searching = false
            }
        }
    }

    fun startDownload(
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int = selectedVideoHeight,
        audioFormat: String = selectedAudioFormat
    ) {
        if (!engineReady) {
            downloadMessage = engineError ?: "O motor de downloads ainda está iniciando."
            return
        }
        if (item.kind == RemoteMediaKind.CHANNEL) {
            downloadMessage = "Abra um vídeo ou uma playlist do canal para baixar."
            return
        }

        val duplicate = tasks.any { task ->
            task.source.url == item.url &&
                task.audioOnly == audioOnly &&
                (audioOnly && task.audioFormat == audioFormat || !audioOnly && task.videoHeight == videoHeight) &&
                task.status in setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando", "Concluído")
        }
        if (duplicate) {
            downloadMessage = "Este conteúdo já está na fila ou foi baixado."
            selectedSection = "Fila"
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
            selectedResult = null
            selectedSection = "Fila"
            downloadMessage = null
        }.onFailure { error ->
            downloadMessage = error.message ?: "Não foi possível adicionar à fila."
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                GaplinEyebrow("Central de mídia")
                Text("Downloads", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp)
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

        if (selectedResult == null) {
            Row(
                Modifier.fillMaxWidth().focusGroup().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Pesquisar", "Fila", "Concluídos").forEach { section ->
                    FilterChip(
                        selected = selectedSection == section,
                        onClick = { selectedSection = section },
                        label = { Text(section) },
                        leadingIcon = {
                            if (section == "Fila") Icon(Icons.Default.History, null, Modifier.size(16.dp))
                            if (section == "Concluídos") Icon(Icons.Default.CheckCircle, null, Modifier.size(16.dp))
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

        when {
            selectedResult != null -> {
                val detailItem = selectedResult!!
                DownloadDetail(
                    item = detailItem,
                    engineReady = engineReady,
                    downloading = downloadInProgress,
                    onBack = { selectedResult = null },
                    onDownloadAudio = { pendingDownloadChoice = PendingDownloadChoice(detailItem, true) },
                    onDownloadVideo = { pendingDownloadChoice = PendingDownloadChoice(detailItem, false) },
                    onPreview = { previewItem = detailItem }
                )
            }
            selectedSection == "Pesquisar" -> {
                Column(
                    Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF1B2B49), Color(0xFF211F3D), Color(0xFF121B30))
                            )
                        )
                        .border(1.dp, Color(0xFF344766), GaplinCorners.CardLarge)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GaplinEyebrow("Descubra e salve")
                    Text("Encontre sua próxima mídia", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Pesquise ou cole um link de conteúdo que você tem autorização para salvar.", color = DownloadMuted, fontSize = 12.sp, lineHeight = 17.sp)
                    Row(
                        Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                            .background(Color(0xFF0B1427))
                            .border(1.dp, GaplinPalette.Outline, GaplinCorners.Control)
                            .padding(start = 12.dp, end = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Link, null, tint = DownloadAccent, modifier = Modifier.size(21.dp))
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it; searchError = null },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Música, artista ou link...", color = DownloadMuted) },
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
                        Text("Downloads disponíveis para conteúdos autorizados e sem DRM.", color = DownloadMuted, fontSize = 10.sp)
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
                                fontSize = 9.sp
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
                            onClick = { cookiesPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                        ) {
                            Text(if (cookiesConfigured) "Trocar" else "Importar", fontSize = 10.sp)
                        }
                    }
                    if (cookieMessage != null) {
                        Text(cookieMessage!!, color = DownloadMuted, fontSize = 10.sp)
                    }
                }

                if (searching) {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 25.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = DownloadAccent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Pesquisando no YouTube...", color = DownloadMuted, fontSize = 13.sp)
                    }
                } else if (results.isNotEmpty()) {
                    Text("RESULTADOS • " + results.size, color = DownloadAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
                    val visibleResults = when (selectedSource) {
                        "YouTube" -> results.filter { it.kind == RemoteMediaKind.VIDEO }
                        "Música" -> results.filter { it.kind == RemoteMediaKind.VIDEO }
                        "Mais" -> results.filter { it.kind != RemoteMediaKind.VIDEO }
                        else -> results
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        visibleResults.forEach { item ->
                            DownloadResultCard(
                                item = item,
                                onOpen = { selectedResult = item },
                                onPreview = { previewItem = item },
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
                    if (visibleResults.isEmpty()) {
                        Text("Nenhum resultado nesta categoria. Escolha outra aba.", color = DownloadMuted, fontSize = 12.sp)
                    }
                } else if (searchError != null) {
                    EmptyDownloadState(
                        title = "Pesquisa não concluída",
                        message = searchError!!,
                        icon = Icons.Default.Info
                    )
                } else {
                    EmptyDownloadState(
                        title = "Sua próxima mídia começa aqui",
                        message = "Digite uma música, artista ou vídeo para encontrar resultados no YouTube.",
                        icon = Icons.Default.Search
                    )
                }
            }
            selectedSection == "Fila" -> {
                if (tasks.isEmpty()) {
                    EmptyDownloadState(
                        title = if (downloadInProgress) "Download em andamento" else "Sua fila está vazia",
                        message = if (downloadInProgress)
                            "A transferência continua ativa enquanto você navega pelo aplicativo. O arquivo aparecerá em Concluídos ao terminar."
                        else
                            "Quando iniciar um download, o progresso aparecerá nesta tela.",
                        icon = Icons.Default.CloudDownload
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("HISTÓRICO DA FILA", color = DownloadMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                DownloadExecutionRuntime.clearFinishedHistory(
                                    context,
                                    tasks.filter { it.status in setOf("Concluído", "Falhou", "Cancelado", "Pausado") }.map { it.id }
                                )
                            }
                        ) {
                            Text("Limpar histórico", color = DownloadAccent, fontSize = 11.sp)
                        }
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        tasks.forEach { task ->
                            DownloadTaskCard(
                                task = task,
                                onPlay = downloaded.firstOrNull { file ->
                                    file.title.contains(task.title, ignoreCase = true) ||
                                        task.title.contains(file.title, ignoreCase = true)
                                }?.let { file -> { onPlayDownloaded(file) } },
                                onRetry = { startDownload(task.source, task.audioOnly, task.videoHeight, task.audioFormat) },
                                onCancel = {
                                    DownloadExecutionRuntime.requestCancel(context, task.id)
                                    if (task.status in setOf("Verificando", "Preparando", "Baixando")) {
                                        manager.cancelCurrentDownload()
                                    }
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                if (downloaded.isEmpty()) {
                    EmptyDownloadState(
                        title = "Nenhum arquivo concluído",
                        message = "Os arquivos baixados aparecerão aqui e também na pasta Downloads/Gaplin Music.",
                        icon = Icons.Default.VideoLibrary
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        downloaded.forEach { file ->
                            DownloadedFileCard(file, onPlay = { onPlayDownloaded(file) })
                        }
                    }
                }
            }
        }

        if (downloadMessage != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(DownloadCardRaised).padding(11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val success = downloadMessage!!.contains("concluído", true) || downloadMessage!!.contains("adicionados", true)
                Icon(
                    if (success) Icons.Default.CheckCircle else Icons.Default.Info,
                    null,
                    tint = if (success) DownloadGreen else DownloadAccent
                )
                Spacer(Modifier.width(8.dp))
                Text(downloadMessage!!, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { downloadMessage = null }) { Text("OK", color = DownloadAccent) }
            }
        }
    }

    previewItem?.let { item -> RemoteMediaPreviewDialog(item) { previewItem = null } }

    pendingDownloadChoice?.let { choice ->
        AlertDialog(
            onDismissRequest = { pendingDownloadChoice = null },
            containerColor = DownloadCard,
            titleContentColor = Color.White,
            textContentColor = DownloadMuted,
            title = {
                Text(
                    if (choice.audioOnly) "Formato e qualidade do áudio" else "Qualidade do vídeo",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (choice.audioOnly) {
                        Text("ÁUDIO • escolha o formato", color = DownloadAccent, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                        Text("O áudio será extraído e salvo na sua biblioteca. O MP3 é convertido pelo FFmpeg integrado.", fontSize = 11.sp)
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
                        Text("VÍDEO • escolha a resolução máxima", color = DownloadAccent, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = .8.sp)
                        Text("O Gaplin seleciona a melhor qualidade disponível até o limite escolhido. A resolução real depende da fonte.",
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
                        startDownload(
                            item = choice.item,
                            audioOnly = choice.audioOnly,
                            videoHeight = selectedVideoHeight,
                            audioFormat = selectedAudioFormat
                        )
                    },
                    enabled = engineReady,
                    colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep)
                ) { Text("Iniciar download") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadChoice = null }) {
                    Text("Cancelar", color = DownloadMuted)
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
        Text(label, color = tint, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .45.sp, maxLines = 1)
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
                model = item.thumbnailUrl,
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
                Text(kindLabel, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = .6.sp)
            }
            if (item.kind != RemoteMediaKind.CHANNEL) {
                Box(
                    Modifier.align(Alignment.Center).size(31.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xD9000000))
                        .border(1.dp, Color.White.copy(alpha = .65f), RoundedCornerShape(50)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(21.dp))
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
            Text(item.author, color = DownloadMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val meta = when (item.kind) {
                RemoteMediaKind.VIDEO -> listOf(item.duration, item.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
                RemoteMediaKind.PLAYLIST -> item.subtitle.ifBlank { "Playlist de vídeos" }
                RemoteMediaKind.CHANNEL -> item.subtitle.ifBlank { "Canal do YouTube" }
            }
            if (meta.isNotBlank()) {
                Text(meta, color = DownloadMuted.copy(alpha = .8f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                FilledTonalIconButton(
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
    engineReady: Boolean,
    downloading: Boolean,
    onBack: () -> Unit,
    onDownloadAudio: () -> Unit,
    onDownloadVideo: () -> Unit,
    onPreview: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Voltar para os resultados", tint = DownloadAccent)
            }
            Column(Modifier.weight(1f)) {
                Text("Detalhes do conteúdo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("Confira a mídia antes de salvar", color = DownloadMuted, fontSize = 10.sp)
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
                    .background(DownloadCardRaised)
            ) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = "Capa de " + item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))
                    )
                )
                if (item.kind != RemoteMediaKind.CHANNEL) {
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
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = .7.sp
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.title, color = Color.White, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
                Text(item.author, color = DownloadMuted, fontSize = 12.sp)
                val metadata = listOf(item.duration, item.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
                if (metadata.isNotBlank()) Text(metadata, color = DownloadAccent, fontSize = 10.sp)
            }
        }
        if (item.kind == RemoteMediaKind.CHANNEL) {
            EmptyDownloadState(
                title = "Escolha um vídeo",
                message = "A pesquisa encontrou um canal. Volte aos resultados e selecione um vídeo específico para reproduzir ou baixar.",
                icon = Icons.Default.VideoLibrary
            )
        } else {
            OutlinedButton(
                onClick = onPreview,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadGreen),
                border = androidx.compose.foundation.BorderStroke(1.dp, DownloadGreen.copy(alpha = .55f))
            ) {
                Icon(Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp))
                Text("Assistir antes de baixar", fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onDownloadVideo,
                enabled = engineReady,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep, contentColor = Color.White)
            ) {
                Icon(Icons.Default.Download, null)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (downloading) "Adicionar à fila"
                    else if (item.kind == RemoteMediaKind.PLAYLIST) "Baixar playlist • escolher qualidade"
                    else "Escolher qualidade do vídeo",
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = onDownloadAudio,
                enabled = engineReady,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = GaplinCorners.Control,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
            ) {
                Icon(Icons.Default.Headphones, null)
                Spacer(Modifier.width(8.dp))
                Text(if (downloading) "Adicionar áudio à fila" else "Escolher MP3 ou M4A")
            }
            Text(
                "A qualidade final depende das opções oferecidas pela fonte original.",
                color = DownloadMuted,
                fontSize = 10.sp
            )
        }
        Row(
            Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                .background(DownloadCard).border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
                .padding(11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Info, null, tint = DownloadAccent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Baixe somente conteúdos que você criou, possui ou tem autorização para salvar. O Gaplin não remove DRM nem contorna controles de acesso.",
                color = DownloadMuted,
                fontSize = 10.sp,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun RemoteMediaPreviewDialog(item: RemoteMediaResult, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var previewFailed by remember(item) { mutableStateOf(false) }
    val videoId = remember(item) {
        val uri = android.net.Uri.parse(item.url)
        val host = uri.host.orEmpty().lowercase()
        when {
            host.contains("youtu.be") -> uri.lastPathSegment
            uri.getQueryParameter("v")?.isNotBlank() == true -> uri.getQueryParameter("v")
            else -> {
                val segments = uri.pathSegments
                val marker = segments.indexOfFirst { it in listOf("embed", "shorts", "live", "v") }
                if (marker >= 0) segments.getOrNull(marker + 1) else item.id.takeIf { it.length in 8..15 }
            }
        }?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,}")) }
    }
    val embedUrl = remember(item, videoId) {
        when (item.kind) {
            RemoteMediaKind.PLAYLIST -> "https://www.youtube.com/embed/videoseries?list=" +
                android.net.Uri.encode(android.net.Uri.parse(item.url).getQueryParameter("list") ?: item.id) +
                "&autoplay=1&playsinline=1&rel=0"
            RemoteMediaKind.VIDEO -> videoId?.let {
                "https://www.youtube.com/embed/$it?autoplay=1&playsinline=1&rel=0&enablejsapi=1"
            } ?: item.url
            RemoteMediaKind.CHANNEL -> item.url
        }
    }
    val openSource: () -> Unit = {
        runCatching {
            val intent = android.content.Intent(
                android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse(item.url)
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.onFailure { previewFailed = true }
        Unit
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                .background(Brush.linearGradient(listOf(Color(0xFF1B2A43), Color(0xFF0B1220))))
                .border(1.dp, GaplinPalette.Outline, GaplinCorners.CardLarge)
                .padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                        .background(DownloadGreen.copy(alpha = .15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = DownloadGreen, modifier = Modifier.size(24.dp))
                }
                Column(Modifier.weight(1f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Prévia do conteúdo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(item.title, color = DownloadMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.ArrowBack, "Fechar prévia", tint = DownloadAccent)
                }
            }
            Box(
                Modifier.fillMaxWidth().height(218.dp).clip(GaplinCorners.Control)
                    .background(Color.Black)
                    .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { webContext ->
                        WebView(webContext).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.allowContentAccess = true
                            settings.userAgentString = settings.userAgentString + " GaplinMusic/1.4.30"
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    error: android.webkit.WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) previewFailed = true
                                }
                                override fun onReceivedHttpError(
                                    view: WebView?,
                                    request: android.webkit.WebResourceRequest?,
                                    errorResponse: android.webkit.WebResourceResponse?
                                ) {
                                    if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 200) >= 400) {
                                        previewFailed = true
                                    }
                                }
                            }
                            setBackgroundColor(android.graphics.Color.BLACK)
                            val iframeSource = when (item.kind) {
                                RemoteMediaKind.CHANNEL -> ""
                                else -> embedUrl
                            }
                            val html = if (iframeSource.isNotBlank()) {
                                """
                                <!doctype html>
                                <html><head>
                                <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
                                <meta name="referrer" content="origin">
                                <style>
                                  html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
                                  iframe{position:absolute;inset:0;width:100%;height:100%;border:0}
                                </style></head><body>
                                <iframe src="$iframeSource" title="Gaplin YouTube Preview"
                                  allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
                                  referrerpolicy="origin" allowfullscreen></iframe>
                                </body></html>
                                """.trimIndent()
                            } else {
                                "<html><body style='background:#000;color:#fff;font-family:sans-serif;display:grid;place-items:center;height:100%'>Abra o conteúdo na plataforma de origem.</body></html>"
                            }
                            // Loading from a secure YouTube base URL gives the iframe a
                            // real HTTPS referrer. Sending a made-up package-name referrer
                            // was rejected by YouTube and caused a black preview / Error 153.
                            loadDataWithBaseURL(
                                "https://www.youtube.com/",
                                html,
                                "text/html",
                                "UTF-8",
                                null
                            )
                        }
                    },
                    update = { },
                    modifier = Modifier.fillMaxSize()
                )
                if (previewFailed) {
                    Column(
                        Modifier.fillMaxWidth().padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Info, null, tint = Color.White, modifier = Modifier.size(28.dp))
                        Text("A prévia incorporada não foi aceita pela plataforma.", color = Color.White, fontSize = 12.sp)
                        Text("Abra diretamente no YouTube para continuar assistindo.", color = DownloadMuted, fontSize = 10.sp)
                        Button(onClick = openSource, colors = ButtonDefaults.buttonColors(containerColor = DownloadAccentDeep)) {
                            Icon(Icons.Default.PlayArrow, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Abrir no YouTube")
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(GaplinCorners.Control)
                    .background(Color(0xFF111D30)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, null, tint = DownloadAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Se a plataforma bloquear a reprodução incorporada, use “Abrir no YouTube”.",
                    color = DownloadMuted,
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = openSource) { Text("Abrir", color = DownloadAccent) }
            }
        }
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
            Icon(
                when (task.status) {
                    "Concluído" -> Icons.Default.CheckCircle
                    "Falhou" -> Icons.Default.Info
                    "Cancelado", "Pausado" -> Icons.Default.History
                    else -> Icons.Default.CloudDownload
                },
                null,
                tint = when (task.status) {
                    "Concluído" -> DownloadGreen
                    "Falhou" -> DownloadPink
                    "Cancelado", "Pausado" -> DownloadMuted
                    else -> DownloadAccent
                }
            )
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(task.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    when {
                        task.audioOnly && task.audioFormat == "mp3" -> "Áudio • MP3 V0"
                        task.audioOnly -> "Áudio • M4A"
                        else -> "Vídeo • até ${task.videoHeight}p"
                    },
                    color = DownloadMuted,
                    fontSize = 10.sp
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
            Text(
                task.status,
                color = when (task.status) {
                    "Falhou" -> DownloadPink
                    "Concluído" -> DownloadGreen
                    "Cancelado", "Pausado" -> DownloadMuted
                    "Cancelando" -> GaplinPalette.Warning
                    else -> DownloadAccent
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (task.status == "Baixando" || task.status == "Preparando" || task.status == "Verificando") {
            LinearProgressIndicator(
                progress = (task.progress / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)),
                color = DownloadAccent,
                trackColor = DownloadCardRaised
            )
            val etaText = if (task.etaSeconds > 0) "aprox. " + task.etaSeconds + "s restantes" else "calculando tempo"
            Text(
                if (task.status == "Verificando") "Verificando se a fonte disponibiliza este conteúdo..."
                else if (task.status == "Preparando") "Preparando o arquivo..."
                else task.progress.toInt().toString() + "% • " + etaText,
                color = DownloadMuted,
                fontSize = 10.sp
            )
        }
        if (task.status in setOf("Na fila", "Verificando", "Preparando", "Baixando")) {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.align(Alignment.End),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 3.dp)
            ) {
                Text("Pausar download • manter progresso", color = DownloadPink, fontSize = 11.sp)
            }
        }
        if (task.error != null) {
            Text(task.error, color = DownloadPink, fontSize = 10.sp)
        }
        if (task.status in setOf("Falhou", "Cancelado", "Pausado")) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.align(Alignment.End),
                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 4.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DownloadAccent)
                ) {
                    Icon(Icons.Default.Refresh, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (task.status == "Pausado" || task.progress > 0f) "Retomar download" else "Tentar novamente", fontSize = 11.sp)
                }
            }
    }
}

@Composable
private fun DownloadedFileCard(file: DownloadedMedia, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(DownloadCard)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(43.dp).clip(RoundedCornerShape(12.dp)).background(DownloadAccentDeep.copy(alpha = .25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(if (file.audioOnly) Icons.Default.LibraryMusic else Icons.Default.Movie, null, tint = DownloadAccent)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(file.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(file.fileName, color = DownloadMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Concluído", color = DownloadGreen, fontSize = 10.sp)
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, "Reproduzir", tint = DownloadAccent, modifier = Modifier.size(27.dp))
        }
    }
}

@Composable
private fun EmptyDownloadState(
    title: String,
    message: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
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
            Icon(icon, null, tint = DownloadAccent, modifier = Modifier.size(27.dp))
        }
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(message, color = DownloadMuted, fontSize = 11.sp, lineHeight = 16.sp)
    }
}
