package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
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
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.MediaDetails
import kotlinx.coroutines.launch

/** Tela de detalhes do filme: capa, sinopse, ficha técnica, Assistir e Favorito. */
class DetailsActivity : AppCompatActivity() {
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
            favoriteButton.text = if (favorites.contains(itemId)) "★ Tirar dos favoritos" else "☆ Favoritar"
        }
        updateFavorite()
        favoriteButton.setOnClickListener {
            favorites.toggle(itemId)
            updateFavorite()
        }

        val playButton = findViewById<Button>(R.id.detailsPlay)
        playButton.isEnabled = !url.isNullOrBlank()
        playButton.setOnClickListener {
            startActivity(Intent(this, PlayerActivity::class.java).apply {
                putExtra(PlayerActivity.EXTRA_URL, url)
                putExtra(PlayerActivity.EXTRA_NAME, name)
                putExtra(PlayerActivity.EXTRA_ID, itemId)
            })
        }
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
