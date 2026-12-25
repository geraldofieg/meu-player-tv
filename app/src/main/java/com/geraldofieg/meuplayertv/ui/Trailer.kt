package com.geraldofieg.meuplayertv.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast

/** Abre o trailer no app do YouTube (ou no navegador) a partir do código ou endereço enviado pelo servidor. */
object Trailer {
    fun url(value: String): String? {
        val text = value.trim()
        if (text.isBlank()) return null
        if (text.startsWith("http", ignoreCase = true)) return text
        if (!text.matches(Regex("^[A-Za-z0-9_-]{6,20}$"))) return null
        return "https://www.youtube.com/watch?v=$text"
    }

    fun open(activity: Activity, value: String) {
        val link = url(value) ?: return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        try {
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                activity,
                "Instale o app do YouTube no Fire TV para assistir ao trailer.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
}
