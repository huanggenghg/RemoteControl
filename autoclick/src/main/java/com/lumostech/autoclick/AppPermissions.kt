package com.lumostech.autoclick

import android.content.Context
import android.provider.Settings

internal data class AppPermissions(
    val service: ClickServiceReadiness,
    val overlay: Boolean,
    val exactTiming: Boolean
) {
    val granted: Boolean get() = service == ClickServiceReadiness.CONNECTED && overlay && exactTiming

    companion object {
        fun read(context: Context) = AppPermissions(
            ClickServiceConnection.readiness(context),
            Settings.canDrawOverlays(context),
            AndroidClickAlarmPlatform(context).canSchedule()
        )
    }
}
