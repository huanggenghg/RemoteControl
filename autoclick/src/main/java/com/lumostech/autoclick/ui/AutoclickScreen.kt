package com.lumostech.autoclick.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lumostech.autoclick.ClickRunState
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.ClickTaskAction
import com.lumostech.autoclick.ClickTaskActionState
import com.lumostech.autoclick.ClickTaskPresentation
import com.lumostech.autoclick.LegacyRecoveryPhase
import com.lumostech.autoclick.LegacyTaskRecoverySession
import com.lumostech.autoclick.R
import com.lumostech.autoclick.RecoveryHelp
import com.lumostech.autoclick.taskActionState
import com.lumostech.autoclick.ui.theme.GlassPageBackdrop
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassIconButton
import com.lumostech.autoclick.ui.theme.GlassInset
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassPanel
import com.lumostech.autoclick.ui.theme.GlassStatusChip
import com.lumostech.autoclick.ui.theme.GlassStatusTone
import com.lumostech.autoclick.ui.theme.rememberGlassBackdrop
import com.lumostech.autoclick.ui.theme.glassSource
import com.lumostech.autoclick.ui.theme.glassPress
import com.lumostech.autoclick.ui.theme.GlassToolbarGroup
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
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val width = LocalConfiguration.current.screenWidthDp
    val compactHeader = fontScale > 1.3f || width < 360
    fun action(which: ClickTaskAction): ClickTaskActionState = if (storageUnconfirmed)
        ClickTaskActionState(false, "保存状态未确认，请稍候重试")
    else taskActionState(
        task, which, busy, runState.active || presentation.editingBlocked,
        connected = true, recordingRecovery = recoverySession != null
    )

    Box(Modifier.fillMaxSize()) {
        val backdrop = rememberGlassBackdrop()
        GlassPageBackdrop(Modifier.matchParentSize().glassSource(backdrop))
        Box(
            Modifier.fillMaxSize().safeDrawingPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 18.dp)) {
                val canDisable = presentation.scheduledEnabled && action(ClickTaskAction.DISABLE).enabled
                val stoppingAvailable = runState.active || runState.stopError != null ||
                    (task?.enabled == true && !canDisable)

                // Quiet header: a frosted mark, clear title, and one compact glass toolbar group.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compactHeader) 6.dp else 9.dp)
                ) {
                    if (!compactHeader || width >= 380) {
                        AutoClickGlassMark(size = if (compactHeader) 40.dp else 46.dp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "自动点击",
                            style = if (compactHeader) MaterialTheme.typography.titleLarge
                            else MaterialTheme.typography.headlineMedium,
                            color = GlassPalette.Ink,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = if (compactHeader) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!compactHeader) {
                            Text(
                                text = "轻触录制 · 定时执行",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GlassPalette.InkSecondary
                            )
                        }
                    }
                    GlassToolbarGroup(backdrop) {
                        val privacyPress = remember { MutableInteractionSource() }
                        val helpPress = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = onPrivacy,
                            interactionSource = privacyPress,
                            modifier = Modifier.size(48.dp).glassPress(privacyPress)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_task_privacy),
                                contentDescription = "隐私与权限说明",
                                tint = GlassPalette.InkSecondary,
                                modifier = Modifier.size(if (compactHeader) 19.dp else 21.dp)
                            )
                        }
                        IconButton(
                            onClick = onHelp,
                            interactionSource = helpPress,
                            modifier = Modifier.size(48.dp).glassPress(helpPress)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_task_help),
                                contentDescription = "使用指南",
                                tint = GlassPalette.InkSecondary,
                                modifier = Modifier.size(if (compactHeader) 19.dp else 21.dp)
                            )
                        }
                    }
                }

                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 4.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (task != null) {
                        GlassPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(onClickLabel = "查看任务详情", onClick = onTaskSummaryClick),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val toggle = action(
                                if (presentation.scheduledEnabled) ClickTaskAction.DISABLE
                                else ClickTaskAction.ENABLE
                            )
                            val trial = action(ClickTaskAction.TRIAL)
                            val legacy = task.protection == null
                            val status = when {
                                storageUnconfirmed -> "保存状态未确认"
                                recoverySession?.phase == LegacyRecoveryPhase.SAVING -> "正在保存新录制"
                                recoverySession?.phase == LegacyRecoveryPhase.PAUSED -> "恢复已暂停，草稿已保留"
                                recoverySession != null -> "正在重新录制"
                                legacy -> "旧版任务需重新录制"
                                else -> presentation.title
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(
                                    Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        Text(
                                            text = "定时任务",
                                            color = GlassPalette.InkSecondary,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "查看详情",
                                            color = GlassPalette.AccentDeep,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    val clockSize = when {
                                        fontScale >= 1.75f -> 32.sp
                                        fontScale > 1.2f -> 36.sp
                                        else -> 56.sp
                                    }
                                    Text(
                                        text = String.format(Locale.getDefault(), "%02d:%02d", task.hour, task.minute),
                                        style = MaterialTheme.typography.displayLarge.copy(
                                            fontSize = clockSize,
                                            lineHeight = (clockSize.value * 1.05f).sp,
                                            letterSpacing = (-2.2).sp,
                                            fontFeatureSettings = "tnum",
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = GlassPalette.Ink,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${repeatDays(task.days)} · ${task.points.size} 步",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = GlassPalette.InkSecondary
                                    )
                                }
                                if (task.protection != null) {
                                    val label = if (presentation.scheduledEnabled) "停用任务" else "启用任务"
                                    Spacer(Modifier.height(22.dp))
                                    ActionHint(label) {
                                        Switch(
                                            checked = presentation.scheduledEnabled,
                                            enabled = toggle.enabled,
                                            onCheckedChange = { onToggleTask() },
                                            modifier = Modifier.semantics { contentDescription = label },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = GlassPalette.Accent,
                                                checkedBorderColor = Color.Transparent,
                                                uncheckedThumbColor = Color.White,
                                                uncheckedTrackColor = Color(0x66394D68),
                                                uncheckedBorderColor = Color.White.copy(alpha = 0.35f),
                                                disabledCheckedThumbColor = Color.White.copy(alpha = 0.78f),
                                                disabledCheckedTrackColor = GlassPalette.Accent.copy(alpha = 0.34f),
                                                disabledUncheckedThumbColor = Color.White.copy(alpha = 0.7f),
                                                disabledUncheckedTrackColor = Color(0x33394D68)
                                            )
                                        )
                                    }
                                }
                            }

                            if (!runState.active || runState.manual || storageUnconfirmed) {
                                val tone = when {
                                    storageUnconfirmed || recoveryError != null -> GlassStatusTone.Danger
                                    legacy || recoverySession != null -> GlassStatusTone.Neutral
                                    presentation.scheduledEnabled -> GlassStatusTone.Success
                                    runState.active -> GlassStatusTone.Accent
                                    else -> GlassStatusTone.Neutral
                                }
                                GlassStatusChip(
                                    text = status,
                                    tone = tone
                                )
                            }
                            if (presentation.detail.isNotBlank()) {
                                Text(
                                    text = presentation.detail,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GlassPalette.InkSecondary
                                )
                            }
                            recoveryError?.let {
                                Text(it, color = GlassPalette.Danger, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (needsPlaybackCapture && !legacy && !runState.active) {
                                GlassInset(Modifier.fillMaxWidth()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (playbackCaptureReady) "正在共享屏幕，执行结束后自动关闭"
                                            else "执行前需持续共享屏幕，未授权将跳过点击",
                                            modifier = Modifier.weight(1f),
                                            color = GlassPalette.InkSecondary,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        TaskIcon(
                                            label = if (playbackCaptureReady) "关闭执行截屏" else "授权执行截屏",
                                            icon = if (playbackCaptureReady) R.drawable.ic_task_stop
                                            else R.drawable.ic_task_capture,
                                            onClick = onPlaybackCapture,
                                            enabled = trial.enabled,
                                            accent = true
                                        )
                                    }
                                }
                            }
                            if (busy && !storageUnconfirmed && recoverySession == null) {
                                Text(
                                    "正在保存…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GlassPalette.InkSecondary
                                )
                            }
                            if (outcome.isNotBlank()) ResultLine("最近结果", outcome)
                            if (!legacy) RecoveryExplanation(task.scheduleId, presentation.recoveryHelp)
                            if (runState.lastTrialResult.isNotBlank() && !runState.active) {
                                ResultLine("最近试运行", runState.lastTrialResult.removePrefix("试运行："))
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(top = 2.dp),
                                thickness = 0.7.dp,
                                color = GlassPalette.Ink.copy(alpha = 0.08f)
                            )
                            val recoverLabel = if (recoverySession == null) "重新录制" else "继续恢复"
                            val recovering = recoverySession?.phase == LegacyRecoveryPhase.RECORDING
                            val recoverEnabled = action(ClickTaskAction.RECOVER).enabled &&
                                recoverySession?.phase != LegacyRecoveryPhase.SAVING
                            if (legacy) {
                                AdaptiveActionRow(
                                    first = { modifier, compact ->
                                        GlassActionButton(
                                            text = "修改时间",
                                            icon = R.drawable.ic_task_edit,
                                            onClick = onEditSchedule,
                                            enabled = action(ClickTaskAction.EDIT_TIME).enabled,
                                            style = GlassButtonStyle.Secondary,
                                            modifier = modifier,
                                            compact = compact
                                        )
                                    },
                                    second = { modifier, compact ->
                                        if (recovering) {
                                            GlassActionButton(
                                                text = "暂停恢复",
                                                icon = R.drawable.ic_task_pause,
                                                onClick = onPauseRecovery,
                                                enabled = !busy,
                                                style = GlassButtonStyle.Secondary,
                                                modifier = modifier,
                                                compact = compact
                                            )
                                        } else {
                                            GlassActionButton(
                                                text = recoverLabel,
                                                icon = R.drawable.ic_task_record,
                                                onClick = onRecover,
                                                enabled = recoverEnabled,
                                                style = GlassButtonStyle.Primary,
                                                modifier = modifier,
                                                compact = compact
                                            )
                                        }
                                    }
                                )
                            } else if (!runState.active) {
                                AdaptiveActionRow(
                                    first = { modifier, compact ->
                                        GlassActionButton(
                                            text = "修改时间",
                                            icon = R.drawable.ic_task_edit,
                                            onClick = onEditSchedule,
                                            enabled = action(ClickTaskAction.EDIT_TIME).enabled,
                                            style = GlassButtonStyle.Secondary,
                                            modifier = modifier,
                                            compact = compact
                                        )
                                    },
                                    second = { modifier, compact ->
                                        GlassActionButton(
                                            text = "试运行",
                                            icon = R.drawable.ic_task_play,
                                            onClick = onTrial,
                                            enabled = trial.enabled &&
                                                (!needsPlaybackCapture || playbackCaptureReady),
                                            style = GlassButtonStyle.Primary,
                                            contentDescription = "5 秒后试运行",
                                            modifier = modifier,
                                            compact = compact
                                        )
                                    }
                                )
                            } else {
                                GlassActionButton(
                                    text = "修改时间",
                                    icon = R.drawable.ic_task_edit,
                                    onClick = onEditSchedule,
                                    enabled = action(ClickTaskAction.EDIT_TIME).enabled,
                                    style = GlassButtonStyle.Secondary,
                                    modifier = Modifier.fillMaxWidth(),
                                    compact = true
                                )
                            }
                        }
                    } else if (storageUnconfirmed) {
                        GlassInset(Modifier.fillMaxWidth()) {
                            Text(
                                "保存状态未确认，请稍后重试",
                                color = GlassPalette.Danger,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else if (runState.lastTrialResult.isNotBlank()) {
                        ResultLine("最近试运行", runState.lastTrialResult.removePrefix("试运行："))
                    }

                    if (recoverySession == null && (task == null || task.protection != null)) {
                        val canRecord = !busy && !runState.active && !presentation.editingBlocked && !storageUnconfirmed
                        val recordLabel = if (pointCount == 0) "开始录制" else "继续录制"
                        val recordStyle = if (task == null) GlassButtonStyle.Primary else GlassButtonStyle.Secondary
                        GlassPanel(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val stack = maxWidth < 268.dp || fontScale > 1.25f
                                if (stack) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(
                                                Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    "录制点击",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = GlassPalette.Ink
                                                )
                                                if (pointCount > 0) {
                                                    Text(
                                                        "草稿 · $pointCount 步",
                                                        color = GlassPalette.InkSecondary,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                            }
                                            if (pointCount > 0) {
                                                TaskIcon(
                                                    label = "清空并重录",
                                                    icon = R.drawable.ic_task_restart,
                                                    onClick = { onRecord(true) },
                                                    enabled = canRecord,
                                                    size = 48.dp
                                                )
                                            }
                                        }
                                        if (task == null) {
                                            Text(
                                                "录制后长按悬浮按钮设置定时任务",
                                                color = GlassPalette.InkSecondary,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                        GlassActionButton(
                                            text = recordLabel,
                                            icon = R.drawable.ic_task_record,
                                            onClick = { onRecord(false) },
                                            enabled = canRecord,
                                            style = recordStyle,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(
                                                Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    "录制点击",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = GlassPalette.Ink
                                                )
                                                if (pointCount > 0) {
                                                    Text(
                                                        "草稿 · $pointCount 步",
                                                        color = GlassPalette.InkSecondary,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                }
                                            }
                                            if (pointCount > 0) {
                                                TaskIcon(
                                                    label = "清空并重录",
                                                    icon = R.drawable.ic_task_restart,
                                                    onClick = { onRecord(true) },
                                                    enabled = canRecord,
                                                    size = 48.dp
                                                )
                                            }
                                            GlassActionButton(
                                                text = recordLabel,
                                                icon = R.drawable.ic_task_record,
                                                onClick = { onRecord(false) },
                                                enabled = canRecord,
                                                style = recordStyle,
                                                compact = true,
                                                modifier = Modifier.widthIn(min = 104.dp)
                                            )
                                        }
                                        if (task == null) {
                                            Text(
                                                "录制后长按悬浮按钮设置定时任务",
                                                color = GlassPalette.InkSecondary,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (task == null && pointCount == 0 && recoverySession == null &&
                        !storageUnconfirmed && runState.lastTrialResult.isBlank()) {
                        EmptyGuidePanel()
                    }
                }

                // Emergency stop stays fixed and distinct from the scrolling content, so it is
                // reachable without hunting through the card.
                if (stoppingAvailable) {
                    GlassPanel(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        strong = true,
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                if (runState.active) {
                                    Text(
                                        runState.message.ifBlank { "正在执行点击" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = GlassPalette.Ink
                                    )
                                }
                                runState.stopError?.let {
                                    Text(
                                        it,
                                        color = GlassPalette.Danger,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                            GlassActionButton(
                                text = "停止",
                                icon = R.drawable.ic_task_stop,
                                onClick = onEmergencyStop,
                                style = GlassButtonStyle.Danger,
                                contentDescription = "停止并停用",
                                compact = true
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Two glass actions share a row when there is room, and stack at large text or narrow widths. */
@Composable
private fun AdaptiveActionRow(
    first: @Composable (Modifier, Boolean) -> Unit,
    second: @Composable (Modifier, Boolean) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.35f
        if (stack) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first(Modifier.fillMaxWidth(), false)
                second(Modifier.fillMaxWidth(), false)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                first(Modifier.weight(1f), true)
                second(Modifier.weight(1f), true)
            }
        }
    }
}

@Composable
private fun AutoClickGlassMark(size: androidx.compose.ui.unit.Dp) {
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = 4.dp,
                shape = shape,
                clip = false,
                ambientColor = GlassPalette.Shadow.copy(alpha = 0.10f),
                spotColor = GlassPalette.Shadow.copy(alpha = 0.08f)
            )
            .clip(shape)
            .background(GlassPalette.Shadow)
            .border(
                0.8.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Black.copy(alpha = 0.20f))),
                shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size * 0.54f)) {
            val stroke = 1.8.dp.toPx()
            val c = center
            val r = this.size.minDimension
            drawCircle(Color.White, radius = r * 0.26f, center = c, style = Stroke(stroke))
            drawCircle(Color.White, radius = r * 0.075f, center = c)
            drawArc(
                color = Color.White.copy(alpha = 0.72f),
                startAngle = -54f,
                sweepAngle = 108f,
                useCenter = false,
                topLeft = Offset(c.x - r * 0.46f, c.y - r * 0.46f),
                size = androidx.compose.ui.geometry.Size(r * 0.92f, r * 0.92f),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionHint(label: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content
    )
}

@Composable
private fun TaskIcon(
    label: String,
    icon: Int,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accent: Boolean = false,
    danger: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 48.dp
) {
    ActionHint(label) {
        GlassIconButton(
            label = label,
            icon = icon,
            onClick = onClick,
            enabled = enabled,
            accent = accent,
            danger = danger,
            size = size
        )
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
    GlassInset(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                color = GlassPalette.InkSecondary,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.widthIn(min = 56.dp)
            )
            Text(
                text = result,
                modifier = Modifier.weight(1f),
                color = GlassPalette.Ink,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun EmptyGuidePanel() {
    GlassPanel(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "三步开始",
            style = MaterialTheme.typography.titleLarge,
            color = GlassPalette.Ink
        )
        GlassInset(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                GuideStep("1", "轻点悬浮按钮", "在目标页面记录每一步点击位置")
                GuideStep("2", "长按悬浮按钮", "选择执行时间与重复日期并保存")
                GuideStep("3", "先试运行，再启用", "确认页面匹配后再安排定时任务")
            }
        }
    }
}

@Composable
private fun GuideStep(number: String, title: String, description: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = number,
            color = GlassPalette.AccentDeep,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(20.dp)
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = GlassPalette.Ink,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = GlassPalette.InkSecondary
            )
        }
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
    TaskIcon(
        label = if (expanded) "收起说明" else label,
        icon = if (expanded) R.drawable.ic_task_close else R.drawable.ic_task_help,
        onClick = { expanded = !expanded }
    )
    if (expanded) {
        val explanation = when (help) {
            RecoveryHelp.EXECUTION_PREPARATION -> "请亮屏解锁，打开录制时的目标应用并确认页面。已结束的本次计划不会自动重试；需要验证时，可使用 5 秒后试运行。"
            RecoveryHelp.RECORD_AGAIN -> "在目标页面重新录制，再长按悬浮按钮保存任务。"
            RecoveryHelp.RESAVE_TIME_ZONE -> "当前时区与保存时不同。请通过现有悬浮按钮的长按设置入口重新选择并保存执行时间。展开说明不会修改时间。"
            RecoveryHelp.REENABLE -> "调度未成功建立。准备好目标页面后，可通过现有启用任务按钮重新启用；已开始过的当天计划不会自动重放。"
            RecoveryHelp.NONE -> ""
        }
        GlassInset(Modifier.fillMaxWidth()) {
            Text(
                explanation,
                color = GlassPalette.InkSecondary,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
