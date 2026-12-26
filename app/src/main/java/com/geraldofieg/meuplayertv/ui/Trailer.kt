package com.geraldofieg.meuplayertv.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Trailer do filme. Toca dentro do app; só abre o YouTube de fora se não houver outro jeito. */
object Trailer {
    private val idPattern = Regex("^[A-Za-z0-9_-]{6,20}$")
    private val linkPattern = Regex("(?:v=|youtu\\.be/|embed/|shorts/)([A-Za-z0-9_-]{6,20})")

    /** Código do vídeo no YouTube, a partir do código puro ou de um link. */
    fun videoId(value: String): String? {
        val text = value.trim()
        if (text.isBlank()) return null
        if (idPattern.matches(text)) return text
        return linkPattern.find(text)?.groupValues?.get(1)
    }

    fun url(value: String): String? {
        val text = value.trim()
        if (text.isBlank()) return null
        if (text.startsWith("http", ignoreCase = true)) return text
        return if (idPattern.matches(text)) "https://www.youtube.com/watch?v=$text" else null
    }

    fun open(activity: Activity, value: String) {
        if (videoId(value) != null) {
            activity.startActivity(Intent(activity, TrailerActivity::class.java).putExtra(TrailerActivity.EXTRA_VALUE, value))
        } else {
            openOutside(activity, value)
        }
    }

    fun openOutside(activity: Activity, value: String) {
        val link = url(value) ?: return
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, "Não foi possível abrir o trailer neste aparelho.", Toast.LENGTH_LONG).show()
        }
    }
}
