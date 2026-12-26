package com.geraldofieg.meuplayertv.update

import android.content.Context
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Versão publicada no GitHub, lida do arquivo version.json que fica junto do APK. */
data class RemoteVersion(val code: Int, val name: String, val apkUrl: String)

/**
 * Procura e baixa versões novas do app.
 * O endereço do APK nunca muda: o número da versão fica dentro do app e no version.json.
 */
object AppUpdate {
    private const val BASE = "https://github.com/geraldofieg/meu-player-tv/releases/download/v0.1.0/"
    const val VERSION_URL = BASE + "version.json"
    const val APK_URL = BASE + "meu-player-tv-v0.1.0.apk"

    /** Intervalo entre checagens enquanto o app fica aberto. */
    const val CHECK_INTERVAL_MS = 6L * 60 * 60 * 1000

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    fun installedCode(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }

    fun installedName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    /** Lê o version.json. Roda fora da tela principal (chamar em Dispatchers.IO). */
    fun fetchRemote(): RemoteVersion {
        val request = Request.Builder()
            .url("$VERSION_URL?t=${System.currentTimeMillis()}")
            .header("Cache-Control", "no-cache")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("GitHub respondeu HTTP ${response.code}")
            return parse(response.body?.string().orEmpty())
        }
    }

    fun parse(json: String): RemoteVersion {
        val obj = JSONObject(json)
        val code = obj.getInt("versionCode")
        return RemoteVersion(
            code = code,
            name = obj.optString("versionName", code.toString()),
            apkUrl = obj.optString("apk", APK_URL).ifBlank { APK_URL },
        )
    }

    /** Baixa o APK para a pasta temporária do app. [onProgress] recebe 0..100, ou -1 se o tamanho for desconhecido. */
    fun download(context: Context, url: String, onProgress: (Int) -> Unit): File {
        val dir = File(context.externalCacheDir ?: context.cacheDir, "update").apply { mkdirs() }
        val target = File(dir, "meu-player-tv.apk")
        val partial = File(dir, "meu-player-tv.apk.part")
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("GitHub respondeu HTTP ${response.code}")
            val body = response.body ?: error("download vazio")
            val total = body.contentLength()
            var done = 0L
            var lastPercent = -2
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        val percent = if (total > 0) (done * 100 / total).toInt() else -1
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onProgress(percent)
                        }
                    }
                }
            }
            if (done < 100_000) error("arquivo baixado pequeno demais ($done bytes)")
        }
        target.delete()
        if (!partial.renameTo(target)) error("não foi possível salvar o arquivo baixado")
        return target
    }
}
