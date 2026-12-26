package com.geraldofieg.meuplayertv.ui

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.geraldofieg.meuplayertv.update.AppUpdate

/** Histórico do que mudou em cada versão (arquivo assets/novidades.md). */
object WhatsNew {
    private const val NEW_TITLE = "Nova versão"
    private const val SEEN_KEY = "seen_version_code"
    private val VERSION_NUMBER = Regex("""0\.1\.(\d+)""")

    data class Section(val title: String, val items: List<String>)

    fun parse(text: String, installedName: String): List<Section> {
        val sections = mutableListOf<Section>()
        var title: String? = null
        var items = mutableListOf<String>()
        fun flush() {
            title?.let { sections += Section(it, items) }
            items = mutableListOf()
        }
        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("## ") -> {
                    flush()
                    val raw = line.removePrefix("## ").trim()
                    title = if (raw == NEW_TITLE) "Versão $installedName (instalada)" else raw
                }
                line.startsWith("- ") && title != null -> items += line.removePrefix("- ").trim()
            }
        }
        flush()
        return sections
    }

    private fun sections(context: Context): List<Section> {
        val text = runCatching { context.assets.open("novidades.md").bufferedReader().use { it.readText() } }.getOrDefault("")
        return parse(text, AppUpdate.installedName(context))
    }

    /** Engrenagem → Novidades das versões: mostra o histórico todo. */
    fun showAll(activity: AppCompatActivity) = show(activity, "Novidades das versões", sections(activity))

    /** Depois de atualizar, mostra uma vez tudo o que mudou desde a última versão vista. */
    fun showIfUpdated(activity: AppCompatActivity) {
        val prefs = activity.getSharedPreferences("novidades", Context.MODE_PRIVATE)
        val installed = AppUpdate.installedCode(activity)
        val seen = prefs.getLong(SEEN_KEY, -1L)
        prefs.edit().putLong(SEEN_KEY, installed).apply()
        // Sem registro: só mostra se o app foi atualizado por cima (não numa instalação do zero).
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val wasUpdated = info.lastUpdateTime > info.firstInstallTime
        if (installed <= seen || (seen < 0 && !wasUpdated)) return
        val news = unseen(sections(activity), seen)
        if (news.isNotEmpty()) show(activity, "O que há de novo", news)
    }

    /**
     * Tudo o que entrou depois da última versão que a pessoa já tinha visto, da mais nova para a mais antiga.
     * A primeira seção é a versão instalada. Sem registro da anterior, mostra só a instalada.
     */
    fun unseen(sections: List<Section>, seen: Long): List<Section> {
        if (seen < 0) return sections.take(1)
        return sections.take(1) + sections.drop(1).takeWhile { section ->
            val number = VERSION_NUMBER.find(section.title)?.groupValues?.get(1)?.toLongOrNull()
            number != null && number > seen
        }
    }

    private fun show(activity: AppCompatActivity, heading: String, list: List<Section>) {
        val body = SpannableStringBuilder()
        list.forEachIndexed { index, section ->
            if (index > 0) body.append("\n")
            val start = body.length
            body.append(section.title).append("\n")
            body.setSpan(StyleSpan(Typeface.BOLD), start, body.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            body.setSpan(RelativeSizeSpan(1.1f), start, body.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            section.items.forEach { body.append("•  ").append(it).append("\n") }
        }
        val pad = (20 * activity.resources.displayMetrics.density).toInt()
        val text = TextView(activity).apply {
            this.text = body
            textSize = 16f
            setLineSpacing(0f, 1.15f)
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        // Rolável pelo controle: a caixa recebe o foco e ▲ ▼ descem e sobem o texto.
        val scroll = ScrollView(activity).apply {
            isFocusable = true
            addView(text)
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(heading)
            .setView(scroll)
            .setPositiveButton("OK", null)
            .show()
        dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels * 0.6f).toInt(), (activity.resources.displayMetrics.heightPixels * 0.8f).toInt())
    }
}
