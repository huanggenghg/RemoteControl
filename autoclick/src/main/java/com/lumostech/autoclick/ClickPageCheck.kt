package com.lumostech.autoclick

import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickEnvironment
import com.lumostech.accessibilitycore.ClickProtectionFailure
import com.lumostech.accessibilitycore.ClickRecordingProtection

internal sealed interface ClickPageCheck {
    data object Ready : ClickPageCheck
    data object Wait : ClickPageCheck
    data object Stopped : ClickPageCheck
    data class Failed(val reason: ClickProtectionFailure) : ClickPageCheck
}

/** A window transition may defer sampling, but never authorizes a gesture. */
internal fun ClickRecordingProtection.checkPage(
    index: Int, point: ClickCounterPoint, environment: ClickEnvironment?,
    interactive: Boolean, locked: Boolean, waiting: Boolean
): ClickPageCheck {
    val reason = failureAt(index, environment, interactive, locked, point) ?: return ClickPageCheck.Ready
    if (waiting && index > 0) {
        when (reason) {
            ClickProtectionFailure.ENVIRONMENT_UNAVAILABLE, ClickProtectionFailure.WINDOW_MISMATCH ->
                return ClickPageCheck.Wait
            ClickProtectionFailure.APP_CHANGED ->
                if (environment?.packageName == packages[index - 1]) return ClickPageCheck.Wait
            else -> Unit
        }
    }
    return ClickPageCheck.Failed(reason)
}
