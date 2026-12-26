package com.geraldofieg.meuplayertv.settings

import android.app.Activity
import android.view.View

/** Afasta o conteúdo das bordas da tela, para a TV não cortar textos e botões. */
object SafeArea {
    fun apply(activity: Activity, percent: Int) {
        val content = activity.findViewById<View>(android.R.id.content) ?: return
        val metrics = activity.resources.displayMetrics
        val horizontal = (metrics.widthPixels * percent / 100f).toInt()
        val vertical = (metrics.heightPixels * percent / 100f).toInt()
        content.setPadding(horizontal, vertical, horizontal, vertical)
    }
}
