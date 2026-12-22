package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.ContentKind
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class XtreamClient(private val client: OkHttpClient) {
    suspend fun loadCatalog(profile: Profile): ContentCatalog = coroutineScope {
        validateProfile(profile)
        val live = async { loadLive(profile) }
        val movies = async { loadMovies(profile) }
        val series = async { loadSeries(profile) }
        ContentCatalog(live.await(), movies.await(), series.await())
    }

    suspend fun loadEpisodes(profile: Profile, seriesId: Int): List<TvContent> = withContext(Dispatchers.IO) {
        val root = requestJson(profile, "get_series_info", mapOf("series_id" to seriesId.toString())) as? JSONObject
            ?: error("O servidor não devolveu os episódios esperados.")
        val episodes = root.optJSONObject("episodes") ?: return@withContext emptyList()
        val result = mutableListOf<TvContent>()

        episodes.keys().forEach { seasonKey ->
            val season = episodes.optJSONArray(seasonKey) ?: return@forEach
            for (index in 0 until season.length()) {
                val episode = season.optJSONObject(index) ?: continue
                val id = episode.optInt("id", -1)
                if (id < 0) continue
                val number = episode.optInt("episode_num", index + 1)
                val title = episode.optString("title").ifBlank { "Episódio $number" }
                val extension = episode.optString("container_extension", "mp4").safeExtension()
                result += TvContent(
                    id = "xtream:episode:$id",
                    name = title,
                    group = "Temporada $seasonKey • Episódio $number",
                    streamUrl = streamUrl(profile, "series", id, extension),
                    kind = ContentKind.EPISODE,
                )
            }
        }
        result.sortedWith(compareBy<TvContent>({ seasonNumber(it.group) }, { episodeNumber(it.group) }))
    }

    private suspend fun loadLive(profile: Profile): List<TvContent> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_live_categories")
        val streams = requestArray(profile, "get_live_streams")
        buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("stream_id", -1)
                if (id < 0) continue
                add(
                    TvContent(
                        id = "xtream:live:$id",
                        name = item.optString("name").ifBlank { "Canal $id" },
                        group = categories[item.optString("category_id")].orEmpty().ifBlank { "Sem categoria" },
                        logoUrl = item.optString("stream_icon").takeIf(String::isNotBlank),
                        streamUrl = streamUrl(profile, "live", id, "ts"),
                        kind = ContentKind.LIVE,
                    )
                )
            }
        }
    }

    private suspend fun loadMovies(profile: Profile): List<TvContent> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_vod_categories")
        val streams = requestArray(profile, "get_vod_streams")
        buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("stream_id", -1)
                if (id < 0) continue
                val extension = item.optString("container_extension", "mp4").safeExtension()
                add(
                    TvContent(
                        id = "xtream:movie:$id",
                        name = item.optString("name").ifBlank { "Filme $id" },
                        group = categories[item.optString("category_id")].orEmpty().ifBlank { "Sem categoria" },
                        logoUrl = item.optString("stream_icon").takeIf(String::isNotBlank),
                        streamUrl = streamUrl(profile, "movie", id, extension),
                        kind = ContentKind.MOVIE,
                    )
                )
            }
        }
    }

    private suspend fun loadSeries(profile: Profile): List<TvContent> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_series_categories")
        val streams = requestArray(profile, "get_series")
        buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("series_id", -1)
                if (id < 0) continue
                add(
                    TvContent(
                        id = "xtream:series:$id",
                        name = item.optString("name").ifBlank { "Série $id" },
                        group = categories[item.optString("category_id")].orEmpty().ifBlank { "Sem categoria" },
                        logoUrl = item.optString("cover").takeIf(String::isNotBlank),
                        kind = ContentKind.SERIES,
                        seriesId = id,
                    )
                )
            }
        }
    }

    private suspend fun categories(profile: Profile, action: String): Map<String, String> {
        val array = requestArray(profile, action)
        return buildMap {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                put(item.optString("category_id"), item.optString("category_name"))
            }
        }
    }

    private suspend fun requestArray(profile: Profile, action: String): JSONArray {
        return requestJson(profile, action) as? JSONArray
            ?: error("O servidor devolveu um formato inesperado para $action.")
    }

    private suspend fun requestJson(
        profile: Profile,
        action: String,
        extra: Map<String, String> = emptyMap(),
    ): Any = withContext(Dispatchers.IO) {
        val base = profile.serverUrl.normalizedBaseUrl()
        val builder = base.newBuilder()
            .addPathSegment("player_api.php")
            .addQueryParameter("username", profile.username)
            .addQueryParameter("password", profile.password)
            .addQueryParameter("action", action)
        extra.forEach { (key, value) -> builder.addQueryParameter(key, value) }

        val request = Request.Builder()
            .url(builder.build())
            .header("User-Agent", "MeuPlayerTV/0.1")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("O servidor respondeu com HTTP ${response.code}.")
            val body = response.body?.string() ?: error("O servidor devolveu uma resposta vazia.")
            val parsed = JSONTokener(body).nextValue()
            if (parsed is JSONObject && parsed.has("user_info")) {
                val authenticated = parsed.optJSONObject("user_info")?.optInt("auth", 0) == 1
                if (!authenticated) error("O servidor recusou o usuário ou a senha.")
            }
            parsed
        }
    }

    internal fun streamUrl(profile: Profile, bucket: String, id: Int, extension: String): String {
        val base = profile.serverUrl.normalizedBaseUrl()
        return base.newBuilder()
            .addPathSegment(bucket)
            .addPathSegment(profile.username)
            .addPathSegment(profile.password)
            .addPathSegment("$id.${extension.safeExtension()}")
            .build()
            .toString()
    }

    private fun validateProfile(profile: Profile) {
        profile.serverUrl.normalizedBaseUrl()
        require(profile.username.isNotBlank()) { "Informe o usuário." }
        require(profile.password.isNotBlank()) { "Informe a senha." }
    }

    private fun String.normalizedBaseUrl(): HttpUrl {
        val normalized = trim().let { if (it.endsWith('/')) it else "$it/" }
        return normalized.toHttpUrlOrNull() ?: error("O endereço do servidor é inválido.")
    }

    private fun String.safeExtension(): String = lowercase()
        .filter { it.isLetterOrDigit() }
        .take(8)
        .ifBlank { "mp4" }

    private fun seasonNumber(group: String): Int = Regex("Temporada (\\d+)").find(group)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    private fun episodeNumber(group: String): Int = Regex("Episódio (\\d+)").find(group)?.groupValues?.get(1)?.toIntOrNull() ?: 0
}
