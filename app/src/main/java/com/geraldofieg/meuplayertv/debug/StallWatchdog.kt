package com.geraldofieg.meuplayertv.debug

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.concurrent.thread

/**
 * Vigia a tela do app. Se ela ficar mais de 2,5 s sem responder, anota em que ponto do código
 * ela está parada. Também anota a memória a cada 15 s.
 */
object StallWatchdog {
    @Volatile private var lastBeat = SystemClock.uptimeMillis()
    private var started = false

    fun start() {
        if (started) return
        started = true
        val main = Handler(Looper.getMainLooper())
        val beat = object : Runnable {
            override fun run() {
                lastBeat = SystemClock.uptimeMillis()
                main.postDelayed(this, 500)
            }
        }
        main.post(beat)

        thread(name = "vigia-de-travamento", isDaemon = true) {
            var stalledSince = 0L
            var lastReport = 0L
            var lastMemory = 0L
            while (true) {
                runCatching { Thread.sleep(1000) }
                val now = SystemClock.uptimeMillis()
                val gap = now - lastBeat
                if (gap > 2500) {
                    if (stalledSince == 0L) stalledSince = lastBeat
                    if (now - lastReport >= 3000) {
                        lastReport = now
                        AppLog.w("TRAVADO", "tela sem responder há ${gap / 1000}s; ${AppLog.memory()}; parada em: ${mainStack()}")
                    }
                } else if (stalledSince != 0L) {
                    AppLog.w("TRAVADO", "tela voltou a responder depois de ${(now - stalledSince) / 1000}s")
                    stalledSince = 0L
                    lastReport = 0L
                }
                if (now - lastMemory >= 15_000) {
                    lastMemory = now
                    AppLog.i("MEM", AppLog.memory())
                }
            }
        }
    }

    private fun mainStack(): String =
        Looper.getMainLooper().thread.stackTrace
            .take(10)
            .joinToString(" <- ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
}
