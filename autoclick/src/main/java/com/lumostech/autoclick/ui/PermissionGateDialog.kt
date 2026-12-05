package com.lumostech.autoclick.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.lumostech.autoclick.AccessibilityGatePhase
import com.lumostech.autoclick.AppPermissions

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
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (needsPermission) Text("请在系统设置中为 AutoClick 开启以下权限，返回后会自动检查。")
                if (needsAccessibility) Text("无障碍服务用于核对目标应用和屏幕环境，并执行录制的点击。")
                if (needsOverlay) Text("悬浮窗用于显示录制和停止按钮。")
                if (needsTiming) Text("闹钟和提醒用于按保存的时间触发定时点击。")
                if (phase == AccessibilityGatePhase.CONNECTING) Text("系统正在连接 AutoClick 无障碍服务，请稍候。")
                if (phase == AccessibilityGatePhase.RECONNECT) Text("请在无障碍设置中关闭后重新开启 AutoClick，再返回应用。")
                TextButton(onClick = onPrivacy) { Text("隐私与权限说明") }
                TextButton(onClick = onHelp) { Text("使用指南") }
            }
        },
        confirmButton = {
            settingsAction?.let { (label, openSettings) -> TextButton(onClick = openSettings) { Text(label) } }
        }
    )
}
