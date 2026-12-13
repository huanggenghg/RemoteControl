package com.lumostech.autoclick.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lumostech.autoclick.R
import androidx.compose.ui.unit.dp
import com.lumostech.autoclick.ClickTaskPresentation
import com.lumostech.autoclick.RecoveryHelp
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.ClickRunState
import com.lumostech.autoclick.ClickTaskAction
import com.lumostech.autoclick.ClickTaskActionState
import com.lumostech.autoclick.LegacyTaskRecoverySession
import com.lumostech.autoclick.LegacyRecoveryPhase
import com.lumostech.autoclick.taskActionState
import java.util.Locale

@Composable
fun AutoclickScreen(
    pointCount: Int,
    task: ClickTask?,
    outcome: String,
    presentation: ClickTaskPresentation,
    busy: Boolean,
    runState: ClickRunState,
    onRecord: (Boolean) -> Unit,
    onToggleTask: () -> Unit,
    onTrial: () -> Unit,
    onEditSchedule: () -> Unit,
    onEmergencyStop: () -> Unit,
    recoverySession: LegacyTaskRecoverySession? = null,
    recoveryError: String? = null,
    storageUnconfirmed: Boolean = false,
    onRecover: () -> Unit = {},
    onPauseRecovery: () -> Unit = {},
    onPrivacy: () -> Unit = {},
    onHelp: () -> Unit = {},
    needsPlaybackCapture: Boolean = false,
    playbackCaptureReady: Boolean = false,
    onPlaybackCapture: () -> Unit = {},
    onTaskSummaryClick: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    fun action(which: ClickTaskAction): ClickTaskActionState = if (storageUnconfirmed)
        ClickTaskActionState(false, "保存状态未确认，请稍候重试")
    else taskActionState(task, which, busy, runState.active || presentation.editingBlocked,
        connected = true, recordingRecovery = recoverySession != null)
    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                val canDisable = presentation.scheduledEnabled && action(ClickTaskAction.DISABLE).enabled
                val stoppingAvailable = runState.active || runState.stopError != null ||
                    (task?.enabled == true && !canDisable)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                            Canvas(Modifier.size(40.dp).padding(9.dp)) {
                                drawCircle(colors.primary, radius = size.minDimension * .32f, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                                drawLine(colors.primary, Offset(center.x, 0f), Offset(center.x, size.height), 2.dp.toPx())
                                drawLine(colors.primary, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
                            }
                        }
                        Text("自动点击", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                        TaskIcon("隐私与权限说明", R.drawable.ic_task_privacy, onPrivacy)
                        TaskIcon("使用指南", R.drawable.ic_task_help, onHelp)
                    }
                    if (task != null) {
                        Panel(Modifier.clickable(onClickLabel = "查看任务详情", onClick = onTaskSummaryClick)) {
                            val toggle = action(if (presentation.scheduledEnabled) ClickTaskAction.DISABLE else ClickTaskAction.ENABLE)
                            val trial = action(ClickTaskAction.TRIAL)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("定时任务", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                                    Text(String.format(Locale.getDefault(), "%02d:%02d", task.hour, task.minute),
                                        style = MaterialTheme.typography.headlineLarge)
                                    Text("${repeatDays(task.days)} · ${task.points.size} 步", style = MaterialTheme.typography.bodyMedium)
                                }
                                if (task.protection != null) {
                                    val label = if (presentation.scheduledEnabled) "停用任务" else "启用任务"
                                    ActionHint(label) {
                                        Switch(checked = presentation.scheduledEnabled, enabled = toggle.enabled,
                                            onCheckedChange = { onToggleTask() },
                                            modifier = Modifier.semantics { contentDescription = label })
                                    }
                                }
                            }
                            val legacy = task.protection == null
                            val status = when {
                                storageUnconfirmed -> "保存状态未确认"
                                recoverySession?.phase == LegacyRecoveryPhase.SAVING -> "正在保存新录制"
                                recoverySession?.phase == LegacyRecoveryPhase.PAUSED -> "恢复已暂停，草稿已保留"
                                recoverySession != null -> "正在重新录制"
                                legacy -> "旧版任务需重新录制"
                                else -> presentation.title
                            }
                            if (!runState.active || runState.manual || storageUnconfirmed) {
                                Surface(shape = MaterialTheme.shapes.medium,
                                    color = if (presentation.scheduledEnabled) colors.primaryContainer else colors.surfaceVariant) {
                                    Text(status, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            if (presentation.detail.isNotBlank()) Text(presentation.detail, style = MaterialTheme.typography.bodyMedium)
                            recoveryError?.let { Text(it, color = colors.error) }
                            if (needsPlaybackCapture && !legacy && !runState.active) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(if (playbackCaptureReady) "正在共享屏幕，执行结束后自动关闭"
                                        else "执行前需持续共享屏幕，未授权将跳过点击",
                                        Modifier.weight(1f), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    TaskIcon(if (playbackCaptureReady) "关闭执行截屏" else "授权执行截屏",
                                        if (playbackCaptureReady) R.drawable.ic_task_stop else R.drawable.ic_task_capture,
                                        onPlaybackCapture, trial.enabled, accent = true)
                                }
                            }
                            if (busy && !storageUnconfirmed && recoverySession == null) Text("正在保存…")
                            if (outcome.isNotBlank()) ResultLine("最近结果", outcome)
                            if (!legacy) RecoveryExplanation(task.scheduleId, presentation.recoveryHelp)
                            if (runState.lastTrialResult.isNotBlank() && !runState.active) {
                                ResultLine("最近试运行", runState.lastTrialResult.removePrefix("试运行："))
                            }
                            HorizontalDivider(color = colors.outlineVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                TaskIcon("修改时间", R.drawable.ic_task_edit, onEditSchedule, action(ClickTaskAction.EDIT_TIME).enabled)
                                if (legacy) {
                                    if (recoverySession?.phase == LegacyRecoveryPhase.RECORDING) {
                                        TaskIcon("暂停恢复", R.drawable.ic_task_pause, onPauseRecovery, !busy, accent = true)
                                    } else {
                                        TaskIcon(if (recoverySession == null) "重新录制" else "继续恢复",
                                            R.drawable.ic_task_record, onRecover, action(ClickTaskAction.RECOVER).enabled &&
                                                recoverySession?.phase != LegacyRecoveryPhase.SAVING, accent = true)
                                    }
                                } else if (!runState.active) {
                                    TaskIcon("5 秒后试运行", R.drawable.ic_task_play, onTrial,
                                        trial.enabled && (!needsPlaybackCapture || playbackCaptureReady), accent = true)
                                }
                            }
                        }
                    } else if (storageUnconfirmed) {
                        Text("保存状态未确认，请稍后重试", color = colors.error)
                    } else if (runState.lastTrialResult.isNotBlank()) {
                        ResultLine("最近试运行", runState.lastTrialResult.removePrefix("试运行："))
                    }
                    if (recoverySession == null && (task == null || task.protection != null)) {
                        Panel {
                            val canRecord = !busy && !runState.active && !presentation.editingBlocked && !storageUnconfirmed
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("录制点击", style = MaterialTheme.typography.titleMedium)
                                    if (pointCount > 0) Text("草稿 · $pointCount 步", color = colors.onSurfaceVariant)
                                }
                                if (pointCount > 0) TaskIcon("清空并重录", R.drawable.ic_task_restart, { onRecord(true) }, canRecord)
                                TaskIcon(if (pointCount == 0) "开始录制" else "继续录制",
                                    R.drawable.ic_task_record, { onRecord(false) }, canRecord, accent = true)
                            }
                            if (task == null) Text("录制后长按悬浮按钮设置定时任务", color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                // Keep the stop action clear of the floating control at the top of the screen.
                if (stoppingAvailable) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (runState.active) Text(runState.message, style = MaterialTheme.typography.titleMedium)
                            runState.stopError?.let { Text(it, color = colors.error) }
                        }
                        TaskIcon("停止并停用", R.drawable.ic_task_stop, onEmergencyStop, accent = true, danger = true)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionHint(label: String, content: @Composable () -> Unit) {
    TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } }, state = rememberTooltipState(), content = content)
}

@Composable
private fun TaskIcon(label: String, icon: Int, onClick: () -> Unit, enabled: Boolean = true,
                     accent: Boolean = false, danger: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val tint = if (danger) colors.error else colors.primary
    ActionHint(label) {
        FilledIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (accent) tint else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = when {
                    !accent -> tint
                    danger -> colors.onError
                    else -> colors.onPrimary
                })) {
            Icon(painterResource(icon), contentDescription = label)
        }
    }
}

private fun repeatDays(days: Set<Int>): String = when (days) {
    (1..7).toSet() -> "每天"
    (2..6).toSet() -> "周一至周五"
    setOf(1, 7) -> "周末"
    else -> "周" + ((2..7).toList() + 1).filter { it in days }.joinToString("、") { "日一二三四五六"[it - 1].toString() }
}

@Composable
private fun ResultLine(label: String, result: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(result, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth()) {
        Column(modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun RecoveryExplanation(scheduleId: String, help: RecoveryHelp) {
    if (help == RecoveryHelp.NONE) return
    var expanded by remember(scheduleId, help) { mutableStateOf(false) }
    val label = when (help) {
        RecoveryHelp.EXECUTION_PREPARATION -> "执行前准备"
        RecoveryHelp.RECORD_AGAIN -> "重新录制说明"
        RecoveryHelp.RESAVE_TIME_ZONE -> "重新设置说明"
        RecoveryHelp.REENABLE -> "重新启用说明"
        RecoveryHelp.NONE -> return
    }
    TaskIcon(if (expanded) "收起说明" else label,
        if (expanded) R.drawable.ic_task_close else R.drawable.ic_task_help, { expanded = !expanded })
    if (expanded) {
        val explanation = when (help) {
            RecoveryHelp.EXECUTION_PREPARATION -> "请亮屏解锁，打开录制时的目标应用并确认页面。已结束的本次计划不会自动重试；需要验证时，可使用 5 秒后试运行。"
            RecoveryHelp.RECORD_AGAIN -> "在目标页面重新录制，再长按悬浮按钮保存任务。"
            RecoveryHelp.RESAVE_TIME_ZONE -> "当前时区与保存时不同。请通过现有悬浮按钮的长按设置入口重新选择并保存执行时间。展开说明不会修改时间。"
            RecoveryHelp.REENABLE -> "调度未成功建立。准备好目标页面后，可通过现有启用任务按钮重新启用；已开始过的当天计划不会自动重放。"
            RecoveryHelp.NONE -> ""
        }
        Text(explanation, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}
