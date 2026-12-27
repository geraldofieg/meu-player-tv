package com.geraldofieg.meuplayertv.ui

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.ContentRepository
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.EpgEntry
import com.geraldofieg.meuplayertv.model.SourceType
import kotlinx.coroutines.launch

/**
 * TV, canal ao vivo: programação dentro da faixa dos controles (aparece com o OK).
 * Só consulta o servidor quando a faixa aparece, e guarda a resposta.
 */
class ProgramPanel(private val activity: AppCompatActivity, safePercent: Int) {
    private val profile = SecureProfileStore(activity).load()?.takeIf { it.type == SourceType.XTREAM }
    private val repository = ContentRepository()
    private val cache = mutableMapOf<Int, Pair<List<EpgEntry>, Long>>()
    private val loading = mutableSetOf<Int>()
    private var showing: Int? = null

    private val nowTag = text(11f, R.color.primary, bold = true)
    private val name = text(14f, R.color.text_primary, bold = true)
    private val timeLeft = text(11f, R.color.text_secondary)
    private val bar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        progressTintList = ColorStateList.valueOf(ContextCompat.getColor(activity, R.color.primary))
    }
    private val nextTag = text(11f, R.color.primary, bold = true)
    private val nextName = text(12f, R.color.text_primary)

    private val root = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(nowTag)
            addView(name, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
            addView(timeLeft)
        })
        addView(bar, LinearLayout.LayoutParams(-1, dp(4)))
        addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(nextTag)
            addView(nextName, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        })
    }

    init {
        val metrics = activity.resources.displayMetrics
        val horizontal = (metrics.widthPixels * safePercent / 100f).toInt()
        val vertical = (metrics.heightPixels * safePercent / 100f).toInt()
        // Mesma altura da faixa dos controles (60dp); à direita fica livre a engrenagem.
        activity.addContentView(root, FrameLayout.LayoutParams(-1, dp(60), Gravity.BOTTOM).apply {
            setMargins(horizontal + dp(16), 0, horizontal + dp(72), vertical)
        })
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun text(size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        textSize = size
        setTextColor(ContextCompat.getColor(activity, color))
        if (bold) setTypeface(typeface, Typeface.BOLD)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
    }

    fun show(channelId: String?) {
        val source = profile ?: return
        val id = channelId?.removePrefix("xtream:live:")?.toIntOrNull() ?: return
        showing = id
        root.visibility = View.VISIBLE
        val cached = cache[id]
        if (cached != null && System.currentTimeMillis() < cached.second) {
            draw(cached.first)
            return
        }
        message("Carregando programação…")
        if (!loading.add(id)) return
        activity.lifecycleScope.launch {
            val list = runCatching { repository.loadShortEpg(source, id) }.getOrDefault(emptyList())
            val now = System.currentTimeMillis()
            cache[id] = list to (ScreenInfo.program(list, now).first?.endMillis ?: (now + 5 * 60_000))
            loading.remove(id)
            if (showing == id) draw(list)
        }
    }

    fun hide() {
        showing = null
        root.visibility = View.GONE
    }

    private fun message(value: String) {
        nowTag.text = ""
        name.text = value
        timeLeft.text = ""
        bar.visibility = View.GONE
        nextTag.text = ""
        nextName.text = ""
    }

    private fun draw(list: List<EpgEntry>) {
        val now = System.currentTimeMillis()
        val (current, next) = ScreenInfo.program(list, now)
        if (current == null && next == null) {
            message("Programação não informada")
            return
        }
        if (current == null) {
            message("Programação atual não informada")
        } else {
            nowTag.text = "AGORA • ${ScreenInfo.hour(current.startMillis)} – ${ScreenInfo.hour(current.endMillis)}"
            name.text = current.title
            timeLeft.text = ScreenInfo.remaining(current.endMillis - now)
            bar.visibility = View.VISIBLE
            val total = (current.endMillis - current.startMillis).coerceAtLeast(1)
            bar.progress = ((now - current.startMillis) * 1000 / total).toInt()
        }
        nextTag.text = next?.let { "A SEGUIR • ${ScreenInfo.hour(it.startMillis)}" }.orEmpty()
        nextName.text = next?.title.orEmpty()
    }
}
