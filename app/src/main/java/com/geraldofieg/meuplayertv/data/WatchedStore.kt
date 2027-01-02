package com.geraldofieg.meuplayertv.data

import android.content.Context

/** Episódios já assistidos. Cada marca guarda quando mudou, para valer a mais nova entre os aparelhos. */
class WatchedStore(context: Context) {
    private val prefs = context.getSharedPreferences("watched", Context.MODE_PRIVATE)

    /** id -> (assistido, quando). É o que a sincronização manda. */
    fun state(): Map<String, Pair<Boolean, Long>> = prefs.all.mapNotNull { (id, value) ->
        (value as? String)?.let { decode(it) }?.let { id to it }
    }.toMap()

    fun ids(): Set<String> = state().filterValues { it.first }.keys

    fun set(ids: Collection<String>, watched: Boolean, at: Long = System.currentTimeMillis()) {
        prefs.edit().apply { ids.forEach { putString(it, encode(watched, at)) } }.apply()
    }

    /** Vídeo que chegou ao fim. Só episódios guardam a marca. */
    fun finished(id: String) {
        if (id.startsWith("xtream:episode:")) set(listOf(id), true)
    }

    /** Marca sem passar por cima de nada que já tenha sido marcado ou desmarcado. */
    fun seed(ids: Collection<String>): Boolean {
        val fresh = ids.filterNot { prefs.contains(it) }
        set(fresh, true, SEED_TIME)
        return fresh.isNotEmpty()
    }

    fun applyRemote(remote: Map<String, Pair<Boolean, Long>>): Boolean {
        val local = state()
        val newer = CloudSync.newer(remote, local) { it.second }
        prefs.edit().apply { newer.forEach { (id, v) -> putString(id, encode(v.first, v.second)) } }.apply()
        return newer.isNotEmpty()
    }

    companion object {
        /** Data "antiga" das marcas iniciais: qualquer escolha feita depois vence. */
        private const val SEED_TIME = 1L

        private fun encode(watched: Boolean, at: Long) = "${if (watched) 1 else 0}|$at"

        private fun decode(text: String): Pair<Boolean, Long>? =
            text.substringAfter('|').toLongOrNull()?.let { (text.substringBefore('|') == "1") to it }
    }
}
