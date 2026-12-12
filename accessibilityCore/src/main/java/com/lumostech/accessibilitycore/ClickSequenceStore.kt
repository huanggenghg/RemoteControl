package com.lumostech.accessibilitycore

import android.content.Context
import android.content.SharedPreferences

data class RecordedClickSnapshot(val sessionId: String?, val points: List<ClickCounterPoint>,
                                 val protection: ClickRecordingProtection?,
                                 val screenshotRefs: List<ClickScreenshotRef> = emptyList())

class ClickSequenceStore(private val preferences: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences("click_recording", Context.MODE_PRIVATE))

    fun loadSnapshot(): RecordedClickSnapshot = synchronized(lock) {
        RecordedClickSnapshot(preferences.getString("session_id", null), load().map { it.copy() },
            loadProtection()?.let { it.copy(packages = it.packages.toList()) }, loadScreenshotRefs())
    }
    fun saveSession(snapshot: RecordedClickSnapshot): Boolean = synchronized(lock) {
        require(!snapshot.sessionId.isNullOrBlank())
        require(snapshot.points.isEmpty() || ClickSequenceCodec.isValid(snapshot.points))
        require(snapshot.protection == null || snapshot.protection.isValid(snapshot.points))
        require(snapshot.screenshotRefs.isEmpty() || snapshot.screenshotRefs.size == snapshot.points.size)
        require(snapshot.screenshotRefs.all { it.isValid() })
        val before = loadSnapshot()
        if (sessionEditor(snapshot).commit()) return true
        // SharedPreferences may have changed memory before reporting a disk failure.
        sessionEditor(before).commit()
        false
    }
    private fun sessionEditor(snapshot: RecordedClickSnapshot): SharedPreferences.Editor = preferences.edit().apply {
        putString("points", ClickSequenceCodec.encode(snapshot.points))
        putString("session_id", snapshot.sessionId)
        if (snapshot.protection == null) remove("protection") else putString("protection", snapshot.protection.encode())
        putString("screenshots", encodeScreenshotRefs(snapshot.screenshotRefs))
    }

    fun load(): List<ClickCounterPoint> =
        ClickSequenceCodec.decode(preferences.getString("points", "") ?: "")

    fun loadProtection(): ClickRecordingProtection? =
        ClickRecordingProtection.decode(preferences.getString("protection", "") ?: "")
            ?.takeIf { it.isValid(load()) }

    fun loadScreenshotRefs(): List<ClickScreenshotRef> =
        decodeScreenshotRefs(preferences.getString("screenshots", null))

    fun save(points: List<ClickCounterPoint>, protection: ClickRecordingProtection? = null) {
        require(protection == null || protection.isValid(points))
        val editor = preferences.edit().putString("points", ClickSequenceCodec.encode(points))
            .remove("session_id").remove("screenshots")
        if (protection == null) editor.remove("protection") else editor.putString("protection", protection.encode())
        editor.apply()
    }

    /** Commits a non-recovery recording and its screenshot references in one preference write. */
    fun saveRecording(points: List<ClickCounterPoint>, protection: ClickRecordingProtection?,
                      screenshotRefs: List<ClickScreenshotRef>): Boolean = synchronized(lock) {
        require(points.isEmpty() || ClickSequenceCodec.isValid(points))
        require(protection == null || protection.isValid(points))
        require(screenshotRefs.isEmpty() || screenshotRefs.size == points.size)
        require(screenshotRefs.all { it.isValid() })
        val previous = preferences.all
        val editor = preferences.edit().putString("points", ClickSequenceCodec.encode(points))
            .remove("session_id").putString("screenshots", encodeScreenshotRefs(screenshotRefs))
        if (protection == null) editor.remove("protection") else editor.putString("protection", protection.encode())
        if (editor.commit()) return true
        val rollback = preferences.edit().clear()
        previous.forEach { (key, value) -> when (value) {
            is String -> rollback.putString(key, value)
            is Int -> rollback.putInt(key, value)
            is Long -> rollback.putLong(key, value)
            is Float -> rollback.putFloat(key, value)
            is Boolean -> rollback.putBoolean(key, value)
            is Set<*> -> rollback.putStringSet(key, value.filterIsInstance<String>().toSet())
        } }
        rollback.commit()
        false
    }
    companion object { private val lock = Any() }
}

private fun encodeScreenshotRefs(refs: List<ClickScreenshotRef>): String =
    org.json.JSONArray().apply {
        refs.forEach { ref -> put(org.json.JSONObject().put("fileName", ref.fileName)
            .put("width", ref.width).put("height", ref.height)) }
    }.toString()

private fun decodeScreenshotRefs(encoded: String?): List<ClickScreenshotRef> = runCatching {
    val array = org.json.JSONArray(encoded ?: "[]")
    List(array.length()) { index ->
        val item = array.getJSONObject(index)
        ClickScreenshotRef(item.getString("fileName"), item.getInt("width"), item.getInt("height"))
    }.takeIf { refs -> refs.all { it.isValid() } }.orEmpty()
}.getOrDefault(emptyList())
