package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.MediaDetails
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.launch

class SeriesActivity : AppCompatActivity() {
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
        findViewById<RecyclerView>(R.id.episodeList).apply {
            layoutManager = LinearLayoutManager(this@SeriesActivity)
            this.adapter = adapter
            itemAnimator = null
        }

        lifecycleScope.launch {
            runCatching { ContentRepository().loadSeriesDetails(profile, seriesId) }
                .onSuccess { result ->
                    findViewById<ProgressBar>(R.id.seriesProgress).visibility = View.GONE
                    showDetails(result.details, cover)
                    if (result.episodes.isEmpty()) showError("O servidor não forneceu episódios para esta série.")
                    adapter.submit(result.episodes, favorites.ids())
                    findViewById<RecyclerView>(R.id.episodeList).post {
                        findViewById<RecyclerView>(R.id.episodeList).getChildAt(0)?.requestFocus()
                    }
                }
                .onFailure { showError(it.message ?: "Falha ao carregar os episódios.") }
        }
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
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.streamUrl)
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
