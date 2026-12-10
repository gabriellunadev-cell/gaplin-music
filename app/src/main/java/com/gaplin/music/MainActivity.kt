package com.gaplin.music

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.SolidColor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.media3.ui.DefaultTimeBar

import android.Manifest
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import android.content.pm.PackageManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.content.ComponentName
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.CancellationSignal
import android.util.Size
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.media3.ui.PlayerView
import java.util.Locale
import kotlin.math.abs
import java.util.concurrent.atomic.AtomicBoolean

private val Bg = GaplinPalette.Background
private val SurfaceDark = GaplinPalette.Surface
private val SurfaceRaised = GaplinPalette.SurfaceRaised
private val Violet = GaplinPalette.Primary
private val VioletSoft = GaplinPalette.PrimarySoft
private val Cyan = GaplinPalette.Secondary
private val TextMuted = GaplinPalette.TextSecondary

/** Coroa desenhada à mão (não existe ícone de coroa no Material): usada no
 *  "Seja Premium" do drawer e no cartão Premium dourado. */
private val CrownIcon: ImageVector by lazy {
    ImageVector.Builder("Crown", 24.dp, 24.dp, 24f, 24f)
        .addPath(
            pathData = listOf(
                PathNode.MoveTo(3f, 16f),
                PathNode.LineTo(3f, 8f),
                PathNode.LineTo(7.5f, 11f),
                PathNode.LineTo(12f, 4f),
                PathNode.LineTo(16.5f, 11f),
                PathNode.LineTo(21f, 8f),
                PathNode.LineTo(21f, 16f),
                PathNode.LineTo(3f, 16f),
                PathNode.Close,
                PathNode.MoveTo(4f, 18f),
                PathNode.LineTo(20f, 18f),
                PathNode.LineTo(20f, 20f),
                PathNode.LineTo(4f, 20f),
                PathNode.LineTo(4f, 18f),
                PathNode.Close
            ),
            fill = SolidColor(Color.Black)
        )
        .build()
}


private enum class AppTab(val label: String) {
    HOME("Início"), MUSIC("Música"), FILES("Pastas"), FAVORITES("Favoritos"), VIDEOS("Vídeo"), DOWNLOADS("Downloads"), MORE("Mais"), ABOUT("Sobre"), PLAYLISTS("Playlists"),
    EXPLORE("Explorar"), PROFILE("Perfil"), RADIO("Rádio Online"), TV("Canais de TV"), SETTINGS("Configurações"), PREMIUM("Seja Premium"), INVITE("Convidar Amigos"), COUPONS("Cupons e Ofertas"), HELP("Ajuda e Suporte")
}

class MainActivity : ComponentActivity() {
    private lateinit var player: MediaController
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var playerReady by mutableStateOf(false)
    private var controllerFailed by mutableStateOf(false)
    private var sleepTimerJob: Job? = null
    private var audioPermission by mutableStateOf(false)
    private var videoPermission by mutableStateOf(false)
    private var spectrumPermissionGranted by mutableStateOf(false)
    private var playbackAudioSessionId by mutableIntStateOf(0)
    private var mediaRefreshToken by mutableStateOf(0)
    private var selectedTreeUri by mutableStateOf<Uri?>(null)

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                selectedTreeUri = uri
                getSharedPreferences("gaplin_music", MODE_PRIVATE).edit()
                    .putString("media_tree_uri", uri.toString()).apply()
            } catch (_: SecurityException) { }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshPermissions()
    }

    private val spectrumPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        spectrumPermissionGranted = granted
    }

    private fun requestSpectrumPermission() {
        spectrumPermissionGranted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!spectrumPermissionGranted) {
            spectrumPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // targetSdk 36 (Android 16) impõe edge-to-edge sem opt-out.
        enableEdgeToEdge()
        connectPlaybackController()
        selectedTreeUri = getSharedPreferences("gaplin_music", MODE_PRIVATE)
            .getString("media_tree_uri", null)?.let(Uri::parse)
        refreshPermissions()
        requestMissingPermissions()
        val isTvDevice = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

        setContent {
            val libraryViewModel: LibraryViewModel = viewModel()
            val libraryRepository = remember { MediaLibraryRepository(this@MainActivity) }
            var catalog by remember { mutableStateOf(MediaSnapshot(emptyList(), emptyList())) }
            var activeTab by remember { mutableStateOf(AppTab.HOME) }
            var search by remember { mutableStateOf("") }
            var exploreQuery by remember { mutableStateOf("") }
            // Rádio Online (1.4.45, bloco 3): busca, top Brasil, favoritas.
            var radioQuery by remember { mutableStateOf("") }
            var radioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
            var radioTopStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
            var radioLoading by remember { mutableStateOf(false) }
            var radioError by remember { mutableStateOf<String?>(null) }
            var radioSource by remember { mutableStateOf(RadioSource.CURATED) }
            var radioLoaded by remember { mutableStateOf(false) }
            var currentRadioStation by remember { mutableStateOf<RadioStation?>(null) }
            // Canais de TV com Xtream Codes (1.4.45, bloco 4): credenciais em
            // DataStore (ver LibraryViewModel), categorias e canais do painel.
            var tvServerInput by remember { mutableStateOf("") }
            var tvUserInput by remember { mutableStateOf("") }
            var tvPasswordInput by remember { mutableStateOf("") }
            var tvConnected by remember { mutableStateOf(false) }
            var tvConnecting by remember { mutableStateOf(false) }
            var tvLoading by remember { mutableStateOf(false) }
            var tvError by remember { mutableStateOf<String?>(null) }
            var tvAccountStatus by remember { mutableStateOf<String?>(null) }
            var tvMode by remember { mutableStateOf(TvMode.LIVE) }
            var tvQuery by remember { mutableStateOf("") }
            var tvLiveCategories by remember { mutableStateOf<List<XtreamCategory>>(emptyList()) }
            var tvSelectedLiveCategory by remember { mutableStateOf<String?>(null) }
            var tvLiveStreams by remember { mutableStateOf<List<XtreamLiveStream>>(emptyList()) }
            var tvVodCategories by remember { mutableStateOf<List<XtreamCategory>>(emptyList()) }
            var tvSelectedVodCategory by remember { mutableStateOf<String?>(null) }
            var tvVodStreams by remember { mutableStateOf<List<XtreamVodStream>>(emptyList()) }
            var tvCurrentLiveStreamId by remember { mutableStateOf<Int?>(null) }
            var tvCurrentVodStreamId by remember { mutableStateOf<Int?>(null) }
            var tvNowPlayingEpg by remember { mutableStateOf<String?>(null) }
            // EPG por canal (1.4.48): grade curta por streamId, buscada só
            // dos canais visíveis; o mapa vazio para um canal = sem grade.
            var tvLiveEpg by remember { mutableStateOf<Map<Int, List<XtreamEpgEntry>>>(emptyMap()) }
            // Canais com busca de EPG em andamento (evita pedir duas vezes).
            val tvEpgLoadingIds = remember { mutableSetOf<Int>() }
            val favoriteUris by libraryViewModel.favoriteUris.collectAsState()
            val radioFavorites by libraryViewModel.radioFavorites.collectAsState()
            val xtreamCredentials by libraryViewModel.xtreamCredentials.collectAsState()
            val playCounts by libraryViewModel.playCounts.collectAsState()
            var currentAudio by remember { mutableStateOf<AudioTrack?>(null) }
            var currentVideo by remember { mutableStateOf<VideoEntry?>(null) }
            var playing by remember { mutableStateOf(false) }
            var miniPlayerPosition by remember { mutableStateOf(0L) }
            var miniPlayerDuration by remember { mutableStateOf(0L) }
            var selectedFolder by remember { mutableStateOf<String?>(null) }
            var selectedSeries by remember { mutableStateOf<String?>(null) }
            var videoMode by remember { mutableStateOf(false) }
            var showPlayer by remember { mutableStateOf(false) }
            var showFullscreenVideo by remember { mutableStateOf(false) }
            var showMusicPlayer by remember { mutableStateOf(false) }
            var musicSection by remember { mutableStateOf("Músicas") }
            // Filtro de visualização da aba Música (1.4.44): Todas / Por
            // categoria (gênero) / Por pasta. Vale enquanto o app estiver
            // aberto; trocar de aba não o perde.
            var musicFilter by remember { mutableStateOf("Todas") }
            var selectedFilterGroup by remember { mutableStateOf<String?>(null) }
            var selectedMusicGroup by remember { mutableStateOf<String?>(null) }
            val playlists by libraryViewModel.playlists.collectAsState()
            var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
            var selectedDevicePlaylistId by remember { mutableStateOf<String?>(null) }
            var selectedSmartGenre by remember { mutableStateOf<String?>(null) }
            var selectedContentUris by remember { mutableStateOf<Set<String>>(emptySet()) }
            var showCreatePlaylist by remember { mutableStateOf(false) }
            var newPlaylistName by remember { mutableStateOf("") }
            var showPlaylistPicker by remember { mutableStateOf(false) }
            // Playlists compartilháveis (1.4.45, bloco 2): exportar/importar via JSON.
            var shareTargetPlaylist by remember { mutableStateOf<SharedPlaylist?>(null) }
            var showImportPlaylist by remember { mutableStateOf(false) }
            var importPastedText by remember { mutableStateOf("") }
            var importError by remember { mutableStateOf<String?>(null) }
            var importReport by remember { mutableStateOf<SharedPlaylistImportReport?>(null) }
            var importedPlaylistId by remember { mutableStateOf<String?>(null) }
            var trackToAdd by remember { mutableStateOf<AudioTrack?>(null) }
            var playbackQueue by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
            var previousVideoOrientation by remember { mutableStateOf(requestedOrientation) }
            var fullscreenVideoLandscape by remember { mutableStateOf(false) }
            var playbackError by remember { mutableStateOf<String?>(null) }
            var equalizerSnapshot by remember { mutableStateOf(AudioEqualizerController.snapshot()) }
            var scanError by remember { mutableStateOf<String?>(null) }
            var scanInProgress by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val shareContext = LocalContext.current
            // Importar playlist de arquivo JSON: o conteúdo vai para o campo do
            // diálogo de importação, onde o usuário confere e confirma.
            val sharedPlaylistFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                if (uri == null) return@rememberLauncherForActivityResult
                scope.launch(Dispatchers.IO) {
                    val text = runCatching {
                        shareContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull().orEmpty()
                    withContext(Dispatchers.Main) {
                        importPastedText = text
                        importError = if (text.isBlank()) "Não foi possível ler este arquivo." else null
                        showImportPlaylist = true
                    }
                }
            }
            val snackbarHostState = remember { SnackbarHostState() }

            // Voltar do sistema sobe um nível em vez de sair do app: pasta ->
            // lista de pastas, playlist/grupo/gênero -> lista, série -> vídeos,
            // Sobre -> Mais. Sem detalhe aberto, o voltar sai do app (padrão).
            BackHandler(
                enabled = selectedFolder != null || selectedSeries != null ||
                    selectedPlaylistId != null || selectedDevicePlaylistId != null ||
                    selectedMusicGroup != null || selectedSmartGenre != null ||
                    selectedFilterGroup != null ||
                    activeTab == AppTab.ABOUT ||
                    activeTab in setOf(AppTab.EXPLORE, AppTab.PROFILE, AppTab.RADIO, AppTab.TV, AppTab.SETTINGS, AppTab.PREMIUM, AppTab.INVITE, AppTab.COUPONS, AppTab.HELP)
            ) {
                when {
                    selectedFolder != null -> selectedFolder = null
                    selectedSeries != null -> selectedSeries = null
                    selectedPlaylistId != null -> selectedPlaylistId = null
                    selectedDevicePlaylistId != null -> selectedDevicePlaylistId = null
                    selectedMusicGroup != null -> selectedMusicGroup = null
                    selectedFilterGroup != null -> selectedFilterGroup = null
                    selectedSmartGenre != null -> selectedSmartGenre = null
                    activeTab in setOf(AppTab.EXPLORE, AppTab.PROFILE, AppTab.RADIO, AppTab.TV, AppTab.SETTINGS, AppTab.PREMIUM, AppTab.INVITE, AppTab.COUPONS, AppTab.HELP) -> activeTab = AppTab.HOME
                    activeTab == AppTab.ABOUT -> activeTab = AppTab.MORE
                }
            }

            LaunchedEffect(playbackAudioSessionId) {
                if (playbackAudioSessionId > 0) {
                    equalizerSnapshot = AudioEqualizerController.attach(this@MainActivity, playbackAudioSessionId)
                }
            }

            // Mini player: acompanha posição/duração para a barra de progresso.
            LaunchedEffect(playerReady, currentAudio?.uri) {
                while (true) {
                    if (playerReady && currentAudio != null) {
                        miniPlayerPosition = player.currentPosition.coerceAtLeast(0L)
                        miniPlayerDuration = (player.duration.takeIf { it > 0L }
                            ?: currentAudio?.durationMs ?: 0L).coerceAtLeast(0L)
                    } else {
                        miniPlayerPosition = 0L
                        miniPlayerDuration = 0L
                    }
                    delay(500)
                }
            }

            fun scanLibrary(forceRefresh: Boolean = false) {
                if (scanInProgress) return
                scope.launch {
                    scanInProgress = true
                    val treeUri = selectedTreeUri
                    try {
                        val snapshot = libraryRepository.scan(
                            includeAudio = audioPermission,
                            includeVideo = videoPermission,
                            selectedTreeUri = treeUri,
                            forceRefresh = forceRefresh
                        )
                        catalog = snapshot
                        libraryViewModel.refreshFavorites()
                    } catch (_: SecurityException) {
                        scanError = "O acesso a uma pasta foi revogado. Selecione a pasta novamente."
                    } catch (_: Exception) {
                        scanError = "Não foi possível atualizar a biblioteca. Tente novamente."
                    } finally {
                        scanInProgress = false
                    }
                }
            }

            LaunchedEffect(audioPermission, videoPermission, selectedTreeUri, mediaRefreshToken) {
                if (audioPermission || videoPermission || selectedTreeUri != null) scanLibrary()
            }

            DisposableEffect(playerReady) {
                if (!playerReady) return@DisposableEffect onDispose { }
                val listener = object : Player.Listener {
                    @OptIn(UnstableApi::class)
                    override fun onAudioSessionIdChanged(newAudioSessionId: Int) {
                        if (newAudioSessionId > 0) {
                            playbackAudioSessionId = newAudioSessionId
                            equalizerSnapshot = AudioEqualizerController.attach(this@MainActivity, newAudioSessionId)
                        }
                    }
                    override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_ENDED) playing = false
                    }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val mediaId = mediaItem?.mediaId ?: return
                        if (mediaId.startsWith("remote:")) {
                            currentAudio = null
                            currentVideo = null
                            playbackQueue = emptyList()
                            videoMode = true
                            return
                        }
                        if (videoMode) {
                            catalog.videos.firstOrNull { it.uri.toString() == mediaId }?.let { currentVideo = it }
                        } else {
                            catalog.audio.firstOrNull { it.uri.toString() == mediaId }?.let { currentAudio = it }
                        }
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        playing = false
                        val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                        playbackError = when (error.errorCode) {
                            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                            PlaybackException.ERROR_CODE_DECODING_FAILED,
                            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                                "O aparelho não conseguiu decodificar este vídeo. Experimente MP4 com vídeo H.264 e áudio AAC."
                            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                                "O arquivo de vídeo não foi encontrado ou o aplicativo perdeu acesso a ele."
                            else -> detail?.let { "Falha na reprodução: $it" }
                                ?: "Não foi possível reproduzir este vídeo. Verifique o formato e o acesso ao arquivo."
                        }
                    }
                }
                player.addListener(listener)
                onDispose { player.removeListener(listener) }
            }

            fun toggleContentSelection(uri: String) {
                selectedContentUris = if (uri in selectedContentUris) selectedContentUris - uri else selectedContentUris + uri
            }

            fun persistPlaylists(updated: List<LocalPlaylist>) {
                libraryViewModel.updatePlaylists(updated)
            }

            fun createPlaylist(name: String, initialTrack: AudioTrack? = null) {
                val cleanName = name.trim()
                if (cleanName.isEmpty()) return
                val newPlaylist = LocalPlaylist(
                    id = java.util.UUID.randomUUID().toString(),
                    name = cleanName,
                    trackUris = initialTrack?.let { listOf(it.uri.toString()) } ?: emptyList(),
                    tracks = initialTrack?.let {
                        listOf(
                            PlaylistTrack(
                                uri = it.uri.toString(),
                                title = it.title,
                                artist = it.artist,
                                type = SharedMediaType.AUDIO,
                                coverUrl = it.artworkUri?.toString() ?: "",
                                durationMs = it.durationMs
                            )
                        )
                    } ?: emptyList()
                )
                persistPlaylists(playlists + newPlaylist)
                selectedPlaylistId = newPlaylist.id
                musicSection = "Playlists"
                selectedMusicGroup = null
            }

            fun addTrackToPlaylist(playlistId: String, track: AudioTrack) {
                val updated = playlists.map { playlist ->
                    if (playlist.id == playlistId && track.uri.toString() !in playlist.trackUris) {
                        playlist.copy(
                            trackUris = playlist.trackUris + track.uri.toString(),
                            tracks = playlist.tracks + PlaylistTrack(
                                uri = track.uri.toString(),
                                title = track.title,
                                artist = track.artist,
                                type = SharedMediaType.AUDIO,
                                coverUrl = track.artworkUri?.toString() ?: "",
                                durationMs = track.durationMs
                            )
                        )
                    } else playlist
                }
                persistPlaylists(updated)
            }

            // Playlists compartilháveis (1.4.45, bloco 2): monta o JSON da playlist
            // local (metadados guardados + catálogo) e importa uma playlist
            // compartilhada (cria a playlist local e enfileira os downloads
            // dos itens com link válido, via o downloader existente).
            fun buildSharedPlaylist(playlist: LocalPlaylist): SharedPlaylist =
                playlist.toSharedPlaylist(catalog.audio)

            fun handleSharedPlaylistImport(rawText: String) {
                val parsed = SharedPlaylist.parseShareInput(rawText)
                if (parsed.isFailure) {
                    importError = parsed.exceptionOrNull()?.message
                        ?: "Não foi possível ler esta playlist."
                    return
                }
                val shared = parsed.getOrThrow()
                importError = null
                scope.launch {
                    val created = libraryViewModel.importSharedPlaylist(shared)
                    val report = enqueueSharedPlaylistItems(shareContext, shared)
                    importedPlaylistId = created.id
                    importReport = report
                    showImportPlaylist = false
                    importPastedText = ""
                }
            }

            fun toggleFavorite(track: AudioTrack) {
                libraryViewModel.toggleFavorite(track.uri.toString())
            }

            // Rádio Online (1.4.45, bloco 3): top Brasil do Radio Browser, com
            // lista curada de reserva quando a API não responde.
            suspend fun loadRadioTop() {
                radioLoading = true
                radioError = null
                val result = RadioBrowserRepository.loadBrazilianStations()
                radioTopStations = result.stations
                radioStations = result.stations
                radioSource = result.source
                radioError = result.errorMessage
                radioLoading = false
                radioLoaded = true
            }


            // Carregadores Xtream (1.4.45): funções locais precisam ser
            // declaradas antes do primeiro uso, por isso ficam antes de
            // connectXtreamWith e de playXtreamLive/playXtreamVod.

            suspend fun loadXtreamLiveStreams(credentials: XtreamCredentials, categoryId: String?) {
                tvSelectedLiveCategory = categoryId
                when (val result = XtreamCodesRepository.getLiveStreams(credentials, categoryId)) {
                    is XtreamResult.Success -> {
                        tvLiveStreams = result.data
                        tvError = null
                    }
                    is XtreamResult.Failure -> tvError = result.message
                }
            }

            suspend fun loadXtreamVodStreams(credentials: XtreamCredentials, categoryId: String?) {
                tvSelectedVodCategory = categoryId
                when (val result = XtreamCodesRepository.getVodStreams(credentials, categoryId)) {
                    is XtreamResult.Success -> {
                        tvVodStreams = result.data
                        tvError = null
                    }
                    is XtreamResult.Failure -> tvError = result.message
                }
            }

            suspend fun loadXtreamCatalog(credentials: XtreamCredentials) {
                tvLoading = true
                when (val result = XtreamCodesRepository.getLiveCategories(credentials)) {
                    is XtreamResult.Success -> tvLiveCategories = result.data
                    is XtreamResult.Failure -> tvError = result.message
                }
                when (val result = XtreamCodesRepository.getVodCategories(credentials)) {
                    is XtreamResult.Success -> tvVodCategories = result.data
                    is XtreamResult.Failure -> tvError = result.message
                }
                loadXtreamLiveStreams(credentials, null)
                loadXtreamVodStreams(credentials, null)
                tvLoading = false
            }

            // EPG por canal (1.4.48): busca a grade curta de um canal, com
            // cache por streamId; falha ou grade vazia vira lista vazia no
            // mapa (a linha mostra "Sem programação no momento") e nunca
            // quebra a lista nem a reprodução.
            fun requestLiveEpg(streamId: Int) {
                val credentials = xtreamCredentials ?: return
                if (streamId in tvLiveEpg || streamId in tvEpgLoadingIds) return
                tvEpgLoadingIds += streamId
                scope.launch {
                    val epg = XtreamCodesRepository.getShortEpg(credentials, streamId, limit = 3)
                    tvLiveEpg = tvLiveEpg + (streamId to epg)
                    tvEpgLoadingIds -= streamId
                }
            }

            // Canais de TV com Xtream Codes (1.4.45, bloco 4): autentica no
            // painel do usuário, guarda as credenciais em DataStore e carrega
            // categorias e canais ao vivo + VOD. Sem credenciais, nada disso
            // roda — a tela mostra o formulário de conexão.
            suspend fun connectXtreamWith(credentials: XtreamCredentials) {
                tvConnecting = true
                tvError = null
                when (val auth = XtreamCodesRepository.authenticate(credentials)) {
                    is XtreamResult.Failure -> {
                        tvError = auth.message
                        tvConnecting = false
                        return
                    }
                    is XtreamResult.Success -> {
                        tvAccountStatus = auth.data.statusLabel
                    }
                }
                libraryViewModel.saveXtreamCredentials(credentials)
                tvConnected = true
                tvConnecting = false
                loadXtreamCatalog(credentials)
            }

            fun connectXtream() {
                val credentials = XtreamCredentials(
                    server = tvServerInput,
                    username = tvUserInput,
                    password = tvPasswordInput
                )
                if (credentials.server.isBlank() || credentials.username.isBlank() ||
                    credentials.password.isBlank()
                ) {
                    tvError = "Preencha o endereço do servidor, o usuário e a senha."
                    return
                }
                scope.launch { connectXtreamWith(credentials) }
            }

            fun disconnectXtream() {
                libraryViewModel.clearXtreamCredentials()
                tvConnected = false
                tvAccountStatus = null
                tvError = null
                tvLiveCategories = emptyList()
                tvLiveStreams = emptyList()
                tvVodCategories = emptyList()
                tvVodStreams = emptyList()
                tvSelectedLiveCategory = null
                tvSelectedVodCategory = null
                tvServerInput = ""
                tvUserInput = ""
                tvPasswordInput = ""
                tvNowPlayingEpg = null
                tvLiveEpg = emptyMap()
                tvEpgLoadingIds.clear()
                tvCurrentLiveStreamId = null
                tvCurrentVodStreamId = null
            }


            fun playVideo(video: VideoEntry, sourceQueue: List<VideoEntry> = listOf(video)) {
                if (!playerReady) {
                    playbackError = "O mecanismo de reprodução ainda está iniciando."
                    return
                }

                currentVideo = video
                currentAudio = null
                videoMode = true
                showPlayer = true
                previousVideoOrientation = requestedOrientation
                fullscreenVideoLandscape = false
                requestedOrientation = if (isTvDevice) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                showFullscreenVideo = true

                val mediaItemBuilder = MediaItem.Builder()
                    .setMediaId(video.uri.toString())
                    .setUri(video.uri)
                video.mimeType?.takeIf { it.isNotBlank() }?.let(mediaItemBuilder::setMimeType)
                val items = sourceQueue.ifEmpty { listOf(video) }.map { entry ->
                    val builder = MediaItem.Builder().setMediaId(entry.uri.toString()).setUri(entry.uri)
                    entry.mimeType?.takeIf { it.isNotBlank() }?.let(builder::setMimeType)
                    builder.setMediaMetadata(MediaMetadata.Builder().setTitle(entry.title).build()).build()
                }
                val startIndex = sourceQueue.indexOfFirst { it.uri == video.uri }.coerceAtLeast(0)
                player.setMediaItems(items, startIndex, 0L)
                player.prepare()
                player.play()
            }

            // Toca o canal no player de vídeo existente: o stream Xtream é um
            // .ts ao vivo (MPEG-TS) e o VOD é o arquivo do painel; o ExoPlayer
            // resolve o resto. Tocar no que já está tocando pausa/retoma.
            fun playXtreamLive(stream: XtreamLiveStream) {
                val credentials = xtreamCredentials ?: return
                val url = XtreamCodesRepository.liveStreamUrl(credentials, stream.streamId)
                if (tvCurrentLiveStreamId == stream.streamId &&
                    currentVideo?.uri.toString() == url
                ) {
                    if (player.isPlaying) player.pause() else player.play()
                    return
                }
                if (!playerReady) {
                    playbackError = "O mecanismo de reprodução ainda está iniciando."
                    return
                }
                tvCurrentLiveStreamId = stream.streamId
                tvCurrentVodStreamId = null
                tvNowPlayingEpg = null
                playVideo(
                    VideoEntry(
                        title = stream.name,
                        uri = Uri.parse(url),
                        folderPath = "Canais de TV",
                        folderName = "Canais de TV",
                        durationMs = 0L,
                        sizeBytes = 0L,
                        season = null,
                        episode = null,
                        mimeType = "video/mp2t"
                    )
                )
                scope.launch {
                    val epg = XtreamCodesRepository.getShortEpg(credentials, stream.streamId)
                    tvLiveEpg = tvLiveEpg + (stream.streamId to epg)
                    // Faixa "Agora:" (1.4.48): só aparece com programa válido
                    // decodificado, com horário local quando houver; sem
                    // grade, a faixa some em vez de mostrar base64 cru.
                    val (currentEpg, _) = XtreamCodesRepository.pickCurrentAndNextEpg(epg)
                    val entry = currentEpg ?: epg.firstOrNull()
                    tvNowPlayingEpg = entry?.let {
                        if (it.timeRangeLabel.isBlank()) it.title
                        else "${it.title} • ${it.timeRangeLabel}"
                    }
                }
            }

            fun playXtreamVod(stream: XtreamVodStream) {
                val credentials = xtreamCredentials ?: return
                val url = XtreamCodesRepository.vodStreamUrl(credentials, stream)
                if (tvCurrentVodStreamId == stream.streamId &&
                    currentVideo?.uri.toString() == url
                ) {
                    if (player.isPlaying) player.pause() else player.play()
                    return
                }
                if (!playerReady) {
                    playbackError = "O mecanismo de reprodução ainda está iniciando."
                    return
                }
                tvCurrentVodStreamId = stream.streamId
                tvCurrentLiveStreamId = null
                tvNowPlayingEpg = null
                playVideo(
                    VideoEntry(
                        title = stream.name,
                        uri = Uri.parse(url),
                        folderPath = "Canais de TV",
                        folderName = "Canais de TV",
                        durationMs = 0L,
                        sizeBytes = 0L,
                        season = null,
                        episode = null,
                        mimeType = XtreamCodesRepository.vodMimeType(stream)
                    )
                )
            }

            // Navegação do drawer / telas novas (bloco 1, 1.4.45): troca a aba,
            // opcionalmente abre uma seção da aba Música e limpa detalhes abertos.
            fun openTab(tab: AppTab, section: String? = null) {
                activeTab = tab
                if (section != null) {
                    musicSection = section
                    musicFilter = "Todas"
                    selectedFilterGroup = null
                }
                selectedFolder = null
                selectedSeries = null
                selectedMusicGroup = null
                selectedFilterGroup = null
                selectedPlaylistId = null
                selectedDevicePlaylistId = null
                selectedSmartGenre = null
                search = ""
            }

            fun playAudio(track: AudioTrack, sourceQueue: List<AudioTrack> = catalog.audio) {
                val key = track.uri.toString()
                libraryViewModel.recordPlay(key)
                currentAudio = track
                currentVideo = null
                videoMode = false
                showPlayer = false
                val queue = sourceQueue.ifEmpty { listOf(track) }
                playbackQueue = queue
                val startIndex = queue.indexOfFirst { it.uri == track.uri }
                if (!playerReady) {
                    playbackError = "O mecanismo de reprodução ainda está iniciando."
                    return
                }
                fun mediaItem(item: AudioTrack): MediaItem {
                    val builder = MediaItem.Builder()
                        .setMediaId(item.uri.toString())
                        .setUri(item.uri)
                    item.mimeType?.takeIf { it.isNotBlank() }?.let(builder::setMimeType)
                    builder.setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(item.title)
                            .setArtist(item.artist)
                            .setAlbumTitle(item.album)
                            .setArtworkUri(item.artworkUri)
                            .build()
                    )
                    return builder.build()
                }
                if (queue.isNotEmpty() && startIndex >= 0) {
                    player.setMediaItems(queue.map(::mediaItem), startIndex, 0L)
                } else {
                    player.setMediaItem(mediaItem(track))
                }
                player.prepare()
                player.play()
            }

            // Rádio Online (1.4.45, bloco 3): toca o stream no player
            // existente. Tocar na estação que já está tocando pausa; tocar de
            // novo retoma. A faixa é um AudioTrack com o Uri do stream, então
            // mini player e player em tela cheia funcionam sem mudança.
            fun playRadio(station: RadioStation) {
                if (!playerReady) {
                    playbackError = "O mecanismo de reprodução ainda está iniciando."
                    return
                }
                if (currentRadioStation?.streamUrl == station.streamUrl &&
                    currentAudio?.uri.toString() == station.streamUrl
                ) {
                    if (player.isPlaying) player.pause() else player.play()
                    return
                }
                val track = station.toAudioTrack()
                playAudio(track, listOf(track))
                currentRadioStation = station
            }


            // Rádio Online (1.4.45, bloco 3): carrega o top Brasil ao abrir a
            // aba e busca por nome com debounce de 500 ms; sem texto, volta
            // ao top carregado.
            LaunchedEffect(activeTab) {
                if (activeTab == AppTab.RADIO && !radioLoaded) loadRadioTop()
            }
            LaunchedEffect(radioQuery, activeTab) {
                if (activeTab != AppTab.RADIO) return@LaunchedEffect
                if (radioQuery.isBlank()) {
                    if (radioLoaded) {
                        radioStations = radioTopStations
                        radioError = null
                    }
                    return@LaunchedEffect
                }
                delay(500)
                if (radioQuery.isBlank() || activeTab != AppTab.RADIO) return@LaunchedEffect
                radioLoading = true
                val result = RadioBrowserRepository.searchStations(radioQuery)
                radioStations = result.stations
                radioSource = result.source
                radioError = result.errorMessage
                radioLoading = false
            }

            // Canais de TV (1.4.45, bloco 4): com credenciais guardadas, conecta
            // sozinho ao abrir a aba; sem credenciais, a tela mostra o formulário.
            LaunchedEffect(activeTab, xtreamCredentials) {
                if (activeTab != AppTab.TV) return@LaunchedEffect
                val saved = xtreamCredentials ?: return@LaunchedEffect
                if (tvServerInput.isBlank()) tvServerInput = saved.server
                if (tvUserInput.isBlank()) tvUserInput = saved.username
                if (tvPasswordInput.isBlank()) tvPasswordInput = saved.password
                if (!tvConnected && !tvConnecting) connectXtreamWith(saved)
            }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Violet,
                    onPrimary = Color.White,
                    secondary = Cyan,
                    onSecondary = Bg,
                    background = Bg,
                    onBackground = GaplinPalette.TextPrimary,
                    surface = SurfaceDark,
                    onSurface = GaplinPalette.TextPrimary,
                    surfaceVariant = SurfaceRaised,
                    onSurfaceVariant = TextMuted,
                    outline = GaplinPalette.Outline,
                    error = GaplinPalette.Danger
                )
            ) {
                LaunchedEffect(playbackError, scanError, controllerFailed) {
                    val message = playbackError ?: scanError ?: if (controllerFailed) {
                        "O serviço de reprodução não conseguiu iniciar. Feche e abra o aplicativo novamente."
                    } else null
                    if (message != null) snackbarHostState.showSnackbar(message)
                    playbackError = null
                    scanError = null
                }
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        GaplinDrawerContent(
                            activeTab = activeTab,
                            musicSection = musicSection,
                            onNavigate = { tab, section ->
                                openTab(tab, section)
                                scope.launch { drawerState.close() }
                            },
                            onExit = { this@MainActivity.finish() }
                        )
                    }
                ) {
                Scaffold(
                    containerColor = Bg,
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            snackbar = { data ->
                                Snackbar(snackbarData = data, containerColor = SurfaceRaised, contentColor = Color.White)
                            }
                        )
                    },
                    bottomBar = {
                        Surface(
                            color = GaplinPalette.NavigationGlass,
                            tonalElevation = 0.dp
                        ) {
                            Row(
                                Modifier.fillMaxWidth().navigationBarsPadding()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                listOf(AppTab.HOME, AppTab.EXPLORE, AppTab.DOWNLOADS, AppTab.PROFILE).forEach { tab ->
                                    val isSelected = activeTab == tab
                                    Column(
                                        Modifier.weight(1f)
                                            .clip(RoundedCornerShape(20.dp))
                                            .then(
                                                if (isSelected) Modifier.background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF8B3DFF), Color(0xFF6D28D9))
                                                    )
                                                ) else Modifier
                                            )
                                            .clickable {
                                                activeTab = tab
                                                selectedFolder = null
                                                selectedSeries = null
                                                selectedMusicGroup = null
                                                selectedFilterGroup = null
                                                selectedPlaylistId = null
                                                selectedDevicePlaylistId = null
                                                search = ""
                                            }
                                            .padding(vertical = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            when (tab) {
                                                AppTab.HOME -> Icons.Default.Home
                                                AppTab.EXPLORE -> Icons.Default.Explore
                                                AppTab.DOWNLOADS -> Icons.Default.Download
                                                AppTab.PROFILE -> Icons.Default.Person
                                                else -> Icons.Default.MoreHoriz
                                            },
                                            contentDescription = tab.label,
                                            tint = if (isSelected) Color.White else TextMuted,
                                            modifier = Modifier.size(if (isSelected) 23.dp else 21.dp)
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            tab.label,
                                            color = if (isSelected) Color.White else TextMuted,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { insets ->
                    Column(
                        Modifier.fillMaxSize().padding(insets)
                            .padding(horizontal = 18.dp)
                    ) {
                        TopBrand(onMenu = { scope.launch { drawerState.open() } }, onSearch = { openTab(AppTab.EXPLORE) }, onSettings = { openTab(AppTab.SETTINGS) })
                        Column(Modifier.weight(1f).fillMaxWidth()) {
                            // Transição de abas com física de mola (item 19): desliza e
                            // desvanece na direção da aba, sem trocar o conteúdo de repente.
                            AnimatedContent(
                                targetState = activeTab,
                                transitionSpec = {
                                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    (fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                                        slideInHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { width -> width / 4 * direction }) togetherWith
                                        (fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                                            slideOutHorizontally(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) { width -> -width / 4 * direction })
                                },
                                modifier = Modifier.fillMaxSize(),
                                label = "tabTransition"
                            ) { tab ->
                                when (tab) {
                            AppTab.HOME -> HomeScreen(
                                catalog = catalog,
                                currentAudio = currentAudio,
                                currentVideo = currentVideo,
                                playing = playing,
                                playCounts = playCounts,
                                playlists = playlists,
                                favoriteUris = favoriteUris,
                                onMusic = { activeTab = AppTab.MUSIC },
                                onVideos = { activeTab = AppTab.VIDEOS },
                                onFiles = { activeTab = AppTab.FILES },
                                onExplore = { openTab(AppTab.EXPLORE) },
                                onDownloads = { openTab(AppTab.DOWNLOADS) },
                                onMore = { openTab(AppTab.MORE) },
                                onPlaylists = { openTab(AppTab.MUSIC, "Playlists") },
                                onPlayAudio = { playAudio(it, catalog.audio) },
                                onToggleFavorite = ::toggleFavorite,
                                onOpenPlaylist = { playlistId ->
                                    selectedPlaylistId = playlistId
                                    activeTab = AppTab.MUSIC
                                    musicSection = "Playlists"
                                    musicFilter = "Todas"
                                    selectedFilterGroup = null
                                },
                                onRefresh = { scanLibrary(forceRefresh = true) }
                            )
                            // Aba Playlists (1.4.44): atalho da barra inferior para a
                            // seção Playlists da aba Música — o toque já ajusta
                            // activeTab = MUSIC e musicSection = "Playlists", então
                            // PLAYLISTS renderiza o mesmo conteúdo de MUSIC.
                            AppTab.MUSIC, AppTab.PLAYLISTS -> {
                                ScreenHeading(stringResource(R.string.music_title), "${catalog.audio.size} faixas na biblioteca")
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            startActivity(
                                                Intent(this@MainActivity, FileManagerActivity::class.java)
                                                    .putExtra("initial_filter", ManagerFilter.AUDIO.name)
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 16.dp)
                                    ) {
                                        Icon(Icons.Default.FolderOpen, "Pasta", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.dialog_select_delete), fontSize = 11.sp)
                                    }
                                }
                                // Filtro de visualização (1.4.44): Todas / Por categoria / Por pasta.
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("Todas", "Por categoria", "Por pasta").forEach { filter ->
                                        FilterChip(
                                            selected = musicFilter == filter,
                                            onClick = { musicFilter = filter; selectedFilterGroup = null },
                                            label = { Text(filter, fontSize = 12.sp, fontWeight = if (musicFilter == filter) FontWeight.SemiBold else FontWeight.Medium) },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Violet.copy(alpha = .24f),
                                                selectedLabelColor = Color.White,
                                                labelColor = TextMuted
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = musicFilter == filter,
                                                borderColor = GaplinPalette.Outline,
                                                selectedBorderColor = Violet.copy(alpha = .72f)
                                            )
                                        )
                                    }
                                }
                                if (musicFilter == "Todas") {
                                Row(
                                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("Músicas", "Recentemente adicionadas", "Mix inteligente", "Playlists", "Pastas", "Artistas", "Álbuns").forEach { section ->
                                        FilterChip(
                                            selected = musicSection == section,
                                            onClick = {
                                                musicSection = section
                                                selectedMusicGroup = null
                                                selectedPlaylistId = null
                                                selectedSmartGenre = null
                                            },
                                            label = { Text(section, fontSize = 12.sp, fontWeight = if (musicSection == section) FontWeight.SemiBold else FontWeight.Medium) },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = Violet.copy(alpha = .24f),
                                                selectedLabelColor = Color.White,
                                                labelColor = TextMuted
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = musicSection == section,
                                                borderColor = GaplinPalette.Outline,
                                                selectedBorderColor = Violet.copy(alpha = .72f)
                                            )
                                        )
                                    }
                                }
                                }
                                SearchBox(search) { search = it }
                                val filtered = remember(catalog.audio, search) {
                                    catalog.audio.filter {
                                        it.title.contains(search, true) || it.artist.contains(search, true) ||
                                            it.album.contains(search, true) || it.folderPath.contains(search, true)
                                    }
                                }
                                val groupedTracks = remember(filtered, musicSection) {
                                    when (musicSection) {
                                        "Pastas" -> filtered.groupBy { it.folderPath }
                                        "Artistas" -> filtered.groupBy { it.artist }
                                        "Álbuns" -> filtered.groupBy { it.album }
                                        else -> emptyMap()
                                    }
                                }
                                val filterGroups = remember(filtered, musicFilter) {
                                    when (musicFilter) {
                                        "Por pasta" -> filtered.groupBy { it.folderPath }
                                        "Por categoria" -> MusicGenreClassifier.tracksByGenre(filtered)
                                        else -> emptyMap()
                                    }
                                }
                                val sortedFilterGroups = remember(filterGroups) { filterGroups.keys.sortedBy { it.lowercase() } }
                                if (musicFilter != "Todas") {
                                    // Visão agrupada do filtro (1.4.44): cartões por
                                    // pasta ou por categoria; tocar abre as faixas.
                                    if (selectedFilterGroup != null) {
                                        val filterTracks = filterGroups[selectedFilterGroup].orEmpty()
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { selectedFilterGroup = null }) {
                                                Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft)
                                            }
                                            Text(selectedFilterGroup!!.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                        AudioList(
                                            filterTracks, currentAudio, favoriteUris,
                                            { playAudio(it, filterTracks) }, ::toggleFavorite,
                                            selectedUris = selectedContentUris,
                                            onToggleSelection = ::toggleContentSelection,
                                            playing = playing
                                        )
                                    } else if (filterGroups.isEmpty()) {
                                        EmptyPanel(Icons.Default.LibraryMusic, "Nada encontrado", "Adicione músicas à biblioteca e atualize a varredura.")
                                    } else {
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                                            items(sortedFilterGroups, key = { it }) { group ->
                                                MusicGroupCard(
                                                    title = group.substringAfterLast('/'),
                                                    subtitle = if (musicFilter == "Por pasta") group else "Categoria",
                                                    count = filterGroups[group].orEmpty().size,
                                                    icon = if (musicFilter == "Por pasta") Icons.Default.Folder else Icons.Default.Category,
                                                    onClick = { selectedFilterGroup = group }
                                                )
                                            }
                                        }
                                    }
                                } else {
                                when (musicSection) {
                                    "Músicas" -> AudioList(
                                        filtered, currentAudio, favoriteUris,
                                        { playAudio(it, filtered) }, ::toggleFavorite,
                                        selectedUris = selectedContentUris,
                                        onToggleSelection = ::toggleContentSelection,
                                        playing = playing,
                                        onRequestPermission = {
                                            if (audioPermission) folderPicker.launch(selectedTreeUri)
                                            else requestMissingPermissions()
                                        },
                                        emptyActionLabel = if (audioPermission) "Selecionar pasta de músicas" else "Permitir acesso às músicas"
                                    )
                                    "Recentemente adicionadas" -> {
                                        val recentlyAdded = remember(filtered) { MusicLibraryPolicy.recentlyAdded(filtered, { it.dateAddedEpochSeconds }, { it.title }) }
                                        if (recentlyAdded.isEmpty()) {
                                            EmptyPanel(
                                                Icons.Default.History,
                                                "Nenhuma música recente",
                                                "As músicas que você baixar ou adicionar aparecerão aqui, da mais nova para a mais antiga."
                                            )
                                        } else {
                                            AudioList(
                                                recentlyAdded,
                                                currentAudio,
                                                favoriteUris,
                                                { playAudio(it, recentlyAdded) },
                                                ::toggleFavorite,
                                                selectedUris = selectedContentUris,
                                                onToggleSelection = ::toggleContentSelection,
                                                playing = playing
                                            )
                                        }
                                    }
                                    "Mix inteligente" -> {
                                        val smartGroups = remember(filtered) { MusicGenreClassifier.tracksByGenre(filtered) }
                                        val selectedGenreTracks = selectedSmartGenre?.let { smartGroups[it].orEmpty() }
                                        if (selectedSmartGenre != null) {
                                            val smartQueue = remember(selectedSmartGenre, catalog.audio, playCounts, favoriteUris, selectedGenreTracks) { when (selectedSmartGenre) {
                                                "__mix__" -> catalog.audio.sortedWith(
                                                    compareByDescending<AudioTrack> { playCounts[it.uri.toString()] ?: 0 }
                                                        .thenByDescending { it.uri.toString() in favoriteUris }
                                                ).take(60)
                                                "__favorites__" -> catalog.audio.filter { it.uri.toString() in favoriteUris }
                                                "__top__" -> catalog.audio.sortedByDescending { playCounts[it.uri.toString()] ?: 0 }
                                                    .filter { (playCounts[it.uri.toString()] ?: 0) > 0 }.take(60)
                                                "__discover__" -> catalog.audio.filter { (playCounts[it.uri.toString()] ?: 0) == 0 }
                                                    .sortedByDescending { it.dateAddedEpochSeconds }.take(60)
                                                else -> selectedGenreTracks.orEmpty()
                                            } }
                                            val smartTitle = when (selectedSmartGenre) {
                                                "__mix__" -> "Mix para você"
                                                "__favorites__" -> "Suas favoritas"
                                                "__top__" -> "Mais reproduzidas"
                                                "__discover__" -> "Novas descobertas"
                                                else -> selectedSmartGenre!!
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { selectedSmartGenre = null }) {
                                                    Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft)
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(smartTitle, color = Color.White, fontWeight = FontWeight.Bold)
                                                    Text("${smartQueue.size} faixas • mix atualizado automaticamente", color = TextMuted, fontSize = 11.sp)
                                                }
                                            }
                                            AudioList(
                                                smartQueue, currentAudio, favoriteUris,
                                                { playAudio(it, smartQueue) }, ::toggleFavorite,
                                                selectedUris = selectedContentUris, onToggleSelection = ::toggleContentSelection, playing = playing
                                            )
                                        } else {
                                            data class SmartMix(val id: String, val title: String, val subtitle: String, val icon: ImageVector)
                                            val mixes = listOf(
                                                SmartMix("__mix__", "Mix para você", "Suas favoritas e seu histórico", Icons.Default.AutoAwesome),
                                                SmartMix("__top__", "Mais reproduzidas", "Faixas que você mais escuta", Icons.Default.Equalizer),
                                                SmartMix("__favorites__", "Suas favoritas", "Sua coleção marcada com coração", Icons.Default.Favorite),
                                                SmartMix("__discover__", "Novas descobertas", "Músicas pouco ou nunca reproduzidas", Icons.Default.Explore)
                                            )
                                            val detectedGenres = remember(smartGroups) {
                                                (MusicGenreClassifier.genres.map { it.name } + "Não identificado")
                                                    .filter { smartGroups[it].orEmpty().isNotEmpty() }
                                            }

                                            // Contagens dos mixes calculadas uma vez por mudanca na biblioteca/contagens.
                                            val mixCounts = remember(catalog.audio, playCounts, favoriteUris) {
                                                mapOf(
                                                    "__mix__" to catalog.audio.size,
                                                    "__top__" to playCounts.values.sum(),
                                                    "__favorites__" to favoriteUris.size,
                                                    "__discover__" to catalog.audio.count { (playCounts[it.uri.toString()] ?: 0) == 0 }
                                                )
                                            }
                                            // Keep mixes and genres in one scroll container so the bottom section
                                            // cannot be pushed below the viewport by a nested LazyColumn.
                                            LazyColumn(
                                                modifier = Modifier.fillMaxWidth().weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(9.dp),
                                                contentPadding = PaddingValues(top = 2.dp, bottom = 32.dp)
                                            ) {
                                                item(key = "smart-mixes-title") {
                                                    Text(stringResource(R.string.mixes_title), color = VioletSoft, fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                                }
                                                items(mixes, key = { it.id }) { mix ->
                                                    MusicGroupCard(mix.title, mix.subtitle,
                                                        mixCounts[mix.id] ?: 0, mix.icon
                                                    ) { selectedSmartGenre = mix.id }
                                                }
                                                item(key = "detected-genres-title") {
                                                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                        Text(stringResource(R.string.genres_title), color = VioletSoft, fontSize = 11.sp,
                                                            fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                                                        Text(stringResource(R.string.mixes_sub),
                                                            color = TextMuted, fontSize = 11.sp)
                                                    }
                                                }
                                                items(detectedGenres, key = { "genre:$it" }) { genreName ->
                                                    val genre = MusicGenreClassifier.genres.firstOrNull { it.name == genreName }
                                                        ?: MusicGenreClassifier.Genre("Não identificado", "🎧", "Gênero ainda não reconhecido")
                                                    SmartGenreCard(genre, smartGroups[genreName].orEmpty().size) {
                                                        selectedSmartGenre = genreName
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    "Playlists" -> {
                                        val selectedDevicePlaylist = catalog.playlists.firstOrNull { it.id == selectedDevicePlaylistId }
                                        val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }
                                        if (selectedDevicePlaylist != null) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { selectedDevicePlaylistId = null }) { Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft) }
                                                Column(Modifier.weight(1f)) {
                                                    Text(selectedDevicePlaylist.name, color = Color.White, fontWeight = FontWeight.Bold)
                                                    Text("${selectedDevicePlaylist.tracks.size} faixas • ${selectedDevicePlaylist.sourceLabel}", color = TextMuted, fontSize = 11.sp)
                                                }
                                            }
                                            AudioList(selectedDevicePlaylist.tracks, currentAudio, favoriteUris, { playAudio(it, selectedDevicePlaylist.tracks) }, ::toggleFavorite, selectedUris = selectedContentUris, onToggleSelection = ::toggleContentSelection, playing = playing)
                                        } else if (selectedPlaylist != null) {
                                            val tracks = remember(selectedPlaylist, catalog.audio) {
                                                selectedPlaylist.trackUris.mapNotNull { uri ->
                                                    catalog.audio.firstOrNull { it.uri.toString() == uri }
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { selectedPlaylistId = null }) {
                                                    Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft)
                                                }
                                                Column(Modifier.weight(1f)) {
                                                    Text(selectedPlaylist.name, color = Color.White, fontWeight = FontWeight.Bold)
                                                    Text("${tracks.size} faixas", color = TextMuted, fontSize = 11.sp)
                                                }
                                                IconButton(onClick = { shareTargetPlaylist = buildSharedPlaylist(selectedPlaylist) }) {
                                                    Icon(Icons.Default.Share, stringResource(R.string.share_playlist), tint = Cyan)
                                                }
                                            }
                                            AudioList(tracks, currentAudio, favoriteUris, { playAudio(it, tracks) }, ::toggleFavorite, selectedUris = selectedContentUris, onToggleSelection = ::toggleContentSelection, playing = playing)
                                            val pendingTracks = remember(selectedPlaylist) {
                                                selectedPlaylist.tracks.filter { it.uri.isBlank() }
                                            }
                                            if (pendingTracks.isNotEmpty()) {
                                                Text(stringResource(R.string.share_pending_title), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp))
                                                pendingTracks.forEach { pending ->
                                                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                        Icon(Icons.Default.Download, stringResource(R.string.share_pending_title), tint = TextMuted)
                                                        Column(Modifier.weight(1f).padding(start = 8.dp)) {
                                                            Text(pending.title.ifBlank { "Sem título" }, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            Text(
                                                                if (pending.downloadUrl.isBlank()) "${pending.artist} • ${getString(R.string.share_pending_no_link)}" else "${pending.artist} • ${getString(R.string.share_pending_queued)}",
                                                                color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Text(stringResource(R.string.playlists_title), color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                                OutlinedButton(onClick = { importPastedText = ""; importError = null; showImportPlaylist = true }) {
                                                    Icon(Icons.Default.Download, stringResource(R.string.share_import_playlist))
                                                    Text(stringResource(R.string.share_import_playlist))
                                                }
                                                FilledTonalButton(onClick = { newPlaylistName = ""; trackToAdd = null; showCreatePlaylist = true }) {
                                                    Icon(Icons.Default.Add, "Adicionar")
                                                    Text(stringResource(R.string.dialog_create))
                                                }
                                            }
                                            val devicePlaylists = catalog.playlists
                                            if (devicePlaylists.isNotEmpty()) {
                                                Text(stringResource(R.string.playlists_auto), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                LazyColumn(modifier = Modifier.heightIn(max = 250.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    items(devicePlaylists, key = { it.id }) { item ->
                                                        PlaylistCard(item.name, item.tracks.size) { selectedDevicePlaylistId = item.id }
                                                    }
                                                }
                                            }
                                            Text(stringResource(R.string.playlists_created), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            if (playlists.isEmpty() && devicePlaylists.isEmpty()) {
                                                EmptyPanel(Icons.Default.QueueMusic, "Nenhuma playlist encontrada", "O Gaplin procura M3U, M3U8, PLS e WPL nas pastas autorizadas e nas playlists indexadas pelo Android.")
                                            }
                                            val playlistCounts = remember(playlists, catalog.audio) {
                                                playlists.associate { item ->
                                                    item.id to item.trackUris.count { uri -> catalog.audio.any { it.uri.toString() == uri } }
                                                }
                                            }
                                            if (playlists.isNotEmpty()) {
                                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                                                    items(playlists, key = { it.id }) { item ->
                                                        PlaylistCard(item.name, playlistCounts[item.id] ?: 0) { selectedPlaylistId = item.id }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    else -> {
                                        if (selectedMusicGroup != null) {
                                            val tracks = groupedTracks[selectedMusicGroup].orEmpty()
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(onClick = { selectedMusicGroup = null }) {
                                                    Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft)
                                                }
                                                Text(selectedMusicGroup!!, color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                            AudioList(tracks, currentAudio, favoriteUris, { playAudio(it, tracks) }, ::toggleFavorite, playing = playing)
                                        } else if (groupedTracks.isEmpty()) {
                                            EmptyPanel(Icons.Default.LibraryMusic, "Nada encontrado", "Adicione músicas à biblioteca e atualize a varredura.")
                                        } else {
                                            val sortedGroups = remember(groupedTracks) { groupedTracks.keys.sortedBy { it.lowercase() } }
                                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                                                items(sortedGroups, key = { it }) { group ->
                                                    MusicGroupCard(
                                                        title = group.substringAfterLast('/'),
                                                        subtitle = group.takeIf { musicSection == "Pastas" } ?: musicSection,
                                                        count = groupedTracks[group].orEmpty().size,
                                                        icon = when (musicSection) {
                                                            "Pastas" -> Icons.Default.Folder
                                                            "Artistas" -> Icons.Default.Person
                                                            else -> Icons.Default.Album
                                                        },
                                                        onClick = { selectedMusicGroup = group }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                }
                            }
                            AppTab.FAVORITES -> {
                                ScreenHeading(stringResource(R.string.favorites_title), "${favoriteUris.size} músicas salvas")
                                val favorites = remember(catalog.audio, favoriteUris) { catalog.audio.filter { it.uri.toString() in favoriteUris } }
                                if (favorites.isEmpty()) EmptyPanel(
                                    Icons.Default.FavoriteBorder, stringResource(R.string.favorites_empty_title),
                                    stringResource(R.string.favorites_empty_sub)
                                ) else AudioList(favorites, currentAudio, favoriteUris, { playAudio(it, favorites) }, ::toggleFavorite, selectedUris = selectedContentUris, onToggleSelection = ::toggleContentSelection, playing = playing)
                            }
                            AppTab.FILES -> {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(stringResource(R.string.files_title), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                        Text("${catalog.folders.size} pastas indexadas", color = TextMuted, fontSize = 12.sp)
                                    }
                                    OutlinedButton(onClick = { folderPicker.launch(selectedTreeUri) }) {
                                        Icon(Icons.Default.CreateNewFolder, "Adicionar pasta", modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text(stringResource(R.string.files_add_folder), fontSize = 11.sp)
                                    }
                                }
                                if (selectedTreeUri != null) {
                                    TextButton(onClick = {
                                        try {
                                            contentResolver.releasePersistableUriPermission(
                                                selectedTreeUri!!,
                                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                                                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                            )
                                        } catch (_: SecurityException) { }
                                        selectedTreeUri = null
                                        getSharedPreferences("gaplin_music", MODE_PRIVATE).edit().remove("media_tree_uri").apply()
                                        scanLibrary(forceRefresh = true)
                                    }) { Text(stringResource(R.string.files_remove_folder), color = VioletSoft, fontSize = 11.sp) }
                                }
                                SearchBox(search) { search = it }
                                val folders = remember(catalog.folders, search) { catalog.folders.filter { it.contains(search, true) } }
                                val folderCounts = remember(catalog.audio, catalog.videos, folders) {
                                    folders.associateWith { folder ->
                                        catalog.audio.count { it.folderPath == folder } +
                                            catalog.videos.count { it.folderPath == folder }
                                    }
                                }
                                if (selectedFolder == null) {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                                        items(folders, key = { it }) { folder ->
                                            FolderCard(
                                                path = folder,
                                                count = folderCounts[folder] ?: 0,
                                                onClick = { selectedFolder = folder }
                                            )
                                        }
                                        if (folders.isEmpty()) item {
                                            EmptyPanel(Icons.Default.FolderOff, "Nenhuma pasta de mídia", "Adicione arquivos de áudio ou vídeo e atualize a biblioteca.")
                                        }
                                    }
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { selectedFolder = null }) { Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft) }
                                        Column(Modifier.weight(1f)) {
                                            Text(selectedFolder!!.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(selectedFolder!!, color = TextMuted, fontSize = 11.sp)
                                        }
                                    }
                                    val folderAudio = remember(catalog.audio, selectedFolder) { catalog.audio.filter { it.folderPath == selectedFolder } }
                                    val folderVideos = remember(catalog.videos, selectedFolder) { catalog.videos.filter { it.folderPath == selectedFolder } }
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                                        if (folderAudio.isNotEmpty()) item { Text(stringResource(R.string.section_music), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        items(folderAudio, key = { it.uri.toString() }) { track ->
                                            AudioRow(
                                                track = track,
                                                current = currentAudio,
                                                favorite = track.uri.toString() in favoriteUris,
                                                selected = track.uri.toString() in selectedContentUris,
                                                onPlay = { if (selectedContentUris.isEmpty()) playAudio(track, folderAudio) else toggleContentSelection(track.uri.toString()) },
                                                onFavorite = { toggleFavorite(track) },
                                                onLongPress = { toggleContentSelection(track.uri.toString()) },
                                                onSelect = { toggleContentSelection(track.uri.toString()) },
                                                playing = playing
                                            )
                                        }
                                        if (folderVideos.isNotEmpty()) item { Text(stringResource(R.string.section_videos), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        items(folderVideos, key = { it.uri.toString() }) { video ->
                                            VideoRow(video, selected = video.uri.toString() in selectedContentUris, onToggleSelection = { toggleContentSelection(video.uri.toString()) }) { if (selectedContentUris.isEmpty()) playVideo(video) else toggleContentSelection(video.uri.toString()) }
                                        }
                                    }
                                }
                            }
                            AppTab.MORE -> MoreScreen(
                                onHome = { activeTab = AppTab.HOME },
                                onFolders = { activeTab = AppTab.FILES },
                                onFavorites = { activeTab = AppTab.FAVORITES },
                                onPlaylists = {
                                    activeTab = AppTab.MUSIC
                                    musicSection = "Playlists"
                                    musicFilter = "Todas"
                                    selectedFilterGroup = null
                                    selectedPlaylistId = null
                                    selectedDevicePlaylistId = null
                                },
                                onManager = {
                                    startActivity(Intent(this@MainActivity, FileManagerActivity::class.java))
                                },
                                onAbout = { activeTab = AppTab.ABOUT }
                            )
                            AppTab.ABOUT -> AboutScreen(onBack = { activeTab = AppTab.MORE })
                            AppTab.EXPLORE -> ExploreScreen(
                                query = exploreQuery,
                                onQueryChange = { exploreQuery = it },
                                catalog = catalog,
                                currentAudio = currentAudio,
                                favoriteUris = favoriteUris,
                                onPlayAudio = { playAudio(it, catalog.audio) },
                                onPlayVideo = ::playVideo,
                                onToggleFavorite = ::toggleFavorite,
                                onOpenDownloads = { openTab(AppTab.DOWNLOADS) }
                            )
                            AppTab.PROFILE -> ProfileScreen(
                                catalog = catalog,
                                playlists = playlists,
                                favoriteCount = favoriteUris.size,
                                onSettings = { openTab(AppTab.SETTINGS) },
                                onAbout = { openTab(AppTab.ABOUT) },
                                onFavorites = { openTab(AppTab.FAVORITES) },
                                onDownloads = { openTab(AppTab.DOWNLOADS) }
                            )
                            // Rádio Online (1.4.45, bloco 3): tela real com busca,
                            // top Brasil e favoritas.
                            AppTab.RADIO -> RadioScreen(
                                query = radioQuery,
                                onQueryChange = { radioQuery = it },
                                stations = radioStations,
                                favorites = radioFavorites,
                                isLoading = radioLoading,
                                errorMessage = radioError,
                                source = radioSource,
                                favoriteUrls = radioFavorites.map { it.streamUrl }.toSet(),
                                currentStreamUrl = currentAudio?.uri?.toString()
                                    ?.takeIf { it == currentRadioStation?.streamUrl },
                                playing = playing,
                                onPlay = ::playRadio,
                                onToggleFavorite = { libraryViewModel.toggleRadioFavorite(it) },
                                onRetry = { scope.launch { loadRadioTop() } },
                                onBack = { activeTab = AppTab.HOME }
                            )
                            // Canais de TV com Xtream Codes (1.4.45, bloco 4):
                            // formulário de conexão + canais ao vivo e VOD do
                            // painel do usuário, no player de vídeo existente.
                            AppTab.TV -> TvScreen(
                                connected = tvConnected,
                                serverInput = tvServerInput,
                                onServerInputChange = { tvServerInput = it },
                                usernameInput = tvUserInput,
                                onUsernameInputChange = { tvUserInput = it },
                                passwordInput = tvPasswordInput,
                                onPasswordInputChange = { tvPasswordInput = it },
                                savedHostLabel = xtreamCredentials?.hostLabel.orEmpty(),
                                isConnecting = tvConnecting,
                                isLoading = tvLoading,
                                errorMessage = tvError,
                                accountStatus = tvAccountStatus,
                                mode = tvMode,
                                onModeChange = { tvMode = it },
                                liveCategories = tvLiveCategories,
                                selectedLiveCategoryId = tvSelectedLiveCategory,
                                liveStreams = tvLiveStreams,
                                vodCategories = tvVodCategories,
                                selectedVodCategoryId = tvSelectedVodCategory,
                                vodStreams = tvVodStreams,
                                query = tvQuery,
                                onQueryChange = { tvQuery = it },
                                currentLiveStreamId = tvCurrentLiveStreamId,
                                currentVodStreamId = tvCurrentVodStreamId,
                                playing = playing,
                                nowPlayingEpg = tvNowPlayingEpg,
                                liveEpg = tvLiveEpg,
                                onRequestLiveEpg = ::requestLiveEpg,
                                onConnect = { connectXtream() },
                                onDisconnect = { disconnectXtream() },
                                onSelectLiveCategory = { categoryId ->
                                    scope.launch {
                                        xtreamCredentials?.let { loadXtreamLiveStreams(it, categoryId) }
                                    }
                                },
                                onSelectVodCategory = { categoryId ->
                                    scope.launch {
                                        xtreamCredentials?.let { loadXtreamVodStreams(it, categoryId) }
                                    }
                                },
                                onPlayLive = ::playXtreamLive,
                                onPlayVod = ::playXtreamVod,
                                onRetry = {
                                    scope.launch {
                                        xtreamCredentials?.let { loadXtreamCatalog(it) }
                                    }
                                },
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.SETTINGS -> SoonScreen(
                                title = "Configurações",
                                message = "A tela de configurações do Gaplin ainda está sendo preparada e chega em uma próxima atualização.",
                                icon = Icons.Default.Settings,
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.PREMIUM -> SoonScreen(
                                title = "Seja Premium",
                                message = "O Premium do Gaplin está chegando, com recursos exclusivos para quem apoia o app. Avisaremos por aqui quando estiver disponível.",
                                icon = Icons.Default.Diamond,
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.INVITE -> SoonScreen(
                                title = "Convidar Amigos",
                                message = "Convide seus amigos para conhecer o Gaplin Music. O convite direto pelo app está chegando.",
                                icon = Icons.Default.GroupAdd,
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.COUPONS -> SoonScreen(
                                title = "Cupons e Ofertas",
                                message = "Cupons e ofertas exclusivas estão chegando ao Gaplin. Fique de olho nas próximas atualizações.",
                                icon = Icons.Default.CardGiftcard,
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.HELP -> SoonScreen(
                                title = "Ajuda e Suporte",
                                message = "A central de ajuda está chegando. Enquanto isso, consulte a tela Sobre o App para ver a versão e a política de privacidade.",
                                icon = Icons.Default.HelpOutline,
                                onBack = { activeTab = AppTab.HOME }
                            )
                            AppTab.DOWNLOADS -> DownloadsScreen(
                                onLibraryRefresh = { scanLibrary(forceRefresh = true) },
                                onPlayDownloaded = { media ->
                                    if (media.audioOnly) {
                                        scope.launch {
                                            val catalogTrack = withContext(Dispatchers.IO) {
                                                MediaCatalog.scan(
                                                    context = this@MainActivity,
                                                    includeAudio = false,
                                                    includeVideo = false
                                                ).audio.firstOrNull { it.uri == media.uri }
                                            }
                                            val track = catalogTrack ?: AudioTrack(
                                                title = media.title,
                                                artist = "Artista desconhecido",
                                                uri = media.uri,
                                                folderPath = "Downloads/Gaplin Music",
                                                durationMs = 0L,
                                                mimeType = media.mimeType
                                            )
                                            playAudio(track, listOf(track))
                                        }
                                    } else {
                                        val video = VideoEntry(
                                            title = media.title,
                                            uri = media.uri,
                                            folderPath = "Downloads/Gaplin Music",
                                            folderName = "Gaplin Music",
                                            durationMs = 0L,
                                            sizeBytes = 0L,
                                            season = null,
                                            episode = null,
                                            mimeType = media.mimeType
                                        )
                                        playVideo(video)
                                    }
                                }
                            )
                            AppTab.VIDEOS -> {
                                ScreenHeading(stringResource(R.string.videos_title), "${catalog.videos.size} vídeos encontrados")
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            startActivity(
                                                Intent(this@MainActivity, FileManagerActivity::class.java)
                                                    .putExtra("initial_filter", ManagerFilter.VIDEO.name)
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 16.dp)
                                    ) {
                                        Icon(Icons.Default.FolderOpen, "Pasta", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.dialog_select_delete), fontSize = 11.sp)
                                    }
                                }
                                if (catalog.videoPlaylists.isNotEmpty() && selectedSeries == null) {
                                    Text(stringResource(R.string.section_video_playlists), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(catalog.videoPlaylists, key = { "video-playlist:${it.id}" }) { playlist ->
                                            PlaylistCard(playlist.name, playlist.videos.size, "vídeos") {
                                                playlist.videos.firstOrNull()?.let { playVideo(it, playlist.videos) }
                                            }
                                        }
                                    }
                                }
                                SearchBox(search) { search = it }
                                val filtered = remember(catalog.videos, search) {
                                    catalog.videos.filter {
                                        it.title.contains(search, true) || it.seriesName.contains(search, true) ||
                                            it.folderName.contains(search, true)
                                    }
                                }
                                val episodeItems = remember(filtered) { filtered.filter { it.season != null && it.episode != null } }
                                val movieItems = remember(filtered) { filtered.filter { it.season == null || it.episode == null } }
                                val grouped = remember(episodeItems) { episodeItems.groupBy { it.seriesName }.toSortedMap(String.CASE_INSENSITIVE_ORDER) }
                                if (selectedSeries != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { selectedSeries = null }) {
                                            Icon(Icons.Default.ArrowBack, "Voltar", tint = VioletSoft)
                                        }
                                        Text(selectedSeries!!, color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                    val episodes = remember(catalog.videos, selectedSeries) {
                                        catalog.videos.filter { it.seriesName == selectedSeries }
                                            .sortedWith(compareBy<VideoEntry> { it.season ?: 0 }.thenBy { it.episode ?: 0 }.thenBy { it.title })
                                    }
                                    val seasons = remember(episodes) { episodes.groupBy { it.season ?: 1 }.toSortedMap() }
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        seasons.forEach { (season, seasonEpisodes) ->
                                            item(key = "season:$season") {
                                                Text("TEMPORADA $season", color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            items(seasonEpisodes, key = { it.uri.toString() }) { video ->
                                                VideoRow(video, selected = video.uri.toString() in selectedContentUris, onToggleSelection = { toggleContentSelection(video.uri.toString()) }) { if (selectedContentUris.isEmpty()) playVideo(video) else toggleContentSelection(video.uri.toString()) }
                                            }
                                        }
                                    }
                                } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
                                    if (filtered.isNotEmpty()) {
                                        if (movieItems.isNotEmpty()) {
                                            item { Text(stringResource(R.string.section_movies), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                            items(movieItems, key = { "movie:${it.uri}" }) { video ->
                                                VideoRow(video, onPlay = { playVideo(video) })
                                            }
                                        }
                                        if (grouped.isNotEmpty()) {
                                            item { Text(stringResource(R.string.section_series), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                            items(grouped.keys.toList(), key = { "series:$it" }) { series ->
                                                SeriesCard(series, grouped[series].orEmpty(), onClick = { selectedSeries = series })
                                            }
                                        }
                                        if (movieItems.isEmpty() && grouped.isEmpty()) item {
                                            EmptyPanel(Icons.Default.VideoLibrary, "Nenhum vídeo compatível", "Verifique o formato e as permissões de acesso.")
                                        }
                                    } else item {
                                        EmptyPanel(
                                            Icons.Default.VideoLibrary, "Sua biblioteca de vídeos",
                                            "Vídeos locais compatíveis aparecerão aqui. Séries com nomes S01E01 serão agrupadas automaticamente."
                                        )
                                    }
                                }
                            }
                                }
                            }

                        }

                        val remoteSessionItem = if (playerReady) {
                            player.currentMediaItem?.takeIf { it.mediaId.startsWith("remote:") }
                        } else null
                        if (remoteSessionItem != null && activeTab != AppTab.DOWNLOADS) {
                            RemoteSessionMiniBar(
                                title = remoteSessionItem.mediaMetadata.title?.toString().orEmpty().ifBlank { "Conteúdo online" },
                                playing = playing,
                                onToggle = { if (player.isPlaying) player.pause() else player.play() },
                                onOpenDownloads = { activeTab = AppTab.DOWNLOADS },
                                onDismiss = {
                                    player.stop()
                                    player.clearMediaItems()
                                    playing = false
                                }
                            )
                        }

                        if (currentVideo != null && showPlayer && !showFullscreenVideo && playerReady) {
                            VideoPlaybackPanel(
                                player = player,
                                title = currentVideo!!.title,
                                onClose = { player.pause(); showPlayer = false; currentVideo = null; videoMode = false },
                                onFullscreen = {
                                    previousVideoOrientation = requestedOrientation
                                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    showFullscreenVideo = true
                                }
                            )
                        } else if (currentAudio != null && playerReady) {
                            MiniPlayer(
                                track = currentAudio!!,
                                playing = playing,
                                positionMs = miniPlayerPosition,
                                durationMs = miniPlayerDuration,
                                onToggle = { if (player.isPlaying) player.pause() else player.play() },
                                onPrevious = { if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem() },
                                onNext = { if (player.hasNextMediaItem()) player.seekToNextMediaItem() },
                                onOpen = { showMusicPlayer = true }
                            )
                            if (showMusicPlayer && currentAudio != null) {
                                NowPlayingDialog(
                                    player = player,
                                    track = currentAudio!!,
                                    queue = playbackQueue.ifEmpty { catalog.audio },
                                    favorite = run {
                                        val radio = currentRadioStation?.takeIf { it.streamUrl == currentAudio!!.uri.toString() }
                                        if (radio != null) radio.streamUrl in radioFavorites.map { it.streamUrl }
                                        else currentAudio!!.uri.toString() in favoriteUris
                                    },
                                    onFavorite = {
                                        val radio = currentRadioStation?.takeIf { it.streamUrl == currentAudio!!.uri.toString() }
                                        if (radio != null) libraryViewModel.toggleRadioFavorite(radio)
                                        else toggleFavorite(currentAudio!!)
                                    },
                                    onAddToPlaylist = { trackToAdd = currentAudio; showPlaylistPicker = true },
                                    onStartTimer = ::startSleepTimer,
                                    onCancelTimer = ::cancelSleepTimer,
                                    onDismiss = { showMusicPlayer = false },
                                    audioSessionId = playbackAudioSessionId,
                                    spectrumPermissionGranted = spectrumPermissionGranted,
                                    equalizer = equalizerSnapshot,
                                    onRequestSpectrumPermission = ::requestSpectrumPermission,
                                    onEqualizerEnabled = { enabled ->
                                        equalizerSnapshot = AudioEqualizerController.setEnabled(enabled)
                                    },
                                    onEqualizerPreset = { preset ->
                                        equalizerSnapshot = AudioEqualizerController.applyPreset(preset)
                                    },
                                    onEqualizerBandChange = { index, level ->
                                        equalizerSnapshot = AudioEqualizerController.setBandLevel(index, level)
                                    }
                                )
                            }
                        }
                        if (showPlaylistPicker && trackToAdd != null) {
                            AlertDialog(
                                onDismissRequest = { showPlaylistPicker = false; trackToAdd = null },
                                title = { Text(stringResource(R.string.dialog_add_to_playlist)) },
                                text = {
                                    if (playlists.isEmpty()) {
                                        Text(stringResource(R.string.dialog_no_playlists))
                                    } else {
                                        Column {
                                            playlists.forEach { playlist ->
                                                TextButton(
                                                    onClick = {
                                                        addTrackToPlaylist(playlist.id, trackToAdd!!)
                                                        showPlaylistPicker = false
                                                        trackToAdd = null
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(playlist.name, modifier = Modifier.weight(1f))
                                                    Text("${playlist.trackUris.size} faixas", color = TextMuted, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showPlaylistPicker = false
                                        newPlaylistName = ""
                                        showCreatePlaylist = true
                                    }) { Text(stringResource(R.string.dialog_new_playlist)) }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showPlaylistPicker = false; trackToAdd = null }) { Text(stringResource(R.string.dialog_close)) }
                                }
                            )
                        }

                        if (showCreatePlaylist) {
                            AlertDialog(
                                onDismissRequest = { showCreatePlaylist = false; trackToAdd = null },
                                title = { Text(stringResource(R.string.dialog_create_playlist)) },
                                text = {
                                    OutlinedTextField(
                                        value = newPlaylistName,
                                        onValueChange = { newPlaylistName = it.take(40) },
                                        label = { Text(stringResource(R.string.dialog_playlist_name)) },
                                        singleLine = true
                                    )
                                },
                                confirmButton = {
                                    TextButton(
                                        enabled = newPlaylistName.isNotBlank(),
                                        onClick = {
                                            createPlaylist(newPlaylistName, trackToAdd)
                                            newPlaylistName = ""
                                            trackToAdd = null
                                            showCreatePlaylist = false
                                        }
                                    ) { Text(stringResource(R.string.dialog_create)) }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showCreatePlaylist = false; trackToAdd = null }) { Text(stringResource(R.string.dialog_cancel)) }
                                }
                            )
                        }

                        if (shareTargetPlaylist != null) {
                            SharePlaylistDialog(
                                shared = shareTargetPlaylist!!,
                                onShare = {
                                    shareTargetPlaylist?.let { sharePlaylistIntent(shareContext, it) }
                                },
                                onCopyCode = {
                                    shareTargetPlaylist?.let {
                                        copyToClipboard(shareContext, "Código da playlist", it.toShareCode())
                                        scope.launch { snackbarHostState.showSnackbar("Código copiado.") }
                                    }
                                },
                                onCopyJson = {
                                    shareTargetPlaylist?.let {
                                        copyToClipboard(shareContext, "JSON da playlist", it.toJsonString())
                                        scope.launch { snackbarHostState.showSnackbar("JSON copiado.") }
                                    }
                                },
                                onDismiss = { shareTargetPlaylist = null }
                            )
                        }

                        if (showImportPlaylist) {
                            ImportPlaylistDialog(
                                text = importPastedText,
                                onTextChange = { importPastedText = it },
                                error = importError,
                                onPaste = {
                                    val clipboard = shareContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val pasted = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                    if (pasted.isNotBlank()) { importPastedText = pasted; importError = null }
                                },
                                onPickFile = { sharedPlaylistFilePicker.launch("application/json") },
                                onImport = { handleSharedPlaylistImport(importPastedText) },
                                onDismiss = { showImportPlaylist = false; importError = null }
                            )
                        }

                        if (importReport != null) {
                            ImportResultDialog(
                                report = importReport!!,
                                onOpenDownloads = { importReport = null; openTab(AppTab.DOWNLOADS) },
                                onOpenPlaylist = {
                                    importReport = null
                                    importedPlaylistId?.let { selectedPlaylistId = it }
                                    activeTab = AppTab.MUSIC
                                    musicSection = "Playlists"
                                },
                                onDismiss = { importReport = null }
                            )
                        }

                        if (showFullscreenVideo && currentVideo != null && playerReady) {
                            Dialog(
                                onDismissRequest = {
                                    showFullscreenVideo = false
                                    fullscreenVideoLandscape = false
                                    requestedOrientation = previousVideoOrientation
                                },
                                properties = DialogProperties(
                                    usePlatformDefaultWidth = false,
                                    decorFitsSystemWindows = false
                                )
                            ) {
                                val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
                                SideEffect {
                                    dialogWindow?.let { window ->
                                        WindowCompat.setDecorFitsSystemWindows(window, false)
                                        WindowInsetsControllerCompat(window, window.decorView)
                                            .hide(WindowInsetsCompat.Type.systemBars())
                                    }
                                }
                                DisposableEffect(dialogWindow) {
                                    onDispose {
                                        dialogWindow?.let { window ->
                                            WindowInsetsControllerCompat(window, window.decorView)
                                                .show(WindowInsetsCompat.Type.systemBars())
                                        }
                                    }
                                }
                                Box(Modifier.fillMaxSize().background(Color.Black)) {
                                    AndroidView(
                                        factory = { context ->
                                            (android.view.LayoutInflater.from(context)
                                                .inflate(R.layout.gaplin_video_player, null, false) as PlayerView).apply {
                                                player = this@MainActivity.player
                                                styleVideoPlayerAurora(this)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                        update = { styleVideoPlayerAurora(it); it.player = this@MainActivity.player }
                                    )
                                    Row(
                                        modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
                                            .gaplinGlass(RoundedCornerShape(50)),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                fullscreenVideoLandscape = !fullscreenVideoLandscape
                                                requestedOrientation = if (isTvDevice || fullscreenVideoLandscape) {
                                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                                } else {
                                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                                }
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.ScreenRotation,
                                                if (fullscreenVideoLandscape) "Voltar para vertical" else "Girar para horizontal",
                                                tint = Color.White
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                showFullscreenVideo = false
                                                fullscreenVideoLandscape = false
                                                requestedOrientation = previousVideoOrientation
                                            }
                                        ) {
                                            Icon(Icons.Default.Close, "Sair da tela cheia", tint = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
                }
            }
        }
    }

    private fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = lifecycleScope.launch {
            delay(minutes.coerceIn(1, 240) * 60_000L)
            if (playerReady) player.pause()
            sleepTimerJob = null
        }
    }

    private fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
    }

    private fun connectPlaybackController() {
        val token = SessionToken(this, ComponentName(this, com.gaplin.music.playback.PlaybackService::class.java))
        val extrasListener = object : MediaController.Listener {
            override fun onExtrasChanged(controller: MediaController, extras: Bundle) {
                val sessionId = extras.getInt(PlaybackSessionKeys.AUDIO_SESSION_ID, 0)
                if (sessionId > 0) {
                    playbackAudioSessionId = sessionId
                }
            }
        }
        val future = MediaController.Builder(this, token)
            .setListener(extrasListener)
            .buildAsync()
        controllerFuture = future
        future.addListener({
            if (isDestroyed) return@addListener
            try {
                player = future.get()
                playbackAudioSessionId = player.sessionExtras
                    .getInt(PlaybackSessionKeys.AUDIO_SESSION_ID, 0)
                playerReady = true
            } catch (_: Exception) {
                playerReady = false
                controllerFailed = true
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun refreshPermissions() {
        audioPermission = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        spectrumPermissionGranted =
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        videoPermission = if (Build.VERSION.SDK_INT >= 34) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
        } else if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun requestMissingPermissions() {
        val permissions = buildList {
            when {
                Build.VERSION.SDK_INT >= 34 -> {
                    if (!audioPermission) add(Manifest.permission.READ_MEDIA_AUDIO)
                    if (!videoPermission) {
                        add(Manifest.permission.READ_MEDIA_VIDEO)
                        add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                    }
                }
                Build.VERSION.SDK_INT >= 33 -> {
                    if (!audioPermission) add(Manifest.permission.READ_MEDIA_AUDIO)
                    if (!videoPermission) add(Manifest.permission.READ_MEDIA_VIDEO)
                }
                !audioPermission || !videoPermission -> add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            if (
                Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        if (permissions.isNotEmpty()) permissionLauncher.launch(permissions)
    }



    override fun onResume() {
        super.onResume()
        refreshPermissions()
        mediaRefreshToken += 1
    }

    override fun onDestroy() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        super.onDestroy()
    }
}

@Composable
private fun TopBrand(onMenu: () -> Unit, onSearch: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onMenu, modifier = Modifier.size(42.dp)) {
            Icon(
                Icons.Default.Menu,
                "Abrir menu",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_gaplin_logo),
                contentDescription = "Gaplin Music",
                modifier = Modifier.size(40.dp)
            )
            Column(Modifier.padding(start = 8.dp)) {
                Text(
                    "GAPLIN",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp
                )
                GaplinGradientTitle(
                    "MUSIC",
                    fontSize = 23.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        TopCircleButton(onClick = onSearch, icon = Icons.Default.Search, description = "Buscar")
        Spacer(Modifier.width(8.dp))
        TopCircleButton(onClick = onSettings, icon = Icons.Default.Settings, description = "Configurações")
    }
}

/** Botão circular escuro com borda sutil (referência: lupa e engrenagem do topo). */
@Composable
private fun TopCircleButton(
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String
) {
    Box(
        Modifier.size(42.dp).clip(CircleShape)
            .background(SurfaceDark)
            .border(1.dp, GaplinPalette.Outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun MoreScreen(
    onHome: () -> Unit,
    onFolders: () -> Unit,
    onFavorites: () -> Unit,
    onPlaylists: () -> Unit,
    onManager: () -> Unit,
    onAbout: () -> Unit
) {
    // A lista rola: sem rolagem, os últimos itens (Sobre e licenças) ficavam
    // cortados na parte inferior, atrás do mini player.
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = 10.dp, bottom = 16.dp)
    ) {
        ScreenHeading(stringResource(R.string.more_title), stringResource(R.string.more_subtitle))
        MoreOptionCard(stringResource(R.string.more_home), stringResource(R.string.more_home_sub), Icons.Default.Home, onHome)
        MoreOptionCard(stringResource(R.string.more_folders), stringResource(R.string.more_folders_sub), Icons.Default.FolderOpen, onFolders)
        MoreOptionCard(stringResource(R.string.more_favorites), stringResource(R.string.more_favorites_sub), Icons.Default.Favorite, onFavorites)
        MoreOptionCard(stringResource(R.string.more_playlists), stringResource(R.string.more_playlists_sub), Icons.Default.QueueMusic, onPlaylists)
        MoreOptionCard(
            stringResource(R.string.more_manager),
            stringResource(R.string.more_manager_sub),
            Icons.Default.FolderOpen,
            onManager
        )
        MoreOptionCard(stringResource(R.string.more_about), stringResource(R.string.more_about_sub), Icons.Default.Info, onAbout)
        Spacer(Modifier.height(20.dp))
        Spacer(Modifier.height(10.dp))
        GaplinEyebrow("Gaplin Music")
        Text(stringResource(R.string.more_slogan), color = TextMuted, fontSize = 12.sp)
        Text(stringResource(R.string.more_version, "1.4.42"), color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun MoreOptionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(GaplinCorners.Card)
            .background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Card)
            .clickable(onClick = onClick).padding(15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(46.dp).clip(GaplinCorners.Control)
                .background(Violet.copy(alpha = .16f))
                .border(1.dp, Violet.copy(alpha = .22f), GaplinCorners.Control),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = VioletSoft, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextMuted, fontSize = 11.sp)
        }
        Icon(Icons.Default.ChevronRight, "Abrir", tint = TextMuted)
    }
}

/** URL da política de privacidade (placeholder: o arquivo PRIVACY.md ainda
 *  precisa ser criado na branch — ver relatório da 1.4.42, Lote 1, item 5). */
private const val PRIVACY_POLICY_URL =
    "https://github.com/gabriellunadev-cell/gaplin-music/blob/release/1.4.40-background-playback-queue/PRIVACY.md"

/** Avisos de terceiros do motor de downloads — cópia integral de
 *  yt-dlp-runtime/THIRD-PARTY-NOTICES.txt (o arquivo pede inclusão numa
 *  tela "Open Source Licenses" ou "About"). */
private const val THIRD_PARTY_NOTICES = """================================================================================
THIRD-PARTY NOTICES — yt-dlp-android (Free)
--------------------------------------------------------------------------------
YT-DLP-EJS
--------------------------------------------------------------------------------
Copyright (c) yt-dlp contributors.
Licensed under the Unlicense.
Repository: https://github.com/yt-dlp/ejs
Package version bundled: 0.8.0

--------------------------------------------------------------------------------
QUICKJS-NG
--------------------------------------------------------------------------------
Copyright (c) 2017-2026 Fabrice Bellard
Copyright (c) 2017-2024 Charlie Gordon
Copyright (c) 2023-2026 Ben Noordhuis
Copyright (c) 2023-2026 Saúl Ibarra Corretgé
Licensed under the MIT License. The full license is available at:
https://github.com/quickjs-ng/quickjs/blob/v0.17.0/LICENSE
Runtime version bundled: v0.17.0, compiled for Android arm64-v8a and x86_64.

--------------------------------------------------------------------------------
FFMPEG
--------------------------------------------------------------------------------
Copyright (c) 2000-2025 the FFmpeg developers.
Bundled version: n7.1.1, built for Android arm64-v8a and x86_64.
This build enables GPL components and is distributed under GNU GPL version 3.
The complete license is included at licenses/FFmpeg-COPYING.GPLv3.
Source: https://github.com/FFmpeg/FFmpeg/tree/n7.1.1

--------------------------------------------------------------------------------
LAME MP3 ENCODER
--------------------------------------------------------------------------------
Copyright (c) 1999-2023 The LAME project.
Bundled version: 3.100, statically linked as libmp3lame.
Licensed under GNU Library General Public License version 2.
The complete license is included at licenses/LAME-COPYING.LGPLv2.
Source: https://sourceforge.net/projects/lame/files/lame/3.100/

================================================================================
Include this file in your application's "Open Source Licenses" or "About"
screen, or bundle it as an asset accessible to the user.

--------------------------------------------------------------------------------
YT-DLP
--------------------------------------------------------------------------------
Copyright (c) 2021-2026 yt-dlp contributors.
Licensed under the Unlicense (public domain dedication).
Repository: https://github.com/yt-dlp/yt-dlp

--------------------------------------------------------------------------------
CHAQUOPY
--------------------------------------------------------------------------------
Copyright (c) 2017-2026 Chaquo Ltd.
Licensed under the MIT License.
Repository: https://github.com/chaquo/chaquopy

--------------------------------------------------------------------------------
PYTHON
--------------------------------------------------------------------------------
Copyright (c) 2001-2026 Python Software Foundation.
Licensed under the PSF License (BSD-like, permissive).

--------------------------------------------------------------------------------
TERMS OF SERVICE NOTICE
--------------------------------------------------------------------------------
This library provides the technical capability to download media from
internet services. The developer integrating this library is solely
responsible for ensuring that their application's use complies with the
Terms of Service of any third-party platform accessed, applicable
copyright law, and any other relevant regulations.

Jokobee provides the tool. Lawful use is your responsibility.

--------------------------------------------------------------------------------
Build scripts and packaging: copyright (c) 2026 Jokobee (www.jokobee.com)
================================================================================
"""

@Composable
private fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
            Text(stringResource(R.string.about_title), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                .background(GaplinGradients.heroCard())
                .border(1.dp, Color(0xFF344766), GaplinCorners.CardLarge)
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_gaplin_logo),
                    contentDescription = "Gaplin Music",
                    modifier = Modifier.size(72.dp)
                )
                GaplinGradientTitle("Gaplin Music", fontSize = 22.sp)
                Text(stringResource(R.string.more_version, "1.4.42"), color = TextMuted, fontSize = 12.sp)
                Text(stringResource(R.string.more_slogan), color = TextMuted, fontSize = 12.sp)
            }
        }
        Text(stringResource(R.string.about_privacy), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.about_privacy_note), color = TextMuted, fontSize = 12.sp)
        OutlinedButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
        }) {
            Icon(Icons.Default.OpenInBrowser, "Abrir política de privacidade", modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.about_privacy), fontSize = 12.sp)
        }
        Text(stringResource(R.string.about_licenses_title), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.about_gpl_note), color = TextMuted, fontSize = 12.sp)
        Box(
            Modifier.fillMaxWidth().clip(GaplinCorners.Card)
                .background(SurfaceDark)
                .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Card)
                .padding(14.dp)
        ) {
            Text(THIRD_PARTY_NOTICES, color = TextMuted, fontSize = 11.sp)
        }
    }
}


/** Menu lateral conforme a referência: logo GAPLIN/MUSIC em gradiente, cartão
 *  do usuário, 17 itens na ordem da referência e cartão Premium dourado no rodapé. */
@Composable
private fun GaplinDrawerContent(
    activeTab: AppTab,
    musicSection: String,
    onNavigate: (AppTab, String?) -> Unit,
    onExit: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = Color(0xFF070B1E),
        drawerContentColor = GaplinPalette.TextPrimary
    ) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1B2C66).copy(alpha = .55f),
                            Color.Transparent,
                            Color.Transparent,
                            Color(0xFF16265C).copy(alpha = .45f)
                        )
                    )
                )
                .padding(vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF111329))
                        .border(1.dp, Color(0xFF51318A), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_gaplin_logo),
                        contentDescription = "Gaplin Music",
                        modifier = Modifier.size(36.dp)
                    )
                }
                Column(Modifier.weight(1f).padding(start = 11.dp)) {
                    Text(
                        "GAPLIN",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.6.sp
                    )
                    GaplinGradientTitle(
                        "MUSIC",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 26.sp
                    )
                    Text(
                        stringResource(R.string.brand_tagline),
                        color = TextMuted,
                        fontSize = 11.sp,
                        letterSpacing = .45.sp
                    )
                }
            }
            // Cartão do usuário: avatar em gradiente aurora, saudação e seta para o Perfil.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF101A33))
                    .border(1.dp, Color(0xFF22345C), RoundedCornerShape(18.dp))
                    .clickable { onNavigate(AppTab.PROFILE, null) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape)
                        .background(Brush.linearGradient(GaplinGradients.Aurora)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, "Perfil", tint = Color.White, modifier = Modifier.size(28.dp))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Olá, Usuário!", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Seja bem-vindo(a)", color = TextMuted, fontSize = 12.sp)
                }
                Icon(Icons.Default.ChevronRight, "Abrir perfil", tint = TextMuted, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.height(6.dp))
            DrawerItem("Início", Icons.Default.Home, activeTab == AppTab.HOME) { onNavigate(AppTab.HOME, null) }
            DrawerItem("Explorar", Icons.Default.Search, activeTab == AppTab.EXPLORE) { onNavigate(AppTab.EXPLORE, null) }
            DrawerItem("Playlists", Icons.Default.MusicNote, activeTab == AppTab.MUSIC && musicSection == "Playlists") { onNavigate(AppTab.MUSIC, "Playlists") }
            DrawerItem("Favoritos", Icons.Default.Star, activeTab == AppTab.FAVORITES) { onNavigate(AppTab.FAVORITES, null) }
            DrawerItem("Histórico", Icons.Default.History, activeTab == AppTab.MUSIC && musicSection == "Recentemente adicionadas") { onNavigate(AppTab.MUSIC, "Recentemente adicionadas") }
            DrawerItem("Downloads", Icons.Default.Download, activeTab == AppTab.DOWNLOADS) { onNavigate(AppTab.DOWNLOADS, null) }
            DrawerItem("Minha Biblioteca", Icons.Default.LibraryMusic, activeTab == AppTab.MUSIC && musicSection == "Músicas") { onNavigate(AppTab.MUSIC, "Músicas") }
            DrawerItem("Rádio Online", Icons.Default.Equalizer, activeTab == AppTab.RADIO) { onNavigate(AppTab.RADIO, null) }
            DrawerItem("Canais de TV", Icons.Default.LiveTv, activeTab == AppTab.TV) { onNavigate(AppTab.TV, null) }
            DrawerItem("Vídeos", Icons.Default.OndemandVideo, activeTab == AppTab.VIDEOS) { onNavigate(AppTab.VIDEOS, null) }
            DrawerItem("Seja Premium", CrownIcon, activeTab == AppTab.PREMIUM, badge = "VIP") { onNavigate(AppTab.PREMIUM, null) }
            DrawerItem("Convidar Amigos", Icons.Default.CardGiftcard, activeTab == AppTab.INVITE) { onNavigate(AppTab.INVITE, null) }
            DrawerItem("Cupons e Ofertas", Icons.Default.LocalOffer, activeTab == AppTab.COUPONS) { onNavigate(AppTab.COUPONS, null) }
            DrawerItem("Configurações", Icons.Default.Settings, activeTab == AppTab.SETTINGS) { onNavigate(AppTab.SETTINGS, null) }
            DrawerItem("Ajuda e Suporte", Icons.Default.HelpOutline, activeTab == AppTab.HELP) { onNavigate(AppTab.HELP, null) }
            DrawerItem("Sobre o App", Icons.Default.Info, activeTab == AppTab.ABOUT) { onNavigate(AppTab.ABOUT, null) }
            HorizontalDivider(color = GaplinPalette.OutlineSoft, modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))
            DrawerItem("Sair", Icons.Default.Logout, false, onClick = onExit)
            // Cartão Premium dourado no rodapé do drawer.
            Spacer(Modifier.height(18.dp))
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A2B0A), Color(0xFF241A05))))
                    .border(1.dp, Color(0xFF8A6D1B), RoundedCornerShape(20.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(CrownIcon, "Premium", tint = Color(0xFFFFC531), modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Seja Premium", color = Color(0xFFFFC531), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Desfrute de uma experiência sem anúncios!",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(Color(0xFFFFC531))
                        .clickable { onNavigate(AppTab.PREMIUM, null) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saiba Mais", color = Color(0xFF1A1405), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Icon(Icons.Default.ChevronRight, null, tint = Color(0xFF1A1405), modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Item do drawer: ativo vira pílula larga em gradiente roxo/violeta com texto
 *  e ícone brancos; inativo é texto cinza-claro sem fundo. `badge` é o selo
 *  (ex.: "VIP") à direita do texto. */
@Composable
private fun DrawerItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    badge: String? = null,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (selected) Modifier.background(
                    Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFA855F7)))
                ) else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = if (selected) Color.White else Color(0xFFC7CFE0), modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            color = if (selected) Color.White else Color(0xFFC7CFE0),
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(Color(0xFF7C3AED))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Tela simples "em breve": explica que o recurso está chegando, sem fingir função. */
@Composable
private fun SoonScreen(
    title: String,
    message: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onBack: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White) }
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                .background(GaplinGradients.heroCard())
                .border(1.dp, Color(0xFF344766), GaplinCorners.CardLarge)
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape)
                        .background(Violet.copy(alpha = .16f))
                        .border(1.dp, Violet.copy(alpha = .3f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, title, tint = VioletSoft, modifier = Modifier.size(34.dp))
                }
                GaplinGradientTitle(title, fontSize = 22.sp)
                Text("EM BREVE", color = Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                Text(message, color = TextMuted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
            }
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
            Text("Voltar ao início")
        }
    }
}

/** Explorar: busca na biblioteca local (músicas e vídeos) + atalho para buscar e baixar. */
@Composable
private fun ExploreScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    catalog: MediaSnapshot,
    currentAudio: AudioTrack?,
    favoriteUris: Set<String>,
    onPlayAudio: (AudioTrack) -> Unit,
    onPlayVideo: (VideoEntry) -> Unit,
    onToggleFavorite: (AudioTrack) -> Unit,
    onOpenDownloads: () -> Unit
) {
    val audioResults = remember(catalog.audio, query) {
        if (query.isBlank()) emptyList() else catalog.audio.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
    }
    val videoResults = remember(catalog.videos, query) {
        if (query.isBlank()) emptyList() else catalog.videos.filter {
            it.title.contains(query, true) || it.seriesName.contains(query, true) || it.folderName.contains(query, true)
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeading("Explorar", "Busque na sua biblioteca ou descubra para baixar")
        SearchBox(query, onQueryChange)
        if (query.isBlank()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MoreOptionCard(
                    "Buscar e baixar",
                    "Pesquise no YouTube e salve músicas e vídeos na biblioteca.",
                    Icons.Default.Download,
                    onOpenDownloads
                )
                EmptyPanel(
                    Icons.Default.Search,
                    "O que você quer ouvir hoje?",
                    "Digite o nome de uma música, artista ou álbum da sua biblioteca — ou toque em \"Buscar e baixar\" para encontrar conteúdo novo."
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                if (audioResults.isNotEmpty()) {
                    item { Text("MÚSICAS", color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    items(audioResults, key = { it.uri.toString() }) { track ->
                        AudioRow(track, currentAudio, track.uri.toString() in favoriteUris, false, { onPlayAudio(track) }, { onToggleFavorite(track) }, {}, {})
                    }
                }
                if (videoResults.isNotEmpty()) {
                    item { Text("VÍDEOS", color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    items(videoResults, key = { it.uri.toString() }) { video ->
                        VideoRow(video) { onPlayVideo(video) }
                    }
                }
                if (audioResults.isEmpty() && videoResults.isEmpty()) {
                    item {
                        EmptyPanel(
                            Icons.Default.SearchOff,
                            "Nada por aqui",
                            "Nenhuma música ou vídeo da biblioteca corresponde a \"$query\". Tente outro termo ou busque para baixar."
                        )
                    }
                }
            }
        }
    }
}

/** Perfil: dados da biblioteca local do usuário, sem conta externa. */
@Composable
private fun ProfileScreen(
    catalog: MediaSnapshot,
    playlists: List<LocalPlaylist>,
    favoriteCount: Int,
    onSettings: () -> Unit,
    onAbout: () -> Unit,
    onFavorites: () -> Unit,
    onDownloads: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(top = 10.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeading("Perfil", "Sua conta local no Gaplin")
        Box(
            Modifier.fillMaxWidth().clip(GaplinCorners.CardLarge)
                .background(GaplinGradients.heroCard())
                .border(1.dp, Color(0xFF344766), GaplinCorners.CardLarge)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape)
                        .background(Brush.linearGradient(GaplinGradients.Aurora)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, "Usuário", tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Column(Modifier.padding(start = 14.dp)) {
                    Text("Usuário", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("Conta local — sem login ou senha", color = TextMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    GaplinStatusPill("Gaplin Music", GaplinPalette.Secondary)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            StatCard("MÚSICAS", catalog.audio.size.toString(), Icons.Default.MusicNote, Modifier.weight(1f))
            StatCard("PLAYLISTS", playlists.size.toString(), Icons.Default.QueueMusic, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            StatCard("FAVORITOS", favoriteCount.toString(), Icons.Default.Favorite, Modifier.weight(1f))
            StatCard("VÍDEOS", catalog.videos.size.toString(), Icons.Default.Movie, Modifier.weight(1f))
        }
        MoreOptionCard("Favoritos", "Suas músicas salvas", Icons.Default.Favorite, onFavorites)
        MoreOptionCard("Downloads", "Buscar e gerenciar downloads", Icons.Default.Download, onDownloads)
        MoreOptionCard("Configurações", "Preferências do aplicativo", Icons.Default.Settings, onSettings)
        MoreOptionCard("Sobre o App", "Versão, privacidade e licenças", Icons.Default.Info, onAbout)
    }
}

@Composable
private fun HomeScreen(
    catalog: MediaSnapshot,
    currentAudio: AudioTrack?,
    currentVideo: VideoEntry?,
    playing: Boolean,
    playCounts: Map<String, Int>,
    playlists: List<LocalPlaylist>,
    favoriteUris: Set<String>,
    onMusic: () -> Unit,
    onVideos: () -> Unit,
    onFiles: () -> Unit,
    onExplore: () -> Unit,
    onDownloads: () -> Unit,
    onMore: () -> Unit,
    onPlaylists: () -> Unit,
    onPlayAudio: (AudioTrack) -> Unit,
    onToggleFavorite: (AudioTrack) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onRefresh: () -> Unit
) {
    // Tudo vem da biblioteca local e dos downloads do usuário: nada de
    // catálogo externo inventado.
    val trending = remember(catalog.audio, playCounts) {
        catalog.audio.sortedByDescending { playCounts[it.uri.toString()] ?: 0 }.take(8)
    }
    val newest = remember(catalog.audio) {
        catalog.audio.sortedByDescending { it.dateAddedEpochSeconds }.take(6)
    }
    val libraryEmpty = catalog.audio.isEmpty() && catalog.videos.isEmpty()
    // Carrossel do hero (referência): 2 slides, troca sozinho a cada ~5 s;
    // as bolinhas abaixo também trocam o slide.
    var heroPage by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(5000)
            heroPage = (heroPage + 1) % 2
        }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(13.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
        item {
            Box(
                Modifier.fillMaxWidth().height(244.dp).clip(GaplinCorners.CardLarge)
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF0A2A7A), Color(0xFF2A1B8F), Color(0xFF6D28D9))
                        )
                    )
                    .border(1.dp, Color(0xFF3B5B9E), GaplinCorners.CardLarge)
            ) {
                // Brilho aurora + silhueta de fones à direita (sem imagem externa).
                Box(
                    Modifier.align(Alignment.TopEnd).size(190.dp)
                        .background(Brush.radialGradient(listOf(GaplinPalette.AuroraCyan.copy(alpha = .38f), Color.Transparent)))
                )
                Box(
                    Modifier.align(Alignment.BottomEnd).size(170.dp)
                        .background(Brush.radialGradient(listOf(GaplinPalette.AuroraPink.copy(alpha = .30f), Color.Transparent)))
                )
                Icon(
                    Icons.Default.Headphones,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = .16f),
                    modifier = Modifier.align(Alignment.CenterEnd).size(168.dp).padding(end = 6.dp)
                )
                AnimatedContent(
                    targetState = heroPage,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(450)) +
                            slideInHorizontally(animationSpec = tween(450)) { width -> width / 5 }) togetherWith
                            (fadeOut(animationSpec = tween(450)) +
                                slideOutHorizontally(animationSpec = tween(450)) { width -> -width / 5 })
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "heroCarousel"
                ) { page ->
                    Column(
                        Modifier.fillMaxSize().padding(start = 20.dp, end = 88.dp, top = 20.dp, bottom = 34.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            stringResource(R.string.home_hero_line1),
                            color = Color.White,
                            fontSize = 27.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (page == 0) {
                            Text(
                                stringResource(R.string.home_hero_slide1_line2),
                                color = GaplinPalette.AuroraCyan,
                                fontSize = 27.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                stringResource(R.string.home_hero_slide1_sub),
                                color = Color(0xFFD7DEEC),
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        } else {
                            GaplinGradientTitle(
                                stringResource(R.string.home_hero_slide2_line2),
                                fontSize = 27.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                stringResource(R.string.home_hero_slide2_sub),
                                color = Color(0xFFD7DEEC),
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF7C3AED))))
                                .clickable(onClick = onExplore)
                                .padding(horizontal = 16.dp, vertical = 11.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.PlayArrow, "Explorar", tint = Color.White, modifier = Modifier.size(18.dp))
                                Text(
                                    stringResource(R.string.home_explore_now),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                Icon(Icons.Default.ChevronRight, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(2) { index ->
                        Box(
                            Modifier
                                .then(if (index == heroPage) Modifier.size(22.dp, 7.dp) else Modifier.size(7.dp))
                                .clip(RoundedCornerShape(50))
                                .background(if (index == heroPage) GaplinPalette.AuroraCyan else Color(0xFF5B6B8C))
                                .clickable { heroPage = index }
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeShortcut("Músicas", Icons.Default.MusicNote, true, onMusic)
                HomeShortcut("Vídeos", Icons.Default.Movie, false, onVideos)
                HomeShortcut("Downloads", Icons.Default.Download, false, onDownloads)
                HomeShortcut("Mais", Icons.Default.MoreHoriz, false, onMore)
            }
        }
        if (libraryEmpty) {
            item {
                EmptyPanel(
                    Icons.Default.LibraryMusic,
                    stringResource(R.string.home_empty_title),
                    stringResource(R.string.home_empty_sub)
                )
            }
        } else {
            if (trending.isNotEmpty()) {
                item {
                    HomeSectionHeader(stringResource(R.string.home_trending), onSeeMore = onMusic)
                }
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(trending, key = { "trending:${it.uri}" }) { track ->
                            TrackCard(track, playCounts[track.uri.toString()] ?: 0) { onPlayAudio(track) }
                        }
                    }
                }
            }
            item {
                HomeSectionHeader(stringResource(R.string.home_featured_playlists), onSeeMore = onPlaylists)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (playlists.isNotEmpty()) {
                        items(playlists.size, key = { "featured:${playlists[it].id}" }) { index ->
                            val playlist = playlists[index]
                            FeaturedPlaylistCard(
                                name = playlist.name,
                                subtitle = "${playlist.trackUris.size} músicas",
                                colors = FeaturedPlaylistColors[index % FeaturedPlaylistColors.size],
                                icon = FeaturedPlaylistIcons[index % FeaturedPlaylistIcons.size]
                            ) { onOpenPlaylist(playlist.id) }
                        }
                    } else {
                        items(FeaturedHighlights, key = { "highlight:${it.name}" }) { highlight ->
                            FeaturedPlaylistCard(
                                name = highlight.name,
                                subtitle = highlight.subtitle,
                                colors = highlight.colors,
                                icon = highlight.icon
                            ) { onMusic() }
                        }
                    }
                }
            }
            item {
                HomeSectionHeader(stringResource(R.string.home_new_releases), onSeeMore = onMusic)
            }
            items(newest, key = { "new:${it.uri}" }) { track ->
                AudioRow(
                    track = track,
                    current = currentAudio,
                    favorite = track.uri.toString() in favoriteUris,
                    selected = false,
                    onPlay = { onPlayAudio(track) },
                    onFavorite = { onToggleFavorite(track) },
                    onLongPress = {},
                    onSelect = {},
                    playing = playing
                )
            }
        }
    }
}

@Composable
private fun HomeSectionHeader(title: String, onSeeMore: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(4.dp))
                .background(GaplinPalette.AuroraCyan)
        )
        Text(
            title,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 10.dp)
        )
        Spacer(Modifier.weight(1f))
        if (onSeeMore != null) {
            Row(Modifier.clickable(onClick = onSeeMore), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_see_more),
                    color = GaplinPalette.AuroraCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Default.ChevronRight, "Ver mais", tint = GaplinPalette.AuroraCyan, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun HomeShortcut(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .then(
                if (active) Modifier.background(Brush.linearGradient(listOf(Color(0xFF8B3DFF), Color(0xFF6D28D9))))
                else Modifier.background(SurfaceDark).border(1.dp, GaplinPalette.OutlineSoft, RoundedCornerShape(50))
            )
            .clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, label, tint = if (active) Color.White else Color(0xFFB9C4D8), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            color = if (active) Color.White else Color(0xFFB9C4D8),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TrackCard(track: AudioTrack, playCount: Int, onPlay: () -> Unit) {
    Box(
        Modifier.width(150.dp).height(196.dp).clip(GaplinCorners.Card)
            .clickable(onClick = onPlay)
    ) {
        TrackArtwork(track, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .78f))
                )
            )
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, end = 52.dp, bottom = 12.dp)) {
            Text(
                track.artist,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.album.ifBlank { if (playCount > 0) "$playCount reproduções" else "Em alta" },
                color = Color.White.copy(alpha = .75f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(10.dp).size(38.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF8B3DFF))))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, "Reproduzir", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

private data class FeaturedHighlight(
    val name: String,
    val subtitle: String,
    val colors: List<Color>,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

/** Cartões de destaque da referência, usados quando o usuário ainda não
 *  tem playlists: roxo (Top 100 Brasil), verde (Hits do Momento) e
 *  rosa/vermelho (Funk Brasileiro). */
private val FeaturedHighlights = listOf(
    FeaturedHighlight("Top 100 Brasil", "As mais ouvidas do país", listOf(Color(0xFF7C3AED), Color(0xFF4C1D95)), Icons.Default.Star),
    FeaturedHighlight("Hits do Momento", "Os sucessos do momento", listOf(Color(0xFF22C55E), Color(0xFF15803D)), Icons.Default.MusicNote),
    FeaturedHighlight("Funk Brasileiro", "O melhor do funk", listOf(Color(0xFFEC4899), Color(0xFFDC2626)), Icons.Default.Whatshot)
)
private val FeaturedPlaylistColors = FeaturedHighlights.map { it.colors }
private val FeaturedPlaylistIcons = listOf(Icons.Default.Star, Icons.Default.MusicNote, Icons.Default.Whatshot)

/** Cartão quadrado de playlist em destaque (referência): gradiente colorido,
 *  ícone grande e nome em negrito embaixo. */
@Composable
private fun FeaturedPlaylistCard(
    name: String,
    subtitle: String,
    colors: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Box(
        Modifier.size(148.dp).clip(GaplinCorners.Card)
            .background(Brush.linearGradient(colors))
            .border(1.dp, Color.White.copy(alpha = .12f), GaplinCorners.Card)
            .clickable(onClick = onClick)
    ) {
        Icon(icon, name, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(48.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(
                name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                lineHeight = 18.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                color = Color.White.copy(alpha = .85f),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(GaplinCorners.Control)
            .background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier.size(31.dp).clip(GaplinCorners.Small).background(Violet.copy(alpha = .14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = VioletSoft, modifier = Modifier.size(17.dp))
        }
        Text(value, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(label, color = TextMuted, fontSize = 11.sp, letterSpacing = .8.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ScreenHeading(title: String, subtitle: String) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.width(3.dp).height(32.dp).clip(RoundedCornerShape(4.dp))
                .background(Brush.verticalGradient(listOf(Violet, Cyan)))
        )
        Column(Modifier.padding(start = 11.dp)) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.25).sp)
            Text(subtitle, color = TextMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun SearchBox(value: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier.fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(SurfaceDark)
            .border(1.dp, GaplinPalette.Outline, shape)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            placeholder = { Text(stringResource(R.string.home_search_hint), color = TextMuted) },
            leadingIcon = { Icon(Icons.Default.Search, "Buscar", tint = VioletSoft) },
            singleLine = true,
            shape = shape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Violet,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = VioletSoft
            )
        )
    }
}

@Composable
private fun AudioList(
    tracks: List<AudioTrack>,
    current: AudioTrack?,
    favorites: Set<String>,
    onPlay: (AudioTrack) -> Unit,
    onFavorite: (AudioTrack) -> Unit,
    onRequestPermission: (() -> Unit)? = null,
    emptyActionLabel: String = "Permitir acesso às músicas",
    selectedUris: Set<String> = emptySet(),
    onToggleSelection: (String) -> Unit = {},
    playing: Boolean = false
) {
    if (tracks.isEmpty()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            EmptyPanel(
                Icons.Default.MusicOff,
                "Nenhuma música encontrada",
                if (onRequestPermission != null) "Permita o acesso aos arquivos de áudio e atualize a biblioteca."
                else "Adicione músicas à biblioteca ou selecione uma pasta para pesquisar."
            )
            if (onRequestPermission != null) {
                FilledTonalButton(onClick = onRequestPermission) {
                    Icon(Icons.Default.FolderOpen, "Pasta")
                    Spacer(Modifier.width(7.dp))
                    Text(emptyActionLabel)
                }
            }
        }
    } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
            items(tracks, key = { it.uri.toString() }) { track ->
                AudioRow(track, current, track.uri.toString() in favorites, track.uri.toString() in selectedUris, { if (selectedUris.isEmpty()) onPlay(track) else onToggleSelection(track.uri.toString()) }, { onFavorite(track) }, { onToggleSelection(track.uri.toString()) }, { onToggleSelection(track.uri.toString()) }, playing)
            }
        }
    }
}

@Composable
private fun AudioRow(
    track: AudioTrack,
    current: AudioTrack?,
    favorite: Boolean,
    selected: Boolean,
    onPlay: () -> Unit,
    onFavorite: (() -> Unit)?,
    onLongPress: () -> Unit,
    onSelect: () -> Unit,
    playing: Boolean = false
) {
    val isCurrent = current?.uri == track.uri
    val rowShape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().clip(rowShape)
            .background(if (isCurrent) SurfaceRaised else SurfaceDark)
            .then(
                if (selected) Modifier.border(2.dp, VioletSoft, rowShape)
                else if (isCurrent) Modifier.border(1.5.dp, Brush.linearGradient(listOf(GaplinPalette.AuroraViolet, GaplinPalette.AuroraCyan)), rowShape)
                else Modifier.border(1.dp, GaplinPalette.OutlineSoft, rowShape)
            )
            .combinedClickable(onClick = { if (selected) onSelect() else onPlay() }, onLongClick = onLongPress)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) Icon(Icons.Default.CheckCircle, "Selecionado", tint = VioletSoft, modifier = Modifier.size(22.dp))
        TrackArtwork(track, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isCurrent) EqualizerBars(playing, Modifier.padding(end = 4.dp))
        if (onFavorite != null) {
            IconButton(onClick = onFavorite) {
                Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (favorite) "Remover dos favoritos" else "Adicionar aos favoritos", tint = if (favorite) VioletSoft else TextMuted)
            }
        }
        Box(
            Modifier.size(46.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF2E7CF6), Color(0xFF8B3DFF))))
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, "Reproduzir", tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun VideoRow(video: VideoEntry, selected: Boolean = false, onToggleSelection: () -> Unit = {}, onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .combinedClickable(onClick = { if (selected) onToggleSelection() else onPlay() }, onLongClick = onToggleSelection)
            .border(if (selected) 2.dp else 1.dp, if (selected) VioletSoft else GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) Icon(Icons.Default.CheckCircle, "Selecionado", tint = VioletSoft, modifier = Modifier.size(22.dp))
        VideoArtwork(video, Modifier.size(124.dp, 76.dp).clip(GaplinCorners.Small))
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(video.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.folderName, color = TextMuted, fontSize = 11.sp, maxLines = 1)
            Text(formatDuration(video.durationMs), color = VioletSoft, fontSize = 11.sp)
        }
        Icon(Icons.Default.PlayArrow, "Reproduzir", tint = VioletSoft)
    }
}

private object VideoArtworkCache {
    private val cache = android.util.LruCache<String, ImageBitmap>(32)
    private val attempted = android.util.LruCache<String, Boolean>(128)

    @Synchronized fun get(key: String): ImageBitmap? = cache.get(key)
    @Synchronized fun put(key: String, value: ImageBitmap) { cache.put(key, value) }
    @Synchronized fun wasAttempted(key: String): Boolean = attempted.get(key) == true
    @Synchronized fun markAttempted(key: String) { attempted.put(key, true) }
}

@Composable
private fun VideoArtwork(video: VideoEntry, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cacheKey = remember(video.uri) { video.uri.toString() }
    var artwork by remember(cacheKey) { mutableStateOf(VideoArtworkCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (artwork == null && !VideoArtworkCache.wasAttempted(cacheKey)) {
            artwork = withContext(Dispatchers.IO) {
                val thumbnail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        context.contentResolver.loadThumbnail(
                            video.uri,
                            Size(480, 270),
                            CancellationSignal()
                        )
                    }.getOrNull()
                } else null

                val frame = thumbnail ?: runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, video.uri)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                            retriever.getScaledFrameAtTime(
                                1_000_000L,
                                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                480,
                                270
                            ) ?: retriever.frameAtTime
                        } else {
                            retriever.frameAtTime
                        }
                    } finally {
                        retriever.release()
                    }
                }.getOrNull()

                frame?.asImageBitmap()?.also { VideoArtworkCache.put(cacheKey, it) }
                    .also { VideoArtworkCache.markAttempted(cacheKey) }
            }
        }
    }

    Box(
        modifier.background(
            Brush.linearGradient(listOf(Color(0xFF1B3565), Color(0xFF35205F)))
        ),
        contentAlignment = Alignment.Center
    ) {
        artwork?.let {
            Image(
                bitmap = it,
                contentDescription = "Capa do vídeo: ${video.title}",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } ?: Icon(
            Icons.Default.VideoLibrary,
            contentDescription = null,
            tint = VioletSoft,
            modifier = Modifier.size(30.dp)
        )

        Box(
            Modifier.align(Alignment.Center)
                .size(30.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.48f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Reproduzir vídeo",
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun SeriesCard(name: String, episodes: List<VideoEntry>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .clickable(onClick = onClick).padding(13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        episodes.firstOrNull()?.let { firstEpisode ->
            VideoArtwork(firstEpisode, Modifier.size(76.dp, 58.dp).clip(RoundedCornerShape(11.dp)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("${episodes.size} episódio(s) detectado(s)", color = TextMuted, fontSize = 11.sp)
        }
        Icon(Icons.Default.CollectionsBookmark, "Coleção", tint = VioletSoft)
    }
}

@Composable
private fun MusicGroupCard(
    title: String,
    subtitle: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF38236C), Color(0xFF12345E)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = VioletSoft, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count faixas · $subtitle", color = TextMuted, fontSize = 12.sp, maxLines = 1)
        }
        Icon(Icons.Default.ChevronRight, "Abrir", tint = TextMuted)
    }
}

@Composable
private fun SmartGenreCard(
    genre: MusicGenreClassifier.Genre,
    count: Int,
    onClick: () -> Unit
) {
    val palette = when (genre.name) {
        "Gospel" -> listOf(Color(0xFF34245F), Color(0xFF142C4A))
        "Rock" -> listOf(Color(0xFF49233D), Color(0xFF1B223D))
        "Internacional" -> listOf(Color(0xFF16465B), Color(0xFF20234D))
        "MPB", "Bossa nova" -> listOf(Color(0xFF24544F), Color(0xFF172B45))
        "Pagode", "Samba" -> listOf(Color(0xFF60402A), Color(0xFF282344))
        else -> listOf(Color(0xFF302B61), Color(0xFF142C49))
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(GaplinCorners.Control)
            .background(Brush.linearGradient(palette))
            .border(1.dp, Violet.copy(alpha = .38f), GaplinCorners.Control)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                .background(Color.White.copy(alpha = .09f)),
            contentAlignment = Alignment.Center
        ) {
            Text(genre.emoji, fontSize = 23.sp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(genre.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(genre.description, color = Color(0xFFB8C4DA), fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Text("$count faixas • atualização automática", color = Color(0xFF83D9D0), fontSize = 11.sp)
        }
        Icon(Icons.Default.GraphicEq, "Equalizador", tint = VioletSoft, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(5.dp))
        Icon(Icons.Default.ChevronRight, "Abrir", tint = Color.White.copy(alpha = .75f))
    }
}

@Composable
private fun PlaylistCard(name: String, count: Int, countLabel: String = "músicas", onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF6C247D), Color(0xFF1B3572)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.QueueMusic, "Fila de reprodução", tint = Color.White, modifier = Modifier.size(25.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(name, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text("$count $countLabel", color = TextMuted, fontSize = 11.sp)
        }
        Icon(Icons.Default.ChevronRight, "Abrir", tint = TextMuted)
    }
}

@Composable
private fun FolderCard(path: String, count: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(GaplinCorners.Control).background(SurfaceDark)
            .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Folder, "Pasta", tint = VioletSoft, modifier = Modifier.size(34.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(path.substringAfterLast('/'), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(path, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("$count itens", color = VioletSoft, fontSize = 11.sp)
        Icon(Icons.Default.ChevronRight, "Abrir", tint = TextMuted)
    }
}

@Composable
private fun RemoteSessionMiniBar(
    title: String,
    playing: Boolean,
    onToggle: () -> Unit,
    onOpenDownloads: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceRaised)
            .border(1.dp, GaplinPalette.Outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.PlayCircle, "Reproduzir", tint = Cyan, modifier = Modifier.size(27.dp))
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(stringResource(R.string.background_playback), color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onToggle) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pausar" else "Continuar", tint = VioletSoft)
        }
        IconButton(onClick = onOpenDownloads) {
            Icon(Icons.Default.Download, "Abrir downloads", tint = VioletSoft)
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, "Encerrar reprodução", tint = TextMuted)
        }
    }
}

@Composable
private fun MiniPlayer(
    track: AudioTrack,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit
) {
    // Swipe horizontal troca de faixa (esquerda = próxima, direita = anterior).
    // Não há mais gesto de dispensar: o swipe antigo pausava o player, limpava
    // a fila e anulava a faixa atual.
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        // Blur real no vidro (item 19): uma cópia desfocada e ampliada da capa
        // fica por trás do vidro do mini player — vidro fosco de verdade, sem
        // o custo de capturar a lista rolando por baixo.
        Box(Modifier.fillMaxWidth()) {
            TrackArtwork(
                track,
                Modifier.matchParentSize()
                    .clip(GaplinCorners.Control)
                    .blur(20.dp)
                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f; alpha = 0.6f }
            )
        Row(
            Modifier.fillMaxWidth()
                .pointerInput(track.uri) {
                    var horizontalDrag = 0f
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            horizontalDrag += dragAmount
                            change.consume()
                        },
                        onDragEnd = {
                            if (horizontalDrag <= -85f) onNext()
                            else if (horizontalDrag >= 85f) onPrevious()
                            horizontalDrag = 0f
                        },
                        onDragCancel = { horizontalDrag = 0f }
                    )
                }
                .gaplinGlass(GaplinCorners.Control)
                .border(1.dp, Violet.copy(alpha = 0.45f), GaplinCorners.Control)
                .clickable(onClick = onOpen).padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(track, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EqualizerBars(playing = playing, modifier = Modifier.padding(end = 4.dp))
            IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, "Faixa anterior", tint = Color.White) }
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(Brush.linearGradient(listOf(GaplinPalette.AuroraCyan, GaplinPalette.AuroraViolet)))
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center
            ) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pausar" else "Reproduzir", tint = Color.White, modifier = Modifier.size(24.dp))
            }
            IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, "Próxima faixa", tint = Color.White) }
        }
        }
        Box(
            Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp)
                .clip(RoundedCornerShape(50)).background(SurfaceRaised)
        ) {
            Box(
                Modifier.fillMaxWidth(progress).fillMaxHeight()
                    .background(Brush.horizontalGradient(GaplinGradients.Aurora))
            )
        }
    }
}


/** Equalizador animado do mini player: 4 barras roxas que pulsam enquanto toca. */
@Composable
private fun EqualizerBars(playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    Row(
        modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(0.95f, 0.55f, 0.8f, 0.4f).forEachIndexed { index, target ->
            val animated by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = target,
                animationSpec = infiniteRepeatable(
                    animation = tween(420 + index * 130, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "eq$index"
            )
            Box(
                Modifier.width(3.dp)
                    .height(18.dp * if (playing) animated else 0.3f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GaplinPalette.AuroraViolet)
            )
        }
    }
}

private object TrackArtworkCache {
    private val cache = android.util.LruCache<String, ImageBitmap>(64)
    private val attempted = android.util.LruCache<String, Boolean>(256)
    @Synchronized fun get(key: String): ImageBitmap? = cache.get(key)
    @Synchronized fun put(key: String, value: ImageBitmap) { cache.put(key, value) }
    @Synchronized fun wasAttempted(key: String): Boolean = attempted.get(key) == true
    @Synchronized fun markAttempted(key: String) { attempted.put(key, true) }
}

private object CoverColorsCache {
    private val cache = android.util.LruCache<String, CoverColors>(32)
    @Synchronized fun get(key: String): CoverColors? = cache.get(key)
    @Synchronized fun put(key: String, value: CoverColors) { cache.put(key, value) }
}

/** Cores da capa da faixa atual (item 19), extraídas do bitmap que o
 *  TrackArtwork já carrega para o cache. Enquanto a capa não chega, usa as
 *  cores Aurora padrão; ao trocar de faixa, a transição é animada. */
@Composable
private fun rememberCoverColors(track: AudioTrack): CoverColors {
    val cacheKey = remember(track.uri, track.artworkUri) { "${track.uri}|${track.artworkUri}" }
    var colors by remember(cacheKey) { mutableStateOf(CoverColorsCache.get(cacheKey) ?: CoverColors.defaultAurora()) }
    LaunchedEffect(cacheKey) {
        repeat(25) {
            val bitmap = TrackArtworkCache.get(cacheKey)
            if (bitmap != null) {
                val extracted = withContext(Dispatchers.IO) { extractCoverColors(bitmap) }
                CoverColorsCache.put(cacheKey, extracted)
                colors = extracted
                return@LaunchedEffect
            }
            delay(200)
        }
    }
    return colors
}

private fun decodeArtworkBytes(bytes: ByteArray): android.graphics.Bitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

@Composable
private fun TrackArtwork(track: AudioTrack, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val cacheKey = remember(track.uri, track.artworkUri) { "${track.uri}|${track.artworkUri}" }
    var artwork by remember(cacheKey) { mutableStateOf(TrackArtworkCache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (artwork == null && !TrackArtworkCache.wasAttempted(cacheKey)) {
            artwork = withContext(Dispatchers.IO) {
                val providerBitmap = track.artworkUri?.let { uri ->
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { decodeArtworkBytes(it.readBytes()) }
                    }.getOrNull()
                }
                val embeddedBitmap = if (providerBitmap == null) {
                    runCatching {
                        MediaMetadataRetriever().let { retriever ->
                            try {
                                retriever.setDataSource(context, track.uri)
                                retriever.embeddedPicture?.let(::decodeArtworkBytes)
                            } finally {
                                retriever.release()
                            }
                        }
                    }.getOrNull()
                } else null
                (providerBitmap ?: embeddedBitmap)?.asImageBitmap()?.also {
                    TrackArtworkCache.put(cacheKey, it)
                }.also {
                    TrackArtworkCache.markAttempted(cacheKey)
                }
            }
        }
    }

    if (artwork != null) {
        Image(bitmap = artwork!!, contentDescription = "Capa de ${track.album}", modifier = modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(Brush.linearGradient(listOf(Color(0xFF48248A), Color(0xFF102A58)))), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.GraphicEq, "Equalizador", tint = Color(0xFFD9C4FF), modifier = Modifier.size(25.dp))
        }
    }
}


@Composable
private fun ParticleAudioVisualizer(
    isPlaying: Boolean,
    progress: Float,
    spectrum: List<Float>,
    modifier: Modifier = Modifier
) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "gaplin-neural-spectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = if (isPlaying) 5200 else 11000,
                easing = androidx.compose.animation.core.LinearEasing
            )
        ),
        label = "neural-spectrum-phase"
    )
    val motion = if (isPlaying) 1f else 0.28f
    val hasMeasuredSignal = spectrum.any { it > 0.012f }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val centerY = h * 0.51f
        val columns = 84
        val depthRows = 25
        val p = phase + progress * 5.2f
        val palette = listOf(
            Color(0xFF19DDF5),
            Color(0xFF438BFF),
            Color(0xFF8A62FF),
            Color(0xFFE34AEF),
            Color(0xFFFF62B8)
        )

        fun amplitudeAt(x: Float): Float {
            val coordinate = x.coerceIn(0f, 1f)
            val index = (coordinate * (spectrum.size - 1).coerceAtLeast(0)).toInt()
            val measuredEnergy = spectrum.getOrNull(index)?.coerceIn(0f, 1f) ?: 0f
            val ambientEnergy = 0.16f +
                0.25f * kotlin.math.abs(kotlin.math.sin(p * 0.82f - coordinate * 8.6f)) +
                0.12f * kotlin.math.abs(kotlin.math.cos(p * 0.57f + coordinate * 17f))
            val response = if (hasMeasuredSignal) {
                (kotlin.math.sqrt(measuredEnergy) * 0.78f + measuredEnergy * 0.50f).coerceIn(0f, 1f)
            } else {
                ambientEnergy
            }
            val envelope = kotlin.math.sqrt(
                kotlin.math.sin(Math.PI * coordinate).toFloat().coerceAtLeast(0f)
            )
            val microMotion = 0.94f + 0.06f * kotlin.math.sin(p * 1.35f + coordinate * 11f)
            return (0.10f + response * 0.88f) * envelope * microMotion * motion
        }

        fun colorAt(x: Float): Color {
            val scaled = x.coerceIn(0f, 1f) * (palette.size - 1)
            val index = scaled.toInt().coerceIn(0, palette.lastIndex - 1)
            return androidx.compose.ui.graphics.lerp(
                palette[index],
                palette[index + 1],
                scaled - index
            )
        }

        // Deep radial glow keeps the center luminous without washing out the artwork.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0x66514CFF),
                    Color(0x30302A9A),
                    Color(0x10101945),
                    Color.Transparent
                ),
                center = androidx.compose.ui.geometry.Offset(w * 0.5f, centerY),
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = androidx.compose.ui.geometry.Offset(w * 0.5f, centerY)
        )

        // Layered spectral ribbons create depth and a continuous 3D sound field.
        for (layer in 0 until 5) {
            val layerOffset = (layer - 2f) * h * 0.031f
            val layerAlpha = 0.14f + (4 - layer) * 0.035f
            val path = androidx.compose.ui.graphics.Path()
            for (i in 0..columns) {
                val xFactor = i / columns.toFloat()
                val x = w * (0.035f + xFactor * 0.93f)
                val envelope = amplitudeAt(xFactor)
                val carrier = kotlin.math.sin(xFactor * 12.5f - p * 1.25f + layer * 0.55f)
                val secondary = kotlin.math.cos(xFactor * 25f + p * 0.72f - layer)
                val tertiary = kotlin.math.sin(xFactor * 5.8f + p * 0.62f + layer)
                val displacement = (
                    carrier * 0.19f + secondary * 0.056f + tertiary * 0.032f
                ) * h * envelope
                val y = centerY + layerOffset + displacement
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(palette),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = if (layer == 2) 2.2.dp.toPx() else 1.15.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                ),
                alpha = layerAlpha
            )
        }

        // Perspective particle mesh: denser near the horizon, softer at the edges.
        for (row in 0 until depthRows) {
            val depth = row / (depthRows - 1f)
            val perspective = 0.28f + 0.72f * kotlin.math.sin(Math.PI * depth).toFloat()
            val depthY = (depth - 0.5f) * h * 0.58f
            for (column in 0 until columns) {
                val xFactor = column / (columns - 1f)
                val x = w * (0.035f + xFactor * 0.93f)
                val envelope = amplitudeAt(xFactor)
                val waveA = kotlin.math.sin(xFactor * 13f - p * 1.25f + depth * 4.2f)
                val waveB = kotlin.math.cos(xFactor * 23f + p * 0.78f - depth * 5.4f)
                val crossWave = kotlin.math.sin(depth * 9f + xFactor * 8f - p * 0.55f)
                val displacement = (
                    waveA * 0.21f + waveB * 0.064f + crossWave * 0.042f
                ) * h * envelope
                val y = centerY + depthY + displacement
                val pulse = 0.66f + 0.34f * kotlin.math.sin(p * 1.8f + column * 0.12f + row * 0.19f)
                val edge = kotlin.math.sin(Math.PI * xFactor).toFloat().coerceAtLeast(0f)
                val color = colorAt(xFactor)
                val radius = (0.60f + 1.05f * pulse) * perspective
                val alpha = (0.26f + 0.68f * edge * pulse) *
                    (0.34f + 0.66f * envelope.coerceAtMost(1f))

                if (row % 2 == 0 && column % 2 == 0) {
                    drawCircle(
                        color = color.copy(alpha = alpha * 0.16f),
                        radius = radius * 2.8f,
                        center = androidx.compose.ui.geometry.Offset(x, y)
                    )
                }
                drawCircle(
                    color = color.copy(alpha = alpha),
                    radius = radius,
                    center = androidx.compose.ui.geometry.Offset(x, y)
                )
            }
        }

        // Bright central signal anchors the animation visually.
        val signal = androidx.compose.ui.graphics.Path()
        for (i in 0..columns) {
            val xFactor = i / columns.toFloat()
            val x = w * (0.035f + xFactor * 0.93f)
            val env = amplitudeAt(xFactor)
            val y = centerY + kotlin.math.sin(xFactor * 15f - p * 1.45f) * h * 0.20f * env
            if (i == 0) signal.moveTo(x, y) else signal.lineTo(x, y)
        }
        drawPath(
            signal,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF48E8FF), Color(0xFF8C72FF), Color(0xFFFF6BD6))
            ),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 1.6.dp.toPx(),
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            ),
            alpha = if (isPlaying) 0.92f else 0.48f
        )
    }
}

@Composable
private fun NowPlayingDialog(
    player: Player,
    track: AudioTrack,
    queue: List<AudioTrack>,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onStartTimer: (Int) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
    audioSessionId: Int,
    spectrumPermissionGranted: Boolean,
    equalizer: EqualizerSnapshot,
    onRequestSpectrumPermission: () -> Unit,
    onEqualizerEnabled: (Boolean) -> Unit,
    onEqualizerPreset: (String) -> Unit,
    onEqualizerBandChange: (Int, Float) -> Unit
) {
    var position by remember(track.uri) { mutableStateOf(0L) }
    var duration by remember(track.uri) { mutableStateOf(track.durationMs.coerceAtLeast(0L)) }
    var sliderValue by remember(track.uri) { mutableStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var timerMinutes by remember { mutableStateOf("30") }
    var speed by remember { mutableStateOf(1f) }
    var volume by remember { mutableStateOf(player.volume) }
    var shuffle by remember { mutableStateOf(player.shuffleModeEnabled) }
    var repeatMode by remember { mutableStateOf(player.repeatMode) }
    var spectrumData by remember(track.uri) { mutableStateOf(List(AudioSpectrumCapture.BAND_COUNT) { 0f }) }
    var spectrumCaptureMessage by remember { mutableStateOf<String?>(null) }
    var showSpectrumPermissionInfo by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    // Cor dinâmica da capa (item 19): o fundo do player é tingido com as cores
    // da capa atual, com transição animada ao trocar de faixa.
    val coverColors = rememberCoverColors(track)
    val animatedDominant by animateColorAsState(coverColors.dominant, animationSpec = spring(stiffness = Spring.StiffnessLow), label = "coverDominant")
    val animatedVibrant by animateColorAsState(coverColors.vibrant, animationSpec = spring(stiffness = Spring.StiffnessLow), label = "coverVibrant")
    val animatedDeep by animateColorAsState(coverColors.deep, animationSpec = spring(stiffness = Spring.StiffnessLow), label = "coverDeep")
    val dynamicCoverColors = CoverColors(animatedDominant, animatedVibrant, animatedDeep)
    val spectrumHandler = remember { Handler(Looper.getMainLooper()) }
    val spectrumUpdatePending = remember { AtomicBoolean(false) }

    DisposableEffect(audioSessionId, spectrumPermissionGranted) {
        spectrumData = List(AudioSpectrumCapture.BAND_COUNT) { 0f }
        if (!spectrumPermissionGranted) {
            spectrumCaptureMessage = "Ative a análise de áudio para visualizar as frequências reais."
            onDispose { }
        } else if (audioSessionId <= 0) {
            spectrumCaptureMessage = "Aguardando a sessão de áudio do player."
            onDispose { }
        } else {
            val active = AtomicBoolean(true)
            val capture = AudioSpectrumCapture(audioSessionId) { frame ->
                if (active.get() && spectrumUpdatePending.compareAndSet(false, true)) {
                    val immutableFrame = frame.toList()
                    spectrumHandler.post {
                        spectrumUpdatePending.set(false)
                        if (active.get()) spectrumData = immutableFrame
                    }
                }
            }
            spectrumCaptureMessage = if (capture.isAvailable) null else capture.errorMessage
            onDispose {
                active.set(false)
                capture.close()
                spectrumHandler.removeCallbacksAndMessages(null)
                spectrumUpdatePending.set(false)
            }
        }
    }

    LaunchedEffect(player, track.uri) {
        while (true) {
            if (!scrubbing) {
                position = player.currentPosition.coerceAtLeast(0L)
                duration = player.duration.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(0L)
                sliderValue = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            }
            delay(400)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(GaplinGradients.playerBackgroundFromCover(dynamicCoverColors))
        ) {
            Column(
                Modifier.fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 16.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.KeyboardArrowDown, "Fechar player", tint = Color.White) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.player_now_playing), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(stringResource(R.string.player_app_name), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    }
                    IconButton(onClick = { showEqualizer = true }) {
                        Icon(Icons.Default.Equalizer, "Equalizador de áudio", tint = VioletSoft)
                    }
                    IconButton(onClick = { showQueue = !showQueue }) {
                        Icon(Icons.Default.QueueMusic, "Fila de reprodução", tint = Color.White)
                    }
                }

                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.fillMaxWidth().weight(1f).heightIn(min = 220.dp, max = 370.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Capa desfocada em tela cheia atrás do visualizador (item 19):
                    // o fundo do player vira a própria capa, como no Apple Music.
                    TrackArtwork(
                        track,
                        Modifier.fillMaxSize()
                            .blur(28.dp)
                            .graphicsLayer { scaleX = 1.25f; scaleY = 1.25f; alpha = 0.55f }
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
                    ParticleAudioVisualizer(
                        isPlaying = player.isPlaying,
                        progress = sliderValue,
                        spectrum = spectrumData,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.size(226.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .background(GaplinGradients.auroraBrush())
                            .padding(3.dp)
                    ) {
                        TrackArtwork(
                            track,
                            Modifier.fillMaxSize().clip(RoundedCornerShape(29.dp))
                        )
                    }

                    if (!spectrumPermissionGranted) {
                        TextButton(
                            onClick = { showSpectrumPermissionInfo = true },
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .padding(bottom = 5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color(0xCC111A38))
                        ) {
                            Icon(Icons.Default.GraphicEq, "Equalizador", tint = VioletSoft)
                            Spacer(Modifier.width(7.dp))
                            Text(stringResource(R.string.spectrum_activate), color = Color.White, fontSize = 11.sp, letterSpacing = 1.sp)
                        }
                    } else if (spectrumCaptureMessage != null) {
                        Text(
                            spectrumCaptureMessage!!.uppercase(Locale.getDefault()),
                            color = TextMuted,
                            fontSize = 11.sp,
                            letterSpacing = 1.1.sp,
                            maxLines = 2,
                            modifier = Modifier.align(Alignment.BottomCenter)
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xCC111A38))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                Box(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 38.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            track.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Text(
                            track.artist,
                            color = TextMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Text(
                            track.album,
                            color = VioletSoft,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    IconButton(
                        onClick = onFavorite,
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Icon(
                            if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            if (favorite) "Remover dos favoritos" else "Adicionar aos favoritos",
                            tint = if (favorite) Violet else Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(Modifier.height(7.dp))
                Slider(
                    value = sliderValue,
                    onValueChange = {
                        scrubbing = true
                        sliderValue = it
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) player.seekTo((duration * sliderValue).toLong())
                        scrubbing = false
                    },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Violet,
                        inactiveTrackColor = Color(0xFF48516D)
                    )
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(position), color = TextMuted, fontSize = 11.sp)
                    Text(formatDuration(duration), color = TextMuted, fontSize = 11.sp)
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        shuffle = !shuffle
                        player.shuffleModeEnabled = shuffle
                    }) { Icon(Icons.Default.Shuffle, "Aleatório", tint = if (shuffle) Violet else TextMuted) }
                    IconButton(onClick = {
                        if (player.hasPreviousMediaItem()) player.seekToPreviousMediaItem()
                        else player.seekTo(0L)
                    }) { Icon(Icons.Default.SkipPrevious, "Anterior", tint = Color.White, modifier = Modifier.size(34.dp)) }
                    FilledIconButton(
                        onClick = { if (player.isPlaying) player.pause() else player.play() },
                        modifier = Modifier.size(70.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color(0xFF15102B))
                    ) {
                        Icon(if (player.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, "Reproduzir", modifier = Modifier.size(38.dp))
                    }
                    IconButton(onClick = {
                        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                    }) { Icon(Icons.Default.SkipNext, "Próxima", tint = Color.White, modifier = Modifier.size(34.dp)) }
                    IconButton(onClick = {
                        repeatMode = when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        player.repeatMode = repeatMode
                    }) {
                        Icon(Icons.Default.Repeat, "Repetir", tint = if (repeatMode == Player.REPEAT_MODE_OFF) TextMuted else Violet)
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VolumeDown, "Volume", tint = TextMuted, modifier = Modifier.size(18.dp))
                    Slider(
                        value = volume,
                        onValueChange = {
                            volume = it
                            player.volume = it
                        },
                        valueRange = 0f..1f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Cyan, inactiveTrackColor = Color(0xFF48516D))
                    )
                    Text("${speed}×", color = TextMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp).clickable {
                        speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 2f; 2f -> 0.75f; else -> 1f }
                        player.setPlaybackSpeed(speed)
                    })
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton(onClick = onAddToPlaylist) {
                        Icon(Icons.Default.PlaylistAdd, "Adicionar à playlist", tint = VioletSoft)
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.player_playlist), color = Color.White, fontSize = 11.sp)
                    }
                    TextButton(onClick = { showTimer = true }) {
                        Icon(Icons.Default.Timer, "Temporizador", tint = VioletSoft)
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.player_timer), color = Color.White, fontSize = 11.sp)
                    }
                    TextButton(onClick = { showQueue = !showQueue }) {
                        Icon(Icons.Default.QueueMusic, "Fila de reprodução", tint = VioletSoft)
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.player_queue), color = Color.White, fontSize = 11.sp)
                    }
                }

                if (showQueue) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).clip(RoundedCornerShape(16.dp)).background(SurfaceDark).padding(10.dp)) {
                        Text(stringResource(R.string.player_queue_title), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        LazyColumn {
                            items(queue, key = { it.uri.toString() }) { item ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        val index = queue.indexOfFirst { it.uri == item.uri }
                                        if (index >= 0 && index < player.mediaItemCount) {
                                            player.seekTo(index, 0L)
                                            player.play()
                                        }
                                    }.padding(vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.title, color = if (item.uri == track.uri) VioletSoft else Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                                    Text(item.artist, color = TextMuted, fontSize = 11.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpectrumPermissionInfo) {
        AlertDialog(
            onDismissRequest = { showSpectrumPermissionInfo = false },
            title = { Text(stringResource(R.string.spectrum_title)) },
            text = {
                Text(
                    "O Android exige a permissão de áudio para disponibilizar a análise FFT da sessão que o Gaplin Music está reproduzindo. O aplicativo processa os níveis de frequência em memória para animar as ondas; não grava nem salva esses dados."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showSpectrumPermissionInfo = false
                    onRequestSpectrumPermission()
                }) { Text(stringResource(R.string.spectrum_enable)) }
            },
            dismissButton = {
                TextButton(onClick = { showSpectrumPermissionInfo = false }) { Text(stringResource(R.string.spectrum_later)) }
            }
        )
    }

    if (showEqualizer) {
        EqualizerDialog(
            state = equalizer,
            onDismiss = { showEqualizer = false },
            onEnabled = onEqualizerEnabled,
            onPreset = onEqualizerPreset,
            onBandChange = onEqualizerBandChange
        )
    }

    if (showTimer) {
        AlertDialog(
            onDismissRequest = { showTimer = false },
            title = { Text(stringResource(R.string.sleep_title)) },
            text = {
                OutlinedTextField(
                    value = timerMinutes,
                    onValueChange = { timerMinutes = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.sleep_minutes)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val minutes = timerMinutes.toIntOrNull()?.coerceIn(1, 240) ?: 30
                    onStartTimer(minutes)
                    showTimer = false
                }) { Text(stringResource(R.string.sleep_start)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onCancelTimer()
                    showTimer = false
                }) { Text(stringResource(R.string.sleep_cancel)) }
            }
        )
    }
}


@Composable
private fun EqualizerDialog(
    state: EqualizerSnapshot,
    onDismiss: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onPreset: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit
) {
    val presets = AudioEqualizerController.presetNames
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0B1530),
            tonalElevation = 8.dp
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.eq_title), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(stringResource(R.string.eq_subtitle), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "Fechar equalizador", tint = TextMuted)
                    }
                }

                Spacer(Modifier.height(12.dp))
                if (!state.supported) {
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(SurfaceDark).padding(18.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.Equalizer, "Equalizador", tint = VioletSoft, modifier = Modifier.size(35.dp))
                            Spacer(Modifier.height(9.dp))
                            Text(
                                state.message ?: "Inicie uma música para conectar o equalizador ao player.",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(SurfaceDark).padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.eq_active), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(stringResource(R.string.eq_active_sub), color = TextMuted, fontSize = 11.sp)
                        }
                        Switch(checked = state.enabled, onCheckedChange = onEnabled)
                    }

                    Spacer(Modifier.height(13.dp))
                    Text(stringResource(R.string.eq_presets), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(7.dp))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = state.preset == preset,
                                onClick = { onPreset(preset) },
                                label = { Text(preset, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF512477),
                                    selectedLabelColor = Color.White,
                                    labelColor = TextMuted
                                )
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.eq_manual), color = VioletSoft, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        Spacer(Modifier.weight(1f))
                        Text("${state.minDb.toInt()} a +${state.maxDb.toInt()} dB", color = TextMuted, fontSize = 11.sp)
                    }
                    Column(
                        Modifier.fillMaxWidth().weight(1f, fill = false)
                            .heightIn(max = 390.dp).verticalScroll(rememberScrollState())
                    ) {
                        state.bands.forEach { band ->
                            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(band.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        String.format(Locale.getDefault(), "%+.1f dB", band.levelDb),
                                        color = VioletSoft,
                                        fontSize = 11.sp
                                    )
                                }
                                Slider(
                                    value = band.levelDb.coerceIn(state.minDb, state.maxDb),
                                    onValueChange = { onBandChange(band.index, it) },
                                    valueRange = state.minDb..state.maxDb,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = VioletSoft,
                                        inactiveTrackColor = Color(0xFF394665)
                                    )
                                )
                            }
                        }
                    }
                    Text(stringResource(R.string.eq_note), color = TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

/** Aplica as cores Aurora na barra de progresso do PlayerView (a barra padrão é branca). */
private fun styleVideoPlayerAurora(playerView: PlayerView) {
    playerView.findViewById<DefaultTimeBar>(androidx.media3.ui.R.id.exo_progress)?.apply {
        setPlayedColor(GaplinPalette.AuroraViolet.toArgb())
        setScrubberColor(GaplinPalette.AuroraCyan.toArgb())
        setBufferedColor(GaplinPalette.AuroraViolet.copy(alpha = 0.45f).toArgb())
        setUnplayedColor(GaplinPalette.Outline.copy(alpha = 0.8f).toArgb())
    }
}

@Composable
private fun VideoPlaybackPanel(player: Player, title: String, onClose: () -> Unit, onFullscreen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(SurfaceDark)
            .border(1.dp, GaplinGradients.auroraBrush(), RoundedCornerShape(16.dp))
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
            IconButton(onClick = onFullscreen) { Icon(Icons.Default.Fullscreen, "Tela cheia", tint = VioletSoft) }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Fechar", tint = VioletSoft) }
        }
        AndroidView(
            factory = { context ->
                (android.view.LayoutInflater.from(context)
                    .inflate(R.layout.gaplin_video_player, null, false) as PlayerView).apply {
                    this.player = player
                    styleVideoPlayerAurora(this)
                }
            },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            update = { styleVideoPlayerAurora(it); it.player = player }
        )
    }
}

@Composable
private fun EmptyPanel(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, message: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(21.dp))
                .background(Violet.copy(alpha = .13f))
                .border(1.dp, Violet.copy(alpha = .22f), RoundedCornerShape(21.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, title, tint = VioletSoft, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(13.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.height(5.dp))
        Text(message, color = TextMuted, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%d:%02d", totalSeconds / 60, totalSeconds % 60)
}

