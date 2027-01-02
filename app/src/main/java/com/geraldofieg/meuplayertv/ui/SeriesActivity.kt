package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.CloudSync
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.Downloads
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.Progress
import com.geraldofieg.meuplayertv.data.ProgressStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.data.WatchedStore
import com.geraldofieg.meuplayertv.model.MediaDetails
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.launch

class SeriesActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private var episodes: ContentAdapter? = null
    private var shown = ""
    private var season = ""
    private var seasonButtons: Map<String, Button> = emptyMap()
    private var bySeason: Map<String, List<TvContent>> = emptyMap()
    private var watched: Set<String> = emptySet()
    private var progress: Map<String, Progress> = emptyMap()
    private val tick = object : Runnable {
        override fun run() {
            Downloads.refresh(this@SeriesActivity)
            refreshDownloads()
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onStart() {
        super.onStart()
        if (Device.isPhone(this)) handler.post(tick)
    }

    /** Na volta do vídeo, atualiza as marcas de assistido. */
    override fun onResume() {
        super.onResume()
        refreshMarks()
    }

    private fun refreshMarks() {
        watched = WatchedStore(this).ids()
        progress = ProgressStore(this).all()
        seasonButtons.forEach { (number, button) ->
            val mark = SeasonMark(Seasons.share(bySeason[number].orEmpty(), watched), resources.displayMetrics.density)
            button.setCompoundDrawablesWithIntrinsicBounds(null, null, null, mark)
        }
        episodes?.notifyDataSetChanged()
    }

    private fun watchOf(item: TvContent): Watch? {
        val saved = progress[item.id]
        return when {
            saved != null && ProgressStore.shouldResume(saved) && saved.durationMs > 0 -> {
                val minutes = ((saved.durationMs - saved.positionMs + 59_999) / 60_000).coerceAtLeast(1)
                Watch((saved.positionMs * 100 / saved.durationMs).toInt(), "Faltam $minutes min")
            }
            item.id in watched -> Watch(100, "✓ Assistido")
            else -> null
        }
    }

    /** Segurar OK no botão da temporada: marca toda como assistida ou desmarca. */
    private fun toggleSeason(number: String) {
        val ids = bySeason[number].orEmpty().map { it.id }
        val mark = !watched.containsAll(ids)
        WatchedStore(this).set(ids, mark)
        val store = ProgressStore(this)
        if (mark) ids.forEach(store::clear)
        refreshMarks()
        CloudSync.sync(this)
        val name = if (number == "0") "Especiais" else "Temporada $number"
        Toast.makeText(this, if (mark) "$name: marcada como assistida" else "$name: marca removida", Toast.LENGTH_SHORT).show()
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        super.onStop()
    }

    /** Redesenha a lista só quando a situação de algum download muda. */
    private fun refreshDownloads() {
        val now = Downloads.all(this).joinToString { Downloads.state(this, it).label + it.id }
        if (now == shown) return
        shown = now
        episodes?.notifyDataSetChanged()
    }

    private fun episodeDownloads(seriesName: String) = object : EpisodeDownloads {
        private val context = this@SeriesActivity

        override fun status(item: TvContent): String? =
            Downloads.get(context, item.id)?.let { Downloads.state(context, it).label }

        override fun button(item: TvContent): String {
            val download = Downloads.get(context, item.id)
            return when {
                download == null || download.failed -> "Baixar"
                download.done -> "Apagar"
                else -> "Cancelar"
            }
        }

        override fun onClick(item: TvContent) {
            val download = Downloads.get(context, item.id)
            if (download == null || download.failed) {
                val url = item.streamUrl ?: return
                DownloadUi.start(context, item.id, "$seriesName · ${item.group}", "", url, intent.getStringExtra(EXTRA_ID), 0)
                refreshDownloads()
            } else {
                DownloadUi.askRemove(context, item.id) { refreshDownloads() }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_series)

        val title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val seriesId = intent.getIntExtra(EXTRA_SERIES_ID, -1)
        val itemId = intent.getStringExtra(EXTRA_ID).orEmpty()
        val cover = intent.getStringExtra(EXTRA_COVER)
        val profile = SecureProfileStore(this).load()
        findViewById<TextView>(R.id.seriesTitle).text = title
        findViewById<TextView>(R.id.seriesMeta).text = intent.getStringExtra(EXTRA_GROUP).orEmpty()
        if (!cover.isNullOrBlank()) findViewById<ImageView>(R.id.seriesCover).load(cover) { crossfade(false) }

        val favorites = FavoritesStore(this)
        val favoriteButton = findViewById<Button>(R.id.seriesFavorite)
        fun updateFavorite() {
            favoriteButton.text = if (favorites.contains(itemId)) "★ Tirar dos favoritos" else "☆ Favoritar série"
        }
        updateFavorite()
        favoriteButton.setOnClickListener {
            favorites.toggle(itemId)
            updateFavorite()
        }

        if (seriesId < 0 || profile == null) {
            showError("Não foi possível abrir esta série.")
            return
        }

        val adapter = ContentAdapter(
            onClick = ::play,
            onLongClick = { item ->
                val added = favorites.toggle(item.id)
                Toast.makeText(this, if (added) "Adicionado aos favoritos" else "Removido dos favoritos", Toast.LENGTH_SHORT).show()
            },
        )
        if (Device.isPhone(this)) adapter.downloads = episodeDownloads(title)
        adapter.watch = ::watchOf
        episodes = adapter
        findViewById<RecyclerView>(R.id.episodeList).apply {
            layoutManager = LinearLayoutManager(this@SeriesActivity)
            this.adapter = adapter
            itemAnimator = null
        }

        // De fora, o controle só alcança a temporada escolhida; dentro da faixa, anda por todas.
        val seasonList = findViewById<LinearLayout>(R.id.seasonList)
        seasonList.viewTreeObserver.addOnGlobalFocusChangeListener { _, focused ->
            val inside = focused != null && focused.parent === seasonList
            seasonButtons.forEach { (number, button) -> button.isFocusable = inside || number == season }
        }

        lifecycleScope.launch {
            runCatching { ContentRepository().loadSeriesDetails(profile, seriesId) }
                .onSuccess { result ->
                    findViewById<ProgressBar>(R.id.seriesProgress).visibility = View.GONE
                    showDetails(result.details, cover)
                    if (result.episodes.isEmpty()) showError("O servidor não forneceu episódios para esta série.")
                    showSeasons(result.episodes, adapter, favorites)
                }
                .onFailure { showError(it.message ?: "Falha ao carregar os episódios.") }
        }
    }

    /** Um botão por temporada; a lista mostra só os episódios da escolhida. */
    private fun showSeasons(all: List<TvContent>, adapter: ContentAdapter, favorites: FavoritesStore) {
        bySeason = all.groupBy { Seasons.of(it) }
        // Marcas iniciais, só em aparelho com o código da casa.
        if (CloudSync.code(this).isNotEmpty()) {
            val initial = Seasons.initialWatched(intent.getStringExtra(EXTRA_NAME).orEmpty(), all)
            if (WatchedStore(this).seed(initial)) {
                // Uma vez: o primeiro episódio da temporada 6 deixa de aparecer como começado.
                all.filter { it.id in initial && it.group == "Temporada 6 • Episódio 1" }
                    .forEach { ProgressStore(this).clear(it.id) }
                CloudSync.sync(this)
            }
        }
        watched = WatchedStore(this).ids()
        progress = ProgressStore(this).all()
        val touched = ProgressStore(this).all().mapValues { it.value.updatedAt }.toMutableMap()
        lastOpened()?.let { (id, at) -> touched[id] = maxOf(at, touched[id] ?: 0L) }
        val start = Seasons.start(all, touched, watched) ?: return
        val list = findViewById<RecyclerView>(R.id.episodeList)
        val bar = findViewById<HorizontalScrollView>(R.id.seasonBar)
        val container = findViewById<LinearLayout>(R.id.seasonList)

        fun focusEpisode(position: Int) {
            list.scrollToPosition(position)
            list.post { list.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus() }
        }
        fun select(number: String) {
            if (number == season) return
            season = number
            seasonButtons.forEach { (other, button) -> button.isSelected = other == number }
            adapter.submit(bySeason.getValue(number), favorites.ids())
            list.scrollToPosition(0)
        }

        container.removeAllViews()
        seasonButtons = bySeason.keys.associateWith { number ->
            Button(this).apply {
                text = Seasons.label(number)
                isFocusable = true
                textSize = 13f
                val side = (10 * resources.displayMetrics.density).toInt()
                setPadding(side, paddingTop, side, paddingBottom)
                compoundDrawablePadding = (3 * resources.displayMetrics.density).toInt()
                setOnLongClickListener {
                    select(number)
                    toggleSeason(number)
                    true
                }
                setOnFocusChangeListener { _, hasFocus -> if (hasFocus) select(number) }
                setOnClickListener {
                    select(number)
                    if (!isInTouchMode) focusEpisode(0)
                }
                container.addView(this, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = (6 * resources.displayMetrics.density).toInt() })
            }
        }
        bar.visibility = if (bySeason.size > 1) View.VISIBLE else View.GONE
        refreshMarks()
        select(Seasons.of(start))
        seasonButtons.forEach { (number, button) -> button.isFocusable = number == season }
        bar.post { seasonButtons[season]?.let { bar.scrollTo(it.left, 0) } }
        focusEpisode(bySeason.getValue(season).indexOf(start))
    }

    /** Último episódio desta série aberto neste aparelho e quando. */
    private fun lastOpened(): Pair<String, Long>? {
        val saved = getSharedPreferences("series_last", MODE_PRIVATE)
            .getString(intent.getStringExtra(EXTRA_ID), null) ?: return null
        return saved.substringAfter('|') to (saved.substringBefore('|').toLongOrNull() ?: return null)
    }

    private fun showDetails(details: MediaDetails, originalCover: String?) {
        val meta = listOf(
            details.year,
            details.genre,
            details.rating.takeIf { it.isNotBlank() }?.let { "Nota $it" }.orEmpty(),
        ).filter { it.isNotBlank() }
        if (meta.isNotEmpty()) findViewById<TextView>(R.id.seriesMeta).text = meta.joinToString("  •  ")
        val credits = details.cast.takeIf { it.isNotBlank() }?.let { "\n\nElenco: $it" }.orEmpty()
        findViewById<TextView>(R.id.seriesPlot).text =
            details.plot.ifBlank { "O servidor não enviou sinopse para esta série." } + credits
        val trailer = Trailer.url(details.trailer)
        findViewById<Button>(R.id.seriesTrailer).apply {
            visibility = if (trailer == null) View.GONE else View.VISIBLE
            setOnClickListener { Trailer.open(this@SeriesActivity, details.trailer) }
        }
        val better = details.coverUrl
        if (!better.isNullOrBlank() && better != originalCover) {
            findViewById<ImageView>(R.id.seriesCover).load(better) { crossfade(false) }
        }
    }

    private fun play(item: TvContent) {
        val local = if (Device.isPhone(this)) Downloads.localUrl(this, item.id) else null
        if (local != null) open(item, local) else DownloadUi.confirmStream(this) { open(item, item.streamUrl) }
    }

    private fun open(item: TvContent, url: String?) {
        getSharedPreferences("series_last", MODE_PRIVATE).edit()
            .putString(intent.getStringExtra(EXTRA_ID), "${System.currentTimeMillis()}|${item.id}")
            .apply()
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, url)
            putExtra(PlayerActivity.EXTRA_NAME, item.name)
            putExtra(PlayerActivity.EXTRA_ID, item.id)
            putExtra(PlayerActivity.EXTRA_PARENT_ID, intent.getStringExtra(EXTRA_ID))
        })
    }

    private fun showError(message: String) {
        findViewById<ProgressBar>(R.id.seriesProgress).visibility = View.GONE
        findViewById<TextView>(R.id.seriesError).apply {
            text = message
            visibility = View.VISIBLE
        }
    }

    companion object {
        const val EXTRA_SERIES_ID = "series_id"
        const val EXTRA_NAME = "series_name"
        const val EXTRA_ID = "series_item_id"
        const val EXTRA_COVER = "series_cover"
        const val EXTRA_GROUP = "series_group"
    }
}
