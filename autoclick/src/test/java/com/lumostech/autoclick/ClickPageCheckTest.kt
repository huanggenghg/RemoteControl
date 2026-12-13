package com.lumostech.autoclick

import com.lumostech.accessibilitycore.ClickCounterPoint
import com.lumostech.accessibilitycore.ClickEnvironment
import com.lumostech.accessibilitycore.ClickProtectionFailure
import com.lumostech.accessibilitycore.ClickRecordingProtection
import org.junit.Assert.*
import org.junit.Test

class ClickPageCheckTest {
    private val protection = ClickRecordingProtection(360, 640, 0, listOf("previous", "target"))
    private val page = ClickEnvironment(360, 640, 0, "target")
    private fun checkPage(environment: ClickEnvironment?, waiting: Boolean = true, locked: Boolean = false) =
        protection.checkPage(1, ClickCounterPoint(120f, 180f, 0), environment, true, locked, waiting)

    @Test fun transientWindowsWaitOnlyDuringPolling() {
        for (transient in listOf(null, page.copy(packageName = "previous"), page.copy(bottom = 100))) {
            assertEquals(ClickPageCheck.Wait, checkPage(transient))
            assertTrue(checkPage(transient, waiting = false) is ClickPageCheck.Failed)
        }
        assertEquals(ClickPageCheck.Ready, checkPage(page))
    }

    @Test fun permissionsAndUnrelatedAppsAlwaysStopTheSequence() {
        assertEquals(ClickPageCheck.Failed(ClickProtectionFailure.SCREEN_LOCKED), checkPage(null, locked = true))
        assertEquals(ClickPageCheck.Failed(ClickProtectionFailure.APP_CHANGED),
            checkPage(page.copy(packageName = "other")))
        assertEquals(ClickPageCheck.Failed(ClickProtectionFailure.DISPLAY_CHANGED),
            checkPage(page.copy(packageName = "previous", rotation = 1)))
    }
}
