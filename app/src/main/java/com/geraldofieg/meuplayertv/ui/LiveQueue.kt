package com.geraldofieg.meuplayertv.ui

/** Canal da lista que estava na tela quando o usuário abriu o player. */
data class LiveChannel(val id: String, val name: String, val url: String, val adult: Boolean = false)

/** Canal assistido e a lista em que ele estava, para o botão "último canal". */
data class Watched(val channel: LiveChannel, val channels: List<LiveChannel>, val since: Long)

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

    fun current(): LiveChannel? = channels.getOrNull(index)

    /* "Último canal": só conta o canal assistido por 10 segundos ou mais (quem só passa pelas setas não entra). */
    private const val MIN_WATCH_MS = 10_000L
    private var seen: List<Watched> = emptyList()
    private var playing: Watched? = null

    /** Avisa o canal que começou a passar ([channel] nulo = fechou o vídeo). Canal adulto nunca é guardado. */
    fun watching(channel: LiveChannel?, now: Long) {
        val before = playing
        if (before != null && channel?.id == before.channel.id) return
        if (before != null && !before.channel.adult && now - before.since >= MIN_WATCH_MS) {
            seen = (listOf(before) + seen.filter { it.channel.id != before.channel.id }).take(3)
        }
        playing = channel?.let { Watched(it, channels, now) }
    }

    /** O mais recente que não é o canal da tela. */
    fun previous(): Watched? = seen.firstOrNull { it.channel.id != current()?.id }

    /** Volta para o canal guardado; as setas passam a seguir a lista dele. */
    fun jumpTo(target: Watched): LiveChannel {
        channels = target.channels
        index = channels.indexOf(target.channel)
        lastWatchedId = target.channel.id
        return target.channel
    }

    /** Fonte trocada ou lista recarregada: os endereços guardados podem não valer mais. */
    fun forget() {
        seen = emptyList()
        playing = null
    }
}
