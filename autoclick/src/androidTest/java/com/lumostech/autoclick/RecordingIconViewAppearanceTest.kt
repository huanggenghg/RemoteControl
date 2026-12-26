package com.lumostech.autoclick

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.widget.ImageButton
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lumostech.autoclick.ui.widget.RecordingIconView
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingIconViewAppearanceTest {
    @Test
    fun nightEditorIconsUseThemedForegroundColors() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val base = instrumentation.targetContext
        val config = Configuration(base.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val context = ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_MyApp)
        val colors = mutableListOf<Int?>()
        instrumentation.runOnMainSync {
            val panel = LayoutInflater.from(context).inflate(R.layout.layout_confirm, null)
            for (id in listOf(R.id.delete_task, R.id.close_panel)) {
                colors.add(panel.findViewById<ImageButton>(id).imageTintList?.defaultColor)
            }
        }
        assertEquals(listOf(context.getColor(R.color.ac_error), context.getColor(R.color.ac_text)), colors)
    }

    @Test
    fun floating_button_uses_reduced_opacity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = RecordingIconView(context)

        assertEquals(0.50f, view.alpha, 0.001f)
    }
}
