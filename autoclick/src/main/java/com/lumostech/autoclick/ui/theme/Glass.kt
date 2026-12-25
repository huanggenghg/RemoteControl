package com.lumostech.autoclick.ui.theme

import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Transparent, flat page with only a fine grid — the same idea as the reference docs' "page's
 * own colour with a fine grid": no wallpaper gradient and no coloured glow, but enough structure
 * for clear glass to visibly cover and soften.
 */
@Composable
fun GlassPageBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(GlassPalette.Paper)
        val step = 28.dp.toPx()
        val lineWidth = 0.6.dp.toPx()
        val lineColor = Color(0xFF111113).copy(alpha = 0.045f)
        var x = step / 2
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), lineWidth)
            x += step
        }
        var y = step / 2
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), lineWidth)
            y += step
        }
    }
}

/** Plain content panel (not a glass control): flat translucent fill, hairline and soft shadow. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    shape: Shape = RoundedCornerShape(26.dp),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .shadow(
                elevation = if (strong) 10.dp else 6.dp,
                shape = shape,
                clip = false,
                ambientColor = GlassPalette.Shadow.copy(alpha = 0.07f),
                spotColor = GlassPalette.Shadow.copy(alpha = 0.08f)
            )
            .clip(shape)
            .background(Color.White.copy(alpha = if (strong) 0.92f else 0.76f))
            .border(
                width = 0.8.dp,
                color = GlassPalette.Ink.copy(alpha = if (strong) 0.09f else 0.07f),
                shape = shape
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** A translucent, softly recessed glass well used for codes, results and secondary information. */
@Composable
fun GlassInset(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    contentPadding: PaddingValues = PaddingValues(13.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFFF2F2F7).copy(alpha = 0.86f))
            .border(
                width = 0.6.dp,
                color = GlassPalette.Ink.copy(alpha = 0.055f),
                shape = shape
            )
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

enum class GlassButtonStyle { Primary, Secondary, Danger, Overlay }

@Composable
fun GlassActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    enabled: Boolean = true,
    style: GlassButtonStyle = GlassButtonStyle.Primary,
    contentDescription: String = text,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.972f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "glassButtonPress"
    )
    val palette = buttonPalette(style, enabled)
    val minHeight = if (compact) 40.dp else 48.dp
    val hPadding = if (compact) 14.dp else 18.dp
    val vPadding = if (compact) 8.dp else 11.dp
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) palette.elevation else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.shadowColor.copy(alpha = 0.24f),
                spotColor = palette.shadowColor.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(palette.fill)
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(listOf(palette.rimTop, palette.rimBottom)),
                shape = shape
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = minHeight)
                .padding(horizontal = hPadding, vertical = vPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = palette.content,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = palette.content,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (compact) 14.sp else 15.sp
                ),
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

private data class GlassButtonPalette(
    val fill: Color,
    val content: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val elevation: Dp,
    val shadowColor: Color
)

private fun buttonPalette(style: GlassButtonStyle, enabled: Boolean): GlassButtonPalette {
    if (!enabled) {
        return GlassButtonPalette(
            fill = Color(0xFFD9DCE1),
            content = Color(0xFF8A8A92),
            rimTop = Color.White.copy(alpha = 0.35f),
            rimBottom = Color.Black.copy(alpha = 0.06f),
            elevation = 0.dp,
            shadowColor = GlassPalette.Shadow
        )
    }
    return when (style) {
        GlassButtonStyle.Primary -> GlassButtonPalette(
            fill = Color(0xFF0071E3),
            content = Color.White,
            rimTop = Color.White.copy(alpha = 0.42f),
            rimBottom = Color.Black.copy(alpha = 0.16f),
            elevation = 7.dp,
            shadowColor = Color(0xFF0059B8)
        )
        GlassButtonStyle.Secondary -> GlassButtonPalette(
            fill = Color.White.copy(alpha = 0.82f),
            content = GlassPalette.Ink,
            rimTop = Color.White.copy(alpha = 0.94f),
            rimBottom = Color.Black.copy(alpha = 0.16f),
            elevation = 3.dp,
            shadowColor = GlassPalette.Shadow
        )
        GlassButtonStyle.Danger -> GlassButtonPalette(
            fill = Color(0xFFD92D20),
            content = Color.White,
            rimTop = Color.White.copy(alpha = 0.42f),
            rimBottom = Color.Black.copy(alpha = 0.18f),
            elevation = 7.dp,
            shadowColor = Color(0xFF9E1B12)
        )
        GlassButtonStyle.Overlay -> GlassButtonPalette(
            fill = Color.White.copy(alpha = 0.88f),
            content = GlassPalette.Ink,
            rimTop = Color.White.copy(alpha = 0.95f),
            rimBottom = Color.Black.copy(alpha = 0.14f),
            elevation = 6.dp,
            shadowColor = Color.Black
        )
    }
}

@Composable
fun GlassIconButton(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    danger: Boolean = false,
    size: Dp = 44.dp
) {
    val tint = when {
        danger -> GlassPalette.Danger
        accent -> Color.White
        else -> GlassPalette.Ink
    }
    val fill = when {
        !enabled -> Color.White.copy(alpha = 0.32f)
        accent -> Color(0xFF0071E3)
        danger -> Color(0xFFFFE5E5)
        else -> Color.White.copy(alpha = 0.56f)
    }
    val borderColors = when {
        accent && enabled -> listOf(Color.White.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.16f))
        danger && enabled -> listOf(Color.White.copy(alpha = 0.85f), GlassPalette.Danger.copy(alpha = 0.22f))
        else -> listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.14f))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "glassIconPress"
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interaction,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (enabled) 3.dp else 0.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = if (accent) Color(0xFF0059B8).copy(alpha = 0.20f) else GlassPalette.Shadow.copy(alpha = 0.10f),
                spotColor = GlassPalette.Shadow.copy(alpha = 0.08f)
            )
            .clip(CircleShape)
            .background(fill)
            .border(
                0.8.dp,
                Brush.verticalGradient(borderColors),
                CircleShape
            )
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = label,
            tint = tint.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(21.dp)
        )
    }
}

/** Small rounded status capsule used inside task cards. */
@Composable
fun GlassStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    tone: GlassStatusTone = GlassStatusTone.Neutral,
    leadingDot: Boolean = true
) {
    val fg: Color
    val dot: Color
    when (tone) {
        GlassStatusTone.Neutral -> {
            fg = GlassPalette.InkSecondary; dot = GlassPalette.InkTertiary
        }
        GlassStatusTone.Accent -> {
            fg = GlassPalette.AccentDeep; dot = GlassPalette.Accent
        }
        GlassStatusTone.Success -> {
            fg = GlassPalette.Success; dot = GlassPalette.Success
        }
        GlassStatusTone.Danger -> {
            fg = GlassPalette.Danger; dot = GlassPalette.Danger
        }
    }
    Row(
        modifier = modifier
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (leadingDot) {
            Canvas(Modifier.size(6.dp)) {
                drawCircle(dot)
            }
        }
        Text(text, color = fg, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

enum class GlassStatusTone { Neutral, Accent, Success, Danger }

/**
 * A full-width dialog card. The dialog window wraps the card, so the platform dim sits outside the
 * window and tapping the dim area / pressing Back keeps the expected dismiss contract.
 */
@Composable
fun GlassDialog(
    onDismissRequest: () -> Unit,
    dismissOnBackPress: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val screenHeight = configuration.screenHeightDp.dp
    val cardWidth = (screenWidth - 40.dp).coerceAtMost(420.dp).coerceAtLeast(240.dp)
    val cardMaxHeight = (screenHeight - 96.dp).coerceAtLeast(200.dp)
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            dismissOnBackPress = dismissOnBackPress,
            dismissOnClickOutside = dismissOnClickOutside,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        GlassDialogWindowEffects()
        val paneShape = RoundedCornerShape(28.dp)
        Column(
            modifier = Modifier
                .width(cardWidth)
                .heightIn(max = cardMaxHeight)
                .shadow(
                    elevation = 18.dp,
                    shape = paneShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.14f),
                    spotColor = Color.Black.copy(alpha = 0.12f)
                )
                .clip(paneShape)
                .background(Color.White.copy(alpha = 0.988f))
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.32f))
                    ),
                    shape = paneShape
                )
                .padding(22.dp)
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

/** Adds a gentle window blur behind Compose dialogs on Android 12+ (ignored on older releases). */
@Composable
fun GlassDialogWindowEffects() {
    val view = LocalView.current
    val density = LocalDensity.current
    SideEffect {
        val window = view.findDialogWindow() ?: return@SideEffect
        window.setDimAmount(0.26f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                @Suppress("DEPRECATION")
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(with(density) { 34.dp.roundToPx() })
            }
        }
    }
}

private fun View.findDialogWindow(): android.view.Window? {
    var current: View? = this
    while (current != null) {
        if (current is DialogWindowProvider) return current.window
        current = (current.parent as? View) ?: break
    }
    return null
}

@Composable
fun GlassDialogHeader(icon: Int?, title: String, tint: Color = GlassPalette.Accent) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
                if (icon != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = title,
            color = GlassPalette.Ink,
            style = MaterialTheme.typography.headlineSmall
        )
    }
}

/** Groups nearby icon controls into one floating glass capsule, like a compact toolbar. */
@Composable
fun GlassToolbarGroup(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = GlassPalette.Shadow.copy(alpha = 0.10f),
                spotColor = GlassPalette.Shadow.copy(alpha = 0.08f)
            )
            .clip(shape)
            .background(Color.White.copy(alpha = 0.50f))
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.94f), Color.Black.copy(alpha = 0.12f))
                ),
                shape = shape
            )
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** Quiet borderless action used for dialogs' cancel and secondary links. */
@Composable
fun GlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = GlassPalette.AccentDeep,
    contentDescription: String = text
) {
    TextButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 44.dp)
            .semantics { this.contentDescription = contentDescription },
        colors = ButtonDefaults.textButtonColors(contentColor = color)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}
