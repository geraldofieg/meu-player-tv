package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.EpgEntry
import com.geraldofieg.meuplayertv.model.MediaDetails
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ContentRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
) {
    private val xtreamClient = XtreamClient(client)

    suspend fun load(profile: Profile): ContentCatalog = when (profile.type) {
        SourceType.M3U -> loadM3u(profile.m3uUrl)
        SourceType.XTREAM -> xtreamClient.loadCatalog(profile)
    }

    suspend fun loadAccountInfo(profile: Profile): com.geraldofieg.meuplayertv.model.AccountInfo? =
        if (profile.type == SourceType.XTREAM) xtreamClient.loadAccountInfo(profile) else null

    suspend fun loadSeriesDetails(profile: Profile, seriesId: Int) = xtreamClient.loadSeriesDetails(profile, seriesId)

    suspend fun loadMovieDetails(profile: Profile, vodId: Int): MediaDetails =
        if (profile.type == SourceType.XTREAM) xtreamClient.loadMovieDetails(profile, vodId) else MediaDetails()

    suspend fun loadShortEpg(profile: Profile, streamId: Int): List<EpgEntry> =
        if (profile.type == SourceType.XTREAM) xtreamClient.loadShortEpg(profile, streamId) else emptyList()

    private suspend fun loadM3u(url: String): ContentCatalog = withContext(Dispatchers.IO) {
        val text = client.getFollowingJsRedirects(url, XtreamClient.XTREAM_USER_AGENT)
        if (text.toByteArray().size > MAX_PLAYLIST_BYTES) error("A lista é maior que o limite de 20 MB.")
        if (!text.contains("#EXTM3U", ignoreCase = true) && !text.contains("#EXTINF", ignoreCase = true)) {
            val snippet = text.trim().replace(Regex("\\s+"), " ").take(300).maskCredentials()
            error("A resposta não parece uma lista M3U. Começo da resposta: $snippet")
        }
        val catalog = M3uParser().parse(text)
        if (catalog.live.isEmpty() && catalog.movies.isEmpty() && catalog.series.isEmpty()) {
            val snippet = text.trim().replace(Regex("\\s+"), " ").take(300).maskCredentials()
            error("A lista foi lida, mas veio sem itens. Começo da resposta: $snippet")
        }
        catalog
    }

    companion object {
        private const val MAX_PLAYLIST_BYTES = 20L * 1024 * 1024
    }
}
