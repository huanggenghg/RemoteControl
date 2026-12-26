package com.lumostech.accessibilitycore

import org.json.JSONObject

/** App-private PNG associated with one point in a recorded click sequence. */
data class ClickScreenshotRef @JvmOverloads constructor(
    val fileName: String,
    val width: Int,
    val height: Int,
    /** Zero identifies captures saved before marker metadata was available. */
    val markerVersion: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().put("fileName", fileName)
        .put("width", width).put("height", height).put("markerVersion", markerVersion)

    companion object {
        fun fromJson(item: JSONObject) = ClickScreenshotRef(
            item.getString("fileName"), item.getInt("width"), item.getInt("height"),
            item.optInt("markerVersion", 0)
        )
    }

    fun isValid(): Boolean = fileName.matches(Regex("[A-Za-z0-9_-]+\\.png")) && width > 0 && height > 0
}
