package com.geraldofieg.meuplayertv.data

import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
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

    suspend fun loadEpisodes(profile: Profile, seriesId: Int) = xtreamClient.loadEpisodes(profile, seriesId)

    private suspend fun loadM3u(url: String): ContentCatalog = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "MeuPlayerTV/0.1").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("A lista respondeu com HTTP ${response.code}.")
            val body = response.body ?: error("A lista veio vazia.")
            val declaredSize = body.contentLength()
            if (declaredSize > MAX_PLAYLIST_BYTES) error("A lista é maior que o limite de 20 MB.")
            val text = body.string()
            if (text.toByteArray().size > MAX_PLAYLIST_BYTES) error("A lista é maior que o limite de 20 MB.")
            M3uParser().parse(text)
        }
    }

    companion object {
        private const val MAX_PLAYLIST_BYTES = 20L * 1024 * 1024
    }
}
