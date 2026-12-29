package com.geraldofieg.meuplayertv.ui

import android.content.Context
import android.net.ConnectivityManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.RecyclerView
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.DownloadState
import com.geraldofieg.meuplayertv.data.Downloads

/** Perguntas e textos dos downloads (só no celular). */
object DownloadUi {
    /** A conta só permite 1 acesso: avisa antes de abrir um vídeo da internet durante um download. */
    fun confirmStream(context: Context, play: () -> Unit) {
        if (!Device.isPhone(context) || !Downloads.busy(context)) {
            play()
            return
        }
        AlertDialog.Builder(context)
            .setTitle("Há um download em andamento")
            .setMessage("Sua conta permite um acesso por vez. Assistir agora pela internet pode interromper o download ou o vídeo.")
            .setPositiveButton("Assistir assim mesmo") { _, _ -> play() }
            .setNegativeButton("Esperar", null)
            .show()
    }

    /** Apaga (pedindo confirmação) ou cancela. */
    fun askRemove(context: Context, id: String, after: () -> Unit) {
        val item = Downloads.get(context, id) ?: return after()
        if (!item.done) {
            Downloads.remove(context, id)
            after()
            return
        }
        AlertDialog.Builder(context)
            .setTitle("Apagar o download?")
            .setMessage(item.name)
            .setPositiveButton("Apagar") { _, _ ->
                Downloads.remove(context, id)
                after()
            }
            .setNegativeButton("Voltar", null)
            .show()
    }

    fun start(context: Context, id: String, name: String, info: String, url: String, parentId: String?, sizeHint: Long) {
        val error = Downloads.add(context, id, name, info, url, parentId, sizeHint)
        val wifi = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false
        val message = error ?: if (wifi) "Download na fila." else "Na fila: vai baixar quando houver Wi-Fi."
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

/** Lista do grupo "Baixados": nome, situação, Assistir e Apagar/Cancelar. */
class DownloadsAdapter(
    private val onPlay: (DownloadState) -> Unit,
    private val onRemove: (DownloadState) -> Unit,
) : RecyclerView.Adapter<DownloadsAdapter.Holder>() {
    private var items: List<DownloadState> = emptyList()

    fun submit(newItems: List<DownloadState>) {
        // Sem mudança, não redesenha (para o toque não se perder a cada segundo).
        if (newItems == items) return
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_download, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val state = items[position]
        holder.name.text = state.item.name
        holder.status.text = listOf(state.item.info, state.label).filter { it.isNotBlank() }.joinToString(" · ")
        holder.play.visibility = if (state.item.done) View.VISIBLE else View.GONE
        holder.play.setOnClickListener { onPlay(state) }
        holder.remove.text = if (state.item.done || state.item.failed) "Apagar" else "Cancelar"
        holder.remove.setOnClickListener { onRemove(state) }
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.downloadName)
        val status: TextView = view.findViewById(R.id.downloadStatus)
        val play: Button = view.findViewById(R.id.downloadPlay)
        val remove: Button = view.findViewById(R.id.downloadRemove)
    }
}
