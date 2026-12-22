package com.geraldofieg.meuplayertv.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.model.TvContent

class ContentAdapter(
    private val onClick: (TvContent) -> Unit,
    private val onLongClick: (TvContent) -> Unit,
) : RecyclerView.Adapter<ContentAdapter.ViewHolder>() {
    private var items: List<TvContent> = emptyList()
    private var favoriteIds: Set<String> = emptySet()

    fun submit(newItems: List<TvContent>, newFavoriteIds: Set<String>) {
        items = newItems
        favoriteIds = newFavoriteIds
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_content, parent, false)
        return ViewHolder(view as ViewGroup)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.name.text = if (favoriteIds.contains(item.id)) "★ ${item.name}" else item.name
        holder.group.text = item.group
        holder.root.setOnClickListener { onClick(item) }
        holder.root.setOnLongClickListener {
            onLongClick(item)
            true
        }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(val root: ViewGroup) : RecyclerView.ViewHolder(root) {
        val name: TextView = root.findViewById(R.id.itemName)
        val group: TextView = root.findViewById(R.id.itemGroup)
    }
}
