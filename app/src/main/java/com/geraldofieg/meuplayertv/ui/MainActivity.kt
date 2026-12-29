package com.geraldofieg.meuplayertv.ui

import android.text.InputType
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.text.Editable
import android.text.TextWatcher
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.CloudSync
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.DownloadState
import com.geraldofieg.meuplayertv.data.Downloads
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.ProgressStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.EpgEntry
import com.geraldofieg.meuplayertv.model.SourceType
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.TvContent
import com.geraldofieg.meuplayertv.update.AppUpdate
import com.geraldofieg.meuplayertv.update.UpdateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : AppCompatActivity() {
    /** Celular: canal ao vivo passando na telinha ao lado da lista. */
    private var previewing = false
    private var floatingView: PlayerView? = null
    private val previewErrors = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            AppLog.e("PLAYER", "erro na telinha: ${error.errorCodeName}: ${error.message}")
            Toast.makeText(this@MainActivity, "Não foi possível reproduzir este canal.", Toast.LENGTH_LONG).show()
        }
    }
    private val closePreviewOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closePreview()
    }

    private lateinit var adapter: ContentAdapter
    private lateinit var categoryAdapter: CategoryAdapter
    /** Celular: lista do grupo "Baixados". */
    private val downloadsAdapter by lazy {
        DownloadsAdapter(
            onPlay = ::playDownload,
            onRemove = { state -> DownloadUi.askRemove(this, state.item.id) { render() } },
        )
    }
    /** Sem conexão: só os baixados aparecem. */
    private var offline = false
    private var downloadCount = 0
    private val downloadHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val downloadTick = object : Runnable {
        override fun run() {
            Downloads.refresh(this@MainActivity)
            if (catalog != null && tab != Tab.LIVE) {
                if (Downloads.all(this@MainActivity).size != downloadCount) {
                    render()
                } else if (showingDownloads) {
                    showDownloadStates()
                }
            }
            downloadHandler.postDelayed(this, 1_000)
        }
    }
    private var showingDownloads = false
    private val selectedCategory = mutableMapOf<Tab, String>()
    private val repository = ContentRepository()
    private var searchQuery = ""
    private var searchJob: Job? = null
    /** Nomes já sem acento e em minúsculas, por aba. Calculado uma vez, fora da tela principal. */
    private val searchIndex = mutableMapOf<Tab, Map<String, String>>()
    private val searchHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val searchRunnable = Runnable { renderItems() }
    private val epgCache = mutableMapOf<String, CachedEpg>()
    private val epgInFlight = mutableSetOf<String>()
    private val epgLimit = Semaphore(4)
    private val epgProvider = object : EpgProvider {
        override fun cached(item: TvContent): List<EpgEntry>? {
            val entry = epgCache[item.id] ?: return null
            return if (System.currentTimeMillis() < entry.validUntil) entry.listings else null
        }

        override fun request(item: TvContent) {
            val profile = loadedProfile ?: return
            val streamId = item.remoteId ?: return
            if (!epgInFlight.add(item.id)) return
            lifecycleScope.launch {
                val listings = epgLimit.withPermit {
                    runCatching { repository.loadShortEpg(profile, streamId) }.getOrDefault(emptyList())
                }
                val now = System.currentTimeMillis()
                val currentEnd = listings.firstOrNull { it.startMillis <= now && now < it.endMillis }?.endMillis
                epgCache[item.id] = CachedEpg(listings, currentEnd ?: (now + 30 * 60 * 1000))
                epgInFlight.remove(item.id)
                adapter.refresh(item.id)
            }
        }
    }
    private lateinit var favorites: FavoritesStore
    private var catalog: ContentCatalog? = null
    private var loadedProfile: Profile? = null
    private var loadJob: Job? = null
    private var tab = Tab.LIVE
    /** Na TV os grupos de adultos pedem senha; no celular não. */
    private val lockOn by lazy { !Device.isPhone(this) }
    private var openedSetupWithoutProfile = false
    /** Itens que estão na lista da direita agora. */
    private var shownItems: List<TvContent> = emptyList()
    /** Item aberto por último; ao voltar, o foco volta nele (ou no canal para onde o player mudou). */
    private var lastOpenedId: String? = null
    /** Buscando: a data sai da frente e o campo cresce. */
    private var searching = false
    private val clockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = updateClock()
    }
    private val updates by lazy { UpdateFlow(this) }
    private val updateHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val updateTick = object : Runnable {
        override fun run() {
            updates.onResume()
            updateHandler.postDelayed(this, AppUpdate.CHECK_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        favorites = FavoritesStore(this)
        adapter = ContentAdapter(
            onClick = ::openItem,
            onLongClick = { item ->
                if (inContinueList()) {
                    ProgressStore(this).remove(item.id)
                    Toast.makeText(this, "Removido de Continuar assistindo", Toast.LENGTH_SHORT).show()
                } else {
                    val added = favorites.toggle(item.id)
                    Toast.makeText(this, if (added) "Adicionado aos favoritos" else "Removido dos favoritos", Toast.LENGTH_SHORT).show()
                }
                refreshAfterFavoriteChange()
                syncNow()
            },
        )
        findViewById<RecyclerView>(R.id.contentList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            itemAnimator = null
        }
        categoryAdapter = CategoryAdapter(onClick = ::askUnlock) { entry ->
            selectedCategory[tab] = entry.key
            if (!isLockedKey(entry.key)) ParentalLock.lock()
            if (searchQuery.isNotBlank()) {
                searchQuery = ""
                searchHandler.removeCallbacks(searchRunnable)
                findViewById<EditText>(R.id.searchInput).text?.clear()
            }
            renderItems()
        }
        findViewById<RecyclerView>(R.id.categoryList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = categoryAdapter
            itemAnimator = null
        }

        onBackPressedDispatcher.addCallback(this, closePreviewOnBack)
        findViewById<View>(R.id.previewTouch).setOnClickListener { openFullScreen() }

        findViewById<Button>(R.id.liveButton).setOnClickListener { select(Tab.LIVE) }
        findViewById<Button>(R.id.moviesButton).setOnClickListener { select(Tab.MOVIES) }
        findViewById<Button>(R.id.seriesButton).setOnClickListener { select(Tab.SERIES) }
        findViewById<View>(R.id.menuButton).setOnClickListener { showMenu() }

        val search = findViewById<EditText>(R.id.searchInput)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                searchQuery = s?.toString().orEmpty()
                searchHandler.removeCallbacks(searchRunnable)
                searchHandler.postDelayed(searchRunnable, 350)
            }
        })
        search.setOnClickListener {
            searching = true
            updateClock()
            // Com um clique configurado, o OK do controle deixa de abrir o teclado sozinho.
            search.post { getSystemService(InputMethodManager::class.java)?.showSoftInput(search, 0) }
        }
        search.setOnFocusChangeListener { view, focused ->
            // No toque, o primeiro toque só dá o foco (não vira clique).
            searching = focused && view.isInTouchMode
            updateClock()
        }
        // A data começa alinhada com a lista de canais.
        findViewById<View>(R.id.contentList).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateClock() }
        search.setOnEditorActionListener { view, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                searching = false
                updateClock()
                getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(view.windowToken, 0)
                searchHandler.removeCallbacks(searchRunnable)
                renderItems()
                findViewById<RecyclerView>(R.id.contentList).post {
                    findViewById<RecyclerView>(R.id.contentList).getChildAt(0)?.requestFocus()
                }
                true
            } else {
                false
            }
        }
    }

    /** Só muda quando vira o minuto (aviso do próprio Android) ou a tela se reorganiza. */
    private fun updateClock() {
        val clock = findViewById<TextView>(R.id.clockText)
        val density = resources.displayMetrics.density
        val short = Device.isPhone(this) && resources.configuration.screenWidthDp < 900
        val text = if (searching) "" else ScreenInfo.clock(System.currentTimeMillis(), short)
        val gap = maxOf((12 * density).toInt(), findViewById<View>(R.id.contentList).left - clock.left)
        val start = if (searching) maxOf(0, gap - (12 * density).toInt()) else gap
        val end = if (searching) 0 else (4 * density).toInt()
        if (clock.text.toString() == text && clock.paddingStart == start) return
        clock.post {
            clock.text = text
            clock.setPaddingRelative(start, 0, end, 0)
        }
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(
            clockReceiver,
            IntentFilter(Intent.ACTION_TIME_TICK).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            },
        )
        updateClock()
        // Desbloqueou a tela com a janela flutuante aberta: volta a tocar ao vivo.
        if (floatingView != null) {
            LivePlayer.peek()?.apply {
                seekToDefaultPosition()
                prepare()
                play()
            }
        }
        // Ao ligar a TV ou voltar pelo botão Home: sempre Ao vivo, no grupo Favoritos.
        if (com.geraldofieg.meuplayertv.MeuPlayerApp.cameFromBackground) {
            com.geraldofieg.meuplayertv.MeuPlayerApp.cameFromBackground = false
            goToStart()
        }
    }

    /** Volta para Ao vivo → Favoritos (ou o grupo padrão, se ainda não houver favoritos). */
    private fun goToStart() {
        AppLog.i("TELA", "recomeçando em Ao vivo → Favoritos")
        lastOpenedId = null
        LiveQueue.lastWatchedId = null
        tab = if (offline) Tab.MOVIES else Tab.LIVE
        ParentalLock.lock()
        selectedCategory.clear()
        if (searchQuery.isNotEmpty()) {
            searchQuery = ""
            searchHandler.removeCallbacks(searchRunnable)
            findViewById<EditText>(R.id.searchInput).text?.clear()
        }
        if (catalog != null) render()
        focusFirstItemSoon()
    }

    /** Ao voltar do player ou da ficha, deixa selecionado o item que estava sendo assistido. */
    private fun returnFocusToLastOpened() {
        val id = LiveQueue.lastWatchedId?.takeIf { lastOpenedIsLive } ?: lastOpenedId ?: return
        val index = shownItems.indexOfFirst { it.id == id }
        if (index < 0) return
        val list = findViewById<RecyclerView>(R.id.contentList)
        val manager = list.layoutManager
        val offset = list.height / 3
        if (manager is LinearLayoutManager) manager.scrollToPositionWithOffset(index, offset) else list.scrollToPosition(index)
        list.postDelayed({ list.findViewHolderForAdapterPosition(index)?.itemView?.requestFocus() }, 150)
    }

    private var lastOpenedIsLive = false

    private fun focusFirstItemSoon() {
        val list = findViewById<RecyclerView>(R.id.contentList)
        list.postDelayed({ list.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }, 150)
    }

    /** Na lista de itens, ▼ no último volta para o primeiro do mesmo grupo, em vez de pular para outro lugar. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
            val list = findViewById<RecyclerView>(R.id.contentList)
            val focused = currentFocus
            val child = focused?.let { list.findContainingItemView(it) }
            val count = adapter.itemCount
            if (child != null && count > 0) {
                val position = list.getChildAdapterPosition(child)
                val columns = (list.layoutManager as? GridLayoutManager)?.spanCount ?: 1
                val lastRowStart = ((count - 1) / columns) * columns
                if (position != RecyclerView.NO_POSITION && position >= lastRowStart) {
                    // Segurando o botão, para no último; um novo toque volta ao início.
                    if (event.repeatCount == 0) {
                        list.scrollToPosition(0)
                        focusFirstItemSoon()
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onResume() {
        super.onResume()
        val profile = SecureProfileStore(this).load()
        if (profile == null) {
            if (openedSetupWithoutProfile) {
                finish()
            } else {
                openedSetupWithoutProfile = true
                openSetup()
            }
            return
        }
        openedSetupWithoutProfile = false
        if (floatingView == null && LivePlayer.peek() != null) showPreview()
        syncNow()
        if (Device.isPhone(this)) {
            downloadHandler.removeCallbacks(downloadTick)
            downloadHandler.post(downloadTick)
        }
        if (profile != loadedProfile || catalog == null || (offline && connected())) {
            load(profile)
        } else {
            render()
            returnFocusToLastOpened()
        }
        // Procura versão nova ao abrir e a cada 6 horas, só nesta tela (nunca no meio de um vídeo).
        updateHandler.removeCallbacks(updateTick)
        updateHandler.post(updateTick)
    }

    /** Mostra o player guardado na telinha, à direita da lista. */
    private fun showPreview() {
        val player = LivePlayer.peek() ?: return
        previewing = true
        closePreviewOnBack.isEnabled = true
        player.removeListener(previewErrors)
        player.addListener(previewErrors)
        findViewById<View>(R.id.previewPanel).visibility = View.VISIBLE
        setListWeight(4f)
        findViewById<PlayerView>(R.id.previewPlayer).player = player
        findViewById<TextView>(R.id.previewName).text = LiveQueue.current()?.name.orEmpty()
    }

    /** Tira a telinha da tela, sem parar o player. */
    private fun hidePreview() {
        previewing = false
        closePreviewOnBack.isEnabled = false
        LivePlayer.peek()?.removeListener(previewErrors)
        findViewById<PlayerView>(R.id.previewPlayer).player = null
        findViewById<View>(R.id.previewPanel).visibility = View.GONE
        setListWeight(7f)
    }

    private fun closePreview() {
        hidePreview()
        LivePlayer.release()
    }

    private fun setListWeight(weight: Float) {
        val list = findViewById<RecyclerView>(R.id.contentList)
        val params = list.layoutParams as LinearLayout.LayoutParams
        params.weight = weight
        list.layoutParams = params
    }

    /** Toque na telinha: volta para a tela cheia com o mesmo player. */
    private fun openFullScreen() {
        val channel = LiveQueue.current() ?: return
        hidePreview()
        lastOpenedId = channel.id
        lastOpenedIsLive = true
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, channel.url)
            putExtra(PlayerActivity.EXTRA_NAME, channel.name)
            putExtra(PlayerActivity.EXTRA_LIVE_ZAP, true)
        })
    }

    /** Outro canal escolhido com a telinha aberta: troca o canal nela. */
    private fun switchPreview(item: TvContent) {
        val url = item.streamUrl ?: return
        val player = LivePlayer.peek() ?: return
        setLiveQueue(item)
        if (url == LivePlayer.url && player.playerError == null) {
            openFullScreen()
            return
        }
        AppLog.i("PLAYER", "trocando de canal na telinha")
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.playWhenReady = true
        LivePlayer.hold(player, url)
        findViewById<TextView>(R.id.previewName).text = item.name
    }

    /** Qualquer outra tela (filme, série, configuração) encerra a telinha antes de abrir. */
    override fun startActivity(intent: Intent) {
        if (previewing) closePreview()
        super.startActivity(intent)
    }

    /** Botão Início com a telinha aberta: ela vira a janela flutuante. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!previewing || !Device.canFloat(this)) return
        val view = PlayerView(this).apply {
            useController = false
            setBackgroundColor(android.graphics.Color.BLACK)
        }
        addContentView(view, FrameLayout.LayoutParams(-1, -1))
        findViewById<View>(android.R.id.content).setPadding(0, 0, 0, 0)
        findViewById<PlayerView>(R.id.previewPlayer).player = null
        view.player = LivePlayer.peek()
        floatingView = view
        if (!Device.float(this)) {
            removeFloatingView()
            showPreview()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) return
        // Fechou no X: para o vídeo. Tocou para voltar: a telinha volta ao lugar.
        val closed = lifecycle.currentState == Lifecycle.State.CREATED
        removeFloatingView()
        if (closed) closePreview() else showPreview()
    }

    private fun removeFloatingView() {
        val view = floatingView ?: return
        view.player = null
        (view.parent as? android.view.ViewGroup)?.removeView(view)
        floatingView = null
        com.geraldofieg.meuplayertv.settings.SafeArea.apply(
            this,
            com.geraldofieg.meuplayertv.settings.ScreenPrefs(this).safeMargin,
        )
    }

    override fun onStop() {
        unregisterReceiver(clockReceiver)
        // App fora da tela (sem janela flutuante): o canal não fica tocando escondido.
        if (previewing) {
            // Flutuando e a tela foi bloqueada: só pausa. Fora disso, encerra.
            if (floatingView != null) LivePlayer.peek()?.pause() else closePreview()
        }
        super.onStop()
    }

    override fun onPause() {
        updateHandler.removeCallbacks(updateTick)
        downloadHandler.removeCallbacks(downloadTick)
        super.onPause()
    }

    /** Dentro de "Continuar assistindo" (sem busca), segurar OK tira da lista em vez de favoritar. */
    private fun inContinueList() = searchQuery.isBlank() && selectedCategory[tab] == KEY_CONTINUE

    /** Junta favoritos e "continuar assistindo" com os outros aparelhos; só redesenha se algo mudou. */
    private fun syncNow(showResult: Boolean = false) {
        CloudSync.sync(this) { result ->
            if (isFinishing || isDestroyed) return@sync
            if (result.changed && catalog != null) {
                // Aparelho que ainda não tinha favoritos: abre neles quando chegarem.
                if (result.firstFavorites) selectedCategory.clear()
                refreshAfterFavoriteChange()
            }
            if (showResult) {
                Toast.makeText(this, result.error ?: "Sincronizado com os outros aparelhos.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun askSyncCode() {
        val input = EditText(this).apply {
            setText(CloudSync.code(this@MainActivity))
            hint = "o mesmo código das regras do banco"
            setSingleLine()
            // Sem maiúscula automática nem corretor no teclado do celular.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Código da casa (o mesmo em todos os aparelhos)")
            .setView(input)
            .setPositiveButton("Salvar e sincronizar") { _, _ ->
                val code = input.text.toString().trim()
                if (!CloudSync.validCode(code)) {
                    Toast.makeText(this, "O código não pode ter . $ # [ ] nem /", Toast.LENGTH_LONG).show()
                } else {
                    CloudSync.setCode(this, code)
                    if (code.isNotEmpty()) syncNow(showResult = true)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
        input.requestFocus()
    }

    /** Engrenagem: reúne o que é usado raramente (ajustes de tela, log e configurar fonte). */
    private fun showMenu() {
        val view = layoutInflater.inflate(R.layout.dialog_menu, null)
        view.findViewById<TextView>(R.id.menuSource).text = "Fonte: ${loadedProfile?.name.orEmpty()}"
        val dialog = androidx.appcompat.app.AlertDialog.Builder(this).setView(view).create()
        view.findViewById<Button>(R.id.menuScreen).setOnClickListener {
            dialog.dismiss()
            ScreenSettingsDialog(this) {
                com.geraldofieg.meuplayertv.settings.SafeArea.apply(
                    this,
                    com.geraldofieg.meuplayertv.settings.ScreenPrefs(this).safeMargin,
                )
            }.show()
        }
        view.findViewById<Button>(R.id.menuLog).setOnClickListener {
            dialog.dismiss()
            startActivity(Intent(this, LogActivity::class.java))
        }
        view.findViewById<Button>(R.id.menuSource2).setOnClickListener {
            dialog.dismiss()
            openSetup()
        }
        view.findViewById<Button>(R.id.menuSync).apply {
            text = if (CloudSync.code(this@MainActivity).isEmpty()) "Sincronizar favoritos entre aparelhos" else "Sincronização ligada (código da casa)"
            setOnClickListener {
                dialog.dismiss()
                askSyncCode()
            }
        }
        view.findViewById<Button>(R.id.menuRestoreFavorites).apply {
            val restored = getSharedPreferences("favorites", MODE_PRIVATE).getBoolean(GeraldoFavorites.DONE_KEY, false)
            visibility = if (!restored && catalog != null) View.VISIBLE else View.GONE
            setOnClickListener {
                dialog.dismiss()
                restoreGeraldoFavorites()
            }
        }
        view.findViewById<Button>(R.id.menuPin).apply {
            visibility = if (lockOn) View.VISIBLE else View.GONE
            setOnClickListener {
                dialog.dismiss()
                ParentalLock.change(this@MainActivity)
            }
        }
        view.findViewById<Button>(R.id.menuNews).setOnClickListener {
            dialog.dismiss()
            WhatsNew.showAll(this)
        }
        view.findViewById<Button>(R.id.menuUpdate).apply {
            text = "Procurar atualização (versão ${AppUpdate.installedName(this@MainActivity)})"
            setOnClickListener {
                dialog.dismiss()
                Toast.makeText(this@MainActivity, "Procurando versão nova…", Toast.LENGTH_SHORT).show()
                updates.check(manual = true)
            }
        }
        showExpiry(view.findViewById(R.id.menuExpiry))
        dialog.show()
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.55f).toInt(), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        view.findViewById<Button>(R.id.menuScreen).requestFocus()
    }

    private fun showExpiry(view: TextView) {
        val profile = loadedProfile ?: return
        lifecycleScope.launch {
            val expiry = runCatching { repository.loadExpiry(profile) }.getOrNull() ?: return@launch
            val (text, soon) = ScreenInfo.expiry(expiry, System.currentTimeMillis())
            view.text = "📅 $text"
            if (soon) view.setTextColor(android.graphics.Color.parseColor("#FFD54A"))
            view.visibility = View.VISIBLE
        }
    }

    /** Coloca de volta os canais favoritos que o Geraldo tinha na versão antiga (procura pelo nome). */
    private fun restoreGeraldoFavorites() {
        val live = catalog?.live ?: return
        val (ids, missing) = GeraldoFavorites.match(live.map { it.id to it.name })
        val added = favorites.addAll(ids)
        getSharedPreferences("favorites", MODE_PRIVATE).edit().putBoolean(GeraldoFavorites.DONE_KEY, true).apply()
        AppLog.i("FAVORITOS", "restaurados ${ids.size} de ${GeraldoFavorites.NAMES.size} (novos $added); não achados: ${missing.joinToString()}")
        val text = buildString {
            append("${ids.size} de ${GeraldoFavorites.NAMES.size} canais nos favoritos.")
            if (missing.isNotEmpty()) append(" Não achei: ${missing.joinToString()}.")
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
        goToStart()
        syncNow()
    }

    private fun openSetup() {
        startActivity(Intent(this, SetupActivity::class.java))
    }

    private fun load(profile: Profile) {
        loadJob?.cancel()
        loadedProfile = profile
        catalog = null
        offline = false
        LiveQueue.forget()
        searchIndex.clear()
        searchJob?.cancel()
        epgCache.clear()
        epgInFlight.clear()
        findViewById<ProgressBar>(R.id.loading).visibility = View.VISIBLE
        findViewById<TextView>(R.id.errorText).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = "Carregando conteúdo…"

        val loadStarted = android.os.SystemClock.elapsedRealtime()
        AppLog.i("CATALOGO", "carregando a fonte (${profile.type})")
        loadJob = lifecycleScope.launch {
            runCatching { repository.load(profile) }
                .onSuccess {
                    AppLog.i(
                        "CATALOGO",
                        "pronto em ${(android.os.SystemClock.elapsedRealtime() - loadStarted) / 1000}s: " +
                            "ao vivo ${it.live.size}, filmes ${it.movies.size}, séries ${it.series.size}; ${AppLog.memory()}",
                    )
                    catalog = it
                    findViewById<ProgressBar>(R.id.loading).visibility = View.GONE
                    render()
                    focusFirstItemSoon()
                    WhatsNew.showIfUpdated(this@MainActivity)
                }
                .onFailure { throwable ->
                    AppLog.e("CATALOGO", "falha ao carregar: ${throwable.javaClass.simpleName}: ${throwable.message}")
                    findViewById<ProgressBar>(R.id.loading).visibility = View.GONE
                    findViewById<TextView>(R.id.statusText).text = ""
                    if (Device.isPhone(this@MainActivity) && Downloads.all(this@MainActivity).any { it.done }) {
                        showOffline()
                    } else {
                        findViewById<TextView>(R.id.errorText).apply {
                            text = throwable.message ?: "Não foi possível carregar a fonte."
                            visibility = View.VISIBLE
                        }
                    }
                }
        }
    }

    /** Sem internet (ou servidor fora): abre direto nos baixados. */
    private fun showOffline() {
        offline = true
        catalog = ContentCatalog()
        tab = Tab.MOVIES
        selectedCategory[tab] = KEY_DOWNLOADS
        render()
        Toast.makeText(this, "Sem conexão com o servidor: mostrando os baixados.", Toast.LENGTH_LONG).show()
    }

    private fun connected(): Boolean =
        getSystemService(android.net.ConnectivityManager::class.java)?.activeNetwork != null

    private fun showDownloadStates() {
        downloadsAdapter.submit(Downloads.all(this).map { Downloads.state(this, it) })
    }

    private fun showDownloads() {
        val list = findViewById<RecyclerView>(R.id.contentList)
        if (!showingDownloads) {
            list.layoutManager = LinearLayoutManager(this)
            list.adapter = downloadsAdapter
            showingDownloads = true
        }
        shownItems = emptyList()
        showDownloadStates()
        val used = Downloads.all(this).sumOf { it.bytes }
        val label = if (tab == Tab.MOVIES) "Filmes" else "Séries"
        findViewById<TextView>(R.id.errorText).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text =
            "$label • Baixados • toca sem internet • ${Downloads.size(used)} ocupados"
    }

    private fun playDownload(state: DownloadState) {
        val url = Downloads.localUrl(this, state.item.id) ?: return
        PlayerActivity.closeFloating()
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, url)
            putExtra(PlayerActivity.EXTRA_NAME, state.item.name)
            putExtra(PlayerActivity.EXTRA_ID, state.item.id)
            putExtra(PlayerActivity.EXTRA_PARENT_ID, state.item.parentId)
        })
    }

    private fun isLocked(group: String) = lockOn && ParentalLock.isAdult(group)

    private fun isLockedKey(key: String) = key.startsWith(CATEGORY_PREFIX) && isLocked(key.removePrefix(CATEGORY_PREFIX))

    /** OK num grupo protegido: pede a senha e mostra os itens. */
    private fun askUnlock(entry: CategoryEntry) {
        if (!isLockedKey(entry.key) || ParentalLock.unlocked) return
        ParentalLock.unlock(this) {
            renderItems()
            focusFirstItemSoon()
        }
    }

    private fun select(newTab: Tab) {
        ParentalLock.lock()
        // A telinha é só do ao vivo: ir para Filmes ou Séries encerra o canal e devolve o espaço às capas.
        if (previewing && newTab != Tab.LIVE) closePreview()
        tab = newTab
        render()
    }

    private fun itemsOf(currentCatalog: ContentCatalog, forTab: Tab): List<TvContent> = when (forTab) {
        Tab.LIVE -> currentCatalog.live
        Tab.MOVIES -> currentCatalog.movies
        Tab.SERIES -> currentCatalog.series
    }

    private fun categoryOrderOf(currentCatalog: ContentCatalog, forTab: Tab): List<String> = when (forTab) {
        Tab.LIVE -> currentCatalog.liveCategories
        Tab.MOVIES -> currentCatalog.movieCategories
        Tab.SERIES -> currentCatalog.seriesCategories
    }

    /** Monta a coluna de categorias da aba atual: Favoritos, Todos e as categorias do servidor. */
    private fun render() {
        val currentCatalog = catalog ?: return
        val favoriteIds = favorites.ids()
        val everything = itemsOf(currentCatalog, tab)
        val counts = everything.groupingBy { it.group }.eachCount()
        // Itens protegidos não aparecem em Todos, Favoritos, busca nem Continuar assistindo.
        val all = everything.filterNot { isLocked(it.group) }
        val favoriteCount = all.count { favoriteIds.contains(it.id) }
        val continueCount = continueItems(all).size
        downloadCount = if (Device.isPhone(this)) Downloads.all(this).size else 0
        val entries = buildList {
            if (continueCount > 0) add(CategoryEntry(KEY_CONTINUE, "▶ Continuar assistindo", continueCount))
            add(CategoryEntry(KEY_FAVORITES, "★ Favoritos", favoriteCount))
            if (tab != Tab.LIVE && downloadCount > 0) add(CategoryEntry(KEY_DOWNLOADS, "⬇ Baixados", downloadCount))
            add(CategoryEntry(KEY_ALL, "Todos", all.size))
            val recentCount = if (tab == Tab.LIVE) 0 else Recent.pick(all).size
            if (recentCount > 0) add(CategoryEntry(KEY_RECENT, "Adicionados recentemente", recentCount))
            categoryOrderOf(currentCatalog, tab).forEach { name ->
                val count = counts[name] ?: 0
                if (count > 0) add(CategoryEntry(CATEGORY_PREFIX + name, if (isLocked(name)) "🔒 $name" else name, count))
            }
        }
        val remembered = selectedCategory[tab]?.takeIf { key -> entries.any { it.key == key } }
        val key = remembered ?: when {
            tab == Tab.LIVE && favoriteCount > 0 -> KEY_FAVORITES
            continueCount > 0 -> KEY_CONTINUE
            favoriteCount > 0 -> KEY_FAVORITES
            else -> entries.firstOrNull { it.key == KEY_RECENT || it.key.startsWith(CATEGORY_PREFIX) }?.key ?: KEY_ALL
        }
        selectedCategory[tab] = key
        categoryAdapter.submit(entries, key)
        findViewById<RecyclerView>(R.id.categoryList).scrollToPosition(categoryAdapter.indexOf(key))
        renderItems()
    }

    /** Mostra só os itens da categoria escolhida na aba atual. */
    private fun renderItems() {
        val currentCatalog = catalog ?: return
        val favoriteIds = favorites.ids()
        val everything = itemsOf(currentCatalog, tab)
        val all = everything.filterNot { isLocked(it.group) }
        val key = selectedCategory[tab] ?: KEY_ALL
        val protectedNow = isLockedKey(key) && !ParentalLock.unlocked
        val query = normalize(searchQuery)
        searchJob?.cancel()
        findViewById<TextView>(R.id.hintText).setText(if (inContinueList()) R.string.continue_hint else R.string.favorite_hint)

        if (query.isEmpty() && key == KEY_DOWNLOADS) {
            showDownloads()
            return
        }

        if (query.isNotEmpty()) {
            // A busca roda em segundo plano para não travar a tela (são milhares de títulos).
            val tabAtStart = tab
            val searchStarted = android.os.SystemClock.elapsedRealtime()
            searchJob = lifecycleScope.launch {
                val index = searchIndex[tabAtStart] ?: withContext(Dispatchers.Default) {
                    HashMap<String, String>(all.size * 2).also { map ->
                        all.forEach { map[it.id] = normalize(it.name) }
                    }
                }.also { searchIndex[tabAtStart] = it }
                val found = withContext(Dispatchers.Default) {
                    all.filter { index[it.id]?.contains(query) == true }
                }
                AppLog.i(
                    "BUSCA",
                    "aba $tabAtStart, ${query.length} letras: ${found.size} resultados em " +
                        "${android.os.SystemClock.elapsedRealtime() - searchStarted}ms; ${AppLog.memory()}",
                )
                if (tab == tabAtStart && normalize(searchQuery) == query) {
                    showItems(found, "Busca: \"${searchQuery.trim()}\"", favoriteIds, true)
                }
            }
            return
        }

        val items = when {
            key == KEY_CONTINUE -> continueItems(all)
            key == KEY_FAVORITES -> all.filter { favoriteIds.contains(it.id) }
            key == KEY_ALL -> all
            key == KEY_RECENT -> Recent.pick(all)
            protectedNow -> emptyList()
            else -> everything.filter { it.group == key.removePrefix(CATEGORY_PREFIX) }
        }
        val categoryLabel = when {
            key == KEY_CONTINUE -> "Continuar assistindo"
            key == KEY_FAVORITES -> "Favoritos"
            key == KEY_ALL -> "Todos"
            key == KEY_RECENT -> "Adicionados recentemente"
            else -> key.removePrefix(CATEGORY_PREFIX)
        }
        // Dentro de Favoritos todos já são favoritos: a estrela só aparece nas outras listas.
        showItems(items, categoryLabel, favoriteIds, key != KEY_FAVORITES)
        if (protectedNow) {
            findViewById<TextView>(R.id.errorText).apply {
                text = "🔒 Conteúdo protegido. Aperte OK no nome do grupo para digitar a senha."
                visibility = View.VISIBLE
            }
        }
    }

    private fun showItems(items: List<TvContent>, categoryLabel: String, favoriteIds: Set<String>, showStars: Boolean) {
        val label = when (tab) {
            Tab.LIVE -> "Ao vivo"
            Tab.MOVIES -> "Filmes"
            Tab.SERIES -> "Séries"
        }
        if (showingDownloads) {
            showingDownloads = false
            findViewById<RecyclerView>(R.id.contentList).adapter = adapter
        }
        findViewById<TextView>(R.id.errorText).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = "$label • $categoryLabel • ${items.size} itens"
        applyListStyle()
        adapter.showFavoriteMark = showStars
        adapter.submit(items, favoriteIds)
        shownItems = items
        findViewById<RecyclerView>(R.id.contentList).scrollToPosition(0)
    }

    /** Filmes e séries em grade de capas; canais em lista com programação (EPG). */
    private fun applyListStyle() {
        val list = findViewById<RecyclerView>(R.id.contentList)
        val posters = tab != Tab.LIVE
        adapter.epgProvider = if (tab == Tab.LIVE && loadedProfile?.type == SourceType.XTREAM) epgProvider else null
        if (posters && list.layoutManager !is GridLayoutManager) {
            list.layoutManager = GridLayoutManager(this, POSTER_COLUMNS)
        } else if (!posters && list.layoutManager is GridLayoutManager) {
            list.layoutManager = LinearLayoutManager(this)
        }
        adapter.compactRows = !posters && Device.isPhone(this)
        adapter.posterMode = posters
    }

    private fun openItem(item: TvContent) {
        // Canal ao vivo (ou filme de lista M3U) abre o vídeo direto: avisa se há download em andamento.
        if (item.seriesId == null && item.kind != com.geraldofieg.meuplayertv.model.ContentKind.MOVIE) {
            DownloadUi.confirmStream(this) { openNow(item) }
        } else {
            openNow(item)
        }
    }

    private fun openNow(item: TvContent) {
        AppLog.i("ABRIR", "${item.kind} remoto=${item.remoteId ?: item.seriesId}; ${AppLog.memory()}")
        lastOpenedId = item.id
        lastOpenedIsLive = item.kind == com.geraldofieg.meuplayertv.model.ContentKind.LIVE
        PlayerActivity.closeFloating()
        if (previewing && lastOpenedIsLive && !item.streamUrl.isNullOrBlank()) {
            switchPreview(item)
            return
        }
        if (item.seriesId != null) {
            startActivity(Intent(this, SeriesActivity::class.java).apply {
                putExtra(SeriesActivity.EXTRA_SERIES_ID, item.seriesId)
                putExtra(SeriesActivity.EXTRA_NAME, item.name)
                putExtra(SeriesActivity.EXTRA_ID, item.id)
                putExtra(SeriesActivity.EXTRA_COVER, item.logoUrl)
                putExtra(SeriesActivity.EXTRA_GROUP, item.group)
            })
            return
        }
        if (item.streamUrl.isNullOrBlank()) {
            Toast.makeText(this, "Este item não possui endereço de reprodução.", Toast.LENGTH_LONG).show()
            return
        }
        if (item.kind == com.geraldofieg.meuplayertv.model.ContentKind.MOVIE) {
            startActivity(Intent(this, DetailsActivity::class.java).apply {
                putExtra(DetailsActivity.EXTRA_ID, item.id)
                putExtra(DetailsActivity.EXTRA_NAME, item.name)
                putExtra(DetailsActivity.EXTRA_GROUP, item.group)
                putExtra(DetailsActivity.EXTRA_URL, item.streamUrl)
                putExtra(DetailsActivity.EXTRA_VOD_ID, item.remoteId ?: -1)
                putExtra(DetailsActivity.EXTRA_COVER, item.logoUrl)
            })
            return
        }
        if (lastOpenedIsLive) setLiveQueue(item)
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.streamUrl)
            if (lastOpenedIsLive) putExtra(PlayerActivity.EXTRA_LIVE_ZAP, true)
            putExtra(PlayerActivity.EXTRA_NAME, item.name)
            // Canais ao vivo não guardam posição; listas M3U com filmes e séries guardam.
            if (item.kind != com.geraldofieg.meuplayertv.model.ContentKind.LIVE) putExtra(PlayerActivity.EXTRA_ID, item.id)
        })
    }

    /** Canais do grupo aberto, para mudar de canal com as setas dentro do player. */
    private fun setLiveQueue(item: TvContent) {
        LiveQueue.set(
            shownItems.filter { it.kind == com.geraldofieg.meuplayertv.model.ContentKind.LIVE && !it.streamUrl.isNullOrBlank() }
                .map { LiveChannel(it.id, it.name, it.streamUrl!!, ParentalLock.isAdult(it.group)) },
            item.id,
        )
    }

    /** Atualiza contagens e estrelas sem tirar o foco do item atual. */
    private fun refreshAfterFavoriteChange() {
        val list = findViewById<RecyclerView>(R.id.contentList)
        val focused = list.focusedChild?.let { list.getChildAdapterPosition(it) } ?: RecyclerView.NO_POSITION
        val inFavorites = selectedCategory[tab] == KEY_FAVORITES
        render()
        if (!inFavorites && focused != RecyclerView.NO_POSITION) {
            list.scrollToPosition(focused)
            list.post { list.findViewHolderForAdapterPosition(focused)?.itemView?.requestFocus() }
        }
    }

    /**
     * Filmes (ou séries, pelos episódios) que o usuário começou e não terminou, do mais recente para o mais antigo.
     * Só existe em Filmes e Séries.
     */
    private fun continueItems(all: List<TvContent>): List<TvContent> {
        if (tab == Tab.LIVE) return emptyList()
        val lastSeen = HashMap<String, Long>()
        ProgressStore(this).all().forEach { (id, p) ->
            if (ProgressStore.shouldResume(p)) {
                val key = p.parentId ?: id
                lastSeen[key] = maxOf(lastSeen[key] ?: 0L, p.updatedAt)
            }
        }
        if (lastSeen.isEmpty()) return emptyList()
        return all.filter { lastSeen.containsKey(it.id) }.sortedByDescending { lastSeen[it.id] }
    }

    /** Sem acentos e em minúsculas, para "acao" achar "AÇÃO". */
    private fun normalize(text: String): String =
        java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD)
            .replace(ACCENTS, "")
            .lowercase()

    private enum class Tab { LIVE, MOVIES, SERIES }

    private data class CachedEpg(val listings: List<EpgEntry>, val validUntil: Long)

    companion object {
        private const val KEY_CONTINUE = "continuar"
        private const val KEY_FAVORITES = "favoritos"
        private const val KEY_ALL = "todos"
        private const val KEY_RECENT = "recentes"
        private const val KEY_DOWNLOADS = "baixados"
        private const val CATEGORY_PREFIX = "cat:"
        private const val POSTER_COLUMNS = 5
        private val ACCENTS = Regex("\\p{M}+")
    }
}
