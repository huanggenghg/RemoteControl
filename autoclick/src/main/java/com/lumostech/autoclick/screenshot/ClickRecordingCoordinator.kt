package com.lumostech.autoclick.screenshot

import android.content.Context
import android.widget.Toast
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickRecordingTransaction
import com.lumostech.accessibilitycore.ClickSequenceCodec
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.autoclick.ClickTaskStore
import com.lumostech.autoclick.ui.widget.RecordingIconView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.UUID

class ClickRecordingCoordinator(context: Context, private val scope: CoroutineScope) : ClickRecordingTransaction {
    private val appContext = context.applicationContext
    private val repository = ClickScreenshotRepository(appContext)
    private val taskStore = ClickTaskStore(appContext)
    private val capture = ClickScreenshotCapture()
    private val mutex = Mutex()
    private val requestInFlight = AtomicBoolean(false)

    override fun recordClick(x: Float, y: Float, recordedAtElapsedRealtime: Long) {
        if (!requestInFlight.compareAndSet(false, true)) {
            scope.launch(Dispatchers.Main.immediate) {
                Toast.makeText(appContext,
                    "\u6b63\u5728\u4fdd\u5b58\u4e0a\u4e00\u6b65\u622a\u56fe\uff0c\u8bf7\u7a0d\u540e\u518d\u70b9\u3002",
                    Toast.LENGTH_SHORT).show()
            }
            return
        }
        scope.launch(Dispatchers.Main.immediate) {
            try {
                mutex.withLock {
                val service = AccessibilityCoreService.accessibilityCoreService ?: return@withLock
                val before = service.getRecordedSnapshot()
                var newRef: ClickScreenshotRef? = null
                var arrowUpdate: ArrowUpdate? = null
                var committed = false
                try {
                    require(before.points.size < ClickSequenceCodec.MAX_POINTS) {
                        "\u6700\u591a\u5f55\u5236\u0020\u0032\u0030\u0030\u0020\u4e2a\u70b9\u51fb\u6b65\u9aa4"
                    }
                    require((before.points.isEmpty() && before.screenshotRefs.isEmpty()) ||
                        before.screenshotRefs.size == before.points.size) {
                        "\u5f53\u524d\u5f55\u5236\u8349\u7a3f\u7f3a\u5c11\u622a\u56fe\u8bb0\u5f55\uff0c\u8bf7\u91cd\u65b0\u5f00\u59cb\u5f55\u5236\u3002"
                    }
                    val bitmap = capture.capture(service)
                    try {
                        val environment = service.currentClickEnvironment()
                            ?: throw IllegalStateException(
                                "\u65e0\u6cd5\u786e\u8ba4\u5f53\u524d\u9875\u9762\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                            )
                        require(environment.displayId == 0 &&
                            environment.width == bitmap.width && environment.height == bitmap.height) {
                            "\u5f55\u5236\u671f\u95f4\u5c4f\u5e55\u5c3a\u5bf8\u53d1\u751f\u53d8\u5316\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        }
                        require(x >= 0 && y >= 0 && x < environment.width && y < environment.height &&
                            environment.contains(x, y)) {
                            "\u70b9\u51fb\u4f4d\u7f6e\u4e0d\u5728\u5f53\u524d\u5e94\u7528\u7a97\u53e3\u5185\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        }
                        require(before.screenshotRefs.all {
                            it.width == bitmap.width && it.height == bitmap.height
                        }) {
                            "\u5c4f\u5e55\u5c3a\u5bf8\u4e0e\u5df2\u5f55\u5236\u6b65\u9aa4\u4e0d\u4e00\u81f4\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        }
                        val next = withContext(Dispatchers.IO) {
                            repository.write(UUID.randomUUID().toString(), before.points.size, bitmap)
                                .copy(markerVersion = RecordingIconView.MARKER_VERSION)
                        }
                        newRef = next
                        var refs = before.screenshotRefs + next
                        if (before.points.isNotEmpty()) {
                            arrowUpdate = withContext(Dispatchers.IO) {
                                repository.addArrow(before.screenshotRefs.last(), next,
                                    before.points.last(), ClickCounterPoint(x, y, 0L))
                            }
                            val update = requireNotNull(arrowUpdate)
                            refs = before.screenshotRefs.dropLast(1) +
                                update.previousRef + update.currentRef
                        }
                        check(AccessibilityCoreService.accessibilityCoreService === service) {
                            "\u65e0\u969c\u788d\u670d\u52a1\u5df2\u65ad\u5f00\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        }
                        val latest = service.getRecordedSnapshot()
                        check(latest.sessionId == before.sessionId && latest.points == before.points &&
                            latest.screenshotRefs == before.screenshotRefs) {
                            "\u5f55\u5236\u8349\u7a3f\u5df2\u53d8\u5316\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        }
                        committed = service.commitCapturedClick(x, y, recordedAtElapsedRealtime, refs)
                        if (!committed) throw IllegalStateException(
                            "\u70b9\u51fb\u4f4d\u7f6e\u548c\u622a\u56fe\u672a\u80fd\u4fdd\u5b58\u3002"
                        )
                        arrowUpdate?.let { update ->
                            withContext(Dispatchers.IO) {
                                // A resumed draft can still share its last frame with the saved task.
                                val savedRefs = runCatching { taskStore.load()?.screenshotRefs.orEmpty() }
                                    .getOrNull() ?: return@withContext
                                update.commit(refs.toSet() + savedRefs)
                            }
                        }
                    } finally {
                        bitmap.recycle()
                    }
                } catch (failure: Exception) {
                    if (!committed) {
                        withContext(Dispatchers.IO) {
                            runCatching { arrowUpdate?.rollback() }
                            newRef?.let { repository.delete(listOf(it)) }
                        }
                    }
                    val message = when {
                        failure is SecurityException ->
                            "\u5c4f\u5e55\u622a\u56fe\u6743\u9650\u5df2\u5931\u6548\uff0c\u8bf7\u91cd\u65b0\u6388\u6743\u3002"
                        failure.message?.contains("screenshot", ignoreCase = true) == true ->
                            "\u5f53\u524d\u9875\u9762\u65e0\u6cd5\u622a\u56fe\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                        else -> failure.message ?:
                            "\u622a\u56fe\u5931\u8d25\uff0c\u6b64\u6b21\u70b9\u51fb\u672a\u8bb0\u5f55\u3002"
                    }
                    Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                }
                }
            } finally {
                requestInFlight.set(false)
            }
        }
    }
}

