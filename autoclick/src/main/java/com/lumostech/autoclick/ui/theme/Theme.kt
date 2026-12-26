package com.lumostech.autoclick.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.res.colorResource
import com.lumostech.accessibilitycore.R as CoreR
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** These resources are shared with the XML controls and follow the current configuration. */
object GlassPalette {
    val Accent: Color @Composable get() = colorResource(CoreR.color.lg_blue)
    val AccentDeep: Color @Composable get() = colorResource(CoreR.color.lg_link)
    val Ink: Color @Composable get() = colorResource(CoreR.color.lg_ink)
    val InkSecondary: Color @Composable get() = colorResource(CoreR.color.lg_secondary)
    val InkTertiary: Color @Composable get() = colorResource(CoreR.color.lg_tertiary)
    val Paper: Color @Composable get() = colorResource(CoreR.color.lg_paper)
    val Panel: Color @Composable get() = colorResource(CoreR.color.lg_panel)
    val Outline: Color @Composable get() = colorResource(CoreR.color.lg_line)
    val Success: Color @Composable get() = colorResource(CoreR.color.lg_success)
    val Danger: Color @Composable get() = colorResource(CoreR.color.lg_danger)
    val DangerSoft: Color @Composable get() = colorResource(CoreR.color.lg_danger_soft)
    val AccentSoft: Color @Composable get() = colorResource(CoreR.color.lg_blue_soft)
    val Edge: Color @Composable get() = colorResource(CoreR.color.lg_shine)
    val Control: Color @Composable get() = colorResource(CoreR.color.lg_control)
    val Disabled: Color @Composable get() = colorResource(CoreR.color.lg_disabled)
    val Grid: Color @Composable get() = colorResource(CoreR.color.lg_grid)
    val Shadow = Color(0xFF111113)
    val Scrim = Color(0xFF071A35)
}

@Composable
fun AutoclickTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = GlassPalette.Accent,
            onPrimary = if (dark) Color(0xFF002548) else Color.White,
            primaryContainer = GlassPalette.AccentSoft,
            onPrimaryContainer = GlassPalette.AccentDeep,
            secondary = GlassPalette.InkSecondary,
            onSecondary = GlassPalette.Panel,
            secondaryContainer = GlassPalette.Disabled,
            onSecondaryContainer = GlassPalette.Ink,
            background = GlassPalette.Paper,
            onBackground = GlassPalette.Ink,
            surface = GlassPalette.Panel,
            onSurface = GlassPalette.Ink,
            surfaceVariant = GlassPalette.Disabled,
            onSurfaceVariant = GlassPalette.InkSecondary,
            outline = GlassPalette.InkTertiary,
            outlineVariant = GlassPalette.Outline,
            error = GlassPalette.Danger,
            errorContainer = GlassPalette.DangerSoft,
            onErrorContainer = GlassPalette.Danger,
            surfaceTint = Color.Transparent,
            scrim = GlassPalette.Scrim
        ),
        typography = Typography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(30.dp)
        ),
        content = content
    )
}
