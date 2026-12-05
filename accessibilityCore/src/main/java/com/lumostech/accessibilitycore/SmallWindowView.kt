package com.lumostech.accessibilitycore

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import kotlin.math.abs
import kotlin.math.roundToInt

class SmallWindowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val dragFrame = Rect()
    private var touchStartX = 0f
    private var touchStartY = 0f
    private var windowStartX = 0
    private var windowStartY = 0
    private var horizontalTravel = 0
    private var verticalTravel = 0

    var actionUpX: Int = 0
        private set
    var actionUpY: Int = 0
        private set
    var wmParams: WindowManager.LayoutParams? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var longPressTimeoutMs = 0L
    private var isDragging = false
    private var isLongPressed = false
    private val longPress = Runnable {
        isLongPressed = true
        performLongClick()
    }

    fun getClickPointList(): ArrayList<ClickCounterPoint> {
        if (childCount == 1) {
            return (getChildAt(0) as? ClickCounterIconView)?.getClickPointList() ?: ArrayList()
        }
        return ArrayList()
    }

    var isRange: Boolean = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        wmParams = layoutParams as? WindowManager.LayoutParams
    }

    override fun onDetachedFromWindow() {
        resetTouch()
        wmParams = null
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val params = wmParams ?: return super.onTouchEvent(event)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            resetTouch()
            if (event.x < 0 || event.x >= width || event.y < 0 || event.y >= height) {
                return super.onTouchEvent(event)
            }
            isRange = true
            touchStartX = event.rawX
            touchStartY = event.rawY
            getWindowVisibleDisplayFrame(dragFrame)
            // FloatWindowUtils uses center-relative offsets for this overlay.
            horizontalTravel = (dragFrame.width() - width).coerceAtLeast(0)
            verticalTravel = (dragFrame.height() - height).coerceAtLeast(0)
            windowStartX = params.x.coerceIn(-horizontalTravel / 2, (horizontalTravel + 1) / 2)
            windowStartY = params.y.coerceIn(-verticalTravel / 2, (verticalTravel + 1) / 2)
            longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()
            postDelayed(longPress, longPressTimeoutMs)
            return true
        }
        if (!isRange) return super.onTouchEvent(event)

        when (action) {
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val dx = event.rawX - touchStartX
                val dy = event.rawY - touchStartY
                if (!isLongPressed && (isDragging || abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    if (!isDragging) {
                        isDragging = true
                        removeCallbacks(longPress)
                    }
                    updateViewPosition(params, dx, dy)
                }
                if (action == MotionEvent.ACTION_UP) {
                    val pendingPress = !isDragging && !isLongPressed
                    // Input timestamps still reflect the hold when the delayed callback is pending.
                    val held = event.eventTime - event.downTime >= longPressTimeoutMs
                    if (isDragging) {
                        actionUpX = dragFrame.left + horizontalTravel / 2 + params.x + width / 2
                        actionUpY = dragFrame.top + verticalTravel / 2 + params.y + height / 2
                    }
                    resetTouch()
                    if (pendingPress) {
                        if (held) performLongClick() else performClick()
                    }
                }
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> resetTouch()
        }
        return true
    }

    private fun resetTouch() {
        removeCallbacks(longPress)
        isRange = false
        isDragging = false
        isLongPressed = false
    }

    private fun updateViewPosition(params: WindowManager.LayoutParams, dx: Float, dy: Float) {
        val x = (windowStartX + dx.roundToInt())
            .coerceIn(-horizontalTravel / 2, (horizontalTravel + 1) / 2)
        val y = (windowStartY + dy.roundToInt())
            .coerceIn(-verticalTravel / 2, (verticalTravel + 1) / 2)
        if (params.x == x && params.y == y) return
        params.x = x
        params.y = y
        windowManager.updateViewLayout(this, params)
    }

    override fun performClick(): Boolean {
        if (childCount == 1) {
            (getChildAt(0) as? ClickCounterIconView)?.updateClickCountView()
            return true
        }
        return super.performClick()
    }

    override fun performLongClick(): Boolean {
        if (childCount == 1) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            val listener = AccessibilityCoreService.onPointLongClickListener
            if (listener != null) listener.onPointLongClick()
            else context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                intent.putExtra(AccessibilityCoreService.CONFIGURE_CLICKS, true)
                context.startActivity(intent)
            }
            return true
        }
        return super.performLongClick()
    }

    companion object {
        /**
         * 获得状态栏的高�?
         *
         * @param context
         * @return
         */
        @SuppressLint("PrivateApi")
        fun getStatusHeight(context: Context): Int {
            var statusHeight = -1
            try {
                val clazz = Class.forName("com.android.internal.R\$dimen")
                val `object`: Any = clazz.newInstance()
                @Suppress("RECEIVER_NULLABILITY_MISMATCH_BASED_ON_JAVA_ANNOTATIONS") val height =
                    clazz.getField("status_bar_height")
                        .get(`object`).toString().toInt()
                statusHeight = context.resources.getDimensionPixelSize(height)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            return statusHeight
        }
    }
}
