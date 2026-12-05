package com.lumostech.autoclick

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionsTest {
    @Test fun useRequiresAllGrantsAndAnActualAccessibilityConnection() {
        val ready = AppPermissions(ClickServiceReadiness.CONNECTED, overlay = true, exactTiming = true)
        assertTrue(ready.granted)
        assertFalse(ready.copy(service = ClickServiceReadiness.DISABLED).granted)
        assertFalse(ready.copy(service = ClickServiceReadiness.CONNECTING).granted)
        assertFalse(ready.copy(overlay = false).granted)
        assertFalse(ready.copy(exactTiming = false).granted)
    }
}
