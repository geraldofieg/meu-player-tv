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

    fun ids(): Set<String> = preferences.getStringSet("ids", emptySet())?.toSet().orEmpty()
}
