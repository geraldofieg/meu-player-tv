package com.geraldofieg.meuplayertv.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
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
import com.geraldofieg.meuplayertv.model.ContentCatalog
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.TvContent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    private lateinit var adapter: ContentAdapter
    private lateinit var favorites: FavoritesStore
    private var catalog: ContentCatalog? = null
    private var loadedProfile: Profile? = null
    private var loadJob: Job? = null
    private var tab = Tab.LIVE
    private var openedSetupWithoutProfile = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        favorites = FavoritesStore(this)
        adapter = ContentAdapter(
            onClick = ::openItem,
            onLongClick = { item ->
                val added = favorites.toggle(item.id)
                Toast.makeText(this, if (added) "Adicionado aos favoritos" else "Removido dos favoritos", Toast.LENGTH_SHORT).show()
                render()
            },
        )
        findViewById<RecyclerView>(R.id.contentList).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }

        findViewById<Button>(R.id.liveButton).setOnClickListener { select(Tab.LIVE) }
        findViewById<Button>(R.id.moviesButton).setOnClickListener { select(Tab.MOVIES) }
        findViewById<Button>(R.id.seriesButton).setOnClickListener { select(Tab.SERIES) }
        findViewById<Button>(R.id.favoritesButton).setOnClickListener { select(Tab.FAVORITES) }
        findViewById<Button>(R.id.settingsButton).setOnClickListener { openSetup() }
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
        if (profile != loadedProfile || catalog == null) load(profile) else render()
    }

    private fun openSetup() {
        startActivity(Intent(this, SetupActivity::class.java))
    }

    private fun load(profile: Profile) {
        loadJob?.cancel()
        loadedProfile = profile
        catalog = null
        findViewById<TextView>(R.id.sourceTitle).text = profile.name
        findViewById<ProgressBar>(R.id.loading).visibility = View.VISIBLE
        findViewById<TextView>(R.id.errorText).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = "Carregando conteúdo…"

        loadJob = lifecycleScope.launch {
            runCatching { ContentRepository().load(profile) }
                .onSuccess {
                    catalog = it
                    findViewById<ProgressBar>(R.id.loading).visibility = View.GONE
                    render()
                }
                .onFailure { throwable ->
                    findViewById<ProgressBar>(R.id.loading).visibility = View.GONE
                    findViewById<TextView>(R.id.statusText).text = ""
                    findViewById<TextView>(R.id.errorText).apply {
                        text = throwable.message ?: "Não foi possível carregar a fonte."
                        visibility = View.VISIBLE
                    }
                }
        }
    }

    private fun select(newTab: Tab) {
        tab = newTab
        render()
    }

    private fun render() {
        val currentCatalog = catalog ?: return
        val favoriteIds = favorites.ids()
        val items = when (tab) {
            Tab.LIVE -> currentCatalog.live
            Tab.MOVIES -> currentCatalog.movies
            Tab.SERIES -> currentCatalog.series
            Tab.FAVORITES -> currentCatalog.all().filter { favoriteIds.contains(it.id) }
        }
        val label = when (tab) {
            Tab.LIVE -> "Ao vivo"
            Tab.MOVIES -> "Filmes"
            Tab.SERIES -> "Séries"
            Tab.FAVORITES -> "Favoritos"
        }
        findViewById<TextView>(R.id.errorText).visibility = View.GONE
        findViewById<TextView>(R.id.statusText).text = "$label • ${items.size} itens"
        adapter.submit(items, favoriteIds)
    }

    private fun openItem(item: TvContent) {
        if (item.seriesId != null) {
            startActivity(Intent(this, SeriesActivity::class.java).apply {
                putExtra(SeriesActivity.EXTRA_SERIES_ID, item.seriesId)
                putExtra(SeriesActivity.EXTRA_NAME, item.name)
            })
            return
        }
        if (item.streamUrl.isNullOrBlank()) {
            Toast.makeText(this, "Este item não possui endereço de reprodução.", Toast.LENGTH_LONG).show()
            return
        }
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_URL, item.streamUrl)
            putExtra(PlayerActivity.EXTRA_NAME, item.name)
        })
    }

    private enum class Tab { LIVE, MOVIES, SERIES, FAVORITES }
}
