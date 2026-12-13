package com.lumostech.autoclick

import android.os.Build
import com.lumostech.accessibilitybase.utils.Logger
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.autoclick.screenshot.ClickScreenshotCapture
import com.lumostech.autoclick.screenshot.MediaProjectionCaptureService
import com.lumostech.autoclick.screenshot.RecordedPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val PAGE_TIMEOUT_MS = 15_000L
private const val SAMPLE_INTERVAL_MS = 400L
private const val REQUIRED_MATCHES = 2

/** Both trials and alarms use the same visual checks and the service's final dispatch guard. */
internal suspend fun AccessibilityCoreService.executeTaskClicks(
    task: ClickTask,
    handle: ClickExecutionSession.Handle,
    canContinue: (Boolean) -> ClickPageCheck,
    fail: (ClickOutcomeReason, String) -> Boolean,
    beforeDispatch: () -> Boolean
): Boolean {
    fun readyToDispatch() = canContinue(false) == ClickPageCheck.Ready
    // Recordings made before screenshot support have no reference to compare.
    if (task.screenshotRefs.isEmpty()) return executeClickSequence(task.points, beforeDispatch, ::readyToDispatch)

    val capture = ClickScreenshotCapture()
    suspend fun awaitPage(index: Int): Boolean {
        val step = "第 ${index + 1} 步"
        handle.update("等待页面 ${index + 1} / ${task.points.size}")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !MediaProjectionCaptureService.readyForPlayback(task.id)) {
            return fail(ClickOutcomeReason.TARGET_UNAVAILABLE, "$step 缺少截屏授权，请在首页授权后再执行")
        }
        try {
            return withTimeoutOrNull(PAGE_TIMEOUT_MS) {
                val reference = RecordedPage.load(this@executeTaskClicks, task, index, handle.overlay.screenBounds())
                    ?: return@withTimeoutOrNull fail(ClickOutcomeReason.NEEDS_RECORDING, "$step 录制截图缺失或损坏，请重新录制")
                var streak = 0
                // Space requests across gesture boundaries as well as within one step.
                if (index > 0) delay(SAMPLE_INTERVAL_MS)
                while (streak < REQUIRED_MATCHES) {
                    when (canContinue(true)) {
                        ClickPageCheck.Ready -> Unit
                        ClickPageCheck.Wait -> {
                            streak = 0
                            delay(SAMPLE_INTERVAL_MS)
                            continue
                        }
                        else -> return@withTimeoutOrNull false
                    }
                    val matched = try {
                        // Request a fresh display frame even if the projected page is completely static.
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) handle.overlay.view.postInvalidateOnAnimation()
                        val frame = capture.capture(this@executeTaskClicks)
                        try {
                            withContext(Dispatchers.Default) { reference.matches(frame) }
                        } finally { frame.recycle() }
                    } catch (_: AccessibilityCoreService.ScreenshotIntervalException) {
                        false
                    }
                    streak = if (matched) streak + 1 else 0
                    if (streak < REQUIRED_MATCHES) delay(SAMPLE_INTERVAL_MS)
                }
                true
            } ?: (canContinue(true) != ClickPageCheck.Stopped &&
                fail(ClickOutcomeReason.TARGET_UNAVAILABLE, "$step 等待页面超时，已停止后续点击"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Logger.w("PageReadyClicks", "Unable to compare screenshot at step ${index + 1}", error)
            return fail(ClickOutcomeReason.TARGET_UNAVAILABLE, "$step 无法截屏核对页面，已停止后续点击")
        }
    }

    return executeClickSequence(task.points, ::awaitPage, beforeDispatch, ::readyToDispatch)
}
