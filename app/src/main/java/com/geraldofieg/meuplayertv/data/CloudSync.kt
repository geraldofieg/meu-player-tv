package com.geraldofieg.meuplayertv.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.geraldofieg.meuplayertv.debug.AppLog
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
 */
object CloudSync {
    private const val URL = "https://minhas-financas-kappa-six.vercel.app/api/tv"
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

    private fun exchange(context: Context, code: String): SyncResult {
        val favorites = FavoritesStore(context)
        val progress = ProgressStore(context)
        val body = JSONObject()
            .put("codigo", code)
            .put("fav", encodeFavorites(favorites.state()))
            .put("prog", encodeProgress(progress.state()))
            .toString()
        val request = Request.Builder().url(URL).post(body.toRequestBody("text/plain; charset=utf-8".toMediaType())).build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val reason = runCatching { JSONObject(text).optString("erro") }.getOrNull()
                error(reason?.ifBlank { null } ?: "o servidor respondeu com HTTP ${response.code}")
            }
            val json = JSONObject(text)
            val hadFavorites = favorites.ids().isNotEmpty()
            val favoritesChanged = favorites.applyRemote(decodeFavorites(json.optJSONObject("fav")))
            val progressChanged = progress.applyRemote(decodeProgress(json.optJSONObject("prog")))
            AppLog.i("SYNC", "sincronizado; ${favorites.ids().size} favoritos")
            return SyncResult(favoritesChanged || progressChanged, !hadFavorites && favorites.ids().isNotEmpty())
        }
    }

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
