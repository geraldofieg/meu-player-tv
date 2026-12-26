package com.geraldofieg.meuplayertv.ui

/** Canal da lista que estava na tela quando o usuário abriu o player. */
data class LiveChannel(val id: String, val name: String, val url: String)

/**
 * Lista de canais do grupo aberto (ex.: Favoritos), para trocar de canal dentro do player
 * e para a tela principal voltar com o foco no último canal assistido.
 * Fica só na memória: listas como "Todos" têm milhares de canais e não cabem na Intent.
 */
object LiveQueue {
    var channels: List<LiveChannel> = emptyList()
        private set
    var index: Int = -1

    /** Último canal que o player mostrou; a tela principal usa para devolver o foco. */
    var lastWatchedId: String? = null

    fun set(list: List<LiveChannel>, startId: String) {
        channels = list
        index = list.indexOfFirst { it.id == startId }
        lastWatchedId = startId
    }

    /** Anda [step] canais na lista, dando a volta no fim e no começo. */
    fun move(step: Int): LiveChannel? {
        if (channels.isEmpty() || index < 0) return null
        index = Math.floorMod(index + step, channels.size)
        return channels[index].also { lastWatchedId = it.id }
    }

    /** Pula direto para um canal da lista (usado ao voltar da telinha). */
    fun jumpTo(id: String) {
        val found = channels.indexOfFirst { it.id == id }
        if (found >= 0) {
            index = found
            lastWatchedId = id
        }
    }

    fun current(): LiveChannel? = channels.getOrNull(index)
}
