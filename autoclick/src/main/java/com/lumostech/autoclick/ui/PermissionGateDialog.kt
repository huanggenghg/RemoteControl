package com.lumostech.autoclick.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lumostech.autoclick.AccessibilityGatePhase
import com.lumostech.autoclick.AppPermissions
import com.lumostech.autoclick.R
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassDialog
import com.lumostech.autoclick.ui.theme.GlassDialogHeader
import com.lumostech.autoclick.ui.theme.GlassInset
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassTextButton

@Composable
internal fun PermissionGateDialog(
    phase: AccessibilityGatePhase,
    permissions: AppPermissions?,
    onAccessibilitySettings: () -> Unit,
    onOverlaySettings: () -> Unit,
    onTimingSettings: () -> Unit,
    onPrivacy: () -> Unit,
    onHelp: () -> Unit
) {
    val checking = phase == AccessibilityGatePhase.CHECKING
    val connecting = phase == AccessibilityGatePhase.CONNECTING
    val needsAccessibility = phase == AccessibilityGatePhase.ENABLE
    val needsOverlay = !checking && permissions?.overlay == false
    val needsTiming = !checking && permissions?.exactTiming == false
    val needsPermission = needsAccessibility || needsOverlay || needsTiming
    val title = when {
        checking -> "正在检查权限"
        needsPermission -> "请开启所需权限"
        phase == AccessibilityGatePhase.RECONNECT -> "无障碍服务未连接"
        else -> "正在连接服务"
    }
    val settingsAction = when {
        needsAccessibility -> "开启无障碍服务" to onAccessibilitySettings
        needsOverlay -> "开启悬浮窗" to onOverlaySettings
        needsTiming -> "开启闹钟和提醒" to onTimingSettings
        phase == AccessibilityGatePhase.RECONNECT -> "去无障碍设置" to onAccessibilitySettings
        else -> null
    }
    GlassDialog(
        onDismissRequest = {},
        dismissOnBackPress = false,
        dismissOnClickOutside = false
    ) {
        GlassDialogHeader(
            icon = if (needsPermission) R.drawable.ic_task_privacy else R.drawable.ic_task_help,
            title = title
        )
        if (checking || connecting) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = GlassPalette.Accent,
                    strokeWidth = 2.6.dp,
                    trackColor = GlassPalette.Accent.copy(alpha = 0.16f)
                )
                Text(
                    text = if (connecting) "系统正在连接 AutoClick 无障碍服务，请稍候。"
                    else "正在确认无障碍服务与权限状态，请稍候。",
                    style = MaterialTheme.typography.bodyLarge,
                    color = GlassPalette.InkSecondary
                )
            }
        }
        if (needsPermission) {
            Text(
                text = "请在系统设置中为 AutoClick 开启以下权限，返回后会自动检查。",
                style = MaterialTheme.typography.bodyLarge,
                color = GlassPalette.Ink
            )
        }
        var step = 0
        if (needsAccessibility) {
            step += 1
            PermissionRow(
                step = step.toString(),
                title = "无障碍服务",
                description = "无障碍服务用于核对目标应用和屏幕环境，并执行录制的点击。"
            )
        }
        if (needsOverlay) {
            step += 1
            PermissionRow(
                step = step.toString(),
                title = "悬浮窗",
                description = "悬浮窗用于显示录制和停止按钮。"
            )
        }
        if (needsTiming) {
            step += 1
            PermissionRow(
                step = step.toString(),
                title = "闹钟和提醒",
                description = "闹钟和提醒用于按保存的时间触发定时点击。"
            )
        }
        if (phase == AccessibilityGatePhase.RECONNECT) {
            Text(
                text = "请在无障碍设置中关闭后重新开启 AutoClick，再返回应用。",
                style = MaterialTheme.typography.bodyLarge,
                color = GlassPalette.InkSecondary
            )
        }
        settingsAction?.let { (label, openSettings) ->
            GlassActionButton(
                text = label,
                onClick = openSettings,
                style = GlassButtonStyle.Primary,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GlassTextButton(
                text = "隐私与权限说明",
                onClick = onPrivacy,
                modifier = Modifier.weight(1f)
            )
            GlassTextButton(
                text = "使用指南",
                onClick = onHelp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PermissionRow(step: String, title: String, description: String) {
    GlassInset(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = step,
                color = GlassPalette.AccentDeep,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(18.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = GlassPalette.Ink
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassPalette.InkSecondary
                )
            }
        }
    }
}
