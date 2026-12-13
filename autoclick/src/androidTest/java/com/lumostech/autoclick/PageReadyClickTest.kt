package com.lumostech.autoclick

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.accessibilitycore.ViewModelMain
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

@SdkSuppress(minSdkVersion = 30)
class PageReadyClickTest {
    private val f = ExactTimingFixture()
    private val repository = ClickScreenshotRepository(f.context)
    private val refs = mutableListOf<ClickScreenshotRef>()
    private val clicks = CopyOnWriteArrayList<Int>()
    private lateinit var target: View
    private var color = Color.BLUE

    @Before fun setup() = f.setup()
    @After fun cleanup() {
        if (ClickExecutionSession.state.value.active) {
            f.instrumentation.runOnMainSync { ClickExecutionSession.emergencyStop(f.context) }
            f.waitFor("stop test session") { !ClickExecutionSession.state.value.active }
        }
        f.cleanup()
        repository.delete(refs)
    }

    private fun withTarget(test: (ClickTask) -> Unit) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                target = object : View(activity) {
                    val paint = Paint()
                    override fun onDraw(canvas: Canvas) {
                        canvas.drawColor(Color.WHITE)
                        paint.color = Color.DKGRAY
                        canvas.drawRect(0f, height * .20f, width.toFloat(), height * .28f, paint)
                        paint.color = color
                        canvas.drawRect(width / 2f - 80, height / 2f - 36, width / 2f + 80, height / 2f + 36, paint)
                    }
                }
                target.setOnClickListener { clicks.add(color) }
                activity.setContentView(target)
            }
            f.environment()
            f.waitFor("target laid out") {
                var ready = false
                scenario.onActivity { ready = target.isLaidOut && target.width > 0 && target.height > 0 }
                ready
            }
            val location = IntArray(2)
            scenario.onActivity { target.getLocationOnScreen(location) }
            val point = ClickCounterPoint(location[0] + target.width / 2f, location[1] + target.height / 2f, 0)
            test(f.task("page-ready", listOf(point)))
        }
    }

    private fun screenshot(background: Int): ClickScreenshotRef {
        f.instrumentation.runOnMainSync { color = background; target.invalidate() }
        SystemClock.sleep(550)
        val bitmap: Bitmap = runBlocking { AccessibilityCoreService.accessibilityCoreService!!.takeScreenshotBitmap() }
        return try {
            repository.write(UUID.randomUUID().toString(), refs.size, bitmap).also { refs.add(it) }
        } finally { bitmap.recycle() }
    }

    private fun dispatch(task: ClickTask) {
        val due = f.due(task)
        val event = f.seed(task, due)
        runBlocking { ClickAlarmDispatcher.dispatch(f.context, event, f.clock(due)) }
        f.waitFor("scheduled task finished", 25000) { f.store.alarmState()?.active == null }
    }

    @Test fun waitsForSecondButtonEvenWhenPageBackgroundAlreadyMatches() = withTarget { task ->
        val green = screenshot(Color.GREEN)
        val blue = screenshot(Color.BLUE)
        val point = task.points.single()
        val pair = repository.addArrow(blue, green, point, point)
        refs.addAll(listOf(pair.previousRef, pair.currentRef))
        f.instrumentation.runOnMainSync {
            target.setOnClickListener {
                clicks.add(color)
                if (clicks.size == 1) {
                    color = Color.LTGRAY
                    target.invalidate()
                    target.postDelayed({ color = Color.GREEN; target.invalidate() }, 1600)
                }
            }
        }
        dispatch(task.copy(points = listOf(point, point.copy(delay = 50)),
            protection = task.protection!!.copy(packages = task.protection.packages + f.context.packageName),
            screenshotRefs = listOf(pair.previousRef, pair.currentRef)))
        assertEquals(f.store.lastExecutionResult()?.message, ClickOutcomeReason.COMPLETED, f.store.lastExecutionResult()?.reason)
        f.waitFor("both gestures delivered", 2000) { clicks.size == 2 }
        assertEquals(listOf(Color.BLUE, Color.GREEN), clicks)
    }

    @Test fun wrongFirstPageExpiresWithoutClicking() = withTarget { task ->
        val green = screenshot(Color.GREEN)
        f.instrumentation.runOnMainSync { color = Color.LTGRAY; target.invalidate() }
        dispatch(task.copy(screenshotRefs = listOf(green)))
        assertEquals(ClickOutcomeReason.START_EXPIRED, f.store.lastExecutionResult()?.reason)
        assertNull(f.store.startTrace()?.firstDispatchAt)
        assertTrue(clicks.isEmpty())
    }

    @Test fun secondStepTimeoutNeverClicksItOrSkipsAheadToTheThird() = withTarget { task ->
        val green = screenshot(Color.GREEN)
        val blue = screenshot(Color.BLUE)
        val point = task.points.single()
        dispatch(task.copy(points = List(3) { point },
            protection = task.protection!!.copy(packages = List(3) { f.context.packageName }),
            screenshotRefs = listOf(blue, green, blue)))
        val result = f.store.lastExecutionResult()
        assertEquals(result?.message, ClickOutcomeReason.TARGET_UNAVAILABLE, result?.reason)
        assertTrue(result!!.message.contains("第 2 步"))
        assertEquals(listOf(Color.BLUE), clicks)
    }

    @Test fun missingReferenceFileStopsInsteadOfFallingBackToTiming() = withTarget { task ->
        val ref = screenshot(Color.BLUE)
        repository.delete(listOf(ref))
        dispatch(task.copy(screenshotRefs = listOf(ref)))
        assertEquals(ClickOutcomeReason.NEEDS_RECORDING, f.store.lastExecutionResult()?.reason)
        assertNull(f.store.startTrace()?.firstDispatchAt)
        assertTrue(clicks.isEmpty())
    }

    @Test fun corruptReferenceMetadataCannotBeDecodedAsALegacyTimedTask() = withTarget { task ->
        val ref = screenshot(Color.BLUE)
        assertTrue(f.store.save(task.copy(screenshotRefs = listOf(ref))))
        val prefs = f.context.getSharedPreferences("autoclick_task", android.content.Context.MODE_PRIVATE)
        val corrupt = requireNotNull(prefs.getString("task", null)).replace(ref.fileName, "../bad.png")
        assertTrue(prefs.edit().putString("task", corrupt).commit())
        assertNull(f.store.load())
    }

    @Test fun emergencyStopCancelsWhileWaitingWithoutSendingAnyGesture() = withTarget { task ->
        val green = screenshot(Color.GREEN)
        f.instrumentation.runOnMainSync { color = Color.BLUE; target.invalidate() }
        val due = f.due(task)
        val event = f.seed(task.copy(screenshotRefs = listOf(green)), due)
        runBlocking { ClickAlarmDispatcher.dispatch(f.context, event, f.clock(due)) }
        f.waitFor("waiting for visual match", 3000) { ClickExecutionSession.state.value.message.contains("等待页面") }
        f.instrumentation.runOnMainSync { ClickExecutionSession.emergencyStop(f.context) }
        f.waitFor("execution released") { !ClickExecutionSession.state.value.active && f.store.load()?.enabled == false }
        assertTrue(clicks.isEmpty())
        assertNull(f.store.startTrace()?.firstDispatchAt)
    }

    @Test fun trialDoesNotWaitForLongRecordedOffsetWhenPageIsReady() = withTarget { task ->
        val trial = task.copy(enabled = false, points = listOf(task.points.single().copy(delay = 60_000)),
            screenshotRefs = listOf(screenshot(Color.BLUE)))
        assertTrue(f.store.save(trial))
        f.instrumentation.runOnMainSync { assertTrue(ClickExecutionSession.startTrial(f.context, trial)) }
        f.waitFor("trial ignored 60s recorded delay", 12000) { !ClickExecutionSession.state.value.active }
        f.waitFor("one gesture delivered") { clicks.size == 1 }
        assertEquals(listOf(Color.BLUE), clicks)
    }

    @Test fun actualRecordingWithFloatingCounterMatchesAfterTheCounterDisappears() = withTarget { task ->
        val service = AccessibilityCoreService.accessibilityCoreService!!
        val screen = requireNotNull(task.protection)
        f.instrumentation.runOnMainSync {
            service.startRecording()
            ViewModelMain.isShowFloatWindow.value = true
        }
        try {
            SystemClock.sleep(5600) // First-use help bubble has gone away.
            f.shell("input tap ${screen.width / 2} ${screen.height / 2}")
            f.waitFor("one recorded screenshot") { service.getRecordedSnapshot().screenshotRefs.size == 1 }
            val recording = service.getRecordedSnapshot()
            refs.addAll(recording.screenshotRefs)
            f.instrumentation.runOnMainSync { ViewModelMain.isShowFloatWindow.value = false }
            assertTrue(clicks.isEmpty())
            dispatch(task.copy(points = recording.points.map { it.copy(delay = 60_000) },
                screenshotRefs = recording.screenshotRefs))
            assertEquals(f.store.lastExecutionResult()?.message, ClickOutcomeReason.COMPLETED, f.store.lastExecutionResult()?.reason)
            f.waitFor("recorded point clicked") { clicks.size == 1 }
        } finally {
            f.instrumentation.runOnMainSync { service.startRecording() }
        }
    }
}
