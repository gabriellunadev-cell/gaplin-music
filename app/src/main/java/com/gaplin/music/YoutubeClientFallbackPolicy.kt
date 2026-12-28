package com.gaplin.music

/**
 * Cadeia de clientes do YouTube para validação e download.
 *
 * Evidência (2026-12-23, yt-dlp 2026.11.23 pinado, vídeos públicos que
 * falhavam no tablet com mensagem de sessão/cookies): com
 * `player_client=default,tv,android_vr`, o `default` expande para
 * tv_samsung+visionos; o tv_samsung tem os formatos pulados por exigir
 * PO token de GVS, o cliente tv responde "The page needs to be reloaded" e
 * o `bestaudio` escolhe a faixa só-áudio 251 (visionos), cuja transferência
 * pode voltar HTTP 403 sem PO token. O yt-dlp não cai para o próximo
 * formato/cliente quando a transferência falha, então um único 403 ou
 * bot-check ("Sign in to confirm you're not a bot", que NÃO é login real —
 * os vídeos são públicos, sem restrição de idade) derrubava o download
 * inteiro, mesmo existindo o formato progressivo 18 do android_vr.
 *
 * A correção é tentar de novo, na mesma tarefa, com conjuntos de clientes
 * que não dependem de PO token, antes de declarar falha. Conteúdo que
 * exige conta de verdade (membros, idade, privado) não entra na cadeia:
 * nenhum cliente resolve e a mensagem de sessão continua correta.
 */
internal object YoutubeClientFallbackPolicy {

    /** Conjuntos de `player_client` em ordem de tentativa. */
    val clientAttempts: List<String> = listOf(
        // Qualidade máxima quando a rede/sessão não é bloqueada (1.4.50).
        "default,tv,android_vr",
        // Progressivo 360p sem faixa só-áudio e sem PO token de GVS.
        "android_vr",
        // Embutido costuma passar onde o web é barrado; android_vr de reserva.
        "tv_embedded,android_vr",
        // Clientes de música oferecem a faixa só-áudio por outra rota.
        "android_music,ios_music,android_vr",
        // Rotas extras sem PO token antes de pedir confirmação manual.
        "tv_downgraded,android_vr",
        "mweb,web_embedded,android_vr"
    )

    private val fallbackMarkers = listOf(
        "sign in to confirm",
        "please sign in",
        "not a bot",
        "login_required",
        "http error 403",
        "403: forbidden",
        "po token",
        "potoken",
        "proof of origin",
        "requested format is not available",
        "requested format not available",
        "no video formats found",
        "page needs to be reloaded",
        "this content isn't available, try again later"
    )

    private val realAuthMarkers = listOf(
        "members-only",
        "age-restricted",
        "confirm your age",
        "private video",
        "join this channel"
    )

    /**
     * Verdadeiro se vale tentar o próximo conjunto de clientes: erro de
     * bot-check/PO token/formato/403, mas nunca conteúdo que exige a conta
     * do usuário de verdade.
     */
    fun shouldTryNextClient(rawError: String): Boolean {
        val value = rawError.lowercase()
        if (realAuthMarkers.any(value::contains)) return false
        return fallbackMarkers.any(value::contains)
    }
}
