package com.gaplin.music

/**
 * Organização da aba Downloads (1.4.53): ordem da fila, filtros dos
 * concluídos e textos de progresso. Lógica pura, sem Android/Compose,
 * para ser testável em JVM.
 */
internal object DownloadListPolicy {

    val activeStatuses = setOf("Na fila", "Cancelando", "Verificando", "Preparando", "Baixando")
    val attentionStatuses = setOf("Falhou", "Cancelado")
    val finishedStatuses = setOf("Concluído", "Falhou", "Cancelado")

    /** 0 = ativo, 1 = precisa de atenção, 2 = histórico. */
    fun groupOf(status: String): Int = when (status) {
        in activeStatuses -> 0
        in attentionStatuses -> 1
        else -> 2
    }

    fun groupLabel(group: Int): String = when (group) {
        0 -> "Em andamento"
        1 -> "Precisam de atenção"
        else -> "Histórico"
    }

    /** Ativos primeiro (baixando na frente), depois falhas, depois histórico. */
    fun sortTasks(tasks: List<DownloadUiTask>): List<DownloadUiTask> =
        tasks.sortedWith(
            compareBy<DownloadUiTask> { groupOf(it.status) }
                .thenBy { if (it.status == "Baixando") 0 else 1 }
                .thenByDescending { it.progress }
        )

    /** Progresso médio só dos ativos; null quando não há ativo. */
    fun overallProgress(tasks: List<DownloadUiTask>): Float? {
        val active = tasks.filter { it.status in activeStatuses }
        if (active.isEmpty()) return null
        return active.map { it.progress.coerceIn(0f, 100f) }.average().toFloat()
    }

    /** ETA legível: "45s", "2min 10s", "1h 05min"; null se desconhecido. */
    fun etaLabel(etaSeconds: Long): String? {
        if (etaSeconds <= 0) return null
        return when {
            etaSeconds < 60 -> "${etaSeconds}s restantes"
            etaSeconds < 3600 -> "${etaSeconds / 60}min ${"%02d".format(etaSeconds % 60)}s restantes"
            else -> "${etaSeconds / 3600}h ${"%02d".format((etaSeconds % 3600) / 60)}min restantes"
        }
    }

    enum class CompletedFilter { TODOS, AUDIO, VIDEO }

    /** Busca sem acento/caixa nos concluídos + filtro áudio/vídeo. */
    fun filterCompleted(
        files: List<DownloadedMedia>,
        query: String,
        filter: CompletedFilter
    ): List<DownloadedMedia> {
        return files.filter { matchesCompleted(it.title, it.fileName, it.audioOnly, query, filter) }
    }

    fun matchesCompleted(
        title: String,
        fileName: String,
        audioOnly: Boolean,
        query: String,
        filter: CompletedFilter
    ): Boolean {
        val typeOk = when (filter) {
            CompletedFilter.TODOS -> true
            CompletedFilter.AUDIO -> audioOnly
            CompletedFilter.VIDEO -> !audioOnly
        }
        val needle = normalize(query.trim())
        val queryOk = needle.isEmpty() ||
            normalize(title).contains(needle) ||
            normalize(fileName).contains(needle)
        return typeOk && queryOk
    }

    /** Selo de formato a partir do nome do arquivo: MP3, M4A, MP4... */
    fun formatBadge(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").uppercase()
        return if (ext.length in 2..4) ext else "MÍDIA"
    }

    fun normalize(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
}
