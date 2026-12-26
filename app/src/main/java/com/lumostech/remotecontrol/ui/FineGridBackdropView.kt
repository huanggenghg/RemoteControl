package com.lumostech.remotecontrol.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.lumostech.remotecontrol.R

/**
 * Flat neutral page with a fine, low-contrast grid. There is deliberately no gradient and no
 * coloured glow: the grid is the only visual structure that clear glass controls sit on top of.
 */
class FineGridBackdropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    private val density = resources.displayMetrics.density
    private val pagePaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.glass_page)
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, com.lumostech.accessibilitycore.R.color.lg_grid)
        strokeWidth = 0.6f * density
        style = Paint.Style.STROKE
    }
    private val step = 28f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), pagePaint)
        val w = width.toFloat()
        val h = height.toFloat()
        var x = step / 2f
        while (x < w) {
            canvas.drawLine(x, 0f, x, h, linePaint)
            x += step
        }
        var y = step / 2f
        while (y < h) {
            canvas.drawLine(0f, y, w, y, linePaint)
            y += step
        }
    }
}
