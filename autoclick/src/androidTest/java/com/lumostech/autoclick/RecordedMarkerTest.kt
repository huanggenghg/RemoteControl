package com.lumostech.autoclick

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.TypedValue
import androidx.test.platform.app.InstrumentationRegistry
import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickRecordingProtection
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import com.lumostech.autoclick.screenshot.RecordedPage
import com.lumostech.autoclick.ui.widget.RecordingIconView
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordedMarkerTest {
    @Test
    fun unversionedCapturesMatchOnlyTheOriginalTargetWithEitherCounterOrNoCounter() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val repository = ClickScreenshotRepository(context)
        val point = ClickCounterPoint(540f, 1200f, 0)
        val task = ClickTask("test_marker", 8, 30, setOf(2), listOf(point),
            protection = ClickRecordingProtection(1080, 2400, 0, listOf(context.packageName)))
        lateinit var current: Bitmap
        instrumentation.runOnMainSync { current = RecordingIconView(context).recordingMarker(0) }
        val size = current.width.toFloat()
        val plain = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(plain).apply {
            drawColor(Color.WHITE)
            drawRect(0f, 480f, 1080f, 672f, paint.apply { color = Color.DKGRAY })
            drawRect(380f, 1100f, 700f, 1300f, paint.apply { color = Color.BLUE })
        }
        val changed = plain.copy(Bitmap.Config.ARGB_8888, true)
        Canvas(changed).drawRect(380f, 1100f, 700f, 1300f, paint.apply { color = Color.RED })
        val left = (point.x - size / 2).roundToInt().toFloat()
        val top = (point.y - size / 2).roundToInt().toFloat()

        fun checkCapture(label: String, draw: Canvas.() -> Unit) {
            val frame = plain.copy(Bitmap.Config.ARGB_8888, true)
            Canvas(frame).draw()
            val ref = repository.write(UUID.randomUUID().toString(), 0, frame)
            frame.recycle()
            try {
                val model = runBlocking {
                    RecordedPage.load(context, task.copy(screenshotRefs = listOf(ref)), 0, Rect())
                }!!
                assertTrue(label, model.matches(plain))
                assertFalse(label, model.matches(changed))
            } finally {
                repository.delete(listOf(ref))
            }
        }
        try {
            checkCapture("No counter") {}
            checkCapture("Glass counter") { drawBitmap(current, left, top, null) }
            checkCapture("Original green counter") {
                translate(left + size / 2, top + size / 2)
                saveLayerAlpha(null, 127)
                drawCircle(0f, 0f, size * .46f, paint.apply { color = 0xff126b60.toInt() })
                paint.color = Color.WHITE
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = size * .024f
                drawCircle(0f, 0f, size * .43f, paint)
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = size * .035f
                val inner = size * .32f
                val outer = size * .38f
                drawLine(0f, -outer, 0f, -inner, paint)
                drawLine(0f, outer, 0f, inner, paint)
                drawLine(-outer, 0f, -inner, 0f, paint)
                drawLine(outer, 0f, inner, 0f, paint)
                paint.style = Paint.Style.FILL
                paint.textSize = minOf(size * .34f,
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 17f, context.resources.displayMetrics))
                paint.textAlign = Paint.Align.CENTER
                paint.isFakeBoldText = true
                drawText("0", 0f, -(paint.ascent() + paint.descent()) / 2, paint)
                restore()
            }
        } finally {
            plain.recycle()
            current.recycle()
            changed.recycle()
        }
    }
}
