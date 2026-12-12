package com.lumostech.autoclick.screenshot

import android.graphics.PointF

data class ArrowSegments(val leftStart: PointF, val leftEnd: PointF,
                         val rightStart: PointF, val rightEnd: PointF)

/** Splits a line drawn in the 2W × H side-by-side pair space at x = W. */
object ArrowSegmenter {
    fun split(from: PointF, to: PointF, width: Int, height: Int): ArrowSegments {
        require(width > 0 && height > 0)
        require(from.x in 0f..width.toFloat() && to.x in 0f..width.toFloat())
        require(from.y in 0f..height.toFloat() && to.y in 0f..height.toFloat())
        val targetX = to.x + width
        val horizontalSpan = targetX - from.x
        val seamY = if (horizontalSpan == 0f) (from.y + to.y) / 2f
        else from.y + (width - from.x) / horizontalSpan * (to.y - from.y)
        return ArrowSegments(from, PointF(width.toFloat(), seamY), PointF(0f, seamY), to)
    }
}
