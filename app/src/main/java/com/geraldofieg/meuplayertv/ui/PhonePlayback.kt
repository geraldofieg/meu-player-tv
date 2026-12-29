package com.geraldofieg.meuplayertv.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Rational
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.geraldofieg.meuplayertv.data.XtreamClient
import com.geraldofieg.meuplayertv.debug.AppLog

/** Recursos que só valem no celular (telinha na lista e janela flutuante). Na TV nada muda. */
object Device {
    fun isPhone(context: Context): Boolean {
        val pm = context.packageManager
        val mode = context.getSystemService(UiModeManager::class.java)?.currentModeType
        return pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) &&
            mode != Configuration.UI_MODE_TYPE_TELEVISION &&
            !pm.hasSystemFeature("amazon.hardware.fire_tv")
    }

    fun canFloat(context: Context): Boolean = Build.VERSION.SDK_INT >= 26 && isPhone(context) &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /**
     * Vídeo em tela cheia no celular: esconde a barra de cima (hora, sinal) e os botões do Android.
     * Arrastar o dedo a partir da borda mostra as barras por alguns segundos.
     */
    fun immersive(activity: Activity) {
        if (!isPhone(activity)) return
        val window = activity.window
        // Usa também a faixa ao lado da câmera, para não sobrar tarja de um lado só.
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** Encolhe a tela atual para a janela flutuante do Android. */
    fun float(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < 26 || !canFloat(activity)) return false
        return runCatching {
            activity.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build())
        }.onFailure { AppLog.e("PLAYER", "janela flutuante recusada: ${it.message}") }
            .getOrDefault(false)
    }
}

/**
 * O player do canal ao vivo enquanto ele passa da tela cheia para a telinha da lista (e de volta).
 * É sempre o mesmo player: a conta no servidor permite só 1 canal por vez.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object LivePlayer {
    private var held: ExoPlayer? = null
    var url: String? = null
        private set

    fun create(context: Context): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(XtreamClient.XTREAM_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        return ExoPlayer.Builder(context.applicationContext)
            // DefaultDataSource: internet pelo httpFactory e também os arquivos baixados no celular.
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context.applicationContext, httpFactory)))
            .build()
    }

    fun hold(player: ExoPlayer, streamUrl: String?) {
        if (held !== player) release()
        held = player
        url = streamUrl
    }

    fun peek(): ExoPlayer? = held

    /** Entrega o player a quem vai mostrar; a partir daí quem recebeu cuida de soltar. */
    fun take(): ExoPlayer? = held.also {
        held = null
    }

    fun release() {
        held?.release()
        held = null
        url = null
    }
}
