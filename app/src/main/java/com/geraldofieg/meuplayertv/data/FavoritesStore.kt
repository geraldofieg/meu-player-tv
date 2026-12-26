package com.geraldofieg.meuplayertv.data

import android.content.Context

class FavoritesStore(context: Context) {
    private val preferences = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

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
        return added
    }

    /** Acrescenta vários de uma vez, sem tirar os que já existem. Devolve quantos eram novos. */
    fun addAll(newIds: Collection<String>): Int {
        val current = ids()
        val updated = current + newIds
        preferences.edit().putStringSet("ids", updated).apply()
        return updated.size - current.size
    }

    fun ids(): Set<String> = preferences.getStringSet("ids", emptySet())?.toSet().orEmpty()
}
