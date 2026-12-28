package com.gaplin.music

/**
 * Confirmação manual anti-robô do YouTube (pedido do Gabriel, 2026-12-28).
 *
 * Quando todas as rotas automáticas caem no bot-check, o usuário confirma
 * manualmente na página oficial do YouTube aberta dentro do Gaplin
 * (WebView). O app nunca pede senha: se o Google pedir login, é na página
 * oficial dele. Depois da confirmação, só os cookies de youtube.com da
 * WebView são guardados no armazenamento privado (sem backup) para o
 * yt-dlp reusar a sessão, e a fila de downloads retoma sozinha.
 */
internal object YoutubeManualConfirmationPolicy {

    /** Página oficial aberta para a confirmação manual. */
    const val CONFIRMATION_URL = "https://www.youtube.com/"

    /** Origens lidas da WebView após a confirmação. */
    val cookieOrigins: List<String> = listOf(
        "https://www.youtube.com",
        "https://m.youtube.com",
        "https://music.youtube.com"
    )

    private val antiRobotMarkers = listOf(
        "verificação anti-robô",
        "not a bot",
        "sign in to confirm"
    )

    /** Verdadeiro se a falha da fila é o bot-check que a confirmação resolve. */
    fun isAntiRobotFailure(error: String?): Boolean {
        val value = error?.lowercase() ?: return false
        return antiRobotMarkers.any(value::contains)
    }

    /**
     * Converte os cabeçalhos `Cookie` da WebView (origem -> "a=1; b=2") em
     * linhas Netscape só de youtube.com, sem duplicar nome. Valores nunca
     * são registrados em log. Retorna lista vazia se não houver sessão.
     */
    fun netscapeRows(cookieHeadersByOrigin: Map<String, String?>): List<String> {
        val byName = linkedMapOf<String, String>()
        cookieHeadersByOrigin.values.forEach { header ->
            header.orEmpty().split(';').forEach { part ->
                val pair = part.trim()
                val separator = pair.indexOf('=')
                if (separator <= 0) return@forEach
                val name = pair.substring(0, separator).trim()
                val value = pair.substring(separator + 1).trim()
                if (name.isEmpty() || value.isEmpty()) return@forEach
                if (name.any { it == '\t' || it == '\n' || it == '\r' }) return@forEach
                if (value.any { it == '\t' || it == '\n' || it == '\r' }) return@forEach
                byName[name] = value
            }
        }
        // Sem cookie de sessão/visitante não há confirmação aproveitável.
        val sessionNames = setOf("SAPISID", "__Secure-3PAPISID", "SID", "VISITOR_INFO1_LIVE", "LOGIN_INFO")
        if (byName.keys.none { it in sessionNames }) return emptyList()
        val expires = (System.currentTimeMillis() / 1000L) + 180L * 24 * 3600
        return byName.map { (name, value) ->
            ".youtube.com\tTRUE\t/\tTRUE\t$expires\t$name\t$value"
        }
    }
}
