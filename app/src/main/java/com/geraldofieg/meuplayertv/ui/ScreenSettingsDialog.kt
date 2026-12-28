package com.geraldofieg.meuplayertv.ui

import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.debug.AppLog
import com.geraldofieg.meuplayertv.settings.AspectOption
import com.geraldofieg.meuplayertv.settings.SUBTITLE_SIZES
import com.geraldofieg.meuplayertv.settings.ScreenPrefs
import com.geraldofieg.meuplayertv.settings.SubtitlePreset

/** Janela com os ajustes de tela e de legenda. Cada mudança vale na hora e é salva. */
class ScreenSettingsDialog(
    private val activity: AppCompatActivity,
    /** Com o vídeo aberto: janela estreita no canto, sem escurecer, para ver a imagem mudando. */
    private val corner: Boolean = false,
    private val onChanged: () -> Unit,
) {
    private val prefs = ScreenPrefs(activity)

    fun show() {
        val view = LayoutInflater.from(activity).inflate(R.layout.dialog_screen_settings, null)
        val dialog = AlertDialog.Builder(activity).setView(view).create()

        fun text(id: Int) = view.findViewById<TextView>(id)
        fun button(id: Int) = view.findViewById<Button>(id)

        fun refresh() {
            text(R.id.safeLabel).text = "Margem de segurança: ${prefs.safeMargin}%\n(afasta menus e botões das bordas)"
            button(R.id.aspectButton).text = prefs.aspect.label
            text(R.id.sizeLabel).text = "Tamanho da imagem: ${prefs.sizePercent}%"
            button(R.id.subStyleButton).text = prefs.subtitleStyle.label
            text(R.id.subSizeLabel).text = "Tamanho da legenda: ${SUBTITLE_SIZES[prefs.subtitleSizeIndex].first}"
        }

        fun changed(what: String) {
            AppLog.i("AJUSTE", "$what; margem ${prefs.safeMargin}%, proporção ${prefs.aspect}, tamanho ${prefs.sizePercent}%, " +
                "legenda ${prefs.subtitleStyle} / ${SUBTITLE_SIZES[prefs.subtitleSizeIndex].first}")
            refresh()
            onChanged()
        }

        button(R.id.safeMinus).setOnClickListener { prefs.safeMargin -= 1; changed("margem") }
        button(R.id.safePlus).setOnClickListener { prefs.safeMargin += 1; changed("margem") }
        button(R.id.aspectButton).setOnClickListener { prefs.aspectIndex += 1; changed("proporção") }
        button(R.id.sizeMinus).setOnClickListener { prefs.sizePercent -= 5; changed("tamanho") }
        button(R.id.sizePlus).setOnClickListener { prefs.sizePercent += 5; changed("tamanho") }
        button(R.id.subStyleButton).setOnClickListener { prefs.subtitleStyleIndex += 1; changed("estilo da legenda") }
        button(R.id.subSizeMinus).setOnClickListener { prefs.subtitleSizeIndex -= 1; changed("tamanho da legenda") }
        button(R.id.subSizePlus).setOnClickListener { prefs.subtitleSizeIndex += 1; changed("tamanho da legenda") }
        button(R.id.settingsReset).setOnClickListener { prefs.reset(); changed("restaurado o padrão") }
        button(R.id.settingsClose).setOnClickListener { dialog.dismiss() }

        refresh()
        dialog.show()
        val width = (activity.resources.displayMetrics.widthPixels * if (corner) 0.42f else 0.7f).toInt()
        dialog.window?.apply {
            if (corner) {
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setGravity(Gravity.TOP or Gravity.END)
            }
            setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        button(R.id.safePlus).requestFocus()
    }
}
