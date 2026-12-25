package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.ContentKind
import com.geraldofieg.meuplayertv.model.TvContent
import java.security.MessageDigest

class M3uParser {
    private val attributePattern = Regex("([\\w-]+)=\"([^\"]*)\"")
    private val episodePattern = Regex("(?i)(?:s\\d{1,2}e\\d{1,3}|temporada\\s*\\d+|epis[oó]dio\\s*\\d+)")

    fun parse(text: String): ContentCatalog {
        val entries = mutableListOf<TvContent>()
        var pendingInfo: String? = null

        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> pendingInfo = line
                line.isNotBlank() && !line.startsWith("#") && pendingInfo != null -> {
                    parseEntry(pendingInfo.orEmpty(), line)?.let(entries::add)
                    pendingInfo = null
                }
            }
        }

        val live = entries.filter { it.kind == ContentKind.LIVE }
        val movies = entries.filter { it.kind == ContentKind.MOVIE }
        val series = entries.filter { it.kind == ContentKind.SERIES }
        return ContentCatalog(
            live = live,
            movies = movies,
            series = series,
            liveCategories = live.map { it.group }.distinct(),
            movieCategories = movies.map { it.group }.distinct(),
            seriesCategories = series.map { it.group }.distinct(),
        )
    }

    private fun parseEntry(info: String, url: String): TvContent? {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return null

        val attributes = attributePattern.findAll(info).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
        val name = attributes["tvg-name"]?.takeIf { it.isNotBlank() }
            ?: info.substringAfterLast(',', "Sem nome").trim().ifBlank { "Sem nome" }
        val group = attributes["group-title"].orEmpty().ifBlank { "Sem categoria" }
        val kind = classify(name, group, url)

        return TvContent(
            id = "m3u:${sha256(url)}",
            name = name,
            group = group,
            logoUrl = attributes["tvg-logo"],
            streamUrl = url,
            kind = kind,
        )
    }

    internal fun classify(name: String, group: String, url: String): ContentKind {
        val description = "$group $name".lowercase()
        val seriesWords = listOf("série", "series", "seriado", "temporada", "season", "episode", "episódio")
        val movieWords = listOf("filme", "filmes", "movie", "movies", "cinema", "vod")

        return when {
            seriesWords.any(description::contains) || episodePattern.containsMatchIn(name) -> ContentKind.SERIES
            movieWords.any(description::contains) -> ContentKind.MOVIE
            url.substringBefore('?').lowercase().endsWithAny(".mp4", ".mkv", ".avi", ".mov") -> ContentKind.MOVIE
            else -> ContentKind.LIVE
        }
    }

    private fun String.endsWithAny(vararg suffixes: String): Boolean = suffixes.any(::endsWith)

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }
}
