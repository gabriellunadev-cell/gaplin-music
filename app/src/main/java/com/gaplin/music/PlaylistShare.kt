package com.gaplin.music

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent

/**
 * Exportar/importar playlists compartilháveis (1.4.45, bloco 2).
 *
 * Tudo local: o JSON sai por intent do Android ou área de transferência, e
 * a importação cria a playlist local e enfileira os downloads com o
 * downloader que já existe ([DownloadExecutionRuntime.enqueue] — o mesmo
 * fluxo da tela de Downloads, sem duplicar lógica de download).
 *
 * Nenhuma chamada de rede aqui: a integração com a VPS vive em
 * `PlaylistShareService` e fica desativada por padrão.
 */

/**
 * Monta a playlist compartilhável a partir de uma playlist local: cada URI
 * vira um item com título, artista, tipo, link de download, capa e duração
 * — primeiro dos metadados guardados em [LocalPlaylist.tracks], depois dos
 * dados do catálogo. Itens importados ainda sem arquivo local (uri vazio)
 * entram com os metadados guardados na importação.
 */
fun LocalPlaylist.toSharedPlaylist(
    catalogTracks: List<AudioTrack>,
    author: String = ""
): SharedPlaylist {
    val metadataByUri = tracks.associateBy { it.uri }
    val fromUris = trackUris.map { uri ->
        val meta = metadataByUri[uri]
        val audio = catalogTracks.firstOrNull { it.uri.toString() == uri }
        when {
            meta != null -> SharedPlaylistItem(
                title = meta.title.ifBlank { audio?.title ?: uri.substringAfterLast('/') },
                artist = meta.artist.ifBlank { audio?.artist ?: "" },
                type = meta.type,
                downloadUrl = meta.downloadUrl,
                coverUrl = meta.coverUrl.ifBlank { audio?.artworkUri?.toString() ?: "" },
                durationMs = if (meta.durationMs > 0L) meta.durationMs else audio?.durationMs ?: 0L
            )
            audio != null -> SharedPlaylistItem(
                title = audio.title,
                artist = audio.artist,
                type = SharedMediaType.AUDIO,
                downloadUrl = "",
                coverUrl = audio.artworkUri?.toString() ?: "",
                durationMs = audio.durationMs
            )
            else -> SharedPlaylistItem(
                title = uri.substringAfterLast('/').ifBlank { "Faixa sem título" },
                artist = "",
                type = SharedMediaType.AUDIO,
                downloadUrl = "",
                coverUrl = "",
                durationMs = 0L
            )
        }
    }
    val pending = tracks.filter { it.uri.isBlank() }.map { meta ->
        SharedPlaylistItem(
            title = meta.title,
            artist = meta.artist,
            type = meta.type,
            downloadUrl = meta.downloadUrl,
            coverUrl = meta.coverUrl,
            durationMs = meta.durationMs
        )
    }
    return SharedPlaylist(
        id = id,
        name = name,
        description = "",
        author = author,
        items = fromUris + pending
    )
}

/** Compartilha a playlist via intent do Android (ACTION_SEND com o link e o JSON). */
fun sharePlaylistIntent(context: Context, shared: SharedPlaylist) {
    val text = "Playlist \"${shared.name}\" no Gaplin Music " +
        "(${shared.items.size} faixas):\n${shared.toShareLink()}\n\nJSON:\n${shared.toJsonString()}"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Playlist do Gaplin: ${shared.name}")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, "Compartilhar playlist"))
}

/** Copia um texto para a área de transferência (código ou JSON da playlist). */
fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/** Resultado da importação: quantos itens entraram na fila e quais não puderam baixar. */
data class SharedPlaylistImportReport(
    val playlistName: String,
    val totalItems: Int,
    val queued: Int,
    /** "Título — motivo" de cada item que não entrou na fila. */
    val failed: List<String>
)

/**
 * Enfileira o download de cada item da playlist compartilhada usando o
 * downloader existente. Áudio baixa só o áudio (mp3); vídeo baixa o vídeo
 * (720p). Itens sem link válido NÃO quebram a importação: entram em
 * [SharedPlaylistImportReport.failed] para a tela mostrar "não foi possível
 * baixar". Links repetidos na mesma playlist baixam uma só vez.
 */
suspend fun enqueueSharedPlaylistItems(
    context: Context,
    shared: SharedPlaylist
): SharedPlaylistImportReport {
    var queued = 0
    val failed = mutableListOf<String>()
    val seenUrls = mutableSetOf<String>()
    // Mesma fonte de verdade da aba Downloads: item que já está no aparelho
    // não baixa de novo em silêncio na importação; entra no relatório.
    val downloadedFileNames = runCatching {
        DownloadManagerProvider.get(context).listDownloaded().map { it.fileName }
    }.getOrDefault(emptyList())
    shared.items.forEach { item ->
        val url = item.downloadUrl.trim()
        when {
            url.isBlank() -> failed.add("${item.title} — sem link para baixar")
            !url.startsWith("https://") -> failed.add("${item.title} — link inválido (precisa começar com https://)")
            !seenUrls.add(url) -> failed.add("${item.title} — link repetido nesta playlist")
            DownloadDuplicatePolicy.isAlreadyDownloaded(downloadedFileNames, "", url) ->
                failed.add("${item.title} — já estava baixado neste aparelho, não baixou de novo")
            else -> {
                val result = RemoteMediaResult(
                    id = "shared-" + url.hashCode().toUInt().toString(),
                    title = item.title.ifBlank { "Mídia" },
                    author = item.artist,
                    duration = formatDurationText(item.durationMs),
                    thumbnailUrl = item.coverUrl.ifBlank { null },
                    url = url,
                    kind = RemoteMediaKind.VIDEO
                )
                runCatching {
                    DownloadExecutionRuntime.enqueue(
                        context = context,
                        item = result,
                        audioOnly = item.type == SharedMediaType.AUDIO,
                        videoHeight = 720,
                        audioFormat = "mp3"
                    )
                }.onSuccess { queued += 1 }
                    .onFailure { error ->
                        failed.add("${item.title} — ${error.message ?: "não foi possível enfileirar"}")
                    }
            }
        }
    }
    // Só contagens no log (regra do GaplinLog: nada de URLs ou dados do usuário).
    GaplinLog.i(
        "Share",
        "importação de playlist: $queued na fila, ${failed.size} sem download, de ${shared.items.size} itens"
    )
    return SharedPlaylistImportReport(
        playlistName = shared.name,
        totalItems = shared.items.size,
        queued = queued,
        failed = failed
    )
}

private fun formatDurationText(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSeconds = durationMs / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}
