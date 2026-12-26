package com.geraldofieg.meuplayertv.ui

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.XtreamClient
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.settings.AspectOption
import com.geraldofieg.meuplayertv.settings.SUBTITLE_SIZES
import com.geraldofieg.meuplayertv.settings.ScreenPrefs
import com.geraldofieg.meuplayertv.settings.SubtitleEdge

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private val prefs by lazy { ScreenPrefs(this) }

    private val sizeListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = applyAspect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        addSettingsButton()
    }

    override fun onStart() {
        super.onStart()
        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "O item não possui endereço de reprodução.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(XtreamClient.XTREAM_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
        val instance = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().also { builtPlayer ->
                builtPlayer.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        AppLog.e("PLAYER", "erro ao reproduzir: ${error.errorCodeName}: ${error.message}")
                        Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir este item.", Toast.LENGTH_LONG).show()
                    }
                })
                builtPlayer.setMediaItem(MediaItem.fromUri(url))
                builtPlayer.prepare()
                builtPlayer.playWhenReady = true
            }
        player = instance
        findViewById<PlayerView>(R.id.playerView).player = instance
        // Adicionado depois do PlayerView, para a proporção escolhida valer sobre a automática.
        instance.addListener(sizeListener)
        applyScreenPrefs()
    }

    override fun onStop() {
        findViewById<PlayerView>(R.id.playerView).player = null
        player?.release()
        player = null
        super.onStop()
    }

    /** Tecla Menu do controle abre os ajustes de tela e legenda. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            openSettings()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun openSettings() {
        ScreenSettingsDialog(this) { applyScreenPrefs() }.show()
    }

    private fun resId(name: String): Int = resources.getIdentifier(name, "id", packageName)

    private fun addSettingsButton() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        val bar = playerView.findViewById<ViewGroup>(resId("exo_basic_controls")) ?: return
        val button = Button(this).apply {
            text = "Tela / Legenda"
            textSize = 14f
            isFocusable = true
            setOnClickListener { openSettings() }
        }
        bar.addView(button, 0)
    }

    private fun applyScreenPrefs() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        val metrics = resources.displayMetrics
        val horizontal = (metrics.widthPixels * prefs.safeMargin / 100f).toInt()
        val vertical = (metrics.heightPixels * prefs.safeMargin / 100f).toInt()

        // Afasta os controles (tempo, engrenagem, botões) das bordas que a TV corta.
        playerView.findViewById<View>(resId("exo_controller"))?.setPadding(horizontal, vertical, horizontal, vertical)

        playerView.subtitleView?.apply {
            val preset = prefs.subtitleStyle
            val edge = when (preset.edge) {
                SubtitleEdge.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
                SubtitleEdge.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
                SubtitleEdge.SHADOW -> CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW
            }
            setApplyEmbeddedStyles(false)
            setApplyEmbeddedFontSizes(false)
            setStyle(CaptionStyleCompat(preset.textColor, preset.backgroundColor, Color.TRANSPARENT, edge, preset.edgeColor, null))
            setFractionalTextSize(SUBTITLE_SIZES[prefs.subtitleSizeIndex].second)
            setPadding(horizontal, 0, horizontal, vertical)
        }
        applyAspect()
    }

    private fun applyAspect() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        val option = prefs.aspect
        playerView.resizeMode = when (option) {
            AspectOption.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectOption.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val frame = playerView.findViewById<View>(resId("exo_content_frame")) as? AspectRatioFrameLayout ?: return
        val size = player?.videoSize
        val natural = if (size != null && size.width > 0 && size.height > 0) {
            size.width * size.pixelWidthHeightRatio / size.height
        } else {
            0f
        }
        val ratio = option.ratio ?: natural
        if (ratio > 0f) frame.setAspectRatio(ratio)
        applySize(playerView, frame)
    }

    /** Diminui a imagem de forma centralizada, para caber na TV. */
    private fun applySize(playerView: PlayerView, frame: View) {
        val width = playerView.width
        val height = playerView.height
        if (width == 0 || height == 0) {
            playerView.post { applySize(playerView, frame) }
            return
        }
        val horizontal = (width * (100 - prefs.sizePercent) / 200f).toInt()
        val vertical = (height * (100 - prefs.sizePercent) / 200f).toInt()
        val params = frame.layoutParams as? FrameLayout.LayoutParams ?: return
        if (params.leftMargin != horizontal || params.topMargin != vertical) {
            params.setMargins(horizontal, vertical, horizontal, vertical)
            frame.layoutParams = params
        }
    }

    companion object {
        const val EXTRA_URL = "stream_url"
        const val EXTRA_NAME = "stream_name"
    }
}
