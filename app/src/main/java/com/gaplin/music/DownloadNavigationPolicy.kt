package com.gaplin.music

/**
 * Gabriel (2026-12-24): apertar para baixar NÃO muda de tela. O usuário
 * continua na pesquisa/conteúdo onde está, para baixar vários seguidos
 * sem ficar voltando; o retorno é uma faixa leve na própria tela, com
 * ação opcional "Ver downloads" para quem quiser ir à fila.
 */
object DownloadNavigationPolicy {

    /** Iniciar um download nunca navega: a seção atual é mantida. */
    fun sectionAfterDownloadStart(currentSection: String): String = currentSection

    /** Feedback curto exibido sem sair da tela. */
    fun startedMessage(title: String): String {
        val clean = title.trim()
        return if (clean.isEmpty()) {
            "Download iniciado — adicionado à fila."
        } else {
            "Download iniciado: $clean"
        }
    }
}
