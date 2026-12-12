package com.lumostech.accessibilitycore

/** Lets an application add work (such as an authorized screenshot) before a point is committed. */
fun interface ClickRecordingTransaction {
    fun recordClick(x: Float, y: Float, recordedAtElapsedRealtime: Long)
}
