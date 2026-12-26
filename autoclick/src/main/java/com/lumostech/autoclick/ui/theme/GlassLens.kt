package com.lumostech.autoclick.ui.theme

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.IntSize
import com.lumostech.accessibilitycore.R as CoreR
import com.lumostech.accessibilitycore.ui.glassLens
import com.lumostech.accessibilitycore.ui.observeGlassEffects

@Composable
internal fun rememberGlassBackdrop(): GraphicsLayer? {
    val view = LocalView.current
    var enabled by remember(view) { mutableStateOf(false) }
    DisposableEffect(view) {
        val dispose = view.observeGlassEffects { enabled = it }
        onDispose { dispose() }
    }
    return if (enabled) rememberGraphicsLayer() else null
}

/** Record only the root-aligned page layer or the image already displayed by the viewer. */
internal fun Modifier.glassSource(layer: GraphicsLayer?): Modifier =
    if (layer == null) this else drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }

@Composable
internal fun BoxScope.GlassLens(source: GraphicsLayer) {
    if (Build.VERSION.SDK_INT < 31) return
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current.density
    val night = isSystemInDarkTheme()
    val tint = colorResource(CoreR.color.lg_lens_tint)
    val effect = remember(bounds, density, night) {
        if (bounds == IntSize.Zero) null
        else glassLens(bounds.width, bounds.height, density, night).asComposeRenderEffect()
    }
    Box(Modifier.matchParentSize()
        .onGloballyPositioned {
            bounds = it.size
            origin = it.positionInRoot()
        }
        .graphicsLayer {
            clip = true
            renderEffect = effect
        }
        .drawBehind {
            translate(-origin.x, -origin.y) { drawLayer(source) }
            drawRect(tint)
        })
}

@Composable
internal fun Modifier.glassPress(interaction: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    var touch by remember { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            if (it is PressInteraction.Press) touch = it.pressPosition
        }
    }
    val pressure by animateFloatAsState(
        if (pressed && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = .65f, stiffness = 540f),
        label = "glassPressure"
    )
    return graphicsLayer {
        scaleX = 1f - .022f * pressure
        scaleY = 1f - .055f * pressure
    }.drawWithContent {
        drawContent()
        if (pressure > 0.01f && size.minDimension > 0f) {
            drawRoundRect(
                brush = Brush.radialGradient(
                    listOf(Color.White.copy(alpha = .23f), Color.Transparent),
                    center = if (touch.isSpecified) touch else center,
                    radius = size.minDimension * 1.2f
                ),
                cornerRadius = CornerRadius(size.minDimension / 2f),
                alpha = pressure.coerceAtMost(1f)
            )
        }
    }
}
