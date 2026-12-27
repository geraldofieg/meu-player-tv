package com.geraldofieg.meuplayertv

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.debug.StallWatchdog
import com.geraldofieg.meuplayertv.settings.SafeArea
import com.geraldofieg.meuplayertv.settings.ScreenPrefs
import com.geraldofieg.meuplayertv.ui.MainActivity
import com.geraldofieg.meuplayertv.ui.ParentalLock
import com.geraldofieg.meuplayertv.ui.PlayerActivity
import com.geraldofieg.meuplayertv.ui.TrailerActivity

class MeuPlayerApp : Application() {
    private var startedScreens = 0

    override fun onCreate() {
        super.onCreate()
        AppLog.init(this)
        AppLog.i("APP", "iniciado; Android ${Build.VERSION.SDK_INT}, ${Build.MODEL}; ${AppLog.memory()}")
        logPreviousExit()
        installCrashHandler()
        StallWatchdog.start()

        registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                AppLog.w("MEM", "Android pediu para liberar memória (nível $level); ${AppLog.memory()}")
            }
            override fun onLowMemory() {
                AppLog.w("MEM", "memória do aparelho muito baixa; ${AppLog.memory()}")
            }
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
        })
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(a: Activity, s: Bundle?) = AppLog.i("TELA", "${a.javaClass.simpleName} aberta")
            override fun onActivityResumed(a: Activity) {
                AppLog.i("TELA", "${a.javaClass.simpleName} em uso")
                // Player e trailer ocupam a tela toda; as outras telas respeitam a margem de segurança.
                if (a !is PlayerActivity && a !is TrailerActivity) SafeArea.apply(a, ScreenPrefs(a).safeMargin)
            }
            override fun onActivityDestroyed(a: Activity) = AppLog.i("TELA", "${a.javaClass.simpleName} fechada")
            override fun onActivityStarted(a: Activity) {
                startedScreens++
                // Voltou com conteúdo protegido aberto: fecha até chegar na lista, que pede a senha de novo.
                if (ParentalLock.relocked) {
                    if (a is MainActivity) ParentalLock.relocked = false else a.finish()
                }
            }
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) {
                startedScreens--
                if (startedScreens <= 0) {
                    startedScreens = 0
                    cameFromBackground = true
                    if (ParentalLock.unlocked) {
                        ParentalLock.lock()
                        ParentalLock.relocked = true
                    }
                    AppLog.i("APP", "app foi para segundo plano")
                }
            }
            override fun onActivitySaveInstanceState(a: Activity, s: Bundle) = Unit
        })
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val where = error.stackTrace.take(10).joinToString(" <- ") {
                "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
            }
            AppLog.e("CRASH", "o app fechou por erro em '${thread.name}': ${error.javaClass.name}: ${error.message}; ${AppLog.memory()}; em: $where")
            previous?.uncaughtException(thread, error)
        }
    }

    /** Android 11+ guarda por que o app foi encerrado da última vez (travamento, falta de memória, etc.). */
    private fun logPreviousExit() {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val prefs = getSharedPreferences("log", MODE_PRIVATE)
            val seen = prefs.getLong("last_exit_ts", 0L)
            val am = getSystemService(ActivityManager::class.java)
            val exits = am.getHistoricalProcessExitReasons(packageName, 0, 5).filter { it.timestamp > seen }
            exits.forEach { info ->
                val reason = when (info.reason) {
                    1 -> "saiu sozinho"
                    2 -> "encerrado por sinal"
                    3 -> "FALTA DE MEMÓRIA"
                    4 -> "ERRO (crash)"
                    5 -> "ERRO NATIVO"
                    6 -> "TELA TRAVADA (ANR)"
                    7 -> "erro de inicialização"
                    8 -> "encerrado por permissão"
                    10 -> "fechado pelo usuário"
                    13 -> "outro motivo"
                    else -> "código ${info.reason}"
                }
                AppLog.w("SAIDA", "da última vez o app terminou: $reason; ${info.description.orEmpty()}")
            }
            exits.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong("last_exit_ts", it).apply() }
        }
    }

    companion object {
        /** Verdadeiro quando o app saiu da tela (TV desligada, botão Home) e voltou; a tela principal recomeça do início. */
        @Volatile
        var cameFromBackground = false
    }
}
