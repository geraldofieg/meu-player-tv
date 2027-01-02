package com.geraldofieg.meuplayertv.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.geraldofieg.meuplayertv.debug.AppLog
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class SyncResult(val changed: Boolean = false, val firstFavorites: Boolean = false, val error: String? = null)

/**
 * Favoritos e "continuar assistindo" iguais em todos os aparelhos da casa.
 * Só vão os identificadores e as posições; usuário e senha do IPTV ficam no aparelho.
 * O banco é o Realtime Database do projeto Firebase "meu-player": as regras só abrem a gaveta
 * casas/<código>. O código é digitado no aparelho e nunca fica no repositório.
 */
object CloudSync {
    private const val BASE = "https://meu-player-977a3-default-rtdb.firebaseio.com"
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    /** Uma sincronização por vez. */
    private val executor = Executors.newSingleThreadExecutor()
    private val main by lazy { Handler(Looper.getMainLooper()) }

    private fun prefs(context: Context) = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    fun code(context: Context): String = prefs(context).getString("code", "").orEmpty()
    fun setCode(context: Context, code: String) = prefs(context).edit().putString("code", code.trim()).apply()

    /** Não faz nada se o aparelho não tiver código da casa. [done] é chamado na tela principal. */
    fun sync(context: Context, done: (SyncResult) -> Unit = {}) {
        val app = context.applicationContext
        val code = code(app)
        if (code.isEmpty()) return
        executor.execute {
            val result = runCatching { exchange(app, code) }.getOrElse {
                AppLog.w("SYNC", "não sincronizou: ${it.message}")
                SyncResult(error = "Não consegui sincronizar: ${it.message}")
            }
            main.post { done(result) }
        }
    }

    /** Caracteres que o banco não aceita no nome de uma gaveta. */
    fun validCode(code: String): Boolean = code.none { it in ".$#[]/" }

    private fun exchange(context: Context, code: String): SyncResult {
        val favorites = FavoritesStore(context)
        val progress = ProgressStore(context)
        val watched = WatchedStore(context)
        val url = BASE.toHttpUrl().newBuilder().addPathSegment("casas").addPathSegment("$code.json").build()

        // 1) Busca o que está na nuvem e aplica o que for mais novo que o do aparelho.
        val json = call(Request.Builder().url(url).build()).let { if (it == "null") JSONObject() else JSONObject(it) }
        val remoteFavorites = decodeFavorites(json.optJSONObject("fav"))
        val remoteProgress = decodeProgress(json.optJSONObject("prog"))
        val remoteWatched = decodeFavorites(json.optJSONObject("seen"))
        val hadFavorites = favorites.ids().isNotEmpty()
        val favoritesChanged = favorites.applyRemote(remoteFavorites)
        val progressChanged = progress.applyRemote(remoteProgress)

        val watchedChanged = watched.applyRemote(remoteWatched)

        // 2) Manda só o que o aparelho tem de mais novo, item por item, sem apagar o resto.
        val body = JSONObject()
        val newFavorites = encodeFavorites(newer(favorites.state(), remoteFavorites) { it.second })
        val newProgress = encodeProgress(newer(progress.state(), remoteProgress) { it.updatedAt })
        newFavorites.keys().forEach { body.put("fav/$it", newFavorites.get(it)) }
        newProgress.keys().forEach { body.put("prog/$it", newProgress.get(it)) }
        val newWatched = encodeFavorites(newer(watched.state(), remoteWatched) { it.second })
        newWatched.keys().forEach { body.put("seen/$it", newWatched.get(it)) }
        if (body.length() > 0) {
            call(Request.Builder().url(url).patch(body.toString().toRequestBody("application/json".toMediaType())).build())
        }
        AppLog.i("SYNC", "sincronizado; ${favorites.ids().size} favoritos")
        return SyncResult(favoritesChanged || progressChanged || watchedChanged, !hadFavorites && favorites.ids().isNotEmpty())
    }

    private fun call(request: Request): String = client.newCall(request).execute().use { response ->
        if (response.code == 401 || response.code == 403) error("o código não confere com o do banco")
        if (!response.isSuccessful) error("o servidor respondeu com HTTP ${response.code}")
        response.body?.string().orEmpty()
    }

    internal fun <T> newer(local: Map<String, T>, remote: Map<String, T>, time: (T) -> Long): Map<String, T> =
        local.filter { (id, value) -> remote[id]?.let { time(value) > time(it) } ?: true }

    internal fun encodeFavorites(state: Map<String, Pair<Boolean, Long>>): JSONObject = JSONObject().also { json ->
        state.forEach { (id, v) -> json.put(id, JSONArray().put(if (v.first) 1 else 0).put(v.second)) }
    }

    internal fun decodeFavorites(json: JSONObject?): Map<String, Pair<Boolean, Long>> =
        json?.keys()?.asSequence()?.associateWith { id ->
            val v = json.getJSONArray(id)
            (v.getInt(0) == 1) to v.getLong(1)
        }.orEmpty()

    internal fun encodeProgress(state: Map<String, Progress>): JSONObject = JSONObject().also { json ->
        state.forEach { (id, p) ->
            json.put(id, JSONArray().put(p.positionMs).put(p.durationMs).put(p.updatedAt).put(p.parentId.orEmpty()))
        }
    }

    internal fun decodeProgress(json: JSONObject?): Map<String, Progress> =
        json?.keys()?.asSequence()?.associateWith { id ->
            val v = json.getJSONArray(id)
            Progress(v.getLong(0), v.getLong(1), v.getLong(2), v.optString(3).ifBlank { null })
        }.orEmpty()
}
