package com.geraldofieg.meuplayertv.data

import android.content.Context

/** Onde o usuário parou em um filme ou episódio. [parentId] é a série, no caso de episódios. */
data class Progress(
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val parentId: String? = null,
)

/** Guarda no aparelho o ponto em que cada filme ou episódio foi interrompido. */
class ProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)

    fun get(id: String): Progress? = prefs.getString(PREFIX + id, null)?.let(::decode)

    fun save(id: String, positionMs: Long, durationMs: Long, parentId: String?) {
        prefs.edit()
            .putString(PREFIX + id, encode(Progress(positionMs, durationMs, System.currentTimeMillis(), parentId)))
            .apply()
    }

    fun clear(id: String) {
        prefs.edit().remove(PREFIX + id).apply()
    }

    fun all(): Map<String, Progress> = buildMap {
        prefs.all.forEach { (key, value) ->
            if (key.startsWith(PREFIX) && value is String) decode(value)?.let { put(key.removePrefix(PREFIX), it) }
        }
    }

    companion object {
        private const val PREFIX = "p:"
        const val MIN_POSITION_MS = 15_000L
        const val FINISHED_REMAINING_MS = 60_000L

        internal fun encode(p: Progress): String =
            listOf(p.positionMs, p.durationMs, p.updatedAt, p.parentId.orEmpty()).joinToString("|")

        internal fun decode(text: String): Progress? {
            val parts = text.split("|")
            if (parts.size < 3) return null
            return Progress(
                positionMs = parts[0].toLongOrNull() ?: return null,
                durationMs = parts[1].toLongOrNull() ?: return null,
                updatedAt = parts[2].toLongOrNull() ?: return null,
                parentId = parts.getOrNull(3)?.takeIf { it.isNotBlank() },
            )
        }

        /** Falta menos de 1 minuto para acabar (ou mais de 95% assistido): conta como terminado. */
        fun isFinished(positionMs: Long, durationMs: Long): Boolean =
            durationMs > 0 && (durationMs - positionMs < FINISHED_REMAINING_MS || positionMs * 100 / durationMs >= 95)

        /** Vale a pena oferecer "continuar": passou de 15 s e ainda não terminou. */
        fun shouldResume(p: Progress): Boolean = p.positionMs >= MIN_POSITION_MS && !isFinished(p.positionMs, p.durationMs)

        fun format(ms: Long): String {
            val total = (ms / 1000).coerceAtLeast(0)
            val hours = total / 3600
            val minutes = (total % 3600) / 60
            val seconds = total % 60
            return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
        }
    }
}
