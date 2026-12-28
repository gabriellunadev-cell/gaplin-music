package com.gaplin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeManualConfirmationPolicyTest {

    @Test
    fun `detecta falha anti-robo da fila`() {
        assertTrue(
            YoutubeManualConfirmationPolicy.isAntiRobotFailure(
                "O YouTube pediu uma verificação anti-robô para esta rede/sessão"
            )
        )
        assertTrue(
            YoutubeManualConfirmationPolicy.isAntiRobotFailure(
                "Sign in to confirm you're not a bot"
            )
        )
        assertFalse(YoutubeManualConfirmationPolicy.isAntiRobotFailure("HTTP Error 403"))
        assertFalse(YoutubeManualConfirmationPolicy.isAntiRobotFailure(null))
    }

    @Test
    fun `converte cookies da webview em netscape sem duplicar`() {
        val rows = YoutubeManualConfirmationPolicy.netscapeRows(
            mapOf(
                "https://www.youtube.com" to "VISITOR_INFO1_LIVE=abc; SAPISID=xyz; PREF=tz=UTC",
                "https://m.youtube.com" to "SAPISID=xyz2; YSC=123"
            )
        )
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.startsWith(".youtube.com\tTRUE\t/\tTRUE\t") })
        assertTrue(rows.any { it.endsWith("\tSAPISID\txyz2") })
        assertTrue(rows.all { it.split('\t').size == 7 })
    }

    @Test
    fun `sem cookie de sessao nao salva nada`() {
        val rows = YoutubeManualConfirmationPolicy.netscapeRows(
            mapOf("https://www.youtube.com" to "PREF=tz=UTC; CONSENT=YES+1")
        )
        assertTrue(rows.isEmpty())
        assertTrue(
            YoutubeManualConfirmationPolicy.netscapeRows(emptyMap()).isEmpty()
        )
    }
}
