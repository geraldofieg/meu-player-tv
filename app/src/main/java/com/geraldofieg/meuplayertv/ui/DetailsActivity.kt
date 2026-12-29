package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.Downloads
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.MediaDetails
import kotlinx.coroutines.launch

/** Tela de detalhes do filme: capa, sinopse, ficha técnica, Assistir e Favorito. */
class DetailsActivity : AppCompatActivity() {
    private val phone by lazy { Device.isPhone(this) }
    private val handler = Handler(Looper.getMainLooper())
    private var sizeHint = 0L
    private val tick = object : Runnable {
        override fun run() {
            Downloads.refresh(this@DetailsActivity)
            showDownload()
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onStart() {
        super.onStart()
        if (phone) handler.post(tick)
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        super.onStop()
    }

    private fun showDownload() {
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val button = findViewById<Button>(R.id.detailsDownload)
        val info = findViewById<TextView>(R.id.detailsDownloadInfo)
        val bar = findViewById<ProgressBar>(R.id.detailsDownloadBar)
        val state = Downloads.get(this, id)?.let { Downloads.state(this, it) }
        button.visibility = View.VISIBLE
        info.visibility = View.VISIBLE
        button.text = when {
            state == null || state.item.failed -> if (sizeHint > 0) "Baixar · ${Downloads.size(sizeHint)}" else "Baixar"
            state.item.done -> "Apagar download"
            else -> "Cancelar download"
        }
        info.text = state?.label ?: "Só baixa no Wi-Fi. Livre no celular: ${Downloads.size(Downloads.freeBytes(this))}."
        bar.visibility = if (state?.active == true) View.VISIBLE else View.GONE
        bar.progress = state?.percent ?: 0
    }

    private fun setUpDownload(id: String, name: String, url: String) {
        // Tela de celular: capa menor para caberem os quatro botões.
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        findViewById<View>(R.id.detailsCover).apply {
            layoutParams = layoutParams.apply {
                width = dp(150)
                height = dp(225)
            }
        }
        (findViewById<View>(R.id.detailsCover).parent as View).setPadding(dp(20), dp(20), dp(20), dp(12))
        findViewById<Button>(R.id.detailsDownload).setOnClickListener {
            val item = Downloads.get(this, id)
            if (item == null || item.failed) {
                // O nome da categoria costuma dizer se é dublado ou legendado.
                val group = intent.getStringExtra(EXTRA_GROUP).orEmpty()
                DownloadUi.start(this, id, name, group, url, null, sizeHint)
                showDownload()
            } else {
                DownloadUi.askRemove(this, id) { showDownload() }
            }
        }
        showDownload()
        // Tamanho do arquivo, para mostrar no botão (se o servidor informar).
        if (Downloads.get(this, id) == null && !Downloads.busy(this)) {
            lifecycleScope.launch {
                sizeHint = ContentRepository().fileSize(url)
                showDownload()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_details)

        val itemId = intent.getStringExtra(EXTRA_ID).orEmpty()
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val url = intent.getStringExtra(EXTRA_URL)
        val vodId = intent.getIntExtra(EXTRA_VOD_ID, -1)
        val cover = intent.getStringExtra(EXTRA_COVER)

        findViewById<TextView>(R.id.detailsTitle).text = name
        findViewById<TextView>(R.id.detailsMeta).text = intent.getStringExtra(EXTRA_GROUP).orEmpty()
        val coverView = findViewById<ImageView>(R.id.detailsCover)
        if (!cover.isNullOrBlank()) coverView.load(cover) { crossfade(false) }

        val favorites = FavoritesStore(this)
        val favoriteButton = findViewById<Button>(R.id.detailsFavorite)
        fun updateFavorite() {
            val on = favorites.contains(itemId)
            favoriteButton.text = if (on) (if (phone) "★ Favorito" else "★ Tirar dos favoritos") else "☆ Favoritar"
        }
        updateFavorite()
        favoriteButton.setOnClickListener {
            favorites.toggle(itemId)
            updateFavorite()
        }

        val playButton = findViewById<Button>(R.id.detailsPlay)
        playButton.isEnabled = !url.isNullOrBlank()
        fun open(address: String?) {
            startActivity(Intent(this, PlayerActivity::class.java).apply {
                putExtra(PlayerActivity.EXTRA_URL, address)
                putExtra(PlayerActivity.EXTRA_NAME, name)
                putExtra(PlayerActivity.EXTRA_ID, itemId)
            })
        }
        playButton.setOnClickListener {
            // Já baixado: toca do celular, sem usar a internet.
            val local = if (phone) Downloads.localUrl(this, itemId) else null
            if (local != null) open(local) else DownloadUi.confirmStream(this) { open(url) }
        }
        if (phone && !url.isNullOrBlank()) setUpDownload(itemId, name, url)
        playButton.requestFocus()

        val profile = SecureProfileStore(this).load()
        val progress = findViewById<ProgressBar>(R.id.detailsProgress)
        if (profile == null || vodId < 0) {
            progress.visibility = View.GONE
            show(MediaDetails(), cover)
            return
        }
        val started = android.os.SystemClock.elapsedRealtime()
        lifecycleScope.launch {
            val details = runCatching { ContentRepository().loadMovieDetails(profile, vodId) }
                .onFailure { AppLog.e("DETALHES", "falha ao buscar a ficha: ${it.javaClass.simpleName}: ${it.message}") }
                .getOrDefault(MediaDetails())
            AppLog.i(
                "DETALHES",
                "ficha em ${android.os.SystemClock.elapsedRealtime() - started}ms; sinopse ${details.plot.length} letras, " +
                    "trailer ${if (details.trailer.isBlank()) "não" else "sim"}",
            )
            progress.visibility = View.GONE
            show(details, cover)
        }
    }

    private fun show(details: MediaDetails, originalCover: String?) {
        val meta = listOf(
            details.year,
            details.genre,
            details.duration,
            details.rating.takeIf { it.isNotBlank() }?.let { "Nota $it" }.orEmpty(),
        ).filter { it.isNotBlank() }
        if (meta.isNotEmpty()) findViewById<TextView>(R.id.detailsMeta).text = meta.joinToString("  •  ")
        findViewById<TextView>(R.id.detailsPlot).text =
            details.plot.ifBlank { "O servidor não enviou sinopse para este título." }
        findViewById<TextView>(R.id.detailsCredits).text = listOf(
            details.director.takeIf { it.isNotBlank() }?.let { "Direção: $it" },
            details.cast.takeIf { it.isNotBlank() }?.let { "Elenco: $it" },
        ).filterNotNull().joinToString("\n")
        val trailer = Trailer.url(details.trailer)
        findViewById<Button>(R.id.detailsTrailer).apply {
            visibility = if (trailer == null) View.GONE else View.VISIBLE
            setOnClickListener { Trailer.open(this@DetailsActivity, details.trailer) }
        }
        val better = details.coverUrl
        if (!better.isNullOrBlank() && better != originalCover) {
            findViewById<ImageView>(R.id.detailsCover).load(better) { crossfade(false) }
        }
    }

    companion object {
        const val EXTRA_ID = "details_id"
        const val EXTRA_NAME = "details_name"
        const val EXTRA_GROUP = "details_group"
        const val EXTRA_URL = "details_url"
        const val EXTRA_VOD_ID = "details_vod_id"
        const val EXTRA_COVER = "details_cover"
    }
}
