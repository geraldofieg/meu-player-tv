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
    /** Número do item no servidor Xtream (canal ou filme); usado para buscar EPG e sinopse. */
    val remoteId: Int? = null,
    /** Sinopse curta, quando o servidor já manda na lista (episódios). */
    val plot: String? = null,
)

/** Um programa do guia (EPG). Horários em milissegundos desde 1970. */
data class EpgEntry(
    val title: String,
    val description: String,
    val startMillis: Long,
    val endMillis: Long,
)

/** Informações de um filme ou série para a tela de detalhes. */
data class MediaDetails(
    val plot: String = "",
    val genre: String = "",
    val year: String = "",
    val duration: String = "",
    val rating: String = "",
    val cast: String = "",
    val director: String = "",
    val coverUrl: String? = null,
    /** Código do vídeo no YouTube (ou endereço completo), quando o servidor informa. */
    val trailer: String = "",
)

data class SeriesDetails(
    val details: MediaDetails,
    val episodes: List<TvContent>,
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

/** Limite de conexões da conta Xtream (null = o servidor não informou). */
data class AccountInfo(val maxConnections: Int?, val activeConnections: Int?)
