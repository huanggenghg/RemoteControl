package com.lumostech.autoclick.ui.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.Toast
import com.lumostech.accessibilitycore.ClickCounterIconView
import com.lumostech.accessibilitycore.ViewModelMain
import com.lumostech.autoclick.AppPermissions
import com.lumostech.autoclick.MainActivity
import com.lumostech.autoclick.R
import kotlin.math.min

/** Autoclick-only presentation; touch handling remains in the shared overlay. */
class RecordingIconView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ClickCounterIconView(context, attrs, defStyleAttr) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // These values are part of the stored screenshot format and must not follow night mode.
    private val accent = Color.rgb(0, 113, 227)
    private val accentDeep = Color.rgb(0, 98, 203)

    init {
        contentDescription = "录制按钮：轻点记录位置，长按设置定时任务或关闭悬浮窗"
        alpha = FLOATING_BUTTON_ALPHA
    }

    override fun firstAppearanceHint(): CharSequence =
        "轻点：记录点击位置\n拖动：移动悬浮按钮\n长按：设置定时任务或关闭悬浮窗"

    override fun firstLongPressHint(): CharSequence =
        "进入定时任务设置\n选择执行时间和重复日期，保存后即可自动执行"

    override fun updateClickCountView() {
        if (AppPermissions.read(context).granted) {
            super.updateClickCountView()
            return
        }
        try {
            context.startActivity(Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } catch (error: SecurityException) {
            Toast.makeText(context, "请打开 AutoClick 检查所需权限", Toast.LENGTH_LONG).show()
        } finally {
            ViewModelMain.isShowFloatWindow.value = false
        }
    }

    override fun onDraw(canvas: Canvas) {
        drawCounter(canvas, width, height, getClickPointList().size)
    }

    /** Same translucent marker as the one visible in a saved screenshot, before the tap was committed. */
    internal fun recordingMarker(index: Int, legacy: Boolean = false): Bitmap {
        val size = resources.getDimensionPixelSize(R.dimen.recording_button_size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.saveLayerAlpha(null, (FLOATING_BUTTON_ALPHA * 255).toInt())
            drawCounter(canvas, size, size, index, legacy)
            canvas.restore()
        }
    }

    private fun drawCounter(canvas: Canvas, w: Int, h: Int, count: Int, legacy: Boolean = false) {
        val size = min(w, h).toFloat()
        val cx = w / 2f
        val cy = h / 2f
        if (legacy) {
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(18, 107, 96)
            canvas.drawCircle(cx, cy, size * .46f, paint)
            paint.style = Paint.Style.STROKE
            paint.color = Color.WHITE
            paint.strokeWidth = size * .024f
            canvas.drawCircle(cx, cy, size * .43f, paint)
            drawTicksAndNumber(canvas, size, cx, cy, size * .32f, size * .38f, Color.WHITE, count)
            return
        }
        val radius = size * .455f

        // A pale, luminous glass bubble with a crisp rim and a small wet highlight.
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(246, 255, 255, 255)
        canvas.drawCircle(cx, cy, radius, paint)

        paint.style = Paint.Style.STROKE
        paint.color = Color.argb(235, 255, 255, 255)
        paint.strokeWidth = size * .026f
        canvas.drawCircle(cx, cy, radius - paint.strokeWidth / 2, paint)

        paint.style = Paint.Style.FILL
        paint.color = Color.argb(125, 255, 255, 255)
        canvas.save()
        canvas.rotate(-28f, cx, cy)
        canvas.drawOval(
            cx - radius * .35f, cy - radius * .72f,
            cx + radius * .30f, cy - radius * .46f,
            paint
        )
        canvas.restore()

        // The tap mark stays monochrome-accent so the floating button reads at a glance.
        paint.style = Paint.Style.STROKE
        paint.color = accent
        paint.strokeWidth = size * .028f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawCircle(cx, cy, radius * .61f, paint)
        drawTicksAndNumber(canvas, size, cx, cy, radius * .70f, radius * .83f, accentDeep, count)
    }

    private fun drawTicksAndNumber(
        canvas: Canvas, size: Float, cx: Float, cy: Float,
        inner: Float, outer: Float, numberColor: Int, count: Int
    ) {
        paint.strokeWidth = size * .035f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(cx, cy - outer, cx, cy - inner, paint)
        canvas.drawLine(cx, cy + inner, cx, cy + outer, paint)
        canvas.drawLine(cx - outer, cy, cx - inner, cy, paint)
        canvas.drawLine(cx + inner, cy, cx + outer, cy, paint)

        paint.style = Paint.Style.FILL
        paint.color = numberColor
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        paint.textSize = min(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics), size * .34f)
        val baseline = cy - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(count.toString(), cx, baseline, paint)
        paint.isFakeBoldText = false
    }

    companion object {
        internal const val MARKER_VERSION = 2
        private const val FLOATING_BUTTON_ALPHA = 0.50f
    }
}
