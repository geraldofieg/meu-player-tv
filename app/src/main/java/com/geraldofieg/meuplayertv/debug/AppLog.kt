package com.geraldofieg.meuplayertv.debug

import android.content.Context
import android.os.Debug
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro (log) do aplicativo, salvo em arquivo no próprio aparelho.
 * Nunca grava usuário nem senha: trechos desse tipo são trocados por ***.
 */
object AppLog {
    private const val MAX_BYTES = 256 * 1024L
    private const val KEEP_BYTES = 128 * 1024L

    private val lock = Any()
    private var file: File? = null
    private val timeFormat = SimpleDateFormat("dd/MM HH:mm:ss.SSS", Locale("pt", "BR"))

    private val secretParam = Regex("(?i)\\b(password|username|pass|user)=[^&\\s\"']+")
    private val secretPath = Regex("/(live|movie|series)/[^/\\s]+/[^/\\s]+/")

    fun init(context: Context) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        file = File(dir, "meu-player-tv-log.txt")
    }

    fun path(): String = file?.absolutePath ?: "(log indisponível)"

    fun i(tag: String, message: String) = write("I", tag, message)
    fun w(tag: String, message: String) = write("W", tag, message)
    fun e(tag: String, message: String) = write("E", tag, message)

    fun redact(text: String): String =
        text.replace(secretParam) { "${it.groupValues[1]}=***" }
            .replace(secretPath) { "/${it.groupValues[1]}/***/***/" }

    /** Memória do app e atividade do coletor de lixo (quando o Android limpa a memória, a tela congela). */
    fun memory(): String {
        val rt = Runtime.getRuntime()
        val used = (rt.totalMemory() - rt.freeMemory()) / MB
        val max = rt.maxMemory() / MB
        val gc = runCatching {
            "gc=${Debug.getRuntimeStat("art.gc.gc-count")} gcTempo=${Debug.getRuntimeStat("art.gc.gc-time")}ms"
        }.getOrDefault("")
        return "memória ${used}/${max}MB $gc".trim()
    }

    fun readAll(): String = synchronized(lock) {
        val f = file ?: return ""
        runCatching { if (f.exists()) f.readText() else "" }.getOrDefault("")
    }

    fun clear() = synchronized(lock) {
        runCatching { file?.writeText("") }
        Unit
    }

    private fun write(level: String, tag: String, message: String) {
        val f = file ?: return
        synchronized(lock) {
            runCatching {
                if (f.length() > MAX_BYTES) trim(f)
                f.appendText("${timeFormat.format(Date())} $level/$tag: ${redact(message)}\n")
            }
        }
    }

    private fun trim(f: File) {
        RandomAccessFile(f, "r").use { raf ->
            val start = (raf.length() - KEEP_BYTES).coerceAtLeast(0)
            raf.seek(start)
            val bytes = ByteArray((raf.length() - start).toInt())
            raf.readFully(bytes)
            val text = String(bytes, Charsets.UTF_8)
            f.writeText(text.substringAfter('\n', text))
        }
    }

    private const val MB = 1024 * 1024
}
