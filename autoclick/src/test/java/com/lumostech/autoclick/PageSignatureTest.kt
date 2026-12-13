package com.lumostech.autoclick

import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.autoclick.screenshot.PageSignature
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class PageSignatureTest {
    private val point = ClickCounterPoint(180f, 320f, 0)
    private fun page(x: Int, y: Int): Int = when {
        y in 60..116 -> 0x306030
        abs(x - 180) <= 8 && abs(y - 320) <= 8 -> 0x0040cc
        else -> 0xfafafa
    }

    @Test fun smallTargetMissingOrDisabledFailsEvenOnTheRightBackground() {
        val signature = PageSignature.create(360, 640, point, 1f, pixel = ::page)
        for (replacement in listOf(0xfafafa, 0x909090)) {
            assertFalse(signature.matches(360, 640) { x, y ->
                if (y in 310..330) replacement else page(x, y)
            })
        }
    }

    @Test fun matchingTargetOnAnotherPageDoesNotPass() {
        val signature = PageSignature.create(360, 640, point, 1f, pixel = ::page)
        assertFalse(signature.matches(360, 640) { x, y -> if (y < 180) 0xfafafa else page(x, y) })
    }

    @Test fun toleratesSmallChannelNoiseSystemBarsAndAMaskedStopControl() {
        fun masked(x: Int, y: Int) = x >= 160 && y < 105
        val signature = PageSignature.create(360, 640, point, 1f, excluded = ::masked, pixel = ::page)
        assertTrue(signature.matches(360, 640) { x, y -> when {
            masked(x, y) || y < 30 || y > 610 -> 0
            y in 450..455 -> 0xff0000
            else -> page(x, y) - 0x0404
        } })
    }

    @Test fun doesNotMatchBlankOrFullyMaskedReferencesOrDifferentScreenSizes() {
        for (color in listOf(0, 0xffffff)) {
            assertFalse(PageSignature.create(360, 640, point, 1f) { _, _ -> color }
                .matches(360, 640) { _, _ -> color })
        }
        assertFalse(PageSignature.create(360, 640, point, 1f, excluded = { _, _ -> true }, pixel = ::page)
            .matches(360, 640, ::page))
        assertFalse(PageSignature.create(360, 640, point, 1f, pixel = ::page)
            .matches(640, 360) { _, _ -> error("Out of bounds") })
    }

    @Test fun samplesAtScreenEdgeStayInBoundsAndKeepRedContent() {
        fun edge(x: Int, y: Int): Int {
            check(x in 0..359 && y in 0..639)
            return if (x < 24 && y >= 616) 0xff0000 else 0xffffff
        }
        val signature = PageSignature.create(360, 640, ClickCounterPoint(0f, 639f, 0), 2f, pixel = ::edge)
        assertTrue(signature.matches(360, 640, ::edge))
        assertFalse(signature.matches(360, 640) { _, _ -> 0xffffff })
    }
}
