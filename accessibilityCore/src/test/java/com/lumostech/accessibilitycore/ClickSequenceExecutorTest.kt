package com.lumostech.accessibilitycore

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ClickSequenceExecutorTest {
    @Test
    fun readinessReplacesOffsetsAndChecksEachIndexAfterThePreviousGesture() = runBlocking {
        val events = mutableListOf<String>()
        val point = ClickCounterPoint(3f, 4f, 60_000)
        val completed = ClickSequenceExecutor.executeWhenReady(
            listOf(point, point, point),
            awaitReady = { index -> events.add("wait $index"); index < 1 },
            click = { events.add("click"); true }
        )
        assertFalse(completed)
        assertEquals(listOf("wait 0", "click", "wait 1"), events)
    }

    @Test(expected = CancellationException::class)
    fun cancellationDuringPageWaitNeverDispatches() = runBlocking<Unit> {
        ClickSequenceExecutor.executeWhenReady(
            listOf(ClickCounterPoint(1f, 2f, 0)),
            awaitReady = { throw CancellationException("stop") },
            click = { error("dispatched after stop") }
        )
    }

    @Test
    fun preservesOffsetsAndWaitsForEachGesture() = runBlocking {
        var now = 0L
        val started = mutableListOf<Long>()
        val result = ClickSequenceExecutor.execute(
            listOf(ClickCounterPoint(1f, 2f, 0L), ClickCounterPoint(3f, 4f, 100L)),
            now = { now }, wait = { now += it },
            click = { started.add(now); now += 20; true }
        )
        assertTrue(result)
        assertEquals(listOf(0L, 100L), started)
        assertEquals(120L, now)
    }

    @Test
    fun stopsAfterRejectedGesture() = runBlocking {
        var calls = 0
        val result = ClickSequenceExecutor.execute(
            listOf(ClickCounterPoint(1f, 2f, 0), ClickCounterPoint(3f, 4f, 10)),
            now = { 0L }, wait = {}, click = { calls++; false }
        )
        assertFalse(result)
        assertEquals(1, calls)
    }

    @Test
    fun emptySequenceNeverReportsSuccess() = runBlocking {
        assertFalse(ClickSequenceExecutor.execute(emptyList(), now = { 0 }, wait = {}, click = { true }))
    }

    @Test(expected = CancellationException::class)
    fun cancellationPropagatesWithoutExecutingRemainingPoints() = runBlocking<Unit> {
        ClickSequenceExecutor.execute(
            listOf(ClickCounterPoint(1f, 2f, 0)),
            now = { 0 }, wait = {}, click = { throw CancellationException("stopped") }
        )
    }
}
