package com.gaplin.music

import android.util.Log

/**
 * Log central do Gaplin Music (observabilidade mínima, 1.4.43).
 *
 * Regras:
 * - Nunca registrar dados do usuário: sem termos de busca, sem URLs com
 *   identificadores, sem cookies, sem caminhos de arquivo com nomes.
 *   Só mensagens de evento, contagens e códigos de erro.
 * - `d`/`i` só em builds debug (via BuildConfig.DEBUG); `w`/`e` sempre,
 *   para que falhas em produção apareçam no logcat do aparelho.
 * - O próximo passo é plugar um provedor de crash reporting aqui (ver
 *   `docs/OBSERVABILITY.md`): basta implementar `CrashReporter` e
 *   atribuir em `GaplinLog.reporter`. Sem conta criada até agora.
 */
object GaplinLog {
    private const val TAG = "Gaplin"

    /** Provedor opcional de crash reporting (nenhum por padrão). */
    interface CrashReporter {
        fun recordError(tag: String, message: String, error: Throwable?)
    }

    var reporter: CrashReporter? = null

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) Log.d("$TAG/$tag", message)
    }

    fun i(tag: String, message: String) {
        if (BuildConfig.DEBUG) Log.i("$TAG/$tag", message)
    }

    fun w(tag: String, message: String, error: Throwable? = null) {
        Log.w("$TAG/$tag", message, error)
    }

    fun e(tag: String, message: String, error: Throwable? = null) {
        Log.e("$TAG/$tag", message, error)
        reporter?.recordError(tag, message, error)
    }
}
