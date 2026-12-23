package com.gaplin.music

/**
 * Detecção de conteúdo já baixado no aparelho.
 *
 * A fonte de verdade é a mesma lista que a aba Downloads mostra em
 * "Concluídos" (`YtDlpDownloadManager.listDownloaded()`, arquivos em
 * Downloads/Gaplin Music no MediaStore). O nome publicado pelo yt-dlp segue
 * o template "%(title).120B [%(id)s].%(ext)s", então o id do vídeo entre
 * colchetes no nome do arquivo identifica o conteúdo sem registro paralelo
 * que possa dessincronizar (ex.: depois de "Limpar histórico", que apaga só
 * os metadados das tarefas e mantém o arquivo).
 *
 * Pedido de Gabriel (2026-12-23): se já estiver baixado, avisar e pedir
 * confirmação antes de baixar de novo — nada de duplicado silencioso e nada
 * de bloqueio sem saída.
 */
internal object DownloadDuplicatePolicy {

    /** Id do YouTube extraído de uma URL, ou null se não for reconhecível. */
    fun youtubeVideoId(url: String): String? {
        val patterns = listOf(
            Regex("""[?&]v=([A-Za-z0-9_-]{6,})"""),
            Regex("""youtu\.be/([A-Za-z0-9_-]{6,})"""),
            Regex("""/shorts/([A-Za-z0-9_-]{6,})"""),
            Regex("""/live/([A-Za-z0-9_-]{6,})""")
        )
        return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.get(1) }
    }

    /**
     * Verdadeiro se algum arquivo já baixado corresponde ao item. Casa pelo
     * id do item (busca) ou pelo id extraído da URL (link colado e playlist
     * compartilhada, cujos ids internos são sintéticos).
     */
    fun isAlreadyDownloaded(
        downloadedFileNames: List<String>,
        itemId: String,
        itemUrl: String
    ): Boolean {
        val candidates = listOfNotNull(
            itemId.takeIf { it.isNotBlank() },
            youtubeVideoId(itemUrl)
        ).distinct()
        if (candidates.isEmpty()) return false
        return downloadedFileNames.any { fileName ->
            candidates.any { id -> fileName.contains("[$id]") }
        }
    }

    /** Itens do lote que já estão no aparelho (para o aviso em lote). */
    fun alreadyDownloadedItems(
        downloadedFileNames: List<String>,
        items: List<RemoteMediaResult>
    ): List<RemoteMediaResult> = items.filter {
        isAlreadyDownloaded(downloadedFileNames, it.id, it.url)
    }
}
