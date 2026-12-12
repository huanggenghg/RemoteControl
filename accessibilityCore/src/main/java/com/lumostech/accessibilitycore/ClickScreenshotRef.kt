package com.lumostech.accessibilitycore

/** App-private PNG associated with one point in a recorded click sequence. */
data class ClickScreenshotRef(val fileName: String, val width: Int, val height: Int) {
    fun isValid(): Boolean = fileName.matches(Regex("[A-Za-z0-9_-]+\\.png")) && width > 0 && height > 0
}
