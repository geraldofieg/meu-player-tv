package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.FavoritesStore
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.launch

class SeriesActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_series)

        val title = intent.getStringExtra(EXTRA_NAME).orEmpty()
        val seriesId = intent.getIntExtra(EXTRA_SERIES_ID, -1)
        val profile = SecureProfileStore(this).load()
        findViewById<TextView>(R.id.seriesTitle).text = title
        if (seriesId < 0 || profile == null) {
            showError("Não foi possível abrir esta série.")
            return
        }

        val favorites = FavoritesStore(this)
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
        }

        lifecycleScope.launch {
            runCatching { ContentRepository().loadEpisodes(profile, seriesId) }
                .onSuccess { episodes ->
                    findViewById<ProgressBar>(R.id.seriesProgress).visibility = View.GONE
                    if (episodes.isEmpty()) showError("O servidor não forneceu episódios para esta série.")
                    adapter.submit(episodes, favorites.ids())
                }
                .onFailure { showError(it.message ?: "Falha ao carregar os episódios.") }
        }
    }

    private fun play(item: TvContent) {
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.streamUrl)
            putExtra(PlayerActivity.EXTRA_NAME, item.name)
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
    }
}
