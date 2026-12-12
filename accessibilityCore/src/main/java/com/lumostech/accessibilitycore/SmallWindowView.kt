package com.lumostech.accessibilitycore

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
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
    private var guideBubble: TextView? = null
    private val guideHandler = Handler(Looper.getMainLooper())
    private val guidePreferences = context.getSharedPreferences(GUIDE_PREFERENCES, Context.MODE_PRIVATE)
    private val hideGuideBubble = Runnable { removeGuideBubble() }
    private val showAppearanceGuide = Runnable {
        val hint = iconView()?.firstAppearanceHint() ?: return@Runnable
        showGuideBubbleIfNeeded(APPEARANCE_GUIDE_KEY, hint)
    }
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
        guideHandler.postDelayed(showAppearanceGuide, INITIAL_GUIDE_DELAY_MS)
    }

    override fun onDetachedFromWindow() {
        guideHandler.removeCallbacks(showAppearanceGuide)
        removeGuideBubble()
        resetTouch()
        wmParams = null
        super.onDetachedFromWindow()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val params = wmParams ?: return super.dispatchTouchEvent(event)
        val action = event.actionMasked
        if (action == MotionEvent.ACTION_DOWN) {
            resetTouch()
            if (event.x < 0 || event.x >= width || event.y < 0 || event.y >= height) {
                return super.dispatchTouchEvent(event)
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
            val icon = iconView()
            val hint = icon?.firstLongPressHint()
            val shouldShowGuide = hint != null && !guidePreferences.getBoolean(LONG_PRESS_GUIDE_KEY, false)
            val anchor = if (shouldShowGuide) IntArray(2).also { getLocationOnScreen(it) } else null
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            val listener = AccessibilityCoreService.onPointLongClickListener
            if (listener != null) listener.onPointLongClick()
            else context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                intent.putExtra(AccessibilityCoreService.CONFIGURE_CLICKS, true)
                context.startActivity(intent)
            }
            if (shouldShowGuide && hint != null && anchor != null) {
                showGuideBubble(LONG_PRESS_GUIDE_KEY, hint, anchor[0], anchor[1], width, height)
            }
            return true
        }
        return super.performLongClick()
    }

    private fun iconView(): ClickCounterIconView? =
        getChildAt(0) as? ClickCounterIconView

    private fun showGuideBubbleIfNeeded(key: String, hint: CharSequence) {
        if (guidePreferences.getBoolean(key, false)) return
        val anchor = IntArray(2)
        getLocationOnScreen(anchor)
        showGuideBubble(key, hint, anchor[0], anchor[1], width, height)
    }

    private fun showGuideBubble(key: String, hint: CharSequence, anchorX: Int, anchorY: Int, anchorWidth: Int, anchorHeight: Int) {
        removeGuideBubble()
        val bubble = TextView(context).apply {
            text = hint
            setTextColor(Color.WHITE)
            textSize = GUIDE_TEXT_SIZE_SP
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.argb(232, 31, 39, 36))
                cornerRadius = dp(12).toFloat()
            }
            maxWidth = dp(GUIDE_MAX_WIDTH_DP)
            elevation = dp(4).toFloat()
            contentDescription = hint
        }
        bubble.measure(
            View.MeasureSpec.makeMeasureSpec(dp(GUIDE_MAX_WIDTH_DP), View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(dp(GUIDE_MAX_HEIGHT_DP), View.MeasureSpec.AT_MOST)
        )
        val bubbleWidth = bubble.measuredWidth
        val bubbleHeight = bubble.measuredHeight
        val displayMetrics = resources.displayMetrics
        val horizontalMargin = dp(GUIDE_HORIZONTAL_MARGIN_DP)
        val centerX = anchorX + anchorWidth / 2
        val x = (centerX - bubbleWidth / 2).coerceIn(
            horizontalMargin,
            (displayMetrics.widthPixels - bubbleWidth - horizontalMargin).coerceAtLeast(horizontalMargin)
        )
        val belowY = anchorY + anchorHeight + dp(GUIDE_VERTICAL_GAP_DP)
        val aboveY = anchorY - bubbleHeight - dp(GUIDE_VERTICAL_GAP_DP)
        val y = if (belowY + bubbleHeight <= displayMetrics.heightPixels - horizontalMargin) {
            belowY
        } else {
            aboveY.coerceAtLeast(horizontalMargin)
        }
        val params = WindowManager.LayoutParams(
            bubbleWidth,
            bubbleHeight,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
        try {
            windowManager.addView(bubble, params)
            guideBubble = bubble
            guidePreferences.edit().putBoolean(key, true).apply()
            guideHandler.postDelayed(hideGuideBubble, GUIDE_DISPLAY_DURATION_MS)
        } catch (_: RuntimeException) {
            // A window can disappear while the accessibility service is reconnecting.
        }
    }

    private fun removeGuideBubble() {
        guideHandler.removeCallbacks(hideGuideBubble)
        guideBubble?.let { bubble ->
            if (bubble.isAttachedToWindow) {
                runCatching { windowManager.removeView(bubble) }
            }
        }
        guideBubble = null
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        private const val GUIDE_PREFERENCES = "floating_window_guidance"
        private const val APPEARANCE_GUIDE_KEY = "appearance_shown"
        private const val LONG_PRESS_GUIDE_KEY = "long_press_shown"
        private const val INITIAL_GUIDE_DELAY_MS = 350L
        private const val GUIDE_DISPLAY_DURATION_MS = 5_000L
        private const val GUIDE_TEXT_SIZE_SP = 14f
        private const val GUIDE_MAX_WIDTH_DP = 280
        private const val GUIDE_MAX_HEIGHT_DP = 160
        private const val GUIDE_HORIZONTAL_MARGIN_DP = 8
        private const val GUIDE_VERTICAL_GAP_DP = 10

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
