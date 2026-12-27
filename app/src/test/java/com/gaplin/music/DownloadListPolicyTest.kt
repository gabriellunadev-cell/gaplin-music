package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadListPolicyTest {

    private fun task(id: String, status: String, progress: Float = 0f) = DownloadUiTask(
        id = id,
        title = id,
        source = RemoteMediaResult(id, id, "", "", null, "https://example.com/$id"),
        audioOnly = true,
        videoHeight = 0,
        audioFormat = "mp3",
        progress = progress,
        status = status
    )

    @Test
    fun `ativos primeiro baixando na frente falhas depois historico por ultimo`() {
        val sorted = DownloadListPolicy.sortTasks(
            listOf(
                task("done", "Concluído", 100f),
                task("failed", "Falhou", 40f),
                task("queued", "Na fila"),
                task("downloading", "Baixando", 55f),
                task("cancelled", "Cancelado", 10f)
            )
        )
        assertEquals(
            listOf("downloading", "queued", "failed", "cancelled", "done"),
            sorted.map { it.id }
        )
    }

    @Test
    fun `progresso geral so dos ativos`() {
        assertNull(DownloadListPolicy.overallProgress(listOf(task("done", "Concluído", 100f))))
        val overall = DownloadListPolicy.overallProgress(
            listOf(task("a", "Baixando", 50f), task("b", "Na fila", 0f), task("c", "Concluído", 100f))
        )
        assertEquals(25f, overall!!, 0.01f)
    }

    @Test
    fun `eta legivel`() {
        assertNull(DownloadListPolicy.etaLabel(0))
        assertEquals("45s restantes", DownloadListPolicy.etaLabel(45))
        assertEquals("2min 10s restantes", DownloadListPolicy.etaLabel(130))
        assertEquals("1h 05min restantes", DownloadListPolicy.etaLabel(3900))
    }

    @Test
    fun `busca concluido sem acento e filtro por tipo`() {
        assertTrue(
            DownloadListPolicy.matchesCompleted(
                "Música do Coração", "musica.mp3", true, "coracao",
                DownloadListPolicy.CompletedFilter.TODOS
            )
        )
        assertTrue(
            DownloadListPolicy.matchesCompleted(
                "Show ao vivo", "show.mp4", false, "",
                DownloadListPolicy.CompletedFilter.VIDEO
            )
        )
        assertTrue(
            !DownloadListPolicy.matchesCompleted(
                "Show ao vivo", "show.mp4", false, "",
                DownloadListPolicy.CompletedFilter.AUDIO
            )
        )
    }

    @Test
    fun `selo de formato`() {
        assertEquals("MP3", DownloadListPolicy.formatBadge("musica.mp3"))
        assertEquals("M4A", DownloadListPolicy.formatBadge("musica.m4a"))
        assertEquals("MÍDIA", DownloadListPolicy.formatBadge("semextensao"))
    }
}
