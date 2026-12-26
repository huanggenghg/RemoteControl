package com.lumostech.autoclick

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickScreenshotRef
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClickScreenshotRepositoryTest {
    @Test
    fun consecutiveArrowsMeetAtBothSeamsAndKeepTheSavedFrameIntact() {
        val repository = ClickScreenshotRepository(InstrumentationRegistry.getInstrumentation().targetContext)
        val session = UUID.randomUUID().toString()
        val refs = mutableListOf<ClickScreenshotRef>()
        val blank = Bitmap.createBitmap(256, 384, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val top = ClickCounterPoint(128f, 96f, 0L)
        val bottom = ClickCounterPoint(128f, 288f, 1000L)
        try {
            val saved = repository.write(session, 0, blank).also { refs.add(it) }
            val second = repository.write(session, 1, blank).copy(markerVersion = 2).also { refs.add(it) }
            val firstPair = repository.addArrow(saved, second, top, bottom)
            refs.addAll(listOf(firstPair.previousRef, firstPair.currentRef))
            assertEquals(0, firstPair.previousRef.markerVersion)
            assertEquals(2, firstPair.currentRef.markerVersion)
            assertEquals(second, ClickScreenshotRef.fromJson(second.toJson()))
            assertEquals(saved, ClickScreenshotRef.fromJson(saved.toJson().apply { remove("markerVersion") }))
            firstPair.commit(setOf(saved))

            val third = repository.write(session, 2, blank).also { refs.add(it) }
            val secondPair = repository.addArrow(firstPair.currentRef, third, bottom, top)
            refs.addAll(listOf(secondPair.previousRef, secondPair.currentRef))
            secondPair.commit(setOf(saved, firstPair.previousRef))

            assertEquals(Color.WHITE, requireNotNull(repository.load(saved)).getPixel(128, 96))
            assertNull(repository.load(firstPair.currentRef))
            val left = requireNotNull(repository.load(firstPair.previousRef))
            val middle = requireNotNull(repository.load(secondPair.previousRef))
            val right = requireNotNull(repository.load(secondPair.currentRef))
            assertEquals(Color.RED, left.getPixel(128, 96))
            assertEquals(Color.RED, left.getPixel(255, 192))
            assertEquals(Color.RED, middle.getPixel(0, 192))
            assertEquals(Color.RED, middle.getPixel(128, 288))
            assertEquals(Color.RED, middle.getPixel(255, 192))
            assertEquals(Color.RED, right.getPixel(0, 192))
            assertEquals(Color.RED, right.getPixel(128, 96))
        } finally {
            blank.recycle()
            repository.delete(refs)
        }
    }
}
