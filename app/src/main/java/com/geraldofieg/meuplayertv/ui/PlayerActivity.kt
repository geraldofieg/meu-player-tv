package com.geraldofieg.meuplayertv.ui

import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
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
import androidx.media3.common.C
import com.geraldofieg.meuplayertv.data.Progress
import com.geraldofieg.meuplayertv.data.ProgressStore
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

    // "Continuar de onde parou": só para filmes e episódios (itens com id); canais ao vivo não têm.
    private val itemId by lazy { intent.getStringExtra(EXTRA_ID) }
    private val parentId by lazy { intent.getStringExtra(EXTRA_PARENT_ID) }
    private val progress by lazy { ProgressStore(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var resumeAt = 0L
    private var askedToResume = false
    private var waitingForChoice = false
    /** Canal ao vivo: as setas trocam de canal na lista do grupo. */
    private val liveZap by lazy { intent.getBooleanExtra(EXTRA_LIVE_ZAP, false) && LiveQueue.current() != null }
    private var currentUrl: String? = null
    private var banner: TextView? = null
    private val hideBanner = Runnable { banner?.visibility = View.GONE }
    private val tuneNow = Runnable { LiveQueue.current()?.let { tune(it) } }

    // Telinha (PIP): o canal fixado continua passando no canto, sem som, enquanto a tela cheia troca de canal.
    private var pinned: LiveChannel? = null
    private var pip: ExoPlayer? = null
    private var pipBox: android.widget.LinearLayout? = null
    private var pipView: PlayerView? = null
    private var pipLabel: TextView? = null
    /** Dois canais ao mesmo tempo falharam nesta sessão: Menu só volta direto para o canal fixado (plano B). */
    private var pipBlocked = false
    private val backCloses = object : androidx.activity.OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closePip()
    }
    private val saver = object : Runnable {
        override fun run() {
            saveProgress()
            handler.postDelayed(this, SAVE_EVERY_MS)
        }
    }

    private val sizeListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = applyAspect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        addSettingsButton()
        if (liveZap) {
            // Canal ao vivo: os controles (pause etc.) só aparecem quando o usuário aperta OK,
            // nunca sozinhos ao trocar de canal, para dar para seguir zapeando sem esperar.
            findViewById<PlayerView>(R.id.playerView).controllerAutoShow = false
            addBanner()
            onBackPressedDispatcher.addCallback(this, backCloses)
        }
    }

    override fun onStart() {
        super.onStart()
        val url = currentUrl ?: intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrBlank()) {
            Toast.makeText(this, "O item não possui endereço de reprodução.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        if (waitingForChoice) return
        val saved = itemId?.let { progress.get(it) }
        if (!askedToResume && saved != null && ProgressStore.shouldResume(saved)) {
            askedToResume = true
            waitingForChoice = true
            askToResume(saved) { startAt ->
                waitingForChoice = false
                resumeAt = startAt
                startPlayback(url)
            }
            return
        }
        startPlayback(url)
    }

    private fun startPlayback(url: String) {
        currentUrl = url
        val instance = buildPlayer(url, resumeAt, isPip = false)
        player = instance
        findViewById<PlayerView>(R.id.playerView).player = instance
        // Adicionado depois do PlayerView, para a proporção escolhida valer sobre a automática.
        instance.addListener(sizeListener)
        applyScreenPrefs()
        if (itemId != null) handler.postDelayed(saver, SAVE_EVERY_MS)
    }

    private fun buildPlayer(url: String, startAt: Long, isPip: Boolean): ExoPlayer {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(XtreamClient.XTREAM_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build().also { builtPlayer ->
                builtPlayer.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        // Erro com a telinha aberta: pode ser o servidor ou o aparelho não aguentando dois canais.
                        val pipPlaying = pip != null
                        if (pipPlaying && (builtPlayer === pip || builtPlayer === player)) {
                            pipFailed(error.errorCode, "${error.errorCodeName}: ${error.message}", fromPip = builtPlayer === pip)
                            return
                        }
                        AppLog.e("PLAYER", "erro ao reproduzir: ${error.errorCodeName}: ${error.message}")
                        Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir este item.", Toast.LENGTH_LONG).show()
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        if (builtPlayer === pip && state == Player.STATE_ENDED) {
                            pipFailed(-1, "a telinha parou sozinha (o servidor pode ter cortado a segunda conexão)", fromPip = true)
                            return
                        }
                        if (state == Player.STATE_ENDED && !isPip) {
                            itemId?.let { progress.clear(it) }
                            resumeAt = 0L
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying && builtPlayer === pip) AppLog.i("PIP", "telinha tocando junto com a tela cheia")
                    }
                })
                if (isPip) builtPlayer.volume = 0f
                builtPlayer.setMediaItem(MediaItem.fromUri(url), startAt)
                builtPlayer.prepare()
                builtPlayer.playWhenReady = true
            }
    }

    private fun askToResume(saved: Progress, onChoice: (Long) -> Unit) {
        val view = layoutInflater.inflate(R.layout.dialog_resume, null)
        val duration = if (saved.durationMs > 0) " de ${ProgressStore.format(saved.durationMs)}" else ""
        view.findViewById<TextView>(R.id.resumeInfo).text = "Você parou em ${ProgressStore.format(saved.positionMs)}$duration."
        val continueButton = view.findViewById<Button>(R.id.resumeContinue)
        continueButton.text = "Continuar de ${ProgressStore.format(saved.positionMs)}"
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .setOnCancelListener { finish() }
            .create()
        dialog.setCanceledOnTouchOutside(false)
        continueButton.setOnClickListener {
            dialog.dismiss()
            AppLog.i("RETOMAR", "continuando de ${ProgressStore.format(saved.positionMs)}")
            onChoice(saved.positionMs)
        }
        view.findViewById<Button>(R.id.resumeRestart).setOnClickListener {
            dialog.dismiss()
            itemId?.let { progress.clear(it) }
            AppLog.i("RETOMAR", "começando do início")
            onChoice(0L)
        }
        dialog.show()
        val width = (resources.displayMetrics.widthPixels * 0.5f).toInt()
        dialog.window?.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        continueButton.requestFocus()
    }

    /** Guarda o ponto atual; se o filme está acabando, apaga o registro. */
    private fun saveProgress() {
        val id = itemId ?: return
        val current = player ?: return
        val position = current.currentPosition
        val duration = current.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        when {
            ProgressStore.isFinished(position, duration) -> progress.clear(id)
            position >= ProgressStore.MIN_POSITION_MS -> progress.save(id, position, duration, parentId)
        }
    }

    override fun onStop() {
        handler.removeCallbacks(saver)
        handler.removeCallbacks(tuneNow)
        player?.let { resumeAt = it.currentPosition.coerceAtLeast(0) }
        saveProgress()
        findViewById<PlayerView>(R.id.playerView).player = null
        player?.release()
        player = null
        if (pinned != null || pip != null) {
            AppLog.i("PIP", "player fechado; telinha desligada")
            closePip()
        }
        super.onStop()
    }

    /**
     * Canal ao vivo, com os controles escondidos: ▲ ◀ vão para o canal de cima da lista, ▼ ▶ para o de baixo.
     * Com os controles na tela (OK mostra), as setas andam pelos botões como antes.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (liveZap && event.keyCode == KeyEvent.KEYCODE_MENU) {
            // Menu liga a telinha; Menu de novo volta para o canal fixado.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (pinned == null) pinCurrent() else returnToPinned()
            }
            return true
        }
        if (liveZap && event.action == KeyEvent.ACTION_DOWN) {
            val step = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_UP -> -1
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_DOWN -> 1
                else -> 0
            }
            val controlsVisible = findViewById<PlayerView>(R.id.playerView).isControllerFullyVisible
            if (step != 0 && !controlsVisible) {
                zap(if (event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP) -1 else step)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Mostra o nome do canal na hora; só troca o vídeo quando o usuário para de apertar (evita travar). */
    private fun zap(step: Int) {
        val next = LiveQueue.move(step) ?: return
        findViewById<PlayerView>(R.id.playerView).hideController()
        showBanner(next)
        handler.removeCallbacks(tuneNow)
        handler.postDelayed(tuneNow, ZAP_DELAY_MS)
    }

    private fun tune(channel: LiveChannel) {
        if (pinned?.id == channel.id) {
            // Chegou no próprio canal da telinha: em vez de abrir duas vezes, ele volta para a tela cheia.
            returnToPinned()
            return
        }
        if (channel.url == currentUrl) return
        AppLog.i("PLAYER", "trocando de canal pela seta (${LiveQueue.index + 1}/${LiveQueue.channels.size})")
        title = channel.name
        currentUrl = channel.url
        findViewById<PlayerView>(R.id.playerView).hideController()
        player?.apply {
            setMediaItem(MediaItem.fromUri(channel.url))
            prepare()
            playWhenReady = true
        }
    }

    private fun addBanner() {
        val view = TextView(this).apply {
            setTextColor(Color.WHITE)
            setBackgroundColor(0xCC10131A.toInt())
            textSize = 20f
            setPadding(32, 16, 32, 16)
            visibility = View.GONE
        }
        val margin = (resources.displayMetrics.heightPixels * 0.06f).toInt()
        addContentView(view, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP or android.view.Gravity.START).apply {
            setMargins(margin, margin, margin, margin)
        })
        banner = view
        LiveQueue.current()?.let { showBanner(it) }
    }

    private fun showBanner(channel: LiveChannel) {
        val view = banner ?: return
        val pin = pinned?.let { "\n${if (pip != null) "Na telinha" else "Fixado"}: ${it.name}   Menu volta   Voltar fecha" }
            ?: "\nMenu: deixar este canal na telinha"
        view.text = "${LiveQueue.index + 1}/${LiveQueue.channels.size}  ${channel.name}\n▲ ◀ canal anterior   ▼ ▶ próximo canal$pin"
        view.visibility = View.VISIBLE
        handler.removeCallbacks(hideBanner)
        handler.postDelayed(hideBanner, BANNER_MS)
    }

    /** Fixa o canal atual na telinha do canto e leva a tela cheia para o próximo canal da lista. */
    private fun pinCurrent() {
        val current = LiveQueue.current() ?: return
        val main = player ?: return
        if (LiveQueue.channels.size < 2) {
            Toast.makeText(this, "Esta lista só tem um canal.", Toast.LENGTH_SHORT).show()
            return
        }
        handler.removeCallbacks(tuneNow)
        pinned = current
        backCloses.isEnabled = true
        val mainView = findViewById<PlayerView>(R.id.playerView)
        mainView.hideController()
        val next = LiveQueue.move(1) ?: return
        if (pipBlocked) {
            AppLog.i("PIP", "canal fixado sem telinha (plano B)")
            tune(next)
            showBanner(next)
            return
        }
        AppLog.i("PIP", "telinha ligada; ${AppLog.memory()}")
        ensurePipViews()
        // O canal atual muda de tela sem recarregar: o mesmo player passa a desenhar na telinha, sem som.
        main.removeListener(sizeListener)
        main.volume = 0f
        PlayerView.switchTargetView(main, mainView, pipView!!)
        pip = main
        pipLabel?.text = "${current.name}  •  Menu volta"
        pipBox?.visibility = View.VISIBLE
        title = next.name
        currentUrl = next.url
        val fresh = buildPlayer(next.url, 0L, isPip = false)
        player = fresh
        mainView.player = fresh
        fresh.addListener(sizeListener)
        applyAspect()
        showBanner(next)
    }

    /** Volta o canal fixado para a tela cheia, com som, e fecha a telinha. */
    private fun returnToPinned() {
        val target = pinned ?: return
        pinned = null
        backCloses.isEnabled = false
        handler.removeCallbacks(tuneNow)
        LiveQueue.jumpTo(target.id)
        val small = pip
        val mainView = findViewById<PlayerView>(R.id.playerView)
        if (small != null) {
            pip = null
            pipBox?.visibility = View.GONE
            player?.let {
                it.removeListener(sizeListener)
                it.release()
            }
            PlayerView.switchTargetView(small, pipView, mainView)
            small.volume = 1f
            small.addListener(sizeListener)
            player = small
            title = target.name
            currentUrl = target.url
            applyAspect()
            AppLog.i("PIP", "voltou para o canal da telinha")
        } else {
            tune(target)
            AppLog.i("PIP", "voltou para o canal fixado (sem telinha)")
        }
        showBanner(target)
    }

    /** Voltar com a telinha aberta: fecha só a telinha e fica no canal da tela cheia. */
    private fun closePip() {
        pinned = null
        backCloses.isEnabled = false
        pip?.let {
            pipView?.player = null
            it.release()
        }
        pip = null
        pipBox?.visibility = View.GONE
        AppLog.i("PIP", "telinha fechada")
    }

    /** Dois canais ao mesmo tempo não deram certo: avisa, anota o motivo e segue com o plano B. */
    private fun pipFailed(code: Int, detail: String, fromPip: Boolean) {
        if (pip == null) return
        val reason = when (code) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            -1 -> "o servidor não aceitou dois canais ao mesmo tempo"
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES -> "o aparelho não aguentou dois vídeos ao mesmo tempo"
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "a internet não deu conta de dois canais"
            else -> "motivo não identificado"
        }
        AppLog.w("PIP", "telinha falhou (${if (fromPip) "na telinha" else "na tela cheia"}): $reason; $detail; ${AppLog.memory()}")
        pipBlocked = true
        pip?.let {
            pipView?.player = null
            it.release()
        }
        pip = null
        pipBox?.visibility = View.GONE
        // A tela cheia tenta de novo, agora sozinha.
        currentUrl?.let { url ->
            player?.apply {
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
        }
        val name = pinned?.name.orEmpty()
        Toast.makeText(this, "A telinha não funcionou aqui: $reason. O Menu agora volta direto para $name.", Toast.LENGTH_LONG).show()
    }

    /** Telinha no canto inferior direito, com um quarto da largura da tela e borda azul. */
    private fun ensurePipViews() {
        if (pipBox != null) return
        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels * 0.25f).toInt()
        val border = (3 * metrics.density).toInt()
        val video = PlayerView(this).apply {
            useController = false
            isFocusable = false
            setShutterBackgroundColor(Color.BLACK)
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            // Sem isto a telinha ficaria escondida atrás do vídeo da tela cheia.
            (videoSurfaceView as? android.view.SurfaceView)?.setZOrderMediaOverlay(true)
        }
        val label = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(border * 2, border, border * 2, border)
        }
        val box = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundColor(androidx.core.content.ContextCompat.getColor(this@PlayerActivity, R.color.primary))
            setPadding(border, border, border, 0)
            visibility = View.GONE
            addView(video, android.widget.LinearLayout.LayoutParams(width - 2 * border, (width - 2 * border) * 9 / 16))
            addView(label, android.widget.LinearLayout.LayoutParams(-1, -2))
        }
        val margin = (metrics.heightPixels * 0.06f).toInt()
        addContentView(box, FrameLayout.LayoutParams(width, -2, android.view.Gravity.BOTTOM or android.view.Gravity.END).apply {
            setMargins(margin, margin, margin, margin)
        })
        pipBox = box
        pipView = video
        pipLabel = label
    }

    private fun openSettings() {
        ScreenSettingsDialog(this) { applyScreenPrefs() }.show()
    }

    private fun resId(name: String): Int = resources.getIdentifier(name, "id", packageName)

    /**
     * A engrenagem do player abre os ajustes de tela e legenda (antes era um botão à parte, e a engrenagem
     * só mudava a velocidade). Se o vídeo tiver mais de um idioma de áudio, ela oferece também a troca de áudio.
     */
    private fun addSettingsButton() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        playerView.findViewById<View>(resId("exo_settings"))?.setOnClickListener { openGearMenu() }
    }

    private fun openGearMenu() {
        val audios = audioOptions()
        if (audios.size < 2) {
            openSettings()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Ajustes")
            .setItems(arrayOf("Tela e legenda", "Idioma do áudio")) { _, which ->
                if (which == 0) openSettings() else chooseAudio(audios)
            }
            .show()
    }

    private data class AudioOption(val label: String, val group: androidx.media3.common.TrackGroup, val track: Int, val selected: Boolean)

    private fun audioOptions(): List<AudioOption> {
        val tracks = player?.currentTracks ?: return emptyList()
        val list = mutableListOf<AudioOption>()
        tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val language = format.language?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale("pt", "BR")) }
                val label = listOfNotNull(format.label, language).distinct().joinToString(" • ").ifBlank { "Áudio ${list.size + 1}" }
                list += AudioOption(label, group.mediaTrackGroup, i, group.isTrackSelected(i))
            }
        }
        return list
    }

    private fun chooseAudio(options: List<AudioOption>) {
        val current = options.indexOfFirst { it.selected }
        AlertDialog.Builder(this)
            .setTitle("Idioma do áudio")
            .setSingleChoiceItems(options.map { it.label }.toTypedArray(), current) { dialog, which ->
                val option = options[which]
                player?.let { p ->
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setOverrideForType(androidx.media3.common.TrackSelectionOverride(option.group, option.track))
                        .build()
                }
                AppLog.i("PLAYER", "áudio trocado para ${option.label}")
                dialog.dismiss()
            }
            .show()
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
        /** Id do filme ou episódio; sem ele (canal ao vivo) o app não guarda onde parou. */
        const val EXTRA_ID = "stream_item_id"
        /** Id da série, quando o item é um episódio. */
        const val EXTRA_PARENT_ID = "stream_parent_id"
        /** Canal ao vivo aberto de uma lista: liga a troca de canal pelas setas. */
        const val EXTRA_LIVE_ZAP = "stream_live_zap"
        private const val SAVE_EVERY_MS = 10_000L
        private const val ZAP_DELAY_MS = 600L
        private const val BANNER_MS = 4_000L
    }
}
