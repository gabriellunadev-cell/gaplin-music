package com.gaplin.music

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import dev.ffmpegkit_maintained.ytdlp.DownloadProgressCallback
import dev.ffmpegkit_maintained.ytdlp.LogCallback
import dev.ffmpegkit_maintained.ytdlp.YtDlp
import dev.ffmpegkit_maintained.ytdlp.YtDlpRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutionException
import java.util.concurrent.Future
import java.util.concurrent.CancellationException

data class RemotePlaybackStream(
    val url: String,
    val mimeType: String?,
    val headers: Map<String, String>,
    val title: String
)

data class DownloadedMedia(
    val uri: Uri,
    val title: String,
    val fileName: String,
    val mimeType: String,
    val audioOnly: Boolean
)

class YtDlpDownloadManager(context: Context) {
    private val appContext = context.applicationContext
    private val initializationMutex = Mutex()

    @Volatile
    private var initialized = false

    // Fila com 2 downloads simultaneos (1.4.52): cada execucao registra o
    // seu Future pelo executionId para o cancelamento atingir so o item
    // certo, sem derrubar o outro download em andamento.
    private val activeExecutions =
        java.util.concurrent.ConcurrentHashMap<String, Future<*>>()

    // Cache da validacao: inspectMedia roda extract_info na fonte, que e lento
    // e pode ser limitado pelo YouTube; uma segunda tentativa do mesmo conteudo
    // (retry, "Retomar") reutiliza o resumo por 10 minutos em vez de rodar
    // extract_info de novo. TTL curto para nao validar conteudo removido.
    private val validationCache = object : LinkedHashMap<String, Pair<Long, String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, String>>): Boolean = size > 20
    }
    private val validationCacheLock = Any()
    private val VALIDATION_CACHE_TTL_MS = 10L * 60L * 1000L

    private val tempDirectory: File by lazy {
        File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
            "gaplin-download-tmp"
        ).apply { mkdirs() }
    }

    private val privateDownloadsDirectory: File by lazy {
        File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir,
            "Gaplin Music"
        ).apply { mkdirs() }
    }

    @Volatile
    private var quickJsVersion: String = "não iniciado"

    @Volatile
    private var ffmpegVersion: String = "não iniciado"

    // YouTube bot-checks the web/android/ios clients ("Sign in to confirm
    // you're not a bot") on many networks and their audio-only formats need a
    // PO token. The tv and android_vr clients do not demand sign-in, so they
    // are always offered as fallback; default stays first for best quality.
    private fun youtubeExtractorArgs(
        clients: String = YoutubeClientFallbackPolicy.clientAttempts.first()
    ): List<String> = listOf(
        "--extractor-args", "youtube:player_client=$clients"
    )

    fun cancelDownload(executionId: String) {
        activeExecutions[executionId]?.cancel(true)
    }

    fun cancelCurrentDownload() {
        activeExecutions.values.forEach { it.cancel(true) }
    }

    suspend fun resolvePreviewStream(item: RemoteMediaResult): RemotePlaybackStream = withContext(Dispatchers.IO) {
        check(initialized) { "O motor de mídia ainda não terminou a inicialização." }
        require(item.kind != RemoteMediaKind.CHANNEL && item.kind != RemoteMediaKind.PLAYLIST) {
            "Abra um vídeo individual para reproduzir a prévia."
        }

        val flags = mutableListOf(
            "--retries", "2",
            "--extractor-retries", "2"
        )
        if (isYouTubeUrl(item.url)) {
            flags.addAll(youtubeExtractorArgs())
            if (hasYoutubeCookies()) {
                flags.addAll(listOf("--cookies", youtubeCookiesFile.absolutePath))
            }
        }

        val result = run {
            val attempts = if (isYouTubeUrl(item.url)) {
                YoutubeClientFallbackPolicy.clientAttempts
            } else {
                listOf<String?>(null)
            }
            var lastError: Exception? = null
            var resolved: org.json.JSONObject? = null
            for ((index, clients) in attempts.withIndex()) {
                val attemptFlags = flags.toMutableList()
                if (clients != null) {
                    // flags já traz a primeira tentativa; troca só o valor.
                    val argsIndex = attemptFlags.indexOfFirst { it.startsWith("youtube:player_client=") }
                    if (argsIndex >= 0) attemptFlags[argsIndex] = "youtube:player_client=$clients"
                }
                try {
                    resolved = org.json.JSONObject(YtDlp.resolveStream(item.url, attemptFlags.toTypedArray()))
                    break
                } catch (error: Exception) {
                    lastError = error
                    val raw = (error.cause?.message ?: error.message).orEmpty()
                    if (index == attempts.lastIndex ||
                        !YoutubeClientFallbackPolicy.shouldTryNextClient(raw)
                    ) break
                }
            }
            resolved ?: run {
                val error = lastError ?: IllegalStateException("A fonte não liberou um fluxo de vídeo.")
                val detail = error.cause?.message ?: error.message ?: "A fonte não liberou um fluxo de vídeo."
                throw IllegalStateException(detail.lineSequence().lastOrNull()?.take(240) ?: detail, error)
            }
        }

        val streamUrl = result.optString("url")
        require(streamUrl.startsWith("https://") || streamUrl.startsWith("http://")) {
            "A fonte não retornou um endereço de vídeo válido."
        }
        val headerJson = result.optJSONObject("headers")
        val headers = buildMap {
            if (headerJson != null) {
                val keys = headerJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = headerJson.optString(key)
                    if (key.isNotBlank() && value.isNotBlank()) put(key, value)
                }
            }
        }
        RemotePlaybackStream(
            url = streamUrl,
            mimeType = result.optString("mime_type").takeIf { it.isNotBlank() },
            headers = headers,
            title = result.optString("title").ifBlank { item.title }
        )
    }

    fun engineVersion(): String = runCatching {
        val ytDlpVersion = YtDlp.getVersion().substringBefore(" +")
        val quickJsShortVersion = quickJsVersion.substringAfterLast(' ').take(16)
        "yt-dlp $ytDlpVersion • QuickJS-NG $quickJsShortVersion • FFmpeg $ffmpegVersion"
    }.getOrDefault("motor pronto")

    suspend fun initialize() = initializationMutex.withLock {
        if (initialized) return@withLock

        withContext(Dispatchers.IO) {
        YtDlp.init(appContext)
        val executable = installQuickJsRuntime()
        val probeOutputFile = File(appContext.cacheDir, "gaplin-qjs-version-${System.nanoTime()}.log")
        val exitCode: Int
        val output: String
        try {
            val probe = ProcessBuilder(executable.absolutePath, "--version")
                .redirectErrorStream(true)
                .redirectOutput(probeOutputFile)
                .start()
            exitCode = awaitProcessExit(probe, 15L, "O QuickJS excedeu o tempo limite durante a inicialização.")
            output = probeOutputFile.takeIf { it.isFile }?.readText(Charsets.UTF_8).orEmpty().trim()
        } finally {
            probeOutputFile.delete()
        }
        if (exitCode != 0 || output.isBlank()) {
            throw IllegalStateException("O runtime QuickJS não conseguiu iniciar neste aparelho: ${output.take(220)}")
        }
        quickJsVersion = output.lineSequence().first().take(60)
        verifyQuickJsScriptExecution(executable)
        val jsTempDirectory = File(appContext.cacheDir, "yt-dlp-js").apply {
            if (!exists() && !mkdirs()) {
                throw IllegalStateException("Não foi possível preparar os arquivos temporários do QuickJS.")
            }
        }
        YtDlp.configureJsRuntime(executable.absolutePath, jsTempDirectory.absolutePath)

        val ffmpeg = installFfmpegRuntime()
        val ffmpegVersionOutput = runNativeTool(ffmpeg, "-version")
        if (!ffmpegVersionOutput.contains("ffmpeg version", ignoreCase = true)) {
            throw IllegalStateException("O FFmpeg nativo não passou na verificação de inicialização.")
        }
        val encoders = runNativeTool(ffmpeg, "-hide_banner", "-encoders")
        if (!FfmpegRuntimePolicy.supportsComponent(encoders, "libmp3lame")) {
            throw IllegalStateException("O FFmpeg incluído não oferece o codificador MP3 libmp3lame.")
        }
        val decoders = runNativeTool(ffmpeg, "-hide_banner", "-decoders")
        val imageDemuxers = runNativeTool(ffmpeg, "-hide_banner", "-demuxers")
        val imageEncoders = listOf("mjpeg", "png")
        val imageDecoders = listOf("mjpeg", "png", "webp")
        val missingImageSupport =
            imageEncoders.filterNot { FfmpegRuntimePolicy.supportsComponent(encoders, it) } +
                imageDecoders.filterNot { FfmpegRuntimePolicy.supportsComponent(decoders, it) } +
                listOf("image2", "webp_pipe").filterNot { FfmpegRuntimePolicy.supportsComponent(imageDemuxers, it) }
        if (missingImageSupport.isNotEmpty()) {
            throw IllegalStateException(
                "O FFmpeg não tem os codecs de imagem necessários para incorporar capas: " +
                    missingImageSupport.distinct().joinToString(", ") + "."
            )
        }
        val ffprobe = File(ffmpeg.parentFile, "libffprobe.so")
        if (!ffprobe.isFile || !ffprobe.canExecute()) {
            throw IllegalStateException("O APK não contém o FFprobe executável necessário para pós-processamento.")
        }
        val ffprobeVersion = runNativeTool(ffprobe, "-version")
        if (!ffprobeVersion.contains("ffprobe version", ignoreCase = true)) {
            throw IllegalStateException("O FFprobe nativo não passou na verificação de inicialização.")
        }
        val bitstreamFilters = runNativeTool(ffmpeg, "-hide_banner", "-bsfs")
        val requiredBitstreamFilters = listOf(
            "aac_adtstoasc", "extract_extradata", "h264_mp4toannexb",
            "hevc_mp4toannexb", "mpeg4_unpack_bframes", "null",
            "setts", "vp9_superframe", "vp9_superframe_split"
        )
        val missingBitstreamFilters = requiredBitstreamFilters.filterNot {
            FfmpegRuntimePolicy.supportsBitstreamFilter(bitstreamFilters, it)
        }
        if (missingBitstreamFilters.isNotEmpty()) {
            throw IllegalStateException(
                "O FFmpeg está incompleto: faltam filtros de fluxo " +
                    missingBitstreamFilters.joinToString(", ") +
                    ". Reinstale uma versão atualizada do Gaplin Music."
            )
        }
        val muxers = runNativeTool(ffmpeg, "-hide_banner", "-muxers")
        if (!FfmpegRuntimePolicy.supportsMuxer(muxers, "mp4")) {
            throw IllegalStateException("O FFmpeg incluído não oferece o contêiner MP4.")
        }
        if (!FfmpegRuntimePolicy.supportsMuxer(muxers, "image2")) {
            throw IllegalStateException("O FFmpeg incluído não consegue gerar imagens de capa.")
        }
        ffmpegVersion = ffmpegVersionOutput.lineSequence().firstOrNull().orEmpty()
            .substringAfter("ffmpeg version", "nativo")
            .substringBefore(" Copyright")
            .substringBefore(" built")
            .trim().take(18)
        YtDlp.configureFfmpegRuntime(ffmpeg.absolutePath)
        cleanupStaleTempDownloads()
        initialized = true
        }
    }

    /**
     * Removes only old resumable transfer workspaces. Each workspace is keyed by URL
     * and output settings, so recent partial downloads remain available to WorkManager
     * retries and explicit user resumes after an app or OS interruption.
     */
    private fun cleanupStaleTempDownloads() {
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        tempDirectory.listFiles().orEmpty()
            .filter { it.isDirectory && it.lastModified() in 1L until cutoff }
            .forEach { directory -> runCatching { directory.deleteRecursively() } }
    }

    private fun installFfmpegRuntime(): File {
        val executable = File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!executable.isFile || executable.length() <= 0L || !executable.canExecute()) {
            throw IllegalStateException(
                "O APK não contém o FFmpeg executável para esta arquitetura Android. Recompile incluindo jniLibs."
            )
        }
        return executable
    }

    private fun awaitProcessExit(process: Process, timeoutSeconds: Long, timeoutMessage: String): Int {
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        return try {
            val completion = executor.submit<Int> { process.waitFor() }
            completion.get(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS)
        } catch (_: java.util.concurrent.TimeoutException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                process.destroyForcibly()
            } else {
                process.destroy()
            }
            throw IllegalStateException(timeoutMessage)
        } finally {
            executor.shutdownNow()
        }
    }

    private fun runNativeTool(executable: File, vararg arguments: String): String {
        val outputFile = File(appContext.cacheDir, "gaplin-native-check-${System.nanoTime()}.log")
        try {
            val process = ProcessBuilder(listOf(executable.absolutePath) + arguments)
                .redirectErrorStream(true)
                .redirectOutput(outputFile)
                .start()
            val exitCode = awaitProcessExit(process, 45L, "O FFmpeg excedeu o tempo limite durante a verificação.")
            val output = outputFile.takeIf { it.isFile }?.readText(Charsets.UTF_8).orEmpty()
            if (exitCode != 0) {
                throw IllegalStateException("Falha ao iniciar FFmpeg: ${output.take(240)}")
            }
            return output
        } finally {
            outputFile.delete()
        }
    }

    private fun verifyQuickJsScriptExecution(executable: File) {
        val script = File(appContext.cacheDir, "quickjs-self-test.js")
        try {
            script.writeText("console.log('GAPLIN_QJS_OK');", Charsets.UTF_8)
            val outputFile = File(appContext.cacheDir, "gaplin-qjs-self-test-${System.nanoTime()}.log")
            try {
                val process = ProcessBuilder(executable.absolutePath, "--script", script.absolutePath)
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile)
                    .start()
                val exitCode = awaitProcessExit(process, 15L, "O QuickJS excedeu o tempo limite no teste interno.")
                val output = outputFile.takeIf { it.isFile }?.readText(Charsets.UTF_8).orEmpty()
                if (exitCode != 0 || "GAPLIN_QJS_OK" !in output) {
                    throw IllegalStateException(
                        "O QuickJS foi iniciado, mas falhou ao executar JavaScript no Android: ${output.take(220)}"
                    )
                }
            } finally {
                outputFile.delete()
            }
        } finally {
            script.delete()
        }
    }

    private fun installQuickJsRuntime(): File {
        val supportedAbi = Build.SUPPORTED_ABIS.firstOrNull {
            it == "arm64-v8a" || it == "x86_64"
        } ?: throw IllegalStateException(
            "O downloader exige uma arquitetura Android de 64 bits compatível (ARM64 ou x86_64)."
        )

        // Android 10+ blocks execve from app-writable filesDir/cacheDir (W^X).
        // jniLibs are extracted by PackageManager into this read-only executable directory.
        val executable = File(appContext.applicationInfo.nativeLibraryDir, "libqjs.so")
        if (!executable.isFile || executable.length() <= 0L || !executable.canExecute()) {
            throw IllegalStateException(
                "O APK não contém o runtime QuickJS executável para $supportedAbi em nativeLibraryDir. Recompile incluindo jniLibs."
            )
        }
        return executable
    }

    suspend fun listDownloaded(): List<DownloadedMedia> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val result = mutableListOf<DownloadedMedia>()
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE
            )
            val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Gaplin Music/"
            // Query every file in the app's Downloads folder. Audio WebM is not
            // accepted by some Android Audio collections, but is valid in Downloads.
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH}=?"
            val selectionArgs = arrayOf(relativePath)

            appContext.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIndex)
                    val name = cursor.getString(nameIndex) ?: "Mídia baixada"
                    val providerMime = cursor.getString(mimeIndex)
                    // MediaStore stores uncommon WebM audio as octet-stream;
                    // recover the real playback MIME from the .weba extension.
                    val mime = DownloadMimePolicy.resolvedMime(
                        providerMime = providerMime,
                        fileName = name,
                        inferredMime = mimeFromName(name)
                    )
                    val audioOnly = mime.startsWith("audio/") || isAudioExtension(name)

                    result += DownloadedMedia(
                        uri = ContentUris.withAppendedId(collection, id),
                        title = name.substringBeforeLast('.', name),
                        fileName = name,
                        mimeType = mime,
                        audioOnly = audioOnly
                    )
                }
            }
            result
        } else {
            privateDownloadsDirectory.listFiles()
                .orEmpty()
                .filter { it.isFile && !it.name.endsWith(".part", true) }
                .sortedByDescending { it.lastModified() }
                .map { file ->
                    val mime = mimeFromName(file.name)
                    DownloadedMedia(
                        uri = Uri.fromFile(file),
                        title = file.name.substringBeforeLast('.', file.name),
                        fileName = file.name,
                        mimeType = mime,
                        audioOnly = mime.startsWith("audio/") || isAudioExtension(file.name)
                    )
                }
        }
    }

    private val youtubeCookiesFile: File by lazy {
        File(appContext.noBackupFilesDir, "yt-dlp-youtube-cookies.txt")
    }

    fun hasYoutubeCookies(): Boolean =
        youtubeCookiesFile.isFile && youtubeCookiesFile.length() > 0L

    suspend fun importYoutubeCookies(uri: Uri): Int = withContext(Dispatchers.IO) {
        val raw = appContext.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 2 * 1024 * 1024) { "O arquivo de cookies excede 2 MB." }
                output.write(buffer, 0, count)
            }
            output.toByteArray().toString(Charsets.UTF_8)
        } ?: throw IllegalStateException("Não foi possível abrir o arquivo selecionado.")

        val lines = raw.lineSequence().map { it.trimEnd('\r') }.toList()
        require(lines.any { it.trim().equals("# Netscape HTTP Cookie File", true) }) {
            "Arquivo inválido. Importe cookies no formato Netscape (.txt)."
        }

        val youtubeRows = lines.filter { line ->
            if (line.isBlank() || line.startsWith("#") && !line.startsWith("#HttpOnly_", true)) {
                false
            } else {
                val domain = line.split('\t').firstOrNull().orEmpty()
                    .removePrefix("#HttpOnly_")
                    .trimStart('.')
                    .lowercase(Locale.ROOT)
                domain == "youtube.com" || domain.endsWith(".youtube.com")
            }
        }
        require(youtubeRows.isNotEmpty()) {
            "O arquivo não contém cookies do YouTube. Exporte os cookies de youtube.com."
        }
        require(youtubeRows.all { it.split('\t').size >= 7 }) {
            "O arquivo de cookies está incompleto ou não está no formato Netscape."
        }

        // Keep only YouTube-domain cookies; the export may contain sessions
        // for unrelated sites. Never log or back up the session file.
        val safeCookieFile = (listOf("# Netscape HTTP Cookie File") + youtubeRows)
            .joinToString(separator = "\n", postfix = "\n")
        val temporary = File(appContext.noBackupFilesDir, "yt-dlp-youtube-cookies.tmp")
        temporary.writeText(safeCookieFile, Charsets.UTF_8)
        if (youtubeCookiesFile.exists() && !youtubeCookiesFile.delete()) {
            temporary.delete()
            throw IllegalStateException("Não foi possível substituir a sessão salva.")
        }
        if (!temporary.renameTo(youtubeCookiesFile)) {
            temporary.delete()
            throw IllegalStateException("Não foi possível salvar a sessão no armazenamento privado.")
        }
        youtubeRows.size
    }

    /**
     * Salva a sessão confirmada manualmente na WebView oficial do YouTube.
     * Só cookies de youtube.com, arquivo privado sem backup, escrita
     * atômica. Nenhum valor é registrado em log.
     */
    suspend fun saveYoutubeSessionFromConfirmation(
        cookieHeadersByOrigin: Map<String, String?>
    ): Int = withContext(Dispatchers.IO) {
        val rows = YoutubeManualConfirmationPolicy.netscapeRows(cookieHeadersByOrigin)
        require(rows.isNotEmpty()) {
            "Ainda não encontrei a confirmação. Conclua a verificação na página do YouTube e toque de novo."
        }
        val content = (listOf("# Netscape HTTP Cookie File") + rows)
            .joinToString(separator = "\n", postfix = "\n")
        val temporary = File(appContext.noBackupFilesDir, "yt-dlp-youtube-cookies.tmp")
        temporary.writeText(content, Charsets.UTF_8)
        if (youtubeCookiesFile.exists() && !youtubeCookiesFile.delete()) {
            temporary.delete()
            throw IllegalStateException("Não foi possível substituir a sessão salva.")
        }
        if (!temporary.renameTo(youtubeCookiesFile)) {
            temporary.delete()
            throw IllegalStateException("Não foi possível salvar a sessão no armazenamento privado.")
        }
        rows.size
    }

    suspend fun clearYoutubeCookies() = withContext(Dispatchers.IO) {
        if (youtubeCookiesFile.exists() && !youtubeCookiesFile.delete()) {
            throw IllegalStateException("Não foi possível remover a sessão salva.")
        }
    }

    suspend fun download(
        executionId: String,
        item: RemoteMediaResult,
        audioOnly: Boolean,
        videoHeight: Int,
        audioFormat: String,
        onStage: (String) -> Unit,
        onProgress: (Float, Long) -> Unit
    ): List<DownloadedMedia> = withContext(Dispatchers.IO) {
        require(item.kind != RemoteMediaKind.CHANNEL) {
            "Escolha um vídeo ou uma playlist para baixar."
        }
        require(item.url.startsWith("https://")) {
            "Por segurança, somente links HTTPS são aceitos."
        }

        initialize()
        if (DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)) {
            throw CancellationException("Download cancelado.")
        }
        val safeAudioFormat = DownloadFormatPolicy.validateAudioFormat(audioFormat)
        // Velocidade (1.4.52): item individual vindo da busca/link ja foi
        // resolvido; validar aqui rodava extract_info completo (com desafio
        // JS) e o download extraia tudo de novo — extracao dobrada a cada
        // musica. Playlist continua validando (contagem/tamanho do lote) e
        // o proprio download reporta indisponibilidade com a mesma cadeia
        // de clientes e mensagens de erro.
        if (item.kind == RemoteMediaKind.PLAYLIST) {
            onStage("Validando disponibilidade")
            val mediaSummary = validateMedia(item, audioOnly, videoHeight)
            requireFreeSpace(audioOnly, videoHeight, mediaSummary)
        }
        if (DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)) {
            throw CancellationException("Download cancelado.")
        }
        onStage("Iniciando transferência")

        // Stable transfer identity lets yt-dlp reuse its .part files after a
        // transient network failure, Android process death, or an explicit retry.
        // A completed transfer removes this directory; different qualities/formats
        // use different workspaces and cannot corrupt one another.
        val transferKey = DownloadResumePolicy.transferKey(item.url, audioOnly, videoHeight, safeAudioFormat)
        val format = DownloadFormatPolicy.selector(audioOnly, videoHeight, safeAudioFormat)
        val clientAttempts: List<String?> = if (isYouTubeUrl(item.url)) {
            YoutubeClientFallbackPolicy.clientAttempts
        } else {
            listOf(null)
        }

        // Cadeia de clientes (YoutubeClientFallbackPolicy): se a tentativa
        // cair em bot-check/PO token/403/formato, tenta o próximo conjunto
        // na mesma tarefa antes de declarar falha. Cada tentativa usa pasta
        // própria para o .part de um formato não contaminar o outro; a
        // primeira mantém a pasta histórica de resume.
        var lastFailure: IllegalStateException? = null
        for ((attemptIndex, clients) in clientAttempts.withIndex()) {
            if (DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)) {
                throw CancellationException("Download cancelado.")
            }
            if (attemptIndex > 0) onStage("Tentando rota alternativa")
            val jobDirectory = File(
                tempDirectory,
                if (attemptIndex == 0) transferKey else "$transferKey-alt$attemptIndex"
            ).apply {
                if (!exists() && !mkdirs() || !isDirectory) {
                    throw IllegalStateException("Não foi possível preparar a pasta temporária do download.")
                }
            }
            val outputTemplate = File(
                jobDirectory,
                "%(title).120B [%(id)s].%(ext)s"
            ).absolutePath

            // The packaged FFmpeg includes MP4 and Matroska muxers. Download separate
            // video/audio streams and merge them into a mobile-friendly MP4 container.
            val request = YtDlpRequest(item.url)
                .setOutputTemplate(outputTemplate)
                .addOption("-f", format)
                .addOption("--retries", "5")
                .addOption("--fragment-retries", "5")
                .addOption("--extractor-retries", "3")
                .addOption("--file-access-retries", "3")
                .addOption("--continue")
                .addOption(
                    "--concurrent-fragments",
                    DownloadFormatPolicy.concurrentFragments.toString()
                )
                .addOption("--http-chunk-size", DownloadFormatPolicy.httpChunkSize)
                .addOption("--buffer-size", DownloadFormatPolicy.bufferSize)
                .addOption("--no-overwrites")
                .addOption("--newline")

            if (audioOnly) {
                request.addOption("-x")
                    .addOption("--audio-format", safeAudioFormat)
                    .addOption("--audio-quality", "0")
            } else {
                request.addOption("--merge-output-format", DownloadFormatPolicy.videoMergeContainer)
            }

            // Embed the source thumbnail and metadata in supported media containers.
            // Mutagen is packaged in Chaquopy for MP3/M4A; FFmpeg remains available as fallback.
            request.addOption("--embed-thumbnail")
                .addOption("--embed-metadata")
                .addOption("--convert-thumbnails", "jpg")

            if (clients != null) {
                youtubeExtractorArgs(clients).chunked(2).forEach { (name, value) ->
                    request.addOption(name, value)
                }
                if (hasYoutubeCookies()) {
                    request.addOption("--cookies", youtubeCookiesFile.absolutePath)
                }
            }

            if (item.kind == RemoteMediaKind.VIDEO) {
                request.addOption("--no-playlist")
            }

            val callback = object : DownloadProgressCallback {
                override fun onProgressUpdate(progress: Float, etaInSeconds: Long, line: String?) {
                    onProgress(progress.coerceIn(0f, 100f), etaInSeconds.coerceAtLeast(0L))
                }

                override fun isCancelled(): Boolean =
                    Thread.currentThread().isInterrupted ||
                        activeExecutions[executionId]?.isCancelled == true ||
                        DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)
            }

            val diagnostics = CopyOnWriteArrayList<String>()
            val logCallback = LogCallback { level, message ->
                if (level == "ERROR" || level == "WARNING") {
                    diagnostics.add("$level: " + sanitizeDiagnostic(message))
                }
            }

            val execution = YtDlp.executeDebug(request, logCallback, callback)
            activeExecutions[executionId] = execution
            val response = try {
                execution.get()
            } catch (error: CancellationException) {
                throw error
            } catch (error: InterruptedException) {
                Thread.currentThread().interrupt()
                execution.cancel(true)
                throw CancellationException("Download cancelado.")
            } catch (error: ExecutionException) {
                val cause = error.cause ?: error
                if (
                    cause is InterruptedException ||
                    execution.isCancelled ||
                    DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)
                ) {
                    throw CancellationException("Download cancelado.")
                }
                val raw = diagnostics.joinToString(" ") + " " + cause.message.orEmpty()
                lastFailure = IllegalStateException(
                    buildDownloadError(cause.message, diagnostics),
                    cause
                )
                if (attemptIndex < clientAttempts.lastIndex &&
                    YoutubeClientFallbackPolicy.shouldTryNextClient(raw)
                ) {
                    continue
                }
                throw lastFailure ?: IllegalStateException("Falha desconhecida no motor yt-dlp.")
            } finally {
                activeExecutions.remove(executionId, execution)
            }

            if (DownloadExecutionRuntime.isCancellationRequested(appContext, executionId)) {
                throw CancellationException("Download cancelado.")
            }

            if (!response.isSuccess) {
                val raw = diagnostics.joinToString(" ")
                lastFailure = IllegalStateException(
                    buildDownloadError(
                        diagnostics.lastOrNull() ?: "Código de saída ${response.exitCode}.",
                        diagnostics
                    )
                )
                if (attemptIndex < clientAttempts.lastIndex &&
                    YoutubeClientFallbackPolicy.shouldTryNextClient(raw)
                ) {
                    continue
                }
                throw lastFailure ?: IllegalStateException("Falha desconhecida no motor yt-dlp.")
            }

            val completedFiles = jobDirectory.listFiles()
                .orEmpty()
                .filter { file -> file.isFile && isMediaOutputFile(file, audioOnly) }
                .sortedBy { it.name }
                .map { file ->
                    // Give audio-only WebM the audio-specific .weba extension.
                    // This keeps it identifiable as audio without transcoding.
                    if (audioOnly && file.extension.equals("webm", true)) {
                        val renamed = File(file.parentFile, file.nameWithoutExtension + ".weba")
                        if (!file.renameTo(renamed)) {
                            throw IllegalStateException("Não foi possível preparar o arquivo de áudio WebM.")
                        }
                        renamed
                    } else file
                }

            if (completedFiles.isEmpty()) {
                throw IllegalStateException(
                    "O yt-dlp terminou sem criar um arquivo. Verifique se a mídia está disponível e se o formato pode ser baixado."
                )
            }

            val publishedFiles = completedFiles.map { file -> publish(file, audioOnly) }
            // Only remove resumable fragments after every output has been published.
            jobDirectory.deleteRecursively()
            return@withContext publishedFiles
        }
        throw lastFailure ?: IllegalStateException("Falha desconhecida no motor yt-dlp.")
    }

    private fun publish(source: File, audioOnly: Boolean): DownloadedMedia {
        val extension = source.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = when {
            audioOnly && extension == "weba" -> "audio/webm"
            audioOnly && extension == "mp4" -> "audio/mp4"
            else -> mimeFromName(source.name).let {
                if (it == "application/octet-stream" && audioOnly) "audio/*" else it
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Store in Downloads rather than Audio/Video collections so uncommon
            // but valid containers (notably audio/webm) are accepted by Android.
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
                // Android MediaStore rejects audio/webm on some devices.
                // Store the file generically, and retain its real MIME in DownloadedMedia.
                put(
                    MediaStore.MediaColumns.MIME_TYPE,
                    DownloadMimePolicy.storageMime(mime, audioOnly, source.name)
                )
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Gaplin Music")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val resolver = appContext.contentResolver
            val uri = resolver.insert(collection, values)
                ?: throw IllegalStateException("Não foi possível criar o arquivo na biblioteca de mídia.")

            try {
                val expectedBytes = source.length()
                val copiedBytes = resolver.openOutputStream(uri, "w")?.use { output ->
                    source.inputStream().use { input -> input.copyTo(output) }
                } ?: throw IllegalStateException("Não foi possível gravar o arquivo baixado.")
                if (expectedBytes > 0L && copiedBytes != expectedBytes) {
                    throw IllegalStateException(
                        "A gravação ficou incompleta: esperado $expectedBytes bytes, gravado $copiedBytes bytes."
                    )
                }

                val published = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                if (resolver.update(uri, published, null, null) <= 0) {
                    throw IllegalStateException("O Android não conseguiu publicar o arquivo na pasta de downloads.")
                }

                return DownloadedMedia(
                    uri = uri,
                    title = source.name.substringBeforeLast('.', source.name),
                    fileName = source.name,
                    mimeType = mime,
                    audioOnly = audioOnly || mime.startsWith("audio/")
                )
            } catch (error: Exception) {
                resolver.delete(uri, null, null)
                throw error
            }
        }

        val safeName = File(source.name).name
        val dot = safeName.lastIndexOf('.').takeIf { it > 0 } ?: safeName.length
        val baseName = safeName.substring(0, dot)
        val extensionPart = safeName.substring(dot)
        var destination = File(privateDownloadsDirectory, safeName)
        var suffix = 2
        while (destination.exists()) {
            destination = File(privateDownloadsDirectory, "$baseName ($suffix)$extensionPart")
            suffix++
        }
        val expectedBytes = source.length()
        val copied = source.copyTo(destination, overwrite = false)
        if (expectedBytes > 0L && copied.length() != expectedBytes) {
            destination.delete()
            throw IllegalStateException("A cópia do download ficou incompleta.")
        }
        return DownloadedMedia(
            uri = Uri.fromFile(destination),
            title = destination.name.substringBeforeLast('.', destination.name),
            fileName = destination.name,
            mimeType = mime,
            audioOnly = audioOnly || mime.startsWith("audio/")
        )
    }

    private fun buildDownloadError(
        causeMessage: String?,
        diagnostics: List<String>
    ): String {
        val raw = diagnostics.lastOrNull { it.startsWith("ERROR:") }
            ?: diagnostics.lastOrNull()
            ?: causeMessage?.lineSequence()?.lastOrNull()?.trim()
            ?: "Falha desconhecida no motor yt-dlp."
        val details = sanitizeDiagnostic(raw)

        val combined = (details + " " + causeMessage.orEmpty())
        return DownloadFailurePolicy.userMessage(
            raw = combined,
            hasOwnSession = hasYoutubeCookies(),
            isYouTube = isYoutubeError(combined.lowercase(Locale.ROOT))
        )
    }

    private fun validateMedia(item: RemoteMediaResult, audioOnly: Boolean, videoHeight: Int): org.json.JSONObject {
        val flags = mutableListOf("--retries", "2", "--extractor-retries", "2")
        if (isYouTubeUrl(item.url)) {
            flags.addAll(youtubeExtractorArgs())
            if (hasYoutubeCookies()) {
                flags.addAll(listOf("--cookies", youtubeCookiesFile.absolutePath))
            }
        }

        val cacheKey = "${item.url}|$audioOnly|$videoHeight"
        val cachedSummary = synchronized(validationCacheLock) { validationCache[cacheKey] }
            ?.takeIf { System.currentTimeMillis() - it.first < VALIDATION_CACHE_TTL_MS }
            ?.second?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
        val summary = cachedSummary ?: run {
            // Mesma cadeia de clientes do download: a validação não pode
            // barrar por bot-check/PO token um conteúdo que o android_vr
            // entregaria.
            val attempts: List<String?> = if (isYouTubeUrl(item.url)) {
                YoutubeClientFallbackPolicy.clientAttempts
            } else {
                listOf(null)
            }
            var lastError: Exception? = null
            var inspected: org.json.JSONObject? = null
            for ((index, clients) in attempts.withIndex()) {
                val attemptFlags = flags.toMutableList()
                if (clients != null) {
                    val argsIndex = attemptFlags.indexOfFirst { it.startsWith("youtube:player_client=") }
                    if (argsIndex >= 0) attemptFlags[argsIndex] = "youtube:player_client=$clients"
                }
                try {
                    inspected = org.json.JSONObject(
                        YtDlp.inspectMedia(item.url, attemptFlags.toTypedArray())
                    )
                    break
                } catch (error: Exception) {
                    lastError = error
                    val raw = (error.cause?.message ?: error.message).orEmpty()
                    if (index == attempts.lastIndex ||
                        !YoutubeClientFallbackPolicy.shouldTryNextClient(raw)
                    ) break
                }
            }
            val fresh = inspected ?: run {
                val error = lastError ?: IllegalStateException("Falha ao consultar a fonte.")
                val raw = error.cause?.message ?: error.message ?: "Falha ao consultar a fonte."
                throw IllegalStateException(
                    buildDownloadError(raw, listOf("ERROR: " + sanitizeDiagnostic(raw))),
                    error
                )
            }
            synchronized(validationCacheLock) {
                validationCache[cacheKey] = System.currentTimeMillis() to fresh.toString()
            }
            fresh
        }

        if (summary.optBoolean("is_playlist")) {
            if (summary.optInt("entry_count") <= 0) {
                throw IllegalStateException("A playlist está vazia ou não possui itens acessíveis.")
            }
            return summary
        }

        val audioFormats = summary.optInt("audio_formats")
        val videoFormats = summary.optInt("video_formats")
        if (audioOnly && audioFormats <= 0) {
            throw IllegalStateException("Este conteúdo não oferece uma faixa de áudio acessível nesta sessão.")
        }
        if (!audioOnly) {
            if (videoFormats <= 0 || audioFormats <= 0) {
                throw IllegalStateException("A fonte não oferece faixas compatíveis de vídeo e áudio nesta sessão.")
            }
            val heights = summary.optJSONArray("video_heights")
            val hasRequestedQuality = (0 until (heights?.length() ?: 0)).any { index ->
                val height = heights?.optInt(index) ?: 0
                height in 144..videoHeight
            }
            if (!hasRequestedQuality) {
                val available = (0 until (heights?.length() ?: 0))
                    .mapNotNull { heights?.optInt(it) }
                    .maxOrNull()
                throw IllegalStateException(
                    if (available != null) "Esta fonte não oferece vídeo até ${videoHeight}p. A maior resolução disponível é ${available}p."
                    else "Esta fonte não disponibiliza uma resolução de vídeo compatível."
                )
            }
        }
        return summary
    }

    /**
     * Checagem previa de espaco antes de baixar. O tamanho estimado vem do
     * resumo da validacao (`audio_bytes` + o maior `video_bytes` ate a altura
     * pedida); quando a fonte nao informa tamanho, nao ha como checar e o
     * download segue. No pico o download ocupa ~2x o tamanho (temporario +
     * copia publicada), mais 64 MB de margem.
     */
    private fun requireFreeSpace(audioOnly: Boolean, videoHeight: Int, summary: org.json.JSONObject) {
        val audioBytes = summary.optLong("audio_bytes", 0L)
        val videoBytes = if (audioOnly) {
            0L
        } else {
            val byHeight = summary.optJSONObject("video_bytes") ?: return
            var best = 0L
            val keys = byHeight.keys()
            while (keys.hasNext()) {
                val height = keys.next().toIntOrNull() ?: continue
                if (height <= videoHeight) best = maxOf(best, byHeight.optLong(height.toString(), 0L))
            }
            best
        }
        val estimatedBytes = audioBytes + videoBytes
        if (estimatedBytes <= 0L) return
        val neededBytes = estimatedBytes * 2 + 64L * 1024L * 1024L
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val freeBytes = runCatching { StatFs(downloadsDir.absolutePath).availableBytes }.getOrNull() ?: return
        if (neededBytes > freeBytes) {
            throw IllegalStateException(
                "Espaço insuficiente: este download precisa de cerca de ${formatMegabytes(neededBytes)} livres " +
                    "(arquivo de ~${formatMegabytes(estimatedBytes)}), mas há apenas ${formatMegabytes(freeBytes)} livres. " +
                    "Libere espaço e tente novamente."
            )
        }
    }

    private fun formatMegabytes(bytes: Long): String = "${bytes / (1024L * 1024L)} MB"

    private fun isYouTubeUrl(url: String): Boolean {
        val host = Uri.parse(url).host.orEmpty().lowercase(Locale.ROOT)
        return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") ||
            host == "youtube-nocookie.com" || host.endsWith(".youtube-nocookie.com")
    }

    private fun isYoutubeError(message: String): Boolean =
        "youtube" in message || "googlevideo.com" in message

    private fun sanitizeDiagnostic(message: String): String {
        return message
            .replace(Regex("(?i)(authorization|cookie|token)=\\S+")) { match -> match.groupValues[1] + "=[oculto]" }
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun safePathPart(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "media" }

    private fun isMediaOutputFile(file: File, audioOnly: Boolean): Boolean {
        val extension = file.extension.lowercase(Locale.ROOT)
        val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba", "webm")
        val videoExtensions = setOf("mp4", "m4v", "mkv", "webm", "3gp", "mpeg", "mpg", "avi", "mov")
        return if (audioOnly) extension in audioExtensions else extension in videoExtensions
    }

    private fun mimeFromName(name: String): String {
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: when (extension) {
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "weba" -> "audio/webm"
            "webm" -> "video/webm"
            else -> "application/octet-stream"
        }
    }

    private fun isAudioExtension(name: String): Boolean {
        return name.substringAfterLast('.', "").lowercase(Locale.ROOT) in
            setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba")
    }
}
