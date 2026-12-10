package com.gaplin.music

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.util.LruCache
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.Locale

data class AudioTrack(
    val title: String,
    val artist: String,
    val uri: Uri,
    val folderPath: String,
    val durationMs: Long,
    val album: String = "Álbum desconhecido",
    val albumId: Long = -1L,
    val artworkUri: Uri? = null,
    val mimeType: String? = null,
    val dateAddedEpochSeconds: Long = 0L,
    val embeddedGenre: String? = null
)

data class VideoEntry(
    val title: String,
    val uri: Uri,
    val folderPath: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val season: Int?,
    val episode: Int?,
    val mimeType: String? = null
) {
    val seriesName: String
        get() = title
            .replace(Regex("(?i)[. _-]*(S\\d{1,2}E\\d{1,3}|\\d{1,2}x\\d{1,3}).*$"), "")
            .replace(Regex("(?i)[. _-]*(temporada|season)[. _-]*\\d+.*$"), "")
            .replace(Regex("[._]+"), " ")
            .trim()
            .ifBlank { folderName }
}

private data class EmbeddedAudioMetadata(
    val title: String?,
    val artist: String?,
    val album: String?,
    val artworkUri: Uri?,
    val genre: String? = null
)

private object EmbeddedAudioMetadataCache {
    private val cache = object : LruCache<String, EmbeddedAudioMetadata>(256) {}
    @Synchronized fun get(key: String): EmbeddedAudioMetadata? = cache.get(key)
    @Synchronized fun put(key: String, value: EmbeddedAudioMetadata) { cache.put(key, value) }
}

private object MediaDurationCache {
    private val cache = object : LruCache<String, Long>(512) {}
    @Synchronized fun get(key: String): Long? = cache.get(key)
    @Synchronized fun put(key: String, value: Long) { cache.put(key, value) }
}

data class DevicePlaylist(val id: String, val name: String, val tracks: List<AudioTrack>, val sourceLabel: String)
data class DeviceVideoPlaylist(val id: String, val name: String, val videos: List<VideoEntry>, val sourceLabel: String)

data class MediaSnapshot(
    val audio: List<AudioTrack>,
    val videos: List<VideoEntry>,
    val playlists: List<DevicePlaylist> = emptyList(),
    val videoPlaylists: List<DeviceVideoPlaylist> = emptyList()
) {
    val folders: List<String>
        get() = (audio.map { it.folderPath } + videos.map { it.folderPath })
            .filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }

    val series: Map<String, List<VideoEntry>>
        get() = videos.groupBy { it.seriesName }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
}

object MediaCatalog {
    @Suppress("DEPRECATION")
    fun scan(
        context: Context,
        includeAudio: Boolean = true,
        includeVideo: Boolean = true
    ): MediaSnapshot {
        val audio = ((if (includeAudio) scanAudio(context) else emptyList()) + scanGaplinDownloadsAudio(context))
            .distinctBy { "${it.uri.authority}:${it.uri.lastPathSegment}" }
            .sortedWith(compareByDescending<AudioTrack> { it.dateAddedEpochSeconds }.thenBy { it.title.lowercase() })
        val videos = ((if (includeVideo) scanVideos(context) else emptyList()) + scanGaplinDownloadsVideos(context))
            .distinctBy { "${it.folderPath.lowercase()}|${it.title.lowercase()}|${it.mimeType.orEmpty().lowercase()}" }
        val devicePlaylists = scanMediaStorePlaylists(context, audio)
        // Cada pasta de música do aparelho também vira uma playlist automática.
        // A identidade usa o caminho completo para não misturar pastas homônimas.
        val folderPlaylists = audio
            .filter { it.folderPath.isNotBlank() }
            .groupBy { it.folderPath.trimEnd('/') }
            .toSortedMap(String.CASE_INSENSITIVE_ORDER)
            .mapNotNull { (folderPath, tracks) ->
                val orderedTracks = tracks.sortedWith(
                    compareBy<AudioTrack> { it.title.lowercase(Locale.ROOT) }
                        .thenBy { it.artist.lowercase(Locale.ROOT) }
                )
                orderedTracks.takeIf { it.isNotEmpty() }?.let {
                    val folderName = folderPath.substringAfterLast('/').ifBlank { "Músicas do dispositivo" }
                    DevicePlaylist("folder:$folderPath", folderName, it, "Pasta do dispositivo")
                }
            }
        val allPlaylists = (devicePlaylists + folderPlaylists)
            .distinctBy { it.id }
            .sortedWith(compareBy<DevicePlaylist> { it.sourceLabel != "Pasta do dispositivo" }
                .thenBy { it.name.lowercase(Locale.ROOT) })
        return MediaSnapshot(audio, videos, allPlaylists)
    }

    private fun scanMediaStorePlaylists(context: Context, audio: List<AudioTrack>): List<DevicePlaylist> {
        val result = mutableListOf<DevicePlaylist>()
        runCatching {
            context.contentResolver.query(MediaStore.Audio.Playlists.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Playlists._ID, MediaStore.Audio.Playlists.NAME), null, null,
                "${MediaStore.Audio.Playlists.NAME} COLLATE NOCASE ASC")?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Playlists._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Playlists.NAME)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol)?.takeIf(String::isNotBlank) ?: "Playlist"
                    val members = mutableListOf<AudioTrack>()
                    val membersUri = MediaStore.Audio.Playlists.Members.getContentUri("external", id)
                    context.contentResolver.query(membersUri, arrayOf(MediaStore.Audio.Playlists.Members.AUDIO_ID),
                        null, null, MediaStore.Audio.Playlists.Members.PLAY_ORDER)?.use { memberCursor ->
                        val audioIdCol = memberCursor.getColumnIndexOrThrow(MediaStore.Audio.Playlists.Members.AUDIO_ID)
                        while (memberCursor.moveToNext()) {
                            val audioId = memberCursor.getLong(audioIdCol).toString()
                            audio.firstOrNull { it.uri.lastPathSegment == audioId }?.let(members::add)
                        }
                    }
                    if (members.isNotEmpty()) result += DevicePlaylist("mediastore:$id", name, members, "Neste dispositivo")
                }
            }
        }
        return result
    }

    private data class PendingPlaylist(val id: String, val name: String, val uri: Uri, val parent: String, val entries: List<String>)

    private fun readPlaylistEntries(context: Context, uri: Uri, ext: String): List<String> {
        val content = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        }.getOrNull().orEmpty()
        return when (ext.lowercase(Locale.ROOT)) {
            "m3u", "m3u8" -> content.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
            "pls" -> content.lineSequence().mapNotNull { Regex("(?i)^File\\d+\\s*=\\s*(.+)$").find(it.trim())?.groupValues?.get(1)?.trim() }.toList()
            "wpl" -> Regex("(?is)<media\\b[^>]*\\bsrc\\s*=\\s*[\"']([^\"']+)[\"']").findAll(content).map { it.groupValues[1].trim() }.toList()
            else -> emptyList()
        }
    }


    private fun resolvePlaylistVideos(entries: List<String>, parent: String, videos: List<VideoEntry>): List<VideoEntry> {
        val result = mutableListOf<VideoEntry>()
        entries.forEach { raw ->
            val entry = raw.trim().replace('\\', '/')
            if (entry.startsWith("http://", true) || entry.startsWith("https://", true)) return@forEach
            val decoded = runCatching { java.net.URLDecoder.decode(entry, Charsets.UTF_8.name()) }.getOrDefault(entry)
            val path = if (decoded.startsWith("file:", true) || decoded.startsWith("content:", true)) Uri.parse(decoded).path.orEmpty() else decoded
            val base = path.substringAfterLast('/').substringBeforeLast('.').replace(Regex("[._]+"), " ").trim()
            val normalized = path.trimStart('/').lowercase(Locale.ROOT)
            val match = videos.firstOrNull { video ->
                val videoPath = video.uri.path.orEmpty().trimStart('/').lowercase(Locale.ROOT)
                val folder = video.folderPath.removePrefix("SAF: ").trim('/').lowercase(Locale.ROOT)
                video.uri.toString().equals(decoded, true) || videoPath == normalized ||
                    (video.title.equals(base, true) && (folder.isBlank() || normalized.contains(folder) || parent.lowercase(Locale.ROOT).contains(folder)))
            }
            if (match != null && result.none { it.uri == match.uri }) result += match
        }
        return result
    }

    private fun resolvePlaylistTracks(entries: List<String>, parent: String, audio: List<AudioTrack>): List<AudioTrack> {
        val result = mutableListOf<AudioTrack>()
        entries.forEach { raw ->
            val entry = raw.trim().replace('\\', '/')
            if (entry.startsWith("http://", true) || entry.startsWith("https://", true)) return@forEach
            val decoded = runCatching { java.net.URLDecoder.decode(entry, Charsets.UTF_8.name()) }.getOrDefault(entry)
            val path = if (decoded.startsWith("file:", true)) Uri.parse(decoded).path.orEmpty() else decoded
            val base = path.substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
            val normalized = path.trimStart('/').lowercase(Locale.ROOT)
            val match = audio.firstOrNull { track ->
                val trackPath = track.uri.path.orEmpty().trimStart('/').lowercase(Locale.ROOT)
                val folder = track.folderPath.removePrefix("SAF: ").trim('/').lowercase(Locale.ROOT)
                track.uri.toString().equals(decoded, true) || trackPath == normalized ||
                    (track.title.equals(base, true) && (folder.isBlank() || normalized.contains(folder) || parent.lowercase(Locale.ROOT).contains(folder)))
            }
            if (match != null && result.none { it.uri == match.uri }) result += match
        }
        return result
    }

    @Suppress("DEPRECATION")
    private fun scanAudio(context: Context): List<AudioTrack> {
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.MIME_TYPE
        )
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        projection += pathColumn
        val result = mutableListOf<AudioTrack>()
        // MediaStore.Audio.Media já contém apenas arquivos de áudio.
        // Não filtrar por IS_MUSIC: alguns aparelhos deixam essa flag zerada
        // para músicas copiadas manualmente ou recebidas por outros aplicativos.
        resolver.query(
            collection,
            projection.toTypedArray(),
            null,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAdded = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val mimeType = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val path = cursor.getColumnIndexOrThrow(pathColumn)
            while (cursor.moveToNext()) {
                val rawPath = cursor.getString(path).orEmpty()
                // Gaplin downloads are read from MediaStore.Downloads below so their
                // embedded tags and artwork are preserved instead of a generic audio row.
                val gaplinDownloadPath = "${Environment.DIRECTORY_DOWNLOADS}/Gaplin Music"
                if (
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    rawPath.trimEnd('/') == gaplinDownloadPath
                ) continue

                result += AudioTrack(
                    title = cursor.getString(title)?.takeIf(String::isNotBlank) ?: "Faixa sem título",
                    artist = cursor.getString(artist)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Artista desconhecido",
                    uri = ContentUris.withAppendedId(collection, cursor.getLong(id)),
                    folderPath = normalizePath(rawPath),
                    durationMs = cursor.getLong(duration),
                    album = cursor.getString(album)?.takeIf(String::isNotBlank) ?: "Álbum desconhecido",
                    albumId = cursor.getLong(albumId),
                    artworkUri = cursor.getLong(albumId).takeIf { it > 0L }?.let {
                        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), it)
                    },
                    mimeType = cursor.getString(mimeType),
                    dateAddedEpochSeconds = cursor.getLong(dateAdded)
                )
            }
        }
        return result
    }

    /**
     * Downloads made by Gaplin are stored in Downloads/Gaplin Music.
     * Query MediaStore.Files instead of Audio.Media because Android may index
     * WebM audio as application/octet-stream and omit it from the audio collection.
     */
    private fun scanGaplinDownloadsAudio(context: Context): List<AudioTrack> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val directory = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "Gaplin Music"
            )
            return directory.listFiles().orEmpty()
                .filter { it.isFile && it.extension.lowercase() in setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba") }
                .sortedByDescending { it.lastModified() }
                .map { file ->
                    val uri = Uri.fromFile(file)
                    val embedded = readEmbeddedAudioMetadata(
                        context, uri, "legacy-${file.name.hashCode()}-${file.lastModified()}"
                    )
                    AudioTrack(
                        title = embedded.title?.takeIf(String::isNotBlank)
                            ?: file.nameWithoutExtension,
                        artist = embedded.artist?.takeIf(String::isNotBlank) ?: "Artista desconhecido",
                        uri = uri,
                        folderPath = "Downloads/Gaplin Music",
                        durationMs = readDuration(context, uri, "legacy-audio-${file.name.hashCode()}-${file.lastModified()}"),
                        album = embedded.album?.takeIf(String::isNotBlank) ?: "Downloads",
                        artworkUri = embedded.artworkUri,
                        embeddedGenre = embedded.genre,
                        mimeType = downloadedMime(file.name),
                        dateAddedEpochSeconds = file.lastModified() / 1000L
                    )
                }
        }

        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val relativePath = "${android.os.Environment.DIRECTORY_DOWNLOADS}/Gaplin Music/"
        val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba")
        val result = mutableListOf<AudioTrack>()

        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(relativePath),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mime = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val date = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val duration = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val path = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)

            while (cursor.moveToNext()) {
                val fileName = cursor.getString(name).orEmpty()
                val extension = fileName.substringAfterLast('.', "").lowercase()
                val providerMime = cursor.getString(mime).orEmpty()
                val isAudio = extension in audioExtensions || providerMime.startsWith("audio/")
                if (!isAudio) continue

                val resolvedMime = DownloadMimePolicy.resolvedMime(
                    providerMime = providerMime,
                    fileName = fileName,
                    inferredMime = when (extension) {
                        "mp3" -> "audio/mpeg"
                        "m4a", "mp4" -> "audio/mp4"
                        "aac" -> "audio/aac"
                        "flac" -> "audio/flac"
                        "wav" -> "audio/wav"
                        "ogg" -> "audio/ogg"
                        "opus" -> "audio/opus"
                        "weba", "webm" -> "audio/webm"
                        else -> "audio/*"
                    }
                )

                val mediaUri = ContentUris.withAppendedId(collection, cursor.getLong(id))
                val embedded = readEmbeddedAudioMetadata(
                    context = context,
                    uri = mediaUri,
                    cacheKey = "download-${cursor.getLong(id)}-${cursor.getLong(date)}"
                )
                result += AudioTrack(
                    title = embedded.title?.takeIf(String::isNotBlank)
                        ?: fileName.substringBeforeLast('.', fileName).ifBlank { "Faixa baixada" },
                    artist = embedded.artist?.takeIf(String::isNotBlank) ?: "Artista desconhecido",
                    uri = mediaUri,
                    folderPath = normalizePath(cursor.getString(path).orEmpty()),
                    durationMs = cursor.getLong(duration).coerceAtLeast(0L),
                    album = embedded.album?.takeIf(String::isNotBlank) ?: "Downloads",
                    artworkUri = embedded.artworkUri,
                    embeddedGenre = embedded.genre,
                    mimeType = resolvedMime,
                    dateAddedEpochSeconds = cursor.getLong(date)
                )
            }
        }
        return result
    }

    private fun scanGaplinDownloadsVideos(context: Context): List<VideoEntry> {
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Gaplin Music/"
        val videoExtensions = setOf("mp4", "m4v", "mkv", "webm", "3gp", "mpeg", "mpg")

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val directory = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "Gaplin Music"
            )
            return directory.listFiles().orEmpty()
                .filter { it.isFile && it.extension.lowercase() in videoExtensions }
                .sortedByDescending { it.lastModified() }
                .map { file ->
                    val uri = Uri.fromFile(file)
                    videoEntry(
                        fileName = file.name,
                        uri = uri,
                        folderPath = "Downloads/Gaplin Music",
                        sizeBytes = file.length(),
                        durationMs = readDuration(context, uri, "legacy-video-${file.name.hashCode()}-${file.lastModified()}"),
                        mimeType = downloadedMime(file.name)
                    )
                }
        }

        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val result = mutableListOf<VideoEntry>()
        context.contentResolver.query(
            collection,
            projection,
            "${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(relativePath),
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val sizeIndex = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val durationIndex = cursor.getColumnIndex(MediaStore.MediaColumns.DURATION)
            val pathIndex = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
            while (cursor.moveToNext()) {
                val fileName = cursor.getString(nameIndex).orEmpty()
                if (fileName.substringAfterLast('.', "").lowercase() !in videoExtensions) continue
                val uri = ContentUris.withAppendedId(collection, cursor.getLong(idIndex))
                val folderPath = normalizePath(
                    if (pathIndex >= 0) cursor.getString(pathIndex).orEmpty() else relativePath
                )
                val size = if (sizeIndex >= 0) cursor.getLong(sizeIndex).coerceAtLeast(0L) else 0L
                val duration = if (durationIndex >= 0) cursor.getLong(durationIndex).coerceAtLeast(0L) else 0L
                val mime = if (mimeIndex >= 0) cursor.getString(mimeIndex).orEmpty().ifBlank {
                    downloadedMime(fileName)
                } else downloadedMime(fileName)
                result += videoEntry(fileName, uri, folderPath, size, duration, mime)
            }
        }
        return result
    }

    private fun videoEntry(
        fileName: String,
        uri: Uri,
        folderPath: String,
        sizeBytes: Long,
        durationMs: Long,
        mimeType: String
    ): VideoEntry {
        val fileNameWithoutExtension = fileName.substringBeforeLast('.', fileName)
        val episodeMatch = Regex("(?i)S(\\d{1,2})E(\\d{1,3})").find(fileName)
            ?: Regex("(?i)(\\d{1,2})x(\\d{1,3})").find(fileName)
            ?: Regex("(?i)(?:temporada|season)[ ._-]*(\\d+).*?(?:epis[oó]dio|episode|ep)[ ._-]*(\\d+)").find(fileName)
        return VideoEntry(
            title = fileNameWithoutExtension.replace(Regex("[._]+"), " ").trim(),
            uri = uri,
            folderPath = folderPath,
            folderName = folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Vídeos" },
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            season = episodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull(),
            episode = episodeMatch?.groupValues?.getOrNull(2)?.toIntOrNull(),
            mimeType = mimeType
        )
    }

    private fun readDuration(context: Context, uri: Uri, cacheKey: String = uri.toString()): Long {
        MediaDurationCache.get(cacheKey)?.let { return it }
        val retriever = MediaMetadataRetriever()
        val duration = try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
        MediaDurationCache.put(cacheKey, duration)
        return duration
    }

    private fun downloadedMime(fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: when (extension) {
            "m4a", "mp4" -> if (extension == "m4a") "audio/mp4" else "video/mp4"
            "weba" -> "audio/webm"
            else -> "application/octet-stream"
        }
    }

    @Suppress("DEPRECATION")
    private fun scanVideos(context: Context): List<VideoEntry> {
        val resolver = context.contentResolver
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.MediaColumns.MIME_TYPE
        )
        val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            MediaStore.Video.Media.RELATIVE_PATH else MediaStore.Video.Media.DATA
        projection += pathColumn
        val result = mutableListOf<VideoEntry>()
        resolver.query(
            collection,
            projection.toTypedArray(),
            null,
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val name = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val duration = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val size = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val mimeType = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val path = cursor.getColumnIndexOrThrow(pathColumn)
            while (cursor.moveToNext()) {
                val fileName = cursor.getString(name)?.ifBlank { "Vídeo sem título" } ?: "Vídeo sem título"
                val folderPath = normalizePath(cursor.getString(path).orEmpty())
                val folderName = folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Vídeos" }
                val episodeMatch = Regex("(?i)S(\\d{1,2})E(\\d{1,3})").find(fileName)
                    ?: Regex("(?i)(\\d{1,2})x(\\d{1,3})").find(fileName)
                    ?: Regex("(?i)(?:temporada|season)[ ._-]*(\\d+).*?(?:epis[oó]dio|episode|ep)[ ._-]*(\\d+)").find(fileName)
                val season = episodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                val episode = episodeMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                result += VideoEntry(
                    title = fileName.substringBeforeLast('.', fileName).replace(Regex("[._]+"), " ").trim(),
                    uri = ContentUris.withAppendedId(collection, cursor.getLong(id)),
                    folderPath = folderPath,
                    folderName = folderName,
                    durationMs = cursor.getLong(duration),
                    sizeBytes = cursor.getLong(size),
                    season = season,
                    episode = episode,
                    mimeType = cursor.getString(mimeType)
                )
            }
        }
        return result
    }

    fun scanSelectedTree(context: Context, treeUri: Uri): MediaSnapshot {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return MediaSnapshot(emptyList(), emptyList())
        val audio = mutableListOf<AudioTrack>()
        val videos = mutableListOf<VideoEntry>()
        val audioExt = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "weba")
        val videoExt = setOf("mp4", "m4v", "mkv", "webm", "3gp", "mpeg", "mpg")
        fun visit(directory: DocumentFile, depth: Int, relativePath: String) {
            if (depth > 12 || !directory.isDirectory) return
            val children = try {
                directory.listFiles()
            } catch (_: SecurityException) {
                return
            } catch (_: IllegalStateException) {
                return
            }
            children.forEach { file ->
                if (file.isDirectory) {
                    val childName = file.name?.takeIf(String::isNotBlank) ?: return@forEach
                    visit(file, depth + 1, listOf(relativePath, childName).filter(String::isNotBlank).joinToString("/"))
                } else if (file.isFile) {
                    val name = file.name ?: return@forEach
                    val ext = name.substringAfterLast('.', "").lowercase()
                    val folder = "SAF: $relativePath"
                    val folderName = relativePath.substringAfterLast('/').ifBlank { root.name ?: "Pasta selecionada" }
                    val modifiedSeconds = runCatching { file.lastModified() / 1000L }.getOrDefault(0L)
                    when (ext) {
                        in audioExt -> {
                            // SAF files do not always have MediaStore metadata. Read embedded tags
                            // and artwork so music selected from external folders is not shown as
                            // an untitled, zero-duration generic file.
                            val embedded = readEmbeddedAudioMetadata(
                                context = context,
                                uri = file.uri,
                                cacheKey = "saf-${file.uri.toString().hashCode()}-$modifiedSeconds"
                            )
                            audio += AudioTrack(
                                title = embedded.title?.takeIf(String::isNotBlank)
                                    ?: name.substringBeforeLast('.'),
                                artist = embedded.artist?.takeIf(String::isNotBlank) ?: "Artista desconhecido",
                                uri = file.uri,
                                folderPath = folder,
                                durationMs = readDuration(context, file.uri, "saf-audio-${file.uri}-${modifiedSeconds}"),
                                album = embedded.album?.takeIf(String::isNotBlank) ?: "Álbum desconhecido",
                                artworkUri = embedded.artworkUri,
                                dateAddedEpochSeconds = modifiedSeconds,
                                mimeType = file.type?.takeIf(String::isNotBlank) ?: downloadedMime(name)
                            )
                        }
                        in videoExt -> {
                            val match = Regex("(?i)S(\\d{1,2})E(\\d{1,3})").find(name)
                                ?: Regex("(?i)(\\d{1,2})x(\\d{1,3})").find(name)
                                ?: Regex("(?i)(?:temporada|season)[ ._-]*(\\d+).*?(?:epis[oó]dio|episode|ep)[ ._-]*(\\d+)").find(name)
                            videos += VideoEntry(
                                title = name.substringBeforeLast('.').replace(Regex("[._]+"), " ").trim(),
                                uri = file.uri,
                                folderPath = folder,
                                folderName = folderName,
                                durationMs = readDuration(context, file.uri, "saf-video-${file.uri}-${modifiedSeconds}"),
                                sizeBytes = runCatching { file.length() }.getOrDefault(0L),
                                season = match?.groupValues?.getOrNull(1)?.toIntOrNull(),
                                episode = match?.groupValues?.getOrNull(2)?.toIntOrNull(),
                                mimeType = file.type?.takeIf(String::isNotBlank) ?: downloadedMime(name)
                            )
                        }
                    }
                }
            }
        }
        val rootName = root.name?.takeIf(String::isNotBlank) ?: "Pasta selecionada"
        val pending = mutableListOf<PendingPlaylist>()
        fun collect(directory: DocumentFile, depth: Int, parent: String) {
            if (depth > 12 || !directory.isDirectory) return
            runCatching { directory.listFiles() }.getOrDefault(emptyArray()).forEach { file ->
                if (file.isDirectory) {
                    val name = file.name ?: return@forEach
                    collect(file, depth + 1, listOf(parent, name).filter(String::isNotBlank).joinToString("/"))
                } else {
                    val name = file.name ?: return@forEach
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                    if (ext in setOf("m3u", "m3u8", "pls", "wpl")) {
                        val entries = readPlaylistEntries(context, file.uri, ext)
                        if (entries.isNotEmpty()) pending += PendingPlaylist(file.uri.toString(), name.substringBeforeLast('.'), file.uri, parent, entries)
                    }
                }
            }
        }
        visit(root, 0, rootName)
        collect(root, 0, rootName)
        val playlists = pending.mapNotNull { p ->
            resolvePlaylistTracks(p.entries, p.parent, audio).takeIf { it.isNotEmpty() }?.let {
                DevicePlaylist(p.id, p.name, it, p.uri.toString())
            }
        }
        val videoPlaylists = pending.mapNotNull { p ->
            resolvePlaylistVideos(p.entries, p.parent, videos).takeIf { it.isNotEmpty() }?.let {
                DeviceVideoPlaylist(p.id, p.name, it, p.uri.toString())
            }
        }
        return MediaSnapshot(audio, videos, playlists, videoPlaylists)
    }

    private fun readEmbeddedAudioMetadata(
        context: Context,
        uri: Uri,
        cacheKey: String
    ): EmbeddedAudioMetadata {
        EmbeddedAudioMetadataCache.get(cacheKey)?.let { cached ->
            val artworkStillExists = cached.artworkUri?.path?.let { File(it).isFile } ?: (cached.artworkUri == null)
            if (artworkStillExists) return cached
        }

        val directory = File(context.cacheDir, "gaplin-audio-artwork")
        val retriever = MediaMetadataRetriever()
        val metadata = try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            val picture = retriever.embeddedPicture
            val artworkUri = if (
                picture != null && picture.isNotEmpty() && picture.size <= 8 * 1024 * 1024 &&
                (directory.isDirectory || directory.mkdirs())
            ) {
                val cached = File(directory, "$cacheKey.img")
                if (!cached.isFile || cached.length() != picture.size.toLong()) {
                    cached.outputStream().use { it.write(picture) }
                }
                Uri.fromFile(cached)
            } else null
            EmbeddedAudioMetadata(title, artist, album, artworkUri, genre)
        } catch (_: Exception) {
            EmbeddedAudioMetadata(null, null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
        EmbeddedAudioMetadataCache.put(cacheKey, metadata)
        return metadata
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/').trimEnd('/').ifBlank { "Armazenamento interno" }
}
