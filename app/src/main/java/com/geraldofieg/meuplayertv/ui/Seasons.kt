package com.geraldofieg.meuplayertv.ui

import com.geraldofieg.meuplayertv.model.TvContent

/** Separa os episódios de uma série por temporada. */
object Seasons {
    /** Número da temporada, tirado de "Temporada N • Episódio M". */
    fun of(episode: TvContent): String = episode.group.substringBefore(" • ").removePrefix("Temporada ").trim()

    fun label(season: String): String = if (season == "0") "Especiais" else "Temp. $season"

    /**
     * Episódio em que a tela abre: o mexido por último (aberto neste aparelho ou com ponto de
     * parada vindo de outro). Sem nenhum, o primeiro. [touched] é id do episódio -> quando.
     */
    fun start(episodes: List<TvContent>, touched: Map<String, Long>): TvContent? =
        episodes.filter { it.id in touched }.maxByOrNull { touched.getValue(it.id) } ?: episodes.firstOrNull()
}
