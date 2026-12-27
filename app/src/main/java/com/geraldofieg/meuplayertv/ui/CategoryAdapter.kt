package com.geraldofieg.meuplayertv.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.geraldofieg.meuplayertv.R

data class CategoryEntry(val key: String, val label: String, val count: Int)

/** Coluna de categorias. Ao focar (andar com o controle) ou apertar OK, a categoria é escolhida. */
class CategoryAdapter(
    private val onClick: (CategoryEntry) -> Unit = {},
    private val onSelect: (CategoryEntry) -> Unit,
) : RecyclerView.Adapter<CategoryAdapter.ViewHolder>() {
    private var entries: List<CategoryEntry> = emptyList()
    private var selectedKey: String? = null

    fun submit(newEntries: List<CategoryEntry>, newSelectedKey: String?) {
        entries = newEntries
        selectedKey = newSelectedKey
        notifyDataSetChanged()
    }

    fun indexOf(key: String?): Int = entries.indexOfFirst { it.key == key }.coerceAtLeast(0)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_category, parent, false)
        return ViewHolder(view as ViewGroup)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val entry = entries[position]
        holder.name.text = entry.label
        holder.count.text = entry.count.toString()
        holder.root.isSelected = entry.key == selectedKey
        holder.root.setOnClickListener {
            choose(entry)
            onClick(entry)
        }
        holder.root.setOnFocusChangeListener { _, hasFocus -> if (hasFocus) choose(entry) }
    }

    private fun choose(entry: CategoryEntry) {
        if (entry.key == selectedKey) return
        val previous = indexOf(selectedKey)
        selectedKey = entry.key
        notifyItemChanged(previous)
        notifyItemChanged(indexOf(entry.key))
        onSelect(entry)
    }

    override fun getItemCount(): Int = entries.size

    class ViewHolder(val root: ViewGroup) : RecyclerView.ViewHolder(root) {
        val name: TextView = root.findViewById(R.id.categoryName)
        val count: TextView = root.findViewById(R.id.categoryCount)
    }
}
