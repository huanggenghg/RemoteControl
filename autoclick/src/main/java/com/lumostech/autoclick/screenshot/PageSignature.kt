package com.lumostech.autoclick.screenshot

import com.lumostech.accessibilitycore.ClickCounterPoint
import kotlin.math.abs
import kotlin.math.roundToInt

/** Only these sparse RGB samples survive decoding the recorded PNG. */
internal class PageSignature private constructor(
    private val width: Int,
    private val height: Int,
    private val page: Region,
    private val target: Region,
    private val center: Region
) {
    private data class Sample(val x: Int, val y: Int, val color: Int)

    private class Region(private val samples: List<Sample>) {
        // Separate foreground detail from large areas of flat background. A missing
        // icon on an otherwise identical white screen must not pass by majority.
        private val background = samples.groupingBy { it.color and 0xf0f0f0 }
            .eachCount().maxByOrNull { it.value }?.key ?: 0
        private val details = samples.filter { distance(it.color, background) > 40 }.toSet()

        val distinct get() = details.size >= 4

        fun matches(minimum: Int, percent: Int, pixel: (Int, Int) -> Int): Boolean {
            if (samples.size < minimum) return false
            var hits = 0
            var detailHits = 0
            for (sample in samples) {
                if (distance(sample.color, pixel(sample.x, sample.y)) <= RGB_TOLERANCE) {
                    hits++
                    if (sample in details) detailHits++
                }
            }
            return hits * 100 >= samples.size * percent &&
                (!distinct || detailHits * 100 >= details.size * DETAIL_PERCENT)
        }
    }

    fun matches(width: Int, height: Int, pixel: (Int, Int) -> Int): Boolean =
        width == this.width && height == this.height && (page.distinct || target.distinct) &&
            center.matches(6, 85, pixel) && target.matches(40, 90, pixel) && page.matches(64, 82, pixel)

    companion object {
        private const val RGB_TOLERANCE = 24
        private const val DETAIL_PERCENT = 70
        private const val COLUMNS = 16
        private const val ROWS = 24

        fun create(
            width: Int,
            height: Int,
            point: ClickCounterPoint,
            density: Float,
            excluded: (Int, Int) -> Boolean = { _, _ -> false },
            pixel: (Int, Int) -> Int
        ): PageSignature {
            val page = mutableListOf<Sample>()
            val target = mutableListOf<Sample>()
            val center = mutableListOf<Sample>()
            // Leave the top/bottom 5% out of the page grid (clock and navigation).
            for (row in 0 until ROWS) {
                val y = (height * (.05 + .90 * (row + .5) / ROWS)).toInt()
                for (column in 0 until COLUMNS) {
                    val x = (width * (column + .5) / COLUMNS).toInt()
                    if (!excluded(x, y)) page.add(Sample(x, y, pixel(x, y)))
                }
            }
            for (row in -10..10) for (column in -10..10) {
                val x = (point.x + 4 * density * column).roundToInt()
                val y = (point.y + 4 * density * row).roundToInt()
                if (x !in 0 until width || y !in 0 until height || excluded(x, y)) continue
                val sample = Sample(x, y, pixel(x, y))
                target.add(sample)
                if (abs(row) <= 3 && abs(column) <= 3) center.add(sample)
            }
            return PageSignature(width, height, Region(page), Region(target), Region(center))
        }

        private fun distance(a: Int, b: Int): Int = maxOf(
            abs((a shr 16 and 255) - (b shr 16 and 255)),
            abs((a shr 8 and 255) - (b shr 8 and 255)),
            abs((a and 255) - (b and 255))
        )
    }
}
