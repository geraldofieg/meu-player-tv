package com.geraldofieg.meuplayertv.data

import android.content.Context

class FavoritesStore(context: Context) {
    private val preferences = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)
    /** Quando cada item foi marcado ou desmarcado, para a sincronização entre aparelhos. */
    private val times = context.getSharedPreferences("favorite_times", Context.MODE_PRIVATE)

    fun contains(id: String): Boolean = ids().contains(id)

    fun toggle(id: String): Boolean {
        val updated = ids().toMutableSet()
        val added = if (updated.contains(id)) {
            updated.remove(id)
            false
        } else {
            updated.add(id)
            true
        }
        preferences.edit().putStringSet("ids", updated).apply()
        times.edit().putLong(id, System.currentTimeMillis()).apply()
        return added
    }

    /** Acrescenta vários de uma vez, sem tirar os que já existem. Devolve quantos eram novos. */
    fun addAll(newIds: Collection<String>): Int {
        val current = ids()
        val updated = current + newIds
        preferences.edit().putStringSet("ids", updated).apply()
        val now = System.currentTimeMillis()
        times.edit().apply { (updated - current).forEach { putLong(it, now) } }.apply()
        return updated.size - current.size
    }

    /** Estado de cada item: marcado ou não e quando mudou. Favorito antigo, sem data, vale 1. */
    fun state(): Map<String, Pair<Boolean, Long>> {
        val ids = ids()
        val saved = times.all
        return (ids + saved.keys).associateWith { (it in ids) to (saved[it] as? Long ?: 1L) }
    }

    /** Aplica o que veio de outro aparelho, só onde for mais novo. Devolve se algo mudou na tela. */
    fun applyRemote(remote: Map<String, Pair<Boolean, Long>>): Boolean {
        val local = state()
        val updated = ids().toMutableSet()
        val editor = times.edit()
        remote.forEach { (id, value) ->
            val (on, at) = value
            if (at > (local[id]?.second ?: 0L)) {
                if (on) updated.add(id) else updated.remove(id)
                editor.putLong(id, at)
            }
        }
        editor.apply()
        val changed = updated != ids()
        if (changed) preferences.edit().putStringSet("ids", updated).apply()
        return changed
    }

    fun ids(): Set<String> = preferences.getStringSet("ids", emptySet())?.toSet().orEmpty()
}
