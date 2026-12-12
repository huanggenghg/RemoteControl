package com.lumostech.autoclick

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumostech.autoclick.ui.widget.RecordingIconView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingIconViewAppearanceTest {
    @Test
    fun floating_button_uses_reduced_opacity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = RecordingIconView(context)

        assertEquals(0.50f, view.alpha, 0.001f)
    }
}
