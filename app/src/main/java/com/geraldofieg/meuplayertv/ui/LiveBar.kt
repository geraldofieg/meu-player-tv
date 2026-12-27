package com.geraldofieg.meuplayertv.ui

import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.geraldofieg.meuplayertv.R

/**
 * TV, canal ao vivo: a faixa que aparece com o OK. À esquerda o botão do último canal (já selecionado,
 * para voltar com OK, OK), pausa e tela; à direita a programação.
 */
class LiveBar(
    private val activity: AppCompatActivity,
    onLast: () -> Unit,
    onPause: () -> Unit,
    onScreen: () -> Unit,
) {
    private val last = button(onLast).apply { maxWidth = dp(200) }
    private val pause = button(onPause)
    private val screen = button(onScreen)
    private val program = ProgramPanel(activity)

    private val root = LinearLayout(activity).apply {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xE610131A.toInt())
        visibility = View.INVISIBLE
        listOf(last, pause, screen).forEach {
            addView(it, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(8) })
        }
        addView(program.view, LinearLayout.LayoutParams(0, dp(60), 1f).apply { marginStart = dp(8) })
    }

    val visible: Boolean get() = root.visibility == View.VISIBLE

    init {
        // As setas não saem da faixa.
        screen.nextFocusRightId = screen.id
        activity.addContentView(root, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }

    /** Afasta a faixa das bordas que a TV corta. */
    fun setSafe(percent: Int) {
        val metrics = activity.resources.displayMetrics
        val horizontal = (metrics.widthPixels * percent / 100f).toInt()
        val vertical = (metrics.heightPixels * percent / 100f).toInt()
        root.setPadding(horizontal + dp(16), dp(8), horizontal + dp(16), vertical + dp(8))
    }

    fun show(channelId: String?, previousName: String?, paused: Boolean) {
        last.text = previousName?.let { "⇄ $it" }.orEmpty()
        last.visibility = if (previousName == null) View.GONE else View.VISIBLE
        screen.text = if (previousName == null) "⚙ Tela e legenda" else "⚙ Tela"
        setPaused(paused)
        val first = if (previousName == null) pause else last
        first.nextFocusLeftId = first.id
        pause.nextFocusLeftId = if (previousName == null) pause.id else last.id
        root.visibility = View.VISIBLE
        program.show(channelId)
        // Depois do desenho: o botão que acabou de aparecer ainda não tem tamanho para receber o foco.
        root.post { first.requestFocus() }
    }

    fun setPaused(paused: Boolean) {
        pause.text = if (paused) "▶ Continuar" else "❚❚ Pausa"
    }

    fun hide() {
        root.visibility = View.INVISIBLE
        program.hide()
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun button(action: () -> Unit) = Button(activity).apply {
        id = View.generateViewId()
        background = ContextCompat.getDrawable(activity, R.drawable.button_background)
        setTextColor(Color.WHITE)
        textSize = 14f
        isAllCaps = false
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        minWidth = 0
        minimumWidth = 0
        minHeight = 0
        minimumHeight = 0
        stateListAnimator = null
        setPadding(dp(14), 0, dp(14), 0)
        setOnClickListener { action() }
    }
}
