package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.TvContent

/** Separa os episódios de uma série por temporada. */
object Seasons {
    /** Número da temporada, tirado de "Temporada N • Episódio M". */
    fun of(episode: TvContent): String = episode.group.substringBefore(" • ").removePrefix("Temporada ").trim()

    fun label(season: String): String = if (season == "0") "Especiais" else "Temp. $season"

    /**
     * Episódio em que a tela abre: o mexido por último (aberto neste aparelho ou com ponto de
     * parada vindo de outro); se ele já foi assistido, o seguinte. Sem nenhum, o que vem depois
     * do último assistido. [touched] é id do episódio -> quando.
     */
    fun start(episodes: List<TvContent>, touched: Map<String, Long>, watched: Set<String> = emptySet()): TvContent? {
        val last = episodes.indices.filter { episodes[it].id in touched }.maxByOrNull { touched.getValue(episodes[it].id) }
        val index = when {
            last == null -> episodes.indexOfLast { it.id in watched } + 1
            episodes[last].id in watched -> last + 1
            else -> last
        }
        return episodes.getOrNull(index) ?: episodes.lastOrNull()
    }

    /** Parte da temporada já assistida, de 0 a 1. */
    fun share(episodes: List<TvContent>, watched: Set<String>): Float =
        if (episodes.isEmpty()) 0f else episodes.count { it.id in watched }.toFloat() / episodes.size

    /**
     * Pedido do Geraldo: em Emily em Paris, as temporadas 1 a 5 e o primeiro episódio da 6 já
     * começam como assistidos. Só vale em aparelho com o código da casa.
     */
    fun initialWatched(series: String, episodes: List<TvContent>): List<String> {
        if (!series.trim().lowercase().startsWith("emily em paris")) return emptyList()
        return episodes.filter {
            val season = of(it).toIntOrNull() ?: return@filter false
            season in 1..5 || (season == 6 && it.group.endsWith("Episódio 1"))
        }.map { it.id }
    }
}
