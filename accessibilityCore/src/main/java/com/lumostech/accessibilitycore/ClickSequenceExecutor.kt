package com.lumostech.accessibilitycore

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

object ClickSequenceExecutor {
    suspend fun execute(
        points: List<ClickCounterPoint>,
        now: () -> Long,
        wait: suspend (Long) -> Unit,
        click: suspend (ClickCounterPoint) -> Boolean
    ): Boolean {
        val started = now()
        return executeWhenReady(points, awaitReady = { index ->
            val remaining = points[index].delay - (now() - started)
            if (remaining > 0) wait(remaining)
            true
        }, click)
    }

    suspend fun executeWhenReady(
        points: List<ClickCounterPoint>,
        awaitReady: suspend (Int) -> Boolean,
        click: suspend (ClickCounterPoint) -> Boolean
    ): Boolean {
        if (!ClickSequenceCodec.isValid(points)) return false
        for ((index, point) in points.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (!awaitReady(index)) return false
            currentCoroutineContext().ensureActive()
            if (!click(point)) return false
        }
        return true
    }
}
