package com.geraldofieg.meuplayertv.ui

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.XtreamClient

class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty()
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
                    Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir este item.", Toast.LENGTH_LONG).show()
                }
            })
            builtPlayer.setMediaItem(MediaItem.fromUri(url))
            builtPlayer.prepare()
            builtPlayer.playWhenReady = true
        }
        player = instance
        findViewById<PlayerView>(R.id.playerView).player = instance
    }

    override fun onStop() {
        findViewById<PlayerView>(R.id.playerView).player = null
        player?.release()
        player = null
        super.onStop()
    }

    companion object {
        const val EXTRA_URL = "stream_url"
        const val EXTRA_NAME = "stream_name"
    }
}
