package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadNavigationPolicyTest {
    @Test
    fun startingDownloadKeepsCurrentSection() {
        // Baixar da pesquisa continua na pesquisa; do detalhe/fila idem.
        assertEquals("Pesquisar", DownloadNavigationPolicy.sectionAfterDownloadStart("Pesquisar"))
        assertEquals("Fila", DownloadNavigationPolicy.sectionAfterDownloadStart("Fila"))
        assertEquals("Concluídos", DownloadNavigationPolicy.sectionAfterDownloadStart("Concluídos"))
    }

    @Test
    fun startedMessageNamesTheContent() {
        assertTrue(
            DownloadNavigationPolicy.startedMessage("O Rappa - Anjos")
                .contains("O Rappa - Anjos")
        )
        assertTrue(
            DownloadNavigationPolicy.startedMessage("  ")
                .contains("adicionado à fila")
        )
    }
}
