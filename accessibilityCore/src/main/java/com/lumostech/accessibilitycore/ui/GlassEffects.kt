package com.lumostech.accessibilitycore.ui

import android.app.ActivityManager
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import com.lumostech.accessibilitybase.utils.Logger
import java.util.function.Consumer

/** Opt out of GPU work on constrained devices and follow the system's live blur setting. */
fun View.observeGlassEffects(onChange: (Boolean) -> Unit): () -> Unit {
    if (Build.VERSION.SDK_INT < 31 || context.getSystemService(ActivityManager::class.java)?.isLowRamDevice != false) {
        onChange(false)
        return {}
    }
    val manager = requireNotNull(context.getSystemService(WindowManager::class.java))
    val attachment = object : View.OnAttachStateChangeListener {
        private val listener = Consumer<Boolean> { enabled ->
            if (isAttachedToWindow) onChange(enabled && isHardwareAccelerated)
        }

        override fun onViewAttachedToWindow(view: View) {
            // Registration immediately reports the current setting on the main executor.
            manager.addCrossWindowBlurEnabledListener(listener)
        }

        override fun onViewDetachedFromWindow(view: View) {
            manager.removeCrossWindowBlurEnabledListener(listener)
        }
    }
    addOnAttachStateChangeListener(attachment)
    if (isAttachedToWindow) attachment.onViewAttachedToWindow(this)
    return {
        removeOnAttachStateChangeListener(attachment)
        if (isAttachedToWindow) attachment.onViewDetachedFromWindow(this)
    }
}

/** Only modal dialogs may soften the whole page. Never apply this to a recording or playback overlay. */
fun Window.installModalGlass(): () -> Unit = decorView.observeGlassEffects { enabled ->
    attributes = attributes.apply {
        flags = flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        dimAmount = if (enabled) .22f else .38f
        if (Build.VERSION.SDK_INT >= 31) {
            val blurFlag = WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            flags = if (enabled) flags or blurFlag else flags and blurFlag.inv()
            blurBehindRadius = if (enabled) (12 * context.resources.displayMetrics.density).toInt() else 0
        }
    }
}

/** Apply only to an isolated, capsule-sized copy of the backdrop, never the controls. */
@RequiresApi(31)
fun glassLens(width: Int, height: Int, density: Float, dark: Boolean): RenderEffect {
    val blur = RenderEffect.createBlurEffect(2.4f * density, 2.4f * density, Shader.TileMode.CLAMP)
    if (Build.VERSION.SDK_INT < 33) return blur
    return try {
        val shader = RuntimeShader(LENS_SHADER).apply {
            setFloatUniform("bounds", width.toFloat(), height.toFloat())
            setFloatUniform("density", density)
            setFloatUniform("night", if (dark) 1f else 0f)
        }
        RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "backdrop"), blur)
    } catch (failure: IllegalArgumentException) {
        Logger.e("GlassEffects", "Lens unavailable, using local blur", failure)
        blur
    }
}

// Distance to the capsule's centre line gives both a continuous surface normal and rim depth.
private const val LENS_SHADER = """
    uniform shader backdrop;
    uniform float2 bounds;
    uniform float density;
    uniform float night;

    half4 main(float2 p) {
        float2 center = bounds * 0.5;
        float radius = min(center.x, center.y);
        float2 q = p - center;
        float2 axis = center - radius;
        float2 delta = q - clamp(q, -axis, axis);
        float lengthToAxis = length(delta);
        float2 normal = delta / max(lengthToAxis, 0.001);
        float depth = max(0.0, radius - lengthToAxis);
        float edge = 1.0 - smoothstep(0.0, min(radius, 10.0 * density), depth);
        float2 samplePos = p - normal * (5.0 * density * edge * edge);
        float3 rgb = backdrop.eval(samplePos).rgb;
        float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
        float3 tint = mix(float3(1.0), float3(0.10, 0.11, 0.14), night);
        float contrast = mix(1.0 - luma, luma, night);
        float3 body = mix(rgb, tint, 0.24 + 0.38 * contrast);
        float light = dot(normal, float2(-0.48, -0.877));
        float rim = 1.0 - smoothstep(0.0, 1.6 * density, depth);
        body += (0.045 * light - 0.018) * edge;
        body += (0.08 + 0.30 * max(light, 0.0)) * rim;
        return half4(clamp(body, 0.0, 1.0), 1.0);
    }
"""
