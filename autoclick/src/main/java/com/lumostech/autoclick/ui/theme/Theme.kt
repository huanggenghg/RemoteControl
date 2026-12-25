package com.lumostech.autoclick.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Semantic colours for the daylight Liquid Glass appearance shared by Compose and XML. */
object GlassPalette {
    val Accent = Color(0xFF0071E3)
    val AccentBright = Color(0xFF0A84FF)
    val AccentDeep = Color(0xFF0059B8)
    val AccentSoft = Color(0xFFE8F2FF)
    val Ink = Color(0xFF111113)
    val InkSecondary = Color(0xFF5B5B63)
    val InkTertiary = Color(0xFF8A8A92)
    val Paper = Color(0xFFF2F2F7)
    val Panel = Color(0xFFFFFFFF)
    val Outline = Color(0xFFD1D1D6)
    val Success = Color(0xFF18794E)
    val SuccessSoft = Color(0xFFE7F5EC)
    val Danger = Color(0xFFC92A2F)
    val DangerSoft = Color(0xFFFDECEC)
    val Shadow = Color(0xFF111113)
    val GlassEdge = Color(0xFFFFFFFF)
    val Scrim = Color(0xFF071A35)
}

/** XML and Compose share the same palette, including service-owned overlays. */
@Composable
fun AutoclickTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = GlassPalette.Accent,
            onPrimary = Color.White,
            primaryContainer = GlassPalette.AccentSoft,
            onPrimaryContainer = Color(0xFF00336B),
            secondary = Color(0xFF5B5B63),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE8E8ED),
            onSecondaryContainer = Color(0xFF2C2C2E),
            tertiary = Color(0xFF6E6E73),
            onTertiary = Color.White,
            background = GlassPalette.Paper,
            onBackground = GlassPalette.Ink,
            surface = GlassPalette.Panel,
            onSurface = GlassPalette.Ink,
            surfaceVariant = Color(0xFFE8E8ED),
            onSurfaceVariant = GlassPalette.InkSecondary,
            outline = Color(0xFF8E8E93),
            outlineVariant = GlassPalette.Outline,
            error = GlassPalette.Danger,
            onError = Color.White,
            errorContainer = GlassPalette.DangerSoft,
            onErrorContainer = Color(0xFF551016),
            inverseSurface = Color(0xFF2C2C2E),
            inverseOnSurface = Color(0xFFF2F2F7),
            inversePrimary = Color(0xFF64B5FF),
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
