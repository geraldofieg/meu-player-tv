package com.geraldofieg.meuplayertv.ui

import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.Lifecycle
import java.lang.ref.WeakReference
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.geraldofieg.meuplayertv.R
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import com.geraldofieg.meuplayertv.data.Progress
import com.geraldofieg.meuplayertv.data.CloudSync
import com.geraldofieg.meuplayertv.data.ProgressStore
import com.geraldofieg.meuplayertv.data.WatchedStore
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
    /** Faixa do canal ao vivo, só na TV (no celular valem os controles de toque). */
    private var liveBar: LiveBar? = null
    private val hideBar = Runnable { if (player?.playWhenReady != false) liveBar?.hide() }
    private var swallowOkUp = false
    private val hideBanner = Runnable { banner?.visibility = View.GONE }
    private val tuneNow = Runnable { LiveQueue.current()?.let { tune(it) } }
    private val saver = object : Runnable {
        override fun run() {
            saveProgress()
            handler.postDelayed(this, SAVE_EVERY_MS)
        }
    }

    private val phone by lazy { Device.isPhone(this) }
    private var floating = false

    private val playbackListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            AppLog.e("PLAYER", "erro ao reproduzir: ${error.errorCodeName}: ${error.message}")
            Toast.makeText(this@PlayerActivity, "Não foi possível reproduzir este item.", Toast.LENGTH_LONG).show()
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) {
                itemId?.let {
                    progress.clear(it)
                    WatchedStore(this@PlayerActivity).finished(it)
                }
                resumeAt = 0L
            }
        }
    }

    private val sizeListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) = applyAspect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Abriu outro vídeo com um ainda flutuando: fecha o antigo (a conta só permite 1 por vez).
        closeFloating()
        open = WeakReference(this)
        setContentView(R.layout.activity_player)
        Device.immersive(this)
        title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        addSettingsButton()
        ScreenPrefs.titleKey = if (liveZap) null else parentId ?: itemId
        if (!liveZap) addAspectButton()
        if (!liveZap && phone) addSubtitleButton()
        if (liveZap) {
            // Canal ao vivo: os controles (pause etc.) só aparecem quando o usuário aperta OK,
            // nunca sozinhos ao trocar de canal, para dar para seguir zapeando sem esperar.
            findViewById<PlayerView>(R.id.playerView).controllerAutoShow = false
            addBanner()
            if (!phone) addLiveBar()
        }
        if (liveZap && phone) {
            // No celular, Voltar leva para a lista com o canal continuando na telinha.
            onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    handOff()
                    finish()
                }
            })
        }
    }

    /** Depois de uma janela (ajustes, áudio, "continuar de") o Android traz as barras de volta: esconde de novo. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) Device.immersive(this)
    }

    /** Entrega o player, ainda tocando, para a telinha da tela principal. */
    private fun handOff() {
        val current = player ?: return
        handler.removeCallbacks(tuneNow)
        LiveQueue.current()?.let { tune(it) }
        current.removeListener(playbackListener)
        current.removeListener(sizeListener)
        findViewById<PlayerView>(R.id.playerView).player = null
        LivePlayer.hold(current, currentUrl)
        player = null
    }

    /** Botão Início do celular: o vídeo vai para a janela flutuante. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!waitingForChoice && player?.playWhenReady == true) Device.float(this)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        floating = isInPictureInPictureMode
        val playerView = findViewById<PlayerView>(R.id.playerView)
        playerView.useController = !floating && liveBar == null
        if (floating) {
            handler.removeCallbacks(hideBanner)
            banner?.visibility = View.GONE
        } else if (lifecycle.currentState == Lifecycle.State.CREATED) {
            // Fechou a janela flutuante no X: encerra o vídeo.
            finish()
        }
        playerView.post { applyAspect() }
    }

    override fun onDestroy() {
        if (open?.get() === this) open = null
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        ScreenPrefs.titleKey = if (liveZap) null else parentId ?: itemId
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
        // Vindo da telinha, o player já está tocando: só muda de tela, sem reconectar.
        val heldUrl = LivePlayer.url
        val reused = if (liveZap) LivePlayer.take() else null
        if (reused == null) LivePlayer.release()
        val instance = reused ?: LivePlayer.create(this)
        instance.addListener(playbackListener)
        if (reused == null || heldUrl != url || instance.playerError != null) {
            instance.setMediaItem(MediaItem.fromUri(url), resumeAt)
            instance.prepare()
        }
        instance.playWhenReady = true
        player = instance
        if (liveZap) LiveQueue.watching(LiveQueue.current(), SystemClock.elapsedRealtime())
        findViewById<PlayerView>(R.id.playerView).player = if (liveZap && phone) channelButtons(instance) else instance
        // Adicionado depois do PlayerView, para a proporção escolhida valer sobre a automática.
        instance.addListener(sizeListener)
        applyScreenPrefs()
        if (itemId != null) handler.postDelayed(saver, SAVE_EVERY_MS)
    }

    /** Celular, ao vivo: as setas ⏮ ⏭ da barra do player viram canal anterior e próximo canal. */
    private fun channelButtons(base: Player): Player = object : ForwardingPlayer(base) {
        override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
            .addAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT)
            .build()

        override fun isCommandAvailable(command: Int): Boolean =
            command == Player.COMMAND_SEEK_TO_PREVIOUS || command == Player.COMMAND_SEEK_TO_NEXT ||
                super.isCommandAvailable(command)

        override fun seekToPrevious() = zap(-1)

        override fun seekToNext() = zap(1)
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
            ProgressStore.isFinished(position, duration) -> {
                progress.clear(id)
                WatchedStore(this).finished(id)
            }
            position >= ProgressStore.MIN_POSITION_MS -> progress.save(id, position, duration, parentId)
        }
    }

    override fun onStop() {
        handler.removeCallbacks(saver)
        handler.removeCallbacks(tuneNow)
        handler.removeCallbacks(hideBar)
        liveBar?.hide()
        LiveQueue.watching(null, SystemClock.elapsedRealtime())
        player?.let { resumeAt = it.currentPosition.coerceAtLeast(0) }
        saveProgress()
        findViewById<PlayerView>(R.id.playerView).player = null
        player?.removeListener(playbackListener)
        player?.removeListener(sizeListener)
        player?.release()
        player = null
        if (open?.get() === this) {
            ScreenPrefs.titleKey = null
            ScreenPrefs.videoRatio = 0f
        }
        super.onStop()
        // Saiu do vídeo (ou desligou a TV): manda a posição para os outros aparelhos.
        CloudSync.sync(this)
    }

    /**
     * Canal ao vivo, com a faixa escondida: ▲ ◀ vão para o canal de cima da lista, ▼ ▶ para o de baixo,
     * e na TV o OK mostra a faixa. Com a faixa na tela, ◀ ▶ andam pelos botões.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!liveZap) return super.dispatchKeyEvent(event)
        val bar = liveBar
        if (bar != null && handleBarKey(bar, event)) return true
        if (event.action == KeyEvent.ACTION_DOWN) {
            val step = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_UP -> -1
                KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_DOWN -> 1
                else -> 0
            }
            val channelKey = event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP || event.keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN
            val controlsVisible = bar?.visible ?: findViewById<PlayerView>(R.id.playerView).isControllerFullyVisible
            if (step != 0 && (channelKey || !controlsVisible)) {
                zap(step)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Teclas da faixa da TV; devolve true quando a tecla já foi resolvida. */
    private fun handleBarKey(bar: LiveBar, event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        val first = down && event.repeatCount == 0
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                if (first) {
                    player?.let {
                        it.playWhenReady = when (event.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PLAY -> true
                            KeyEvent.KEYCODE_MEDIA_PAUSE -> false
                            else -> !it.playWhenReady
                        }
                    }
                    showBar()
                }
                return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (first && !bar.visible) {
                    swallowOkUp = true
                    showBar()
                    return true
                }
                if (swallowOkUp) {
                    if (!down) swallowOkUp = false
                    return true
                }
                // Segurar o OK não repete o botão.
                if (down && event.repeatCount > 0) return true
                restartBarTimer()
                return false
            }
            KeyEvent.KEYCODE_BACK -> {
                if (!bar.visible) return false
                if (!down) bar.hide()
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (bar.visible && down) restartBarTimer()
                return false
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> return bar.visible
            else -> return false
        }
    }

    /** Mostra o nome do canal na hora; só troca o vídeo quando o usuário para de apertar (evita travar). */
    private fun zap(step: Int) {
        val next = LiveQueue.move(step) ?: return
        liveBar?.hide()
        showBanner(next)
        handler.removeCallbacks(tuneNow)
        handler.postDelayed(tuneNow, ZAP_DELAY_MS)
    }

    private fun tune(channel: LiveChannel) {
        if (channel.url == currentUrl) return
        AppLog.i("PLAYER", "trocando de canal (${LiveQueue.index + 1}/${LiveQueue.channels.size})")
        LiveQueue.watching(channel, SystemClock.elapsedRealtime())
        title = channel.name
        currentUrl = channel.url
        liveBar?.hide()
        player?.apply {
            setMediaItem(MediaItem.fromUri(channel.url))
            prepare()
            playWhenReady = true
        }
    }

    /** TV: a faixa própria do canal ao vivo substitui os controles padrão do player. */
    private fun addLiveBar() {
        findViewById<PlayerView>(R.id.playerView).useController = false
        liveBar = LiveBar(
            this,
            onLast = { goToLastChannel() },
            onPause = {
                player?.let {
                    it.playWhenReady = !it.playWhenReady
                    liveBar?.setPaused(!it.playWhenReady)
                }
                restartBarTimer()
            },
            onScreen = {
                liveBar?.hide()
                openGearMenu()
            },
        )
    }

    private fun showBar() {
        liveBar?.show(LiveQueue.current()?.id, LiveQueue.previous()?.channel?.name, player?.playWhenReady == false)
        restartBarTimer()
    }

    /** A faixa some sozinha em 5 segundos (fica enquanto o canal está pausado). */
    private fun restartBarTimer() {
        handler.removeCallbacks(hideBar)
        handler.postDelayed(hideBar, BAR_MS)
    }

    private fun goToLastChannel() {
        val target = LiveQueue.previous() ?: return
        handler.removeCallbacks(tuneNow)
        liveBar?.hide()
        val channel = LiveQueue.jumpTo(target)
        showBanner(channel)
        tune(channel)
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
        if (floating) return
        val hint = if (phone) "Voltar: escolher outro canal   •   Início: janela flutuante" else "▲ ◀ canal anterior   ▼ ▶ próximo canal"
        view.text = "${LiveQueue.index + 1}/${LiveQueue.channels.size}  ${channel.name}\n$hint"
        view.visibility = View.VISIBLE
        handler.removeCallbacks(hideBanner)
        handler.postDelayed(hideBanner, BANNER_MS)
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
        ScreenSettingsDialog(this, corner = true) { applyScreenPrefs() }.show()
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

    /** Filmes e séries: botão de proporção ao lado da engrenagem; cada OK passa para a próxima. */
    private fun addAspectButton() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        val bar = playerView.findViewById<View>(resId("exo_basic_controls")) as? ViewGroup ?: return
        val button = Button(this).apply {
            id = View.generateViewId()
            background = ContextCompat.getDrawable(context, R.drawable.button_background)
            setTextColor(Color.WHITE)
            textSize = 13f
            isAllCaps = false
            maxLines = 1
            minHeight = 0
            minimumHeight = 0
            stateListAnimator = null
        }
        fun label() {
            button.text = "▭ ${prefs.aspect.shortLabel}"
        }
        button.setOnClickListener {
            prefs.cycleAspect()
            AppLog.i("AJUSTE", "proporção ${prefs.aspect}")
            label()
            applyAspect()
            playerView.showController()
        }
        // O texto acompanha mudanças feitas na janela de ajustes.
        button.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (button.text != "▭ ${prefs.aspect.shortLabel}") button.post { label() }
        }
        label()
        bar.addView(button, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    /** Celular, filmes e episódios: escolhe a legenda que vem dentro do arquivo. */
    private fun addSubtitleButton() {
        val playerView = findViewById<PlayerView>(R.id.playerView)
        val bar = playerView.findViewById<View>(resId("exo_basic_controls")) as? ViewGroup ?: return
        val button = Button(this).apply {
            background = ContextCompat.getDrawable(context, R.drawable.button_background)
            setTextColor(Color.WHITE)
            textSize = 13f
            isAllCaps = false
            maxLines = 1
            minHeight = 0
            minimumHeight = 0
            stateListAnimator = null
            text = "Legenda"
            setOnClickListener { chooseSubtitle() }
        }
        bar.addView(button, 0, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    private fun chooseSubtitle() {
        val p = player ?: return
        val options = trackOptions(C.TRACK_TYPE_TEXT, "Legenda")
        if (options.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Legenda")
                .setMessage("Este vídeo não traz legenda separada. Se ela aparece na imagem, está gravada no próprio vídeo.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        val off = C.TRACK_TYPE_TEXT in p.trackSelectionParameters.disabledTrackTypes
        val selected = options.indexOfFirst { it.selected }
        val current = if (off || selected < 0) options.size else selected
        AlertDialog.Builder(this)
            .setTitle("Legenda")
            .setSingleChoiceItems((options.map { it.label } + "Sem legenda").toTypedArray(), current) { dialog, which ->
                val builder = p.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, which == options.size)
                options.getOrNull(which)?.let {
                    builder.setOverrideForType(androidx.media3.common.TrackSelectionOverride(it.group, it.track))
                }
                p.trackSelectionParameters = builder.build()
                AppLog.i("PLAYER", "legenda ${options.getOrNull(which)?.label ?: "desligada"}")
                dialog.dismiss()
            }
            .show()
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

    private fun audioOptions(): List<AudioOption> = trackOptions(C.TRACK_TYPE_AUDIO, "Áudio")

    private fun trackOptions(type: Int, fallback: String): List<AudioOption> {
        val tracks = player?.currentTracks ?: return emptyList()
        val list = mutableListOf<AudioOption>()
        tracks.groups.filter { it.type == type }.forEach { group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                val format = group.getTrackFormat(i)
                val language = format.language?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale("pt", "BR")) }
                val label = listOfNotNull(format.label, language).distinct().joinToString(" • ").ifBlank { "$fallback ${list.size + 1}" }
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
        liveBar?.setSafe(prefs.safeMargin)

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
        ScreenPrefs.videoRatio = natural
        ScreenPrefs.screenRatio = if (playerView.height > 0) playerView.width.toFloat() / playerView.height else 0f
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
        // Na janela flutuante a imagem ocupa tudo.
        val percent = if (floating) 100 else prefs.sizePercent
        val horizontal = (width * (100 - percent) / 200f).toInt()
        val vertical = (height * (100 - percent) / 200f).toInt()
        val params = frame.layoutParams as? FrameLayout.LayoutParams ?: return
        if (params.leftMargin != horizontal || params.topMargin != vertical) {
            params.setMargins(horizontal, vertical, horizontal, vertical)
            frame.layoutParams = params
        }
    }

    companion object {
        private var open: WeakReference<PlayerActivity>? = null

        /** Fecha um vídeo que esteja na janela flutuante, soltando a conexão na hora. */
        fun closeFloating() {
            val activity = open?.get() ?: return
            if (!activity.floating) return
            activity.player?.stop()
            activity.finish()
            open = null
        }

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
        private const val BAR_MS = 5_000L
    }
}
