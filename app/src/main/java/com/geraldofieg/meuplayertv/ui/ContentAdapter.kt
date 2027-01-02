package com.geraldofieg.meuplayertv.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.model.EpgEntry
import com.geraldofieg.meuplayertv.model.TvContent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Fonte do guia de programação (EPG) para os canais ao vivo. */
interface EpgProvider {
    /** Programação já carregada; null se ainda não foi buscada. */
    fun cached(item: TvContent): List<EpgEntry>?
    /** Pede para buscar a programação; quando chegar, o adaptador é avisado. */
    fun request(item: TvContent)
}

interface EpisodeDownloads {
    fun status(item: TvContent): String?
    fun button(item: TvContent): String
    fun onClick(item: TvContent)
}

/** Quanto de um episódio já foi visto (0 a 100) e o texto que acompanha. */
data class Watch(val percent: Int, val label: String)

class ContentAdapter(
    private val onClick: (TvContent) -> Unit,
    private val onLongClick: (TvContent) -> Unit,
    private val onFocus: (TvContent) -> Unit = {},
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var items: List<TvContent> = emptyList()
    private var favoriteIds: Set<String> = emptySet()
    var epgProvider: EpgProvider? = null

    /** Botão de download nos episódios (celular): texto da situação e texto do botão. */
    var downloads: EpisodeDownloads? = null

    /** Marca de assistido nos episódios; null = nada a mostrar. */
    var watch: ((TvContent) -> Watch?)? = null

    /** Mostra a estrela nos itens favoritos. Fica desligada dentro da própria lista de Favoritos. */
    var showFavoriteMark: Boolean = true

    /** Canais no celular: linhas baixas, dividindo a altura da lista para caberem 5. */
    var compactRows: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    /** true = grade de capas (filmes/séries); false = lista (canais/episódios). */
    var posterMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    fun submit(newItems: List<TvContent>, newFavoriteIds: Set<String>) {
        items = newItems
        favoriteIds = newFavoriteIds
        notifyDataSetChanged()
    }

    /** Redesenha só o item que acabou de receber EPG. */
    fun refresh(id: String) {
        val index = items.indexOfFirst { it.id == id }
        if (index >= 0) notifyItemChanged(index)
    }

    override fun getItemViewType(position: Int): Int = when {
        posterMode -> TYPE_POSTER
        compactRows -> TYPE_COMPACT
        else -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_POSTER -> PosterHolder(inflater.inflate(R.layout.item_poster, parent, false))
            TYPE_COMPACT -> RowHolder(inflater.inflate(R.layout.item_channel_compact, parent, false).also { fitFive(it, parent) })
            else -> RowHolder(inflater.inflate(R.layout.item_content, parent, false))
        }
    }

    private fun fitFive(row: View, parent: ViewGroup) {
        val params = row.layoutParams as ViewGroup.MarginLayoutParams
        val minimum = params.height
        val slot = parent.height / ROWS_ON_SCREEN - params.topMargin - params.bottomMargin
        // Com o teclado aberto a lista encolhe: aí vale a altura mínima.
        params.height = maxOf(slot, minimum)
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        val title = if (showFavoriteMark && favoriteIds.contains(item.id)) "★ ${item.name}" else item.name
        when (holder) {
            is PosterHolder -> bindPoster(holder, item, title)
            is RowHolder -> bindRow(holder, item, title)
        }
        holder.itemView.setOnClickListener { onClick(item) }
        holder.itemView.setOnLongClickListener {
            onLongClick(item)
            true
        }
        holder.itemView.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) onFocus(item) }
    }

    private fun bindPoster(holder: PosterHolder, item: TvContent, title: String) {
        holder.name.text = title
        holder.fallback.text = item.name
        holder.image.loadOrClear(item.logoUrl)
    }

    private fun bindRow(holder: RowHolder, item: TvContent, title: String) {
        holder.name.text = title
        holder.image.visibility = if (item.logoUrl.isNullOrBlank()) View.GONE else View.VISIBLE
        holder.image.loadOrClear(item.logoUrl)

        val provider = epgProvider
        val epg = provider?.cached(item)
        if (provider != null && epg == null) provider.request(item)
        val now = System.currentTimeMillis()
        val current = epg?.firstOrNull { it.startMillis <= now && now < it.endMillis }
        val next = epg?.firstOrNull { it.startMillis >= (current?.endMillis ?: now) }

        val seen = watch?.invoke(item)
        if (current != null) {
            holder.group.text = "Agora: ${current.title}  •  ${hour(current.startMillis)}–${hour(current.endMillis)}"
            val total = (current.endMillis - current.startMillis).coerceAtLeast(1)
            holder.progress.progress = (((now - current.startMillis) * 100) / total).toInt().coerceIn(0, 100)
            holder.progress.visibility = View.VISIBLE
        } else {
            holder.group.text = if (seen == null) item.group else "${item.group}  •  ${seen.label}"
            holder.progress.progress = seen?.percent ?: 0
            holder.progress.visibility = if (seen == null) View.GONE else View.VISIBLE
        }

        val actions = downloads
        holder.download?.visibility = if (actions == null) View.GONE else View.VISIBLE
        holder.download?.text = actions?.button(item).orEmpty()
        holder.download?.setOnClickListener { actions?.onClick(item) }
        val status = actions?.status(item)

        val extra = when {
            status != null -> status
            next != null -> "Depois: ${next.title}  •  ${hour(next.startMillis)}"
            !item.plot.isNullOrBlank() -> item.plot
            else -> null
        }
        holder.extra.text = extra.orEmpty()
        holder.extra.visibility = if (extra == null) View.GONE else View.VISIBLE
    }

    private fun ImageView.loadOrClear(url: String?) {
        if (url.isNullOrBlank()) {
            dispose()
            setImageDrawable(null)
        } else {
            load(url) {
                crossfade(false)
                placeholder(null)
                error(null)
            }
        }
    }

    private fun hour(millis: Long): String = hourFormat.format(Date(millis))

    override fun getItemCount(): Int = items.size

    class RowHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.itemImage)
        val name: TextView = view.findViewById(R.id.itemName)
        val group: TextView = view.findViewById(R.id.itemGroup)
        val progress: ProgressBar = view.findViewById(R.id.itemProgress)
        val extra: TextView = view.findViewById(R.id.itemExtra)
        /** A linha compacta de canais não tem este botão. */
        val download: Button? = view.findViewById(R.id.itemDownload)
    }

    class PosterHolder(view: View) : RecyclerView.ViewHolder(view) {
        val image: ImageView = view.findViewById(R.id.posterImage)
        val fallback: TextView = view.findViewById(R.id.posterFallback)
        val name: TextView = view.findViewById(R.id.posterName)
    }

    private companion object {
        const val TYPE_ROW = 0
        const val TYPE_POSTER = 1
        const val TYPE_COMPACT = 2
        const val ROWS_ON_SCREEN = 5
        val hourFormat = SimpleDateFormat("HH:mm", Locale("pt", "BR"))
    }
}
