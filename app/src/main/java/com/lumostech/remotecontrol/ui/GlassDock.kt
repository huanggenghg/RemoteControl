package com.lumostech.remotecontrol.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout

/** Local feedback over remote video. Drawing transforms leave the dock's touch bounds fixed. */
class GlassDock(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val transform = Matrix()
    private var pressure = 0f
    private val animator = ValueAnimator().apply {
        addUpdateListener {
            pressure = it.animatedValue as Float
            invalidate()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (h > 0) glow.shader = RadialGradient(0f, 0f, h * 1.2f, Color.WHITE,
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> animatePressure(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> animatePressure(false)
        }
        if (event.actionMasked == MotionEvent.ACTION_MOVE || event.actionMasked == MotionEvent.ACTION_DOWN) {
            transform.setTranslate(event.x, event.y)
            glow.shader?.setLocalMatrix(transform)
            invalidate()
        }
        return super.dispatchTouchEvent(event)
    }

    private fun animatePressure(pressed: Boolean) {
        animator.cancel()
        animator.setFloatValues(pressure, if (pressed) 1f else 0f)
        animator.duration = if (pressed) 100 else 280
        animator.interpolator = if (pressed) DecelerateInterpolator() else OvershootInterpolator(1.4f)
        animator.start()
    }

    override fun draw(canvas: Canvas) {
        val save = canvas.save()
        val r = height / 2f
        canvas.scale(1f - .015f * pressure, 1f - .05f * pressure, width / 2f, r)
        super.draw(canvas)
        if (pressure > 0f) {
            glow.alpha = (60 * pressure).toInt()
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, glow)
        }
        canvas.restoreToCount(save)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        pressure = 0f
        super.onDetachedFromWindow()
    }
}
