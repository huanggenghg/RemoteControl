package com.lumostech.autoclick.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lumostech.autoclick.R
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassDialog
import com.lumostech.autoclick.ui.theme.GlassDialogHeader
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassTextButton

@Composable
fun LegacyTaskRecoveryDialog(hasDraft: Boolean, onDismiss: () -> Unit, onBegin: () -> Unit, onResume: () -> Unit) {
    GlassDialog(onDismissRequest = onDismiss) {
        GlassDialogHeader(R.drawable.ic_task_restart, "重新录制旧版任务")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "旧录制缺少目标应用、屏幕尺寸和方向信息，因此不能启用或试运行。",
                style = MaterialTheme.typography.bodyLarge,
                color = GlassPalette.Ink
            )
            Text(
                "在目标页面重新录制，长按悬浮按钮确认时间和星期。新任务保存成功前，原任务及其执行历史会保留。",
                style = MaterialTheme.typography.bodyMedium,
                color = GlassPalette.InkSecondary
            )
            Text(
                "新任务保存后保持停用，请先试运行，再手动启用。",
                style = MaterialTheme.typography.bodyMedium,
                color = GlassPalette.InkSecondary
            )
            Text(
                if (hasDraft) "已有恢复草稿。继续会保留已录制点击；重新开始会清空当前录制草稿，原任务仍保留。"
                else "开始会清空当前录制草稿。取消不会修改任务或录制。",
                style = MaterialTheme.typography.bodyMedium,
                color = GlassPalette.InkSecondary
            )
        }
        if (hasDraft) {
            GlassActionButton(
                text = "继续录制",
                icon = R.drawable.ic_task_record,
                onClick = onResume,
                style = GlassButtonStyle.Primary,
                modifier = Modifier.fillMaxWidth()
            )
        }
        GlassActionButton(
            text = if (hasDraft) "清空草稿并重新开始" else "开始重新录制",
            icon = R.drawable.ic_task_restart,
            onClick = onBegin,
            style = if (hasDraft) GlassButtonStyle.Secondary else GlassButtonStyle.Primary,
            modifier = Modifier.fillMaxWidth()
        )
        GlassTextButton(
            text = "取消",
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
