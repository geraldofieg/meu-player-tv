package com.geraldofieg.meuplayertv.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import com.geraldofieg.meuplayertv.debug.AppLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** Um filme ou episódio baixado (ou na fila). [url] é apagado quando o download termina. */
data class Download(
    val id: String,
    val name: String,
    val info: String,
    val url: String,
    val file: String,
    val parentId: String? = null,
    val managerId: Long = -1,
    val done: Boolean = false,
    val failed: Boolean = false,
    val bytes: Long = 0,
)

/** Situação de um download, para as telas. */
data class DownloadState(val item: Download, val downloaded: Long, val total: Long, val waitingWifi: Boolean) {
    val percent: Int get() = if (total > 0) (downloaded * 100 / total).toInt().coerceIn(0, 100) else 0
    val active: Boolean get() = !item.done && !item.failed && item.managerId >= 0
    val label: String
        get() = when {
            item.done -> "Baixado · ${Downloads.size(item.bytes)}"
            item.failed -> "Não baixou. Tente de novo."
            item.managerId < 0 -> "Na fila"
            waitingWifi -> "Esperando o Wi-Fi"
            total > 0 -> "Baixando $percent% · ${Downloads.size(downloaded)} de ${Downloads.size(total)}"
            else -> "Começando a baixar…"
        }
}

/**
 * Downloads do celular. Quem baixa é o próprio Android (DownloadManager), um por vez, só no Wi-Fi,
 * numa pasta privada do app. As TVs não usam nada daqui.
 */
object Downloads {
    private const val PREFS = "downloads"
    private const val KEY = "items"
    private const val FOLDER = "baixados"
    /** Arquivo menor que isto não é vídeo: é página de erro do servidor. */
    private const val MIN_VIDEO_BYTES = 1_000_000L
    private const val SPARE_BYTES = 300_000_000L

    fun all(context: Context): List<Download> = decode(prefs(context).getString(KEY, null))

    fun get(context: Context, id: String): Download? = all(context).firstOrNull { it.id == id }

    /** Há download em andamento ou na fila. */
    fun busy(context: Context): Boolean = all(context).any { !it.done && !it.failed }

    /** Endereço do arquivo no celular, se já terminou de baixar. */
    fun localUrl(context: Context, id: String): String? {
        val item = get(context, id)?.takeIf { it.done } ?: return null
        val file = file(context, item)
        return if (file.exists()) Uri.fromFile(file).toString() else null
    }

    fun state(context: Context, item: Download): DownloadState {
        if (item.done || item.managerId < 0) return DownloadState(item, item.bytes, item.bytes, false)
        manager(context).query(DownloadManager.Query().setFilterById(item.managerId))?.use { cursor ->
            if (cursor.moveToFirst()) {
                fun long(column: String) = cursor.getLong(cursor.getColumnIndexOrThrow(column))
                val status = long(DownloadManager.COLUMN_STATUS).toInt()
                val reason = long(DownloadManager.COLUMN_REASON).toInt()
                return DownloadState(
                    item,
                    long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                    long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES),
                    status == DownloadManager.STATUS_PAUSED && reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI,
                )
            }
        }
        return DownloadState(item, 0, 0, false)
    }

    /** Põe na fila. Devolve a mensagem de erro, ou null se deu certo. */
    @Synchronized
    fun add(context: Context, id: String, name: String, info: String, url: String, parentId: String?, sizeHint: Long): String? {
        if (!url.startsWith("http", ignoreCase = true)) return "Este item não pode ser baixado."
        if (url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) return "Este item não pode ser baixado."
        val free = freeBytes(context)
        if (maxOf(sizeHint, 0) + SPARE_BYTES > free) return "Pouco espaço no celular (livre: ${size(free)})."
        remove(context, id)
        save(context, all(context) + Download(id, name, info, url, fileName(id, url), parentId))
        AppLog.i("DOWNLOAD", "na fila: $id")
        startNext(context)
        return null
    }

    /** Cancela o que está baixando ou apaga o que já foi baixado. */
    @Synchronized
    fun remove(context: Context, id: String) {
        val item = get(context, id) ?: return
        save(context, all(context).filterNot { it.id == id })
        if (item.managerId >= 0 && !item.done) manager(context).remove(item.managerId)
        file(context, item).delete()
        AppLog.i("DOWNLOAD", "removido: $id")
        startNext(context)
    }

    /** Confere o que terminou (ou foi cancelado pela notificação) e começa o próximo da fila. */
    @Synchronized
    fun refresh(context: Context) {
        var changed = false
        val updated = all(context).mapNotNull { item ->
            if (item.done) {
                if (file(context, item).exists()) return@mapNotNull item
                changed = true
                return@mapNotNull null
            }
            if (item.failed || item.managerId < 0) return@mapNotNull item
            val status = status(context, item.managerId)
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    changed = true
                    val length = file(context, item).length()
                    if (length >= MIN_VIDEO_BYTES) {
                        AppLog.i("DOWNLOAD", "terminou: ${item.id}, ${size(length)}")
                        item.copy(done = true, bytes = length, url = "")
                    } else {
                        AppLog.e("DOWNLOAD", "o servidor não mandou o vídeo: ${item.id}, $length bytes")
                        manager(context).remove(item.managerId)
                        item.copy(failed = true, managerId = -1)
                    }
                }
                DownloadManager.STATUS_FAILED -> {
                    changed = true
                    AppLog.e("DOWNLOAD", "falhou: ${item.id}")
                    manager(context).remove(item.managerId)
                    item.copy(failed = true, managerId = -1)
                }
                null -> {
                    changed = true
                    null
                }
                else -> item
            }
        }
        if (changed) save(context, updated)
        startNext(context)
    }

    private fun startNext(context: Context) {
        val items = all(context)
        if (items.any { !it.done && !it.failed && it.managerId >= 0 }) return
        val next = items.firstOrNull { !it.done && !it.failed } ?: return
        val started = runCatching {
            file(context, next).delete()
            val request = DownloadManager.Request(Uri.parse(next.url))
                .setTitle(next.name)
                .setDescription("Meu Player")
                .addRequestHeader("User-Agent", XtreamClient.XTREAM_USER_AGENT)
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, FOLDER, next.file)
            manager(context).enqueue(request)
        }.onFailure { AppLog.e("DOWNLOAD", "o Android recusou: ${it.javaClass.simpleName}") }
        val updated = started.fold(
            onSuccess = { next.copy(managerId = it) },
            onFailure = { next.copy(failed = true) },
        )
        save(context, items.map { if (it.id == next.id) updated else it })
    }

    private fun status(context: Context, managerId: Long): Int? =
        manager(context).query(DownloadManager.Query().setFilterById(managerId))?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)) else null
        }

    fun freeBytes(context: Context): Long =
        runCatching { StatFs(folder(context).path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    private fun folder(context: Context): File =
        (context.getExternalFilesDir(FOLDER) ?: File(context.filesDir, FOLDER)).apply { mkdirs() }

    private fun file(context: Context, item: Download) = File(folder(context), item.file)

    private fun manager(context: Context) = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(context: Context, items: List<Download>) {
        prefs(context).edit().putString(KEY, encode(items)).commit()
    }

    internal fun fileName(id: String, url: String): String {
        val extension = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase().filter { it.isLetterOrDigit() }.take(5).ifBlank { "mp4" }
        return id.replace(Regex("[^A-Za-z0-9]+"), "_").takeLast(60) + "_" + Integer.toHexString(id.hashCode()) + "." + extension
    }

    fun size(bytes: Long): String = when {
        bytes >= 1_000_000_000L -> String.format(Locale("pt", "BR"), "%.1f GB", bytes / 1e9)
        else -> "${bytes / 1_000_000} MB"
    }

    internal fun encode(items: List<Download>): String = JSONArray().apply {
        items.forEach {
            put(
                JSONObject().put("id", it.id).put("name", it.name).put("info", it.info).put("url", it.url)
                    .put("file", it.file).put("parent", it.parentId.orEmpty()).put("manager", it.managerId)
                    .put("done", it.done).put("failed", it.failed).put("bytes", it.bytes),
            )
        }
    }.toString()

    internal fun decode(text: String?): List<Download> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(text)
            (0 until array.length()).map { index ->
                val o = array.getJSONObject(index)
                Download(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    info = o.optString("info"),
                    url = o.optString("url"),
                    file = o.getString("file"),
                    parentId = o.optString("parent").ifBlank { null },
                    managerId = o.optLong("manager", -1),
                    done = o.optBoolean("done"),
                    failed = o.optBoolean("failed"),
                    bytes = o.optLong("bytes"),
                )
            }
        }.getOrDefault(emptyList())
    }
}

/** O Android avisa quando um download acaba, mesmo com o app fechado: daí começa o próximo. */
class DownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) Downloads.refresh(context)
    }
}
