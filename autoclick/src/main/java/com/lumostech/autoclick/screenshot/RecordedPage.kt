package com.lumostech.autoclick.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.ui.widget.RecordingIconView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal class RecordedPage(private val signatures: List<PageSignature>) {
    fun matches(frame: Bitmap): Boolean = signatures.any {
        it.matches(frame.width, frame.height, frame::getPixel)
    }

    companion object {
        suspend fun load(context: Context, task: ClickTask, index: Int, stop: Rect): RecordedPage? {
            val ref = task.screenshotRefs[index]
            val protection = requireNotNull(task.protection)
            if (ref.width != protection.width || ref.height != protection.height) return null
            val point = task.points[index]
            val density = context.resources.displayMetrics.density
            val counter = RecordingIconView(context)
            val markers = when (ref.markerVersion) {
                // Both the original green counter and the first glass release saved untagged PNGs.
                0 -> listOf(counter.recordingMarker(index), counter.recordingMarker(index, legacy = true))
                RecordingIconView.MARKER_VERSION -> listOf(counter.recordingMarker(index))
                else -> emptyList()
            }
            try {
                return withContext(Dispatchers.IO) {
                    val repository = ClickScreenshotRepository(context)
                    val recorded = repository.load(ref) ?: return@withContext null
                    var arrows: Bitmap? = null
                    try {
                        arrows = repository.arrowMask(task.points, index, ref.width, ref.height)
                        fun excluded(x: Int, y: Int) = stop.contains(x, y) ||
                            (arrows != null && Color.alpha(arrows.getPixel(x, y)) != 0)
                        fun signature(pixel: (Int, Int) -> Int) = PageSignature.create(
                            ref.width, ref.height, point, density, ::excluded, pixel
                        )
                        // A capture can also omit the counter. Require one whole signature
                        // to pass all checks, never mix different restorations per pixel.
                        val signatures = mutableListOf(signature(recorded::getPixel))
                        for (marker in markers) {
                            val left = (point.x - marker.width / 2f).roundToInt()
                            val top = (point.y - marker.height / 2f).roundToInt()
                            signatures += signature { x, y ->
                                val color = recorded.getPixel(x, y)
                                val dx = x - left
                                val dy = y - top
                                if (dx in 0 until marker.width && dy in 0 until marker.height)
                                    removeMarker(color, marker.getPixel(dx, dy))
                                else color
                            }
                        }
                        RecordedPage(signatures)
                    } finally {
                        arrows?.recycle()
                        recorded.recycle()
                    }
                }
            } finally {
                markers.forEach { it.recycle() }
            }
        }

        private fun removeMarker(color: Int, marker: Int): Int {
            val alpha = Color.alpha(marker)
            if (alpha == 0) return color
            fun channel(value: Int, foreground: Int) =
                ((value * 255 - foreground * alpha) / (255 - alpha)).coerceIn(0, 255)
            return Color.rgb(channel(Color.red(color), Color.red(marker)),
                channel(Color.green(color), Color.green(marker)), channel(Color.blue(color), Color.blue(marker)))
        }
    }
}
