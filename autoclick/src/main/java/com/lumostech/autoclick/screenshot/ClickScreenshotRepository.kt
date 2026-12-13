package com.lumostech.autoclick.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickScreenshotRef
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Stores each recording page independently in app-private files. */
class ClickScreenshotRepository(context: Context) {
    private val directory = File(context.applicationContext.filesDir, DIRECTORY)

    init {
        directory.listFiles()?.filter { it.name.endsWith(TEMP_SUFFIX) }
            ?.forEach(File::delete)
    }

    @Synchronized
    fun write(sessionId: String, index: Int, bitmap: Bitmap): ClickScreenshotRef {
        require(sessionId.matches(Regex("[A-Za-z0-9_-]+")))
        require(index >= 0 && !bitmap.isRecycled)
        ensureDirectory()
        val ref = ClickScreenshotRef("${sessionId}_$index.png", bitmap.width, bitmap.height)
        val target = ownedFile(ref)
        writePngAtomically(target, bitmap)
        return ref
    }

    /** Adds one arrow across the pair, persisting the two arrow segments into their source PNGs. */
    @Synchronized
    fun addArrow(
        previous: ClickScreenshotRef,
        current: ClickScreenshotRef,
        from: ClickCounterPoint,
        to: ClickCounterPoint
    ): ArrowUpdate {
        require(previous.isValid() && current.isValid())
        require(previous.width == current.width && previous.height == current.height)
        val width = previous.width
        val height = previous.height
        require(from.x in 0f..width.toFloat() && to.x in 0f..width.toFloat())
        require(from.y in 0f..height.toFloat() && to.y in 0f..height.toFloat())

        val segments = ArrowSegmenter.split(PointF(from.x, from.y), PointF(to.x, to.y), width, height)
        val updatedPrevious = ClickScreenshotRef("${UUID.randomUUID()}.png", width, height)
        val updatedCurrent = ClickScreenshotRef("${UUID.randomUUID()}.png", width, height)
        try {
            writeSegment(previous, updatedPrevious, segments.leftStart, segments.leftEnd, arrowHead = false)
            writeSegment(current, updatedCurrent, segments.rightStart, segments.rightEnd, arrowHead = true)
        } catch (failure: Exception) {
            delete(listOf(updatedPrevious, updatedCurrent))
            throw failure
        }
        return ArrowUpdate(this, updatedPrevious, updatedCurrent, listOf(previous, current))
    }

    private fun writeSegment(
        source: ClickScreenshotRef,
        target: ClickScreenshotRef,
        start: PointF,
        end: PointF,
        arrowHead: Boolean
    ) {
        val options = BitmapFactory.Options().apply { inMutable = true }
        val bitmap = BitmapFactory.decodeFile(ownedFile(source).absolutePath, options)
            ?: throw IOException("Stored screenshot is unreadable")
        try {
            drawSegment(bitmap, start.x, start.y, end.x, end.y, arrowHead)
            writePngAtomically(ownedFile(target), bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun load(ref: ClickScreenshotRef): Bitmap? {
        if (!ref.isValid()) return null
        if (!directory.isDirectory) return null
        val file = runCatching { ownedFile(ref) }.getOrNull() ?: return null
        if (!file.isFile) return null
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()?.takeIf {
            if (it.width == ref.width && it.height == ref.height) true else { it.recycle(); false }
        }
    }

    /** Recreate only the marker strokes, so red controls on the page remain usable. */
    internal fun arrowMask(points: List<ClickCounterPoint>, index: Int, width: Int, height: Int): Bitmap? {
        if (points.size == 1) return null
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        val current = points[index]
        fun ClickCounterPoint.position() = PointF(x, y)
        points.getOrNull(index - 1)?.let { previous ->
            val line = ArrowSegmenter.split(previous.position(), current.position(), width, height)
            drawSegment(mask, line.rightStart.x, line.rightStart.y, current.x, current.y, arrowHead = true)
        }
        points.getOrNull(index + 1)?.let { next ->
            val line = ArrowSegmenter.split(current.position(), next.position(), width, height)
            drawSegment(mask, current.x, current.y, line.leftEnd.x, line.leftEnd.y, arrowHead = false)
        }
        return mask
    }

    @Synchronized
    fun delete(refs: List<ClickScreenshotRef>) {
        if (!directory.isDirectory) return
        refs.forEach { ref -> if (ref.isValid()) ownedFile(ref).delete() }
    }

    private fun drawSegment(bitmap: Bitmap, sx: Float, sy: Float, ex: Float, ey: Float, arrowHead: Boolean) {
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            strokeWidth = (bitmap.width * ARROW_STROKE_RATIO).coerceAtLeast(MIN_STROKE)
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        val path = Path().apply { moveTo(sx, sy); lineTo(ex, ey) }
        canvas.drawPath(path, paint)
        if (arrowHead) {
            val angle = atan2(ey - sy, ex - sx)
            val size = (bitmap.width * ARROW_HEAD_RATIO).coerceAtLeast(MIN_HEAD)
            val wing = Math.toRadians(ARROW_WING_DEGREES.toDouble()).toFloat()
            val first = PointF(ex - size * cos(angle - wing), ey - size * sin(angle - wing))
            val second = PointF(ex - size * cos(angle + wing), ey - size * sin(angle + wing))
            canvas.drawLine(ex, ey, first.x, first.y, paint)
            canvas.drawLine(ex, ey, second.x, second.y, paint)
        }
    }

    private fun writePngAtomically(target: File, bitmap: Bitmap) {
        val temp = tempFile(target)
        try {
            writePng(temp, bitmap)
            if (!temp.renameTo(target)) throw IOException("Unable to commit screenshot")
        } finally { temp.delete() }
    }

    private fun writePng(target: File, bitmap: Bitmap) {
        FileOutputStream(target).use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw IOException("PNG encoding failed")
            stream.fd.sync()
        }
    }

    private fun ownedFile(ref: ClickScreenshotRef): File {
        require(ref.isValid())
        val file = File(directory, ref.fileName).canonicalFile
        require(file.parentFile == directory.canonicalFile) { "Screenshot path is outside private storage" }
        return file
    }

    private fun ensureDirectory() {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Unable to create screenshot directory")
    }

    private fun tempFile(target: File, suffix: String = TEMP_SUFFIX): File =
        File(directory, "${target.name}.${UUID.randomUUID()}$suffix")

    companion object {
        private const val DIRECTORY = "click_screenshots"
        private const val TEMP_SUFFIX = ".tmp"
        private const val ARROW_STROKE_RATIO = 0.009f
        private const val ARROW_HEAD_RATIO = 0.035f
        private const val MIN_STROKE = 4f
        private const val MIN_HEAD = 16f
        private const val ARROW_WING_DEGREES = 28
    }
}

class ArrowUpdate internal constructor(
    private val repository: ClickScreenshotRepository,
    val previousRef: ClickScreenshotRef,
    val currentRef: ClickScreenshotRef,
    private val replacedRefs: List<ClickScreenshotRef>
) {
    fun rollback() = repository.delete(listOf(previousRef, currentRef))

    fun commit(preservedRefs: Set<ClickScreenshotRef>) {
        repository.delete(replacedRefs.filterNot { it in preservedRefs })
    }
}
