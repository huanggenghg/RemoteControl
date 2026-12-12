package com.lumostech.autoclick.screenshot

import android.graphics.Bitmap
import android.os.Build
import com.lumostech.accessibilitycore.AccessibilityCoreService

class ClickScreenshotCapture {
    suspend fun capture(service: AccessibilityCoreService): Bitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) service.takeScreenshotBitmap()
        else MediaProjectionCaptureService.capture()
}
