package com.lumostech.remotecontrol.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Outline
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewTreeObserver
import com.lumostech.accessibilitycore.ui.glassLens
import com.lumostech.accessibilitycore.ui.observeGlassEffects
import com.lumostech.remotecontrol.R

/** A clipped copy of the home page behind the toolbar. Never reads display or video pixels. */
class ToolbarBackdropView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var dispose: (() -> Unit)? = null
    private val position = IntArray(2)
    private val origin = IntArray(2)
    private val scroll = ViewTreeObserver.OnScrollChangedListener { if (enabledLens) invalidate() }
    private var enabledLens = false

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, width, height, height / 2f)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnScrollChangedListener(scroll)
        dispose = observeGlassEffects {
            enabledLens = it
            updateLens()
        }
    }

    override fun onDetachedFromWindow() {
        dispose?.invoke()
        dispose = null
        viewTreeObserver.removeOnScrollChangedListener(scroll)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        updateLens()
    }

    private fun updateLens() {
        if (Build.VERSION.SDK_INT >= 31) {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            setRenderEffect(if (enabledLens && width > 0 && height > 0) {
                glassLens(width, height, resources.displayMetrics.density, night == Configuration.UI_MODE_NIGHT_YES)
            } else null)
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!enabledLens || !canvas.isHardwareAccelerated) return
        getLocationInWindow(position)
        drawSource(canvas, rootView.findViewById(R.id.page_grid))
        val pages = rootView.findViewById<ViewGroup>(R.id.content_area)
        for (i in 0 until pages.childCount) {
            val page = pages.getChildAt(i)
            if (page.visibility == VISIBLE && page.scrollY > 0) {
                drawSource(canvas, pages)
                break
            }
        }
        // The title and back button are siblings above this layer and stay sharp.
        canvas.drawColor(context.getColor(com.lumostech.accessibilitycore.R.color.lg_lens_tint))
    }

    private fun drawSource(canvas: Canvas, source: View) {
        source.getLocationInWindow(origin)
        val save = canvas.save()
        canvas.clipRect(0, 0, width, height)
        canvas.translate((origin[0] - position[0]).toFloat(), (origin[1] - position[1]).toFloat())
        source.draw(canvas)
        canvas.restoreToCount(save)
    }
}
