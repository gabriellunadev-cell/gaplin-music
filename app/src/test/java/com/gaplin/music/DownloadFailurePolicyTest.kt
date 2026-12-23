package com.gaplin.music

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFailurePolicyTest {
    @Test
    fun botCheckIsNotReportedAsMissingCookies() {
        // Vídeo público barrado por anti-robô não é falta de login: a
        // mensagem antiga mandava importar cookies sem necessidade.
        val message = DownloadFailurePolicy.userMessage(
            raw = "ERROR: [youtube] g06J-Q08zH8: Sign in to confirm you're not a bot. " +
                "This helps protect our community.",
            hasOwnSession = false,
            isYouTube = true
        )
        assertTrue(message.contains("verificação anti-robô"))
        assertFalse(message.contains("Importe um arquivo de cookies"))
    }

    @Test
    fun realAccountContentStillAsksForOwnSession() {
        val message = DownloadFailurePolicy.userMessage(
            raw = "This video is available to this channel's members-only audience",
            hasOwnSession = false,
            isYouTube = true
        )
        assertTrue(message.contains("sessão autorizada"))
    }
}
