package com.lumostech.autoclick

import android.content.Context
import android.widget.Toast
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.accessibilitycore.ViewModelMain
import com.lumostech.autoclick.screenshot.MediaProjectionCaptureService

/** Exits the recording overlay without discarding the recorded draft. */
internal object RecordingOverlayDismissal {
    fun dismiss(context: Context) {
        val application = context.applicationContext
        val hasDraft = AccessibilityCoreService.accessibilityCoreService?.getRecordedClickPoints()?.isNotEmpty() == true
        ViewModelMain.isShowCustomFloatWindow.value = false
        ViewModelMain.isShowFloatWindow.value = false
        // Android 7–10 keeps a screen-sharing session while recording; it must not outlive the overlay.
        MediaProjectionCaptureService.stop(application)
        Toast.makeText(application,
            if (hasDraft) "悬浮窗已关闭，录制草稿已保留" else "悬浮窗已关闭",
            Toast.LENGTH_SHORT).show()
    }
}
