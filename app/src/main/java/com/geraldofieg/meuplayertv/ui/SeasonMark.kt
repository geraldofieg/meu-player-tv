package com.geraldofieg.meuplayertv.ui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** Tracinho embaixo do botão da temporada: quanto dela já foi assistido. */
class SeasonMark(private val share: Float, private val density: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var focused = false

    override fun draw(canvas: Canvas) {
        val area = bounds
        paint.color = if (focused) 0x550B1220 else 0x55B7C2D0
        canvas.drawRect(area, paint)
        paint.color = if (focused) 0xFF0B1220.toInt() else 0xFF4FD8E8.toInt()
        canvas.drawRect(area.left.toFloat(), area.top.toFloat(), area.left + area.width() * share, area.bottom.toFloat(), paint)
    }

    override fun getIntrinsicWidth(): Int = (40 * density).toInt()
    override fun getIntrinsicHeight(): Int = (4 * density).toInt()
    override fun isStateful(): Boolean = true

    override fun onStateChange(state: IntArray): Boolean {
        val now = android.R.attr.state_focused in state
        if (now == focused) return false
        focused = now
        invalidateSelf()
        return true
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
