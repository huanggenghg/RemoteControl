package com.lumostech.autoclick.ui.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.widget.Toast
import androidx.core.content.ContextCompat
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
    private val primary = ContextCompat.getColor(context, R.color.ac_primary)
    private val foreground = ContextCompat.getColor(context, R.color.ac_on_primary)

    init {
        contentDescription = "录制按钮：轻点记录位置，长按设置定时任务"
        alpha = FLOATING_BUTTON_ALPHA
    }

    override fun firstAppearanceHint(): CharSequence =
        "轻点：记录点击位置\n拖动：移动悬浮按钮\n长按：设置定时任务"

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
    internal fun recordingMarker(index: Int): Bitmap {
        val size = resources.getDimensionPixelSize(R.dimen.recording_button_size)
        return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
            val canvas = Canvas(it)
            canvas.saveLayerAlpha(null, (FLOATING_BUTTON_ALPHA * 255).toInt())
            drawCounter(canvas, size, size, index)
            canvas.restore()
        }
    }

    private fun drawCounter(canvas: Canvas, w: Int, h: Int, count: Int) {
        val size = min(w, h).toFloat()
        val cx = w / 2f
        val cy = h / 2f
        paint.style = Paint.Style.FILL
        paint.color = primary
        canvas.drawCircle(cx, cy, size * .46f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = foreground
        paint.strokeWidth = size * .024f
        canvas.drawCircle(cx, cy, size * .43f, paint)
        paint.strokeWidth = size * .035f
        paint.strokeCap = Paint.Cap.ROUND
        val inner = size * .32f
        val outer = size * .38f
        canvas.drawLine(cx, cy - outer, cx, cy - inner, paint)
        canvas.drawLine(cx, cy + inner, cx, cy + outer, paint)
        canvas.drawLine(cx - outer, cy, cx - inner, cy, paint)
        canvas.drawLine(cx + inner, cy, cx + outer, cy, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.isFakeBoldText = true
        paint.textSize = min(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, resources.displayMetrics), size * .34f)
        val baseline = cy - (paint.ascent() + paint.descent()) / 2
        canvas.drawText(count.toString(), cx, baseline, paint)
    }

    private companion object {
        const val FLOATING_BUTTON_ALPHA = 0.50f
    }
}
