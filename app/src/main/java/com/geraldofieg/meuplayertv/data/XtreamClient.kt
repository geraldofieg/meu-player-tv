package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.model.AccountInfo
import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.ContentKind
import com.geraldofieg.meuplayertv.model.EpgEntry
import com.geraldofieg.meuplayertv.model.MediaDetails
import com.geraldofieg.meuplayertv.model.SeriesDetails
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

class XtreamClient(private val client: OkHttpClient) {
    companion object {
        // Crachá aceito pela maioria dos servidores Xtream; alguns recusam apps desconhecidos.
        const val XTREAM_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
    }

    suspend fun loadCatalog(profile: Profile): ContentCatalog = coroutineScope {
        validateProfile(profile)
        val live = async { loadLive(profile) }
        val movies = async { loadMovies(profile) }
        val series = async { loadSeries(profile) }
        val (liveItems, liveOrder) = live.await()
        val (movieItems, movieOrder) = movies.await()
        val (seriesItems, seriesOrder) = series.await()
        ContentCatalog(
            live = liveItems,
            movies = movieItems,
            series = seriesItems,
            liveCategories = liveOrder,
            movieCategories = movieOrder,
            seriesCategories = seriesOrder,
        )
    }

    /** Dados da conta: quantos canais ao mesmo tempo o servidor permite e quantos estão abertos agora. */
    suspend fun loadAccountInfo(profile: Profile): AccountInfo = withContext(Dispatchers.IO) {
        val raw = requestRaw(profile, "")
        parseAccountInfo(JSONObject(raw))
    }

    internal fun parseAccountInfo(root: JSONObject): AccountInfo {
        val info = root.optJSONObject("user_info") ?: return AccountInfo(null, null)
        fun number(key: String) = info.opt(key)?.toString()?.trim()?.toIntOrNull()
        return AccountInfo(number("max_connections"), number("active_cons"))
    }

    suspend fun loadSeriesDetails(profile: Profile, seriesId: Int): SeriesDetails = withContext(Dispatchers.IO) {
        val root = requestJson(profile, "get_series_info", mapOf("series_id" to seriesId.toString())) as? JSONObject
            ?: error("O servidor não devolveu os episódios esperados.")
        val details = parseDetails(root.optJSONObject("info"))
        val result = mutableListOf<TvContent>()

        fun addSeason(seasonKey: String, season: JSONArray) {
            for (index in 0 until season.length()) {
                val episode = season.optJSONObject(index) ?: continue
                val id = episode.optInt("id", -1)
                if (id < 0) continue
                val seasonNumber = episode.optString("season").ifBlank { seasonKey }
                val number = episode.optInt("episode_num", index + 1)
                val title = episode.optString("title").ifBlank { "Episódio $number" }
                val extension = episode.optString("container_extension", "mp4").safeExtension()
                val info = episode.optJSONObject("info")
                result += TvContent(
                    id = "xtream:episode:$id",
                    name = title,
                    group = "Temporada $seasonNumber • Episódio $number",
                    logoUrl = info?.optString("movie_image")?.cleanUrl(),
                    streamUrl = streamUrl(profile, "series", id, extension),
                    kind = ContentKind.EPISODE,
                    plot = info?.optString("plot")?.cleanText()?.ifBlank { null },
                )
            }
        }

        when (val episodes = root.opt("episodes")) {
            is JSONObject -> episodes.keys().forEach { key -> episodes.optJSONArray(key)?.let { addSeason(key, it) } }
            is JSONArray -> for (i in 0 until episodes.length()) {
                episodes.optJSONArray(i)?.let { addSeason((i + 1).toString(), it) }
            }
        }
        SeriesDetails(
            details = details,
            episodes = result.sortedWith(compareBy<TvContent>({ seasonNumber(it.group) }, { episodeNumber(it.group) })),
        )
    }

    suspend fun loadMovieDetails(profile: Profile, vodId: Int): MediaDetails = withContext(Dispatchers.IO) {
        val root = requestJson(profile, "get_vod_info", mapOf("vod_id" to vodId.toString())) as? JSONObject
            ?: return@withContext MediaDetails()
        parseDetails(root.optJSONObject("info"))
    }

    /** Programa atual e os próximos de um canal (EPG curto do Xtream). */
    suspend fun loadShortEpg(profile: Profile, streamId: Int, limit: Int = 4): List<EpgEntry> = withContext(Dispatchers.IO) {
        val root = runCatching {
            requestJson(profile, "get_short_epg", mapOf("stream_id" to streamId.toString(), "limit" to limit.toString()))
        }.getOrNull() as? JSONObject ?: return@withContext emptyList()
        parseEpg(root)
    }

    internal fun parseEpg(root: JSONObject): List<EpgEntry> {
        val listings = root.optJSONArray("epg_listings") ?: return emptyList()
        return buildList {
            for (i in 0 until listings.length()) {
                val item = listings.optJSONObject(i) ?: continue
                val start = item.optString("start_timestamp").toLongOrNull()?.times(1000) ?: continue
                val end = (item.optString("stop_timestamp").ifBlank { item.optString("end_timestamp") })
                    .toLongOrNull()?.times(1000) ?: continue
                add(
                    EpgEntry(
                        title = decodeEpgText(item.optString("title")),
                        description = decodeEpgText(item.optString("description")),
                        startMillis = start,
                        endMillis = end,
                    )
                )
            }
        }.sortedBy { it.startMillis }
    }

    /** O Xtream costuma mandar título e descrição do EPG em Base64. */
    internal fun decodeEpgText(value: String): String {
        if (value.isBlank()) return ""
        val looksBase64 = value.length % 4 == 0 && value.matches(Regex("^[A-Za-z0-9+/]+={0,2}$"))
        if (!looksBase64) return value.trim()
        return runCatching {
            String(android.util.Base64.decode(value, android.util.Base64.DEFAULT), Charsets.UTF_8).trim()
        }.getOrDefault(value.trim())
    }

    internal fun parseDetails(info: JSONObject?): MediaDetails {
        if (info == null) return MediaDetails()
        fun text(vararg keys: String) = keys.asSequence()
            .map { info.optString(it).cleanText() }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val release = text("releasedate", "releaseDate", "release_date", "year")
        return MediaDetails(
            plot = text("plot", "description", "overview"),
            genre = text("genre"),
            year = Regex("(\\d{4})").find(release)?.value.orEmpty(),
            duration = text("duration"),
            rating = text("rating", "rating_5based").takeUnless { it == "0" }.orEmpty(),
            cast = text("cast", "actors"),
            director = text("director"),
            coverUrl = text("cover_big", "movie_image", "cover").cleanUrl(),
            trailer = text("youtube_trailer", "trailer"),
        )
    }

    private fun String.cleanText(): String = trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()

    private fun String.cleanUrl(): String? = cleanText().takeIf { it.startsWith("http", ignoreCase = true) }

    private suspend fun loadLive(profile: Profile): Pair<List<TvContent>, List<String>> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_live_categories")
        val streams = requestArray(profile, "get_live_streams")
        val items = buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("stream_id", -1)
                if (id < 0) continue
                add(
                    TvContent(
                        id = "xtream:live:$id",
                        name = item.optString("name").ifBlank { "Canal $id" },
                        group = categoryName(categories, item),
                        logoUrl = item.optString("stream_icon").takeIf(String::isNotBlank),
                        streamUrl = streamUrl(profile, "live", id, "ts"),
                        kind = ContentKind.LIVE,
                        remoteId = id,
                    )
                )
            }
        }
        items to categoryOrder(categories, items)
    }

    private suspend fun loadMovies(profile: Profile): Pair<List<TvContent>, List<String>> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_vod_categories")
        val streams = requestArray(profile, "get_vod_streams")
        val items = buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("stream_id", -1)
                if (id < 0) continue
                val extension = item.optString("container_extension", "mp4").safeExtension()
                add(
                    TvContent(
                        id = "xtream:movie:$id",
                        name = item.optString("name").ifBlank { "Filme $id" },
                        group = categoryName(categories, item),
                        logoUrl = item.optString("stream_icon").takeIf(String::isNotBlank),
                        streamUrl = streamUrl(profile, "movie", id, extension),
                        kind = ContentKind.MOVIE,
                        remoteId = id,
                    )
                )
            }
        }
        items to categoryOrder(categories, items)
    }

    private suspend fun loadSeries(profile: Profile): Pair<List<TvContent>, List<String>> = withContext(Dispatchers.IO) {
        val categories = categories(profile, "get_series_categories")
        val streams = requestArray(profile, "get_series")
        val items = buildList {
            for (index in 0 until streams.length()) {
                val item = streams.optJSONObject(index) ?: continue
                val id = item.optInt("series_id", -1)
                if (id < 0) continue
                add(
                    TvContent(
                        id = "xtream:series:$id",
                        name = item.optString("name").ifBlank { "Série $id" },
                        group = categoryName(categories, item),
                        logoUrl = item.optString("cover").takeIf(String::isNotBlank),
                        kind = ContentKind.SERIES,
                        seriesId = id,
                    )
                )
            }
        }
        items to categoryOrder(categories, items)
    }

    /** Nome da categoria do item; aceita "category_id" e, se vazio, o primeiro de "category_ids". */
    internal fun categoryName(categories: Map<String, String>, item: JSONObject): String {
        val direct = item.optString("category_id").takeIf { it.isNotBlank() && it != "null" }
        val fromList = item.optJSONArray("category_ids")?.let { ids ->
            (0 until ids.length()).map { ids.optString(it) }.firstOrNull { categories.containsKey(it) }
        }
        val id = direct?.takeIf { categories.containsKey(it) } ?: fromList ?: direct
        return id?.let { categories[it] }.orEmpty().ifBlank { "Sem categoria" }
    }

    /** Ordem do servidor, só com categorias que têm itens; categorias desconhecidas vão para o fim. */
    internal fun categoryOrder(categories: Map<String, String>, items: List<TvContent>): List<String> {
        val used = items.mapTo(LinkedHashSet()) { it.group }
        val ordered = categories.values.filter { it in used }.distinct()
        return ordered + used.filter { it !in ordered }
    }

    private suspend fun categories(profile: Profile, action: String): Map<String, String> {
        val array = requestArray(profile, action)
        val result = LinkedHashMap<String, String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            result[item.optString("category_id")] = item.optString("category_name").trim()
        }
        return result
    }

    private suspend fun requestArray(profile: Profile, action: String): JSONArray {
        val raw = requestRaw(profile, action)
        val parsed = try {
            JSONTokener(raw).nextValue()
        } catch (e: Exception) {
            error("O servidor não respondeu em JSON para $action. Começo da resposta: ${raw.snippet()}")
        }
        return when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> {
                val userInfo = parsed.optJSONObject("user_info")
                if (userInfo != null && userInfo.optInt("auth", 1) == 0) {
                    error("O servidor recusou o usuário ou a senha.")
                }
                listOf(action, "categories", "data", "result", "items", "available_channels")
                    .firstNotNullOfOrNull { parsed.optJSONArray(it) }
                    ?: error("O servidor devolveu um objeto, não uma lista, em $action. Começo da resposta: ${raw.snippet()}")
            }
            else -> error("O servidor devolveu um formato inesperado em $action. Começo da resposta: ${raw.snippet()}")
        }
    }

    private suspend fun requestJson(
        profile: Profile,
        action: String,
        extra: Map<String, String> = emptyMap(),
    ): Any {
        val raw = requestRaw(profile, action, extra)
        val parsed = try {
            JSONTokener(raw).nextValue()
        } catch (e: Exception) {
            error("O servidor não respondeu em JSON para $action. Começo da resposta: ${raw.snippet()}")
        }
        if (parsed is JSONObject && parsed.has("user_info")) {
            val authenticated = parsed.optJSONObject("user_info")?.optInt("auth", 0) == 1
            if (!authenticated) error("O servidor recusou o usuário ou a senha.")
        }
        return parsed
    }

    private suspend fun requestRaw(
        profile: Profile,
        action: String,
        extra: Map<String, String> = emptyMap(),
    ): String = withContext(Dispatchers.IO) {
        val base = profile.serverUrl.normalizedBaseUrl()
        val builder = base.newBuilder()
            .addPathSegment("player_api.php")
            .addQueryParameter("username", profile.username)
            .addQueryParameter("password", profile.password)
        if (action.isNotEmpty()) builder.addQueryParameter("action", action)
        extra.forEach { (key, value) -> builder.addQueryParameter(key, value) }

        val started = System.nanoTime()
        val body = client.getFollowingJsRedirects(builder.build().toString(), XTREAM_USER_AGENT)
        AppLog.i("REDE", "${action.ifEmpty { "conta" }}: ${(System.nanoTime() - started) / 1_000_000}ms, ${body.length / 1024}KB; ${AppLog.memory()}")
        body
    }

    private fun String.snippet(): String =
        trim().replace(Regex("\\s+"), " ").take(300).maskCredentials()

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
