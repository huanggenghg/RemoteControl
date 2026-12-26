package com.lumostech.remotecontrol

import android.content.res.Configuration
import android.graphics.Color
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.lumostech.remotecontrol.activity.MainActivity
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class GlassControlsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun layout(root: View, width: Int) {
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, width, 2400)
    }

    @Test
    fun expandedDockConsumesItsRimAndLeavesVideoOutsideTouchable() {
        val downs = mutableListOf<Float>()
        instrumentation.runOnMainSync {
            val context = ContextThemeWrapper(instrumentation.targetContext, R.style.FullScreenPage)
            val root = LayoutInflater.from(context).inflate(R.layout.activity_remote_control, null)
            val bottom = root.findViewById<View>(R.id.bottom_controls)
            val dock = root.findViewById<View>(R.id.navigation_dock)
            val dp = context.resources.displayMetrics.density
            root.findViewById<View>(R.id.remoteUserView).setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) downs.add(event.rawY)
                true
            }
            root.findViewById<View>(R.id.home).setOnClickListener {}
            layout(root, (400 * dp).roundToInt())
            bottom.translationY = -72 * dp
            root.findViewById<View>(R.id.more_ver).translationY = bottom.translationY
            val x = bottom.x + dock.x + dock.width / 2f
            val y = bottom.y + dock.y
            for (offset in listOf(-10 * dp, 2 * dp, dock.height / 2f, dock.height - 2 * dp)) {
                val time = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(time, time, action, x, y + offset, 0)
                    root.dispatchTouchEvent(event)
                    event.recycle()
                }
            }
        }
        assertEquals("Only the tap outside the dock should reach the remote view", 1, downs.size)
    }

    @Test
    fun dockAnimationCanReverseBeforeOpeningCompletes() {
        // Use the local activity as a window host, without connecting to a remote device.
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContentView(R.layout.activity_remote_control) }
            val finished = CountDownLatch(1)
            scenario.onActivity {
                val handle = it.findViewById<View>(R.id.more_ver)
                val dock = it.findViewById<View>(R.id.bottom_controls)
                AnimUtils.toggleControls(handle, false, dock)
                handle.postOnAnimation {
                    AnimUtils.toggleControls(handle, false, dock)
                    val deadline = SystemClock.uptimeMillis() + 4000
                    handle.postOnAnimation(object : Runnable {
                        override fun run() {
                            if (handle.translationY == 0f && dock.translationY == 0f && handle.rotation == 0f) {
                                finished.countDown()
                            } else if (handle.isAttachedToWindow && SystemClock.uptimeMillis() < deadline) {
                                handle.postOnAnimation(this)
                            }
                        }
                    })
                }
            }
            assertTrue("Dock and handle did not settle", finished.await(5, TimeUnit.SECONDS))
            scenario.onActivity {
                val handle = it.findViewById<View>(R.id.more_ver)
                val dock = it.findViewById<View>(R.id.bottom_controls)
                assertTrue(!handle.isSelected)
                assertEquals(0f, handle.rotation, .1f)
                assertEquals(0f, handle.translationY, .1f)
                assertEquals(0f, dock.translationY, .1f)
            }
        }
    }

    @Test
    fun nightModeUsesDarkSurfacesAndContrastingText() {
        val base = instrumentation.targetContext
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val context = base.createConfigurationContext(config)
        val surface = Color.luminance(context.getColor(R.color.glass_panel))
        val ink = Color.luminance(context.getColor(R.color.glass_ink))
        val secondary = Color.luminance(context.getColor(R.color.glass_ink_secondary))
        assertTrue("Expect dark panel", surface < .15f)
        assertTrue("Text must stay readable", (minOf(ink, secondary) + .05f) / (surface + .05f) >= 4.5f)
    }

    @Test
    fun fullControlCodeFitsNarrowWindowsAtLargeFontSizes() {
        val failures = mutableListOf<String>()
        instrumentation.runOnMainSync {
            val base = instrumentation.targetContext
            for (width in listOf(280, 320, 360)) for (scale in listOf(1f, 1.5f, 2f)) {
                val config = Configuration(base.resources.configuration).apply {
                    screenWidthDp = width
                    fontScale = scale
                }
                val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_MyApp)
                val root = LayoutInflater.from(context).inflate(R.layout.activity_main, null)
                root.findViewById<View>(R.id.screen_projecting).visibility = View.VISIBLE
                layout(root, (width * context.resources.displayMetrics.density).roundToInt())
                for (id in listOf(R.id.tv_code, R.id.tv_code_projecting)) {
                    val code = root.findViewById<TextView>(id)
                    val line = code.layout
                    if (line.getLineEnd(0) != code.length() || line.getEllipsisCount(0) > 0 ||
                        line.getLineWidth(0) > code.width - code.totalPaddingLeft - code.totalPaddingRight + 1
                    ) failures.add("${code.text} at ${width}dp × $scale")
                }
            }
        }
        assertTrue("Clipped codes $failures", failures.isEmpty())
    }
}
