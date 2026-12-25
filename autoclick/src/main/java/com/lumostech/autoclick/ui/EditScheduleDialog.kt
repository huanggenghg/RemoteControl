package com.lumostech.autoclick.ui

import android.view.LayoutInflater
import androidx.core.view.isVisible
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.databinding.DataBindingUtil
import com.lumostech.autoclick.ClickTask
import com.lumostech.autoclick.R
import com.lumostech.autoclick.databinding.LayoutConfirmBinding
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassDialog
import com.lumostech.autoclick.ui.theme.GlassDialogHeader
import com.lumostech.autoclick.ui.theme.GlassDialogWindowEffects
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassTextButton

@Composable
fun EditScheduleDialog(task: ClickTask, saving: Boolean, saveError: String?,
                       onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Int, Int, Set<Int>) -> Unit) {
    var hour by rememberSaveable(task.id) { mutableIntStateOf(task.hour) }
    var minute by rememberSaveable(task.id) { mutableIntStateOf(task.minute) }
    var days by rememberSaveable(task.id) { mutableStateOf(task.days.sorted()) }
    var validationError by rememberSaveable(task.id) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(task.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val panelWidth = with(LocalDensity.current) { scheduleEditorWidthPixels(context.resources).toDp() }
    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(
        dismissOnBackPress = !saving, dismissOnClickOutside = !saving, usePlatformDefaultWidth = false
    )) {
        GlassDialogWindowEffects()
        AndroidView(modifier = Modifier.width(panelWidth), factory = { viewContext ->
            LayoutConfirmBinding.inflate(LayoutInflater.from(viewContext)).apply {
                dialogTitle.text = "修改时间"
                deleteTask.isVisible = true
                if (android.os.Build.VERSION.SDK_INT >= 26) deleteTask.tooltipText = deleteTask.contentDescription
                configureScheduleEditor(hour, minute, days.toSet()) { selection ->
                    hour = selection.hour
                    minute = selection.minute
                    days = selection.days.sorted()
                    validationError = null
                }
            }.root
        }, update = { view ->
            // The factory already bound this layout when it inflated the view.
            checkNotNull(DataBindingUtil.getBinding<LayoutConfirmBinding>(view)).apply {
                setScheduleTimeZone(task.timeZoneId)
                showScheduleError(validationError ?: saveError)
                setScheduleBusy(saving)
                deleteTask.isEnabled = !saving
                deleteTask.alpha = if (saving) 0.38f else 1f
                deleteTask.setOnClickListener { if (!saving) confirmDelete = true }
                confirm.setOnClickListener {
                    if (!saving) {
                        val selection = readScheduleSelection()
                        validationError = selection.validationError
                        if (validationError == null) onSave(selection.hour, selection.minute, selection.days)
                    }
                }
                cancel.setOnClickListener { if (!saving) onDismiss() }
            }
        })
    }
    if (confirmDelete && !saving) {
        GlassDialog(
            onDismissRequest = { confirmDelete = false },
        ) {
            GlassDialogHeader(R.drawable.ic_task_delete, "删除定时任务？", tint = GlassPalette.Danger)
            Text(
                text = "将删除任务、对应的录制步骤和截图。其他录制草稿将保留。",
                style = MaterialTheme.typography.bodyLarge,
                color = GlassPalette.InkSecondary
            )
            GlassActionButton(
                text = "删除",
                icon = R.drawable.ic_task_delete,
                onClick = { confirmDelete = false; onDelete() },
                style = GlassButtonStyle.Danger,
                modifier = Modifier.fillMaxWidth()
            )
            GlassTextButton(
                text = "取消",
                onClick = { confirmDelete = false },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
