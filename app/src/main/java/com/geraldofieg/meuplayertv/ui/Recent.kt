package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.TvContent

/**
 * "Adicionados recentemente": os 100 filmes ou séries mais novos, pela data que o servidor manda.
 * Os vídeos curtos de celular (Reel Short) ficam só no grupo deles.
 */
object Recent {
    private const val LIMIT = 100
    private val SHORTS = Regex("(reel|rio) ?short", RegexOption.IGNORE_CASE)

    fun pick(items: List<TvContent>): List<TvContent> =
        items.filter { it.added > 0 && !SHORTS.containsMatchIn(it.group) }
            .sortedByDescending { it.added }
            .take(LIMIT)
}
