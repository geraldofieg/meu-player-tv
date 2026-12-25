package com.geraldofieg.meuplayertv.model

enum class SourceType { M3U, XTREAM }

enum class ContentKind { LIVE, MOVIE, SERIES, EPISODE }

data class Profile(
    val name: String,
    val type: SourceType,
    val m3uUrl: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
)

data class TvContent(
    val id: String,
    val name: String,
    val group: String,
    val logoUrl: String? = null,
    val streamUrl: String? = null,
    val kind: ContentKind,
    val seriesId: Int? = null,
)

data class ContentCatalog(
    val live: List<TvContent> = emptyList(),
    val movies: List<TvContent> = emptyList(),
    val series: List<TvContent> = emptyList(),
    /** Nomes das categorias na ordem enviada pelo servidor (ou de aparição na lista M3U). */
    val liveCategories: List<String> = emptyList(),
    val movieCategories: List<String> = emptyList(),
    val seriesCategories: List<String> = emptyList(),
) {
    fun all(): List<TvContent> = live + movies + series
}
