package com.gaplin.music

/**
 * Fila de downloads com vias paralelas (1.4.52).
 *
 * Antes era uma unica cadeia de unique work: um download por vez, e cada
 * musica esperava extracao + transferencia + conversao da anterior. Agora
 * sao [parallelLanes] cadeias independentes; os itens novos alternam de
 * via, entao ate 2 downloads rodam ao mesmo tempo e o total da fila cai
 * quase pela metade quando a rede nao e o gargalo. Dentro de cada via a
 * ordem e preservada e o cancelamento por flag continua valendo sem
 * derrubar os itens atras (mesma mecanica de antes, por via).
 */
internal object DownloadQueuePolicy {
    const val parallelLanes = 2

    fun queueName(sequence: Long): String {
        val lane = ((sequence % parallelLanes) + parallelLanes) % parallelLanes
        return "${DownloadExecutionRuntime.UNIQUE_QUEUE}-lane$lane"
    }
}
