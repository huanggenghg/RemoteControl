package com.lumostech.autoclick

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.doOnLayout
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.accessibilitycore.ClickCounterPoint

internal class ClickExecutionOverlay(private val service: AccessibilityCoreService, onStop: () -> Unit) {
    private val density = service.resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).toInt()
    private val status = TextView(service).apply {
        textSize = 13f
        setTextColor(Color.rgb(17, 17, 19))
        gravity = Gravity.CENTER
        isSingleLine = true
    }
    val view = LinearLayout(service).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        elevation = dp(12).toFloat()
        background = GradientDrawable().apply {
            setColor(Color.argb(244, 255, 255, 255))
            cornerRadius = dp(26).toFloat()
            setStroke(dp(1), Color.argb(31, 17, 17, 19))
        }
        addView(status, LinearLayout.LayoutParams(-1, dp(24)))
        addView(Button(service).apply {
            text = "停止并停用"
            textSize = 15f
            isAllCaps = false
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            elevation = dp(4).toFloat()
            background = GradientDrawable().apply {
                setColor(Color.rgb(217, 45, 32))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.argb(96, 255, 255, 255))
            }
            setOnClickListener { onStop() }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(4) })
    }

    fun show(task: ClickTask): Boolean {
        if (!AppPermissions.read(service).granted) return false
        val protection = task.protection ?: return false
        val width = dp(220).coerceAtMost(protection.width)
        val height = dp(94)
        val position = StopControlPlacement.find(protection.width, protection.height, width, height, task.points) ?: return false
        return service.showExecutionControl(view, position.x, position.y, width, height)
    }

    fun update(message: String) { status.text = message }

    suspend fun awaitReady(): Boolean = withTimeoutOrNull(2_000) {
        suspendCancellableCoroutine { continuation ->
            view.doOnLayout { if (continuation.isActive) continuation.resume(it.isAttachedToWindow && it.width > 0 && it.height > 0) }
        }
    } == true

    fun failureAt(point: ClickCounterPoint): String? {
        if (!AppPermissions.read(service).granted) return "AutoClick 所需权限不可用"
        if (!view.isAttachedToWindow || view.width == 0 || view.height == 0 || view.visibility != View.VISIBLE) {
            return "停止按钮不可用"
        }
        val bounds = Rect()
        if (!view.getGlobalVisibleRect(bounds)) return "停止按钮不可用"
        return if (screenBounds().contains(point.x.toInt(), point.y.toInt())) "点击位置被停止按钮遮挡" else null
    }

    fun screenBounds(): Rect {
        val location = IntArray(2).also { view.getLocationOnScreen(it) }
        return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
    }

    fun close() { service.hideExecutionControl(view) }
}
