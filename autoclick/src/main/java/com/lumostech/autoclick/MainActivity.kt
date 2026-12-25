package com.lumostech.autoclick

import android.content.SharedPreferences
import android.content.Intent
import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.databinding.DataBindingUtil
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.ViewModelProvider
import com.lumostech.autoclick.ui.PermissionGateDialog
import com.lumostech.accessibilitybase.utils.Logger
import com.lumostech.accessibilitycore.*
import com.lumostech.autoclick.ui.EditScheduleDialog
import com.lumostech.autoclick.ui.AutoclickScreen
import com.lumostech.autoclick.ui.LegacyTaskRecoveryDialog
import com.lumostech.autoclick.ui.configureScheduleEditor
import com.lumostech.autoclick.ui.scheduleEditorWidthPixels
import com.lumostech.autoclick.ui.setScheduleBusy
import com.lumostech.autoclick.ui.showScheduleError
import com.lumostech.autoclick.ui.theme.AutoclickTheme
import com.lumostech.autoclick.ui.theme.GlassPageBackdrop
import com.lumostech.autoclick.ui.theme.GlassActionButton
import com.lumostech.autoclick.ui.theme.GlassButtonStyle
import com.lumostech.autoclick.ui.theme.GlassDialog
import com.lumostech.autoclick.ui.theme.GlassDialogHeader
import com.lumostech.autoclick.ui.theme.GlassPalette
import com.lumostech.autoclick.ui.theme.GlassTextButton
import com.lumostech.autoclick.screenshot.MediaProjectionCaptureService
import com.lumostech.autoclick.screenshot.ClickScreenshotRepository
import com.lumostech.autoclick.ui.ClickTaskDetailScreen
import com.lumostech.autoclick.databinding.LayoutConfirmBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import java.text.DateFormat
import java.util.Date

class MainActivity : AccessibilityActivity(), AccessibilityCoreService.OnPointLongClickListener {
    private lateinit var store: ClickTaskStore
    private lateinit var controller: ClickTaskController
    private var task by mutableStateOf<ClickTask?>(null)
    private val screenshotRepository by lazy { ClickScreenshotRepository(applicationContext) }
    private var outcome by mutableStateOf("")
    private var presentation by mutableStateOf(ClickTaskPresentation("正在读取任务状态"))
    private var foreground by mutableStateOf(false)
    private var pointCount by mutableIntStateOf(0)
    private var busy by mutableStateOf(false)
    private var permissions by mutableStateOf<AppPermissions?>(null)
    private lateinit var editViewModel: EditScheduleViewModel
    private lateinit var gateViewModel: AccessibilityGateViewModel
    private lateinit var recoveryViewModel: LegacyTaskRecoveryViewModel
    private var recoveryPrompt by mutableStateOf(false)
    private var storageUnconfirmed by mutableStateOf(false)
    private var confirmBinding: LayoutConfirmBinding? = null
    private var pendingRecordingReset = false
    private var playbackCaptureReady by mutableStateOf(false)
    private var pendingPlaybackId: String? = null
    private val playbackPermissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val id = pendingPlaybackId ?: return@registerForActivityResult
        pendingPlaybackId = null
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            Toast.makeText(this, "未授权截屏，无法核对页面，本次不会执行点击", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        if (!allowed(ClickTaskAction.TRIAL) || task?.id != id || MediaProjectionCaptureService.isActive())
            return@registerForActivityResult
        lifecycleScope.launch {
            try {
                MediaProjectionCaptureService.start(this@MainActivity, result.resultCode, data, id)
                MediaProjectionCaptureService.awaitReady()
                refreshGate()
            } catch (error: Exception) {
                MediaProjectionCaptureService.stopPlayback(this@MainActivity)
                Toast.makeText(this@MainActivity, "执行截屏未就绪，请重新授权", Toast.LENGTH_LONG).show()
            }
        }
    }
    private val screenshotPermissionLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            Toast.makeText(this, "\u5c4f\u5e55\u622a\u56fe\u6743\u9650\u672a\u6388\u4e88\uff0c\u672a\u5f00\u59cb\u5f55\u5236\u3002", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        try {
            MediaProjectionCaptureService.start(this, result.resultCode, data)
        } catch (failure: Exception) {
            Toast.makeText(this, "\u65e0\u6cd5\u542f\u52a8\u5c4f\u5e55\u622a\u56fe\u670d\u52a1\uff1a${failure.message ?: ""}", Toast.LENGTH_LONG).show()
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            try {
                MediaProjectionCaptureService.awaitReady()
                showRecording(pendingRecordingReset)
            } catch (failure: Exception) {
                Toast.makeText(this@MainActivity, "\u5c4f\u5e55\u622a\u56fe\u670d\u52a1\u672a\u5c31\u7eea\uff1a${failure.message ?: ""}", Toast.LENGTH_LONG).show()
            }
        }
    }
    private var gatePhase by mutableStateOf(AccessibilityGatePhase.CHECKING)
    private val permissionsReady: Boolean
        get() = gatePhase == AccessibilityGatePhase.READY && permissions?.granted == true
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshTask() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        Logger.isEnabled = BuildConfig.DEBUG
        Logger.tagPrefix = "Autoclick"
        store = ClickTaskStore(this)
        controller = ClickTaskController(this)
        gateViewModel = ViewModelProvider(this)[AccessibilityGateViewModel::class.java]
        editViewModel = ViewModelProvider(this)[EditScheduleViewModel::class.java]
        recoveryViewModel = ViewModelProvider(this)[LegacyTaskRecoveryViewModel::class.java]
        store.observe(preferenceListener)
        refreshTask()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                snapshotFlow { listOf(recoveryViewModel.session, recoveryViewModel.busy, recoveryViewModel.error,
                    recoveryViewModel.resultMessage, storageUnconfirmed) }.collect {
                    updateRecoveryPanel()
                    recoveryViewModel.resultMessage?.let { message ->
                        recoveryViewModel.clearResult()
                        Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
                        refreshTask()
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                launch {
                    try {
                        ClickTaskStatusObserver(this@MainActivity).observe { current, _ ->
                            presentation = current
                            refreshTask()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.e("MainActivity", "Cannot observe scheduled task", e)
                        presentation = ClickTaskPresentation("暂无法确认下一次计划")
                    }
                }
                while (true) {
                    refreshGate()
                    recoveryViewModel.retryConfirmation()
                    if (permissionsReady) handleConfigureIntent()
                    delay(500)
                }
            }
        }
        ViewModelMain.recordedPointCount.observe(this) { pointCount = it }
        // Resolve permissions before the first composition can dismiss a restored editor.
        refreshGate()
        AccessibilityCoreService.onPointLongClickListener = this
        setContent {
            AutoclickTheme {
                var detailsTask by remember { mutableStateOf<ClickTask?>(null) }
                if (detailsTask != null) {
                    ClickTaskDetailScreen(detailsTask!!, screenshotRepository, onBack = { detailsTask = null })
                    return@AutoclickTheme
                }
                val runState by ClickExecutionSession.state.collectAsState()
                var trialCandidate by remember { mutableStateOf<ClickTask?>(null) }
                val ready = permissionsReady
                LaunchedEffect(ready) { if (!ready) trialCandidate = null }
                LaunchedEffect(ready, task?.id, presentation.editingBlocked, editViewModel.saving) {
                    val candidate = editViewModel.candidate
                    if (candidate != null && !editViewModel.saving &&
                        (!ready || candidate.id != task?.id || presentation.editingBlocked)) {
                        editViewModel.dismiss("任务状态已变化，请重新打开时间设置")
                    }
                }
                LaunchedEffect(editViewModel.resultMessage) {
                    editViewModel.resultMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                        editViewModel.clearResult()
                        refreshTask()
                    }
                }
                if (!ready) {
                    // Keep the luminous glass backdrop behind the modal so the dimmed layer still
                    // carries the product's material, even before the home content is reachable.
                    Box(Modifier.fillMaxSize()) {
                        GlassPageBackdrop(Modifier.matchParentSize())
                    }
                    if (foreground) {
                        PermissionGateDialog(gatePhase, permissions, ::openAccessibilitySettings, ::openOverlaySettings, ::openTimingSettings,
                            onPrivacy = { startActivity(LocalInfoActivity.intent(this@MainActivity)) },
                            onHelp = { startActivity(LocalInfoActivity.intent(this@MainActivity, guide = true)) })
                    }
                    return@AutoclickTheme
                }
                AutoclickScreen(
                    pointCount = pointCount,
                    task = task,
                    outcome = outcome,
                    presentation = presentation,
                    busy = busy || editViewModel.saving || recoveryViewModel.busy,
                    runState = runState,
                    onRecord = ::showRecording,
                    onToggleTask = { if (allowed(if (presentation.scheduledEnabled) ClickTaskAction.DISABLE else ClickTaskAction.ENABLE)) task?.let { mutateTask {
                        controller.setEnabled(!presentation.scheduledEnabled)
                    } } },
                    onTrial = { if (allowed(ClickTaskAction.TRIAL)) trialCandidate = task },
                    onEmergencyStop = { ClickExecutionSession.emergencyStop(this@MainActivity) },
                    onEditSchedule = {
                        if (allowed(ClickTaskAction.EDIT_TIME)) task?.let { editViewModel.open(it) }
                    },
                    recoverySession = recoveryViewModel.session,
                    recoveryError = recoveryViewModel.error,
                    storageUnconfirmed = storageUnconfirmed || recoveryViewModel.storageUnconfirmed,
                    onRecover = { if (allowed(ClickTaskAction.RECOVER)) recoveryPrompt = true },
                    onPauseRecovery = { if (requireReady()) recoveryViewModel.pause() },
                    onPrivacy = { startActivity(LocalInfoActivity.intent(this@MainActivity)) },
                    onHelp = { startActivity(LocalInfoActivity.intent(this@MainActivity, guide = true)) },
                    needsPlaybackCapture = Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
                        task?.screenshotRefs?.isNotEmpty() == true,
                    playbackCaptureReady = playbackCaptureReady,
                    onPlaybackCapture = ::togglePlaybackCapture,
                    onTaskSummaryClick = { task?.let { detailsTask = it } }
                )
                if (recoveryPrompt) LegacyTaskRecoveryDialog(recoveryViewModel.session != null,
                    onDismiss = { recoveryPrompt = false },
                    onBegin = { recoveryPrompt = false; requestRecovery(resume = false) },
                    onResume = { recoveryPrompt = false; requestRecovery(resume = true) })
                editViewModel.candidate?.let { candidate ->
                    EditScheduleDialog(candidate, editViewModel.saving, editViewModel.error,
                        onDismiss = { editViewModel.dismiss() },
                        onDelete = {
                            if (candidate.id == task?.id && allowed(ClickTaskAction.DELETE)) {
                                editViewModel.dismiss()
                                mutateTask { controller.delete(candidate.id) }
                            }
                        },
                        onSave = { hour, minute, days ->
                            if (requireReady()) editViewModel.save(controller, hour, minute, days)
                        })
                }
                trialCandidate?.let { candidate ->
                    GlassDialog(
                        onDismissRequest = { trialCandidate = null },
                    ) {
                        GlassDialogHeader(R.drawable.ic_task_play, "试运行保存的点击")
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val mode = if (candidate.screenshotRefs.isEmpty()) "旧任务按录制间隔点击。"
                                else "每步会截屏核对页面，匹配后点击，超时停止。"
                            Text(
                                text = "会真实点击 ${candidate.points.size} 个位置。$mode",
                                style = MaterialTheme.typography.bodyLarge,
                                color = GlassPalette.Ink
                            )
                            Text(
                                text = "确认后有 5 秒切回目标页面，可随时用悬浮按钮停止并停用任务。试运行不消耗当天的定时次数。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GlassPalette.InkSecondary
                            )
                        }
                        GlassActionButton(
                            text = "开始 5 秒倒计时",
                            icon = R.drawable.ic_task_play,
                            onClick = {
                                trialCandidate = null
                                if (!requireReady()) return@GlassActionButton
                                if (!ClickExecutionSession.startTrial(this@MainActivity, candidate)) {
                                    refreshGate()
                                    if (permissionsReady)
                                        Toast.makeText(this@MainActivity, "无法开始试运行，请查看执行状态", Toast.LENGTH_LONG).show()
                                }
                            },
                            style = GlassButtonStyle.Primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GlassTextButton(
                            text = "取消",
                            onClick = { trialCandidate = null },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        mutateTask { (application as AutoclickApp).awaitStartup() }
        handleConfigureIntent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleConfigureIntent()
    }

    private fun handleConfigureIntent() {
        if (intent.getBooleanExtra(AccessibilityCoreService.CONFIGURE_CLICKS, false) && requireReady()) {
            intent.removeExtra(AccessibilityCoreService.CONFIGURE_CLICKS)
            onPointLongClick()
        }
    }

    private fun refreshTask() {
        if (!::store.isInitialized) return
        try {
            val current = store.load()
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R &&
                (task?.id != current?.id && task != null || task?.enabled == true && current?.enabled != true)) {
                MediaProjectionCaptureService.stopPlayback(this)
            }
            val record = store.lastExecutionResult()
            if (current?.id != task?.id) presentation = ClickTaskPresentation("正在读取任务状态")
            task = current
            storageUnconfirmed = false
            val timestamp = record?.recordedAt ?: 0L
            val message = record?.message.orEmpty()
            outcome = message + if (timestamp > 0) "\n${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))}" else ""
            if (::recoveryViewModel.isInitialized) recoveryViewModel.onTaskChanged(current)
        } catch (failure: RecoveryStorageException) {
            storageUnconfirmed = true
            presentation = presentation.copy(title = "保存状态未确认", detail = "原任务与恢复记录已保留，请稍候重试", editingBlocked = true)
        }
    }

    private fun togglePlaybackCapture() {
        val id = task?.id ?: return
        if (MediaProjectionCaptureService.readyForPlayback(id)) {
            MediaProjectionCaptureService.stop(this)
        } else if (MediaProjectionCaptureService.isActive()) {
            Toast.makeText(this, "请先结束当前录制", Toast.LENGTH_SHORT).show()
        } else if (allowed(ClickTaskAction.TRIAL)) {
            pendingPlaybackId = id
            val manager = getSystemService(android.media.projection.MediaProjectionManager::class.java)
            playbackPermissionLauncher.launch(manager.createScreenCaptureIntent())
        }
    }

    private fun showRecording(reset: Boolean) {
        if (!requireReady()) return
        if (storageUnconfirmed || busy || editViewModel.saving || recoveryViewModel.busy || presentation.editingBlocked) return
        if (task?.protection == null && task != null || recoveryViewModel.session != null) {
            if (reset || recoveryViewModel.session == null) recoveryPrompt = true
            else requestRecovery(resume = true)
            return
        }
        val service = AccessibilityCoreService.accessibilityCoreService
        if (service == null) {
            refreshGate()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && playbackCaptureReady) {
            Toast.makeText(this, "请先关闭执行截屏", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R && !MediaProjectionCaptureService.isActive()) {
            pendingRecordingReset = reset
            val manager = getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
            screenshotPermissionLauncher.launch(manager.createScreenCaptureIntent())
            return
        }
        (application as AutoclickApp).attachRecording(service)
        if (!reset && service.getRecordedSnapshot().sessionId != null) {
            Toast.makeText(this, "这是恢复录制草稿，请进入恢复，或清空后开始新录制", Toast.LENGTH_LONG).show()
            return
        }
        service.enableProtectedRecording()
        if (reset) {
            val oldRefs = service.getRecordedSnapshot().screenshotRefs
                .filterNot { ref -> task?.screenshotRefs?.contains(ref) == true }
            service.startRecording()
            if (oldRefs.isNotEmpty()) lifecycleScope.launch(Dispatchers.IO) { screenshotRepository.delete(oldRefs) }
        }
        ViewModelMain.isShowFloatWindow.value = true
    }

    private fun allowed(action: ClickTaskAction): Boolean = requireReady() && !storageUnconfirmed &&
        taskActionState(task, action, busy || editViewModel.saving || recoveryViewModel.busy,
            ClickExecutionSession.state.value.active || presentation.editingBlocked,
            connected = true, recordingRecovery = recoveryViewModel.session != null).enabled

    private fun requestRecovery(resume: Boolean) {
        refreshTask()
        if (!allowed(ClickTaskAction.RECOVER)) return
        val source = task ?: return
        if (resume) recoveryViewModel.resume(source) else recoveryViewModel.begin(source)
    }

    private fun mutateTask(action: suspend () -> Unit) {
        busy = true
        lifecycleScope.launch {
            try {
                action()
                refreshTask()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Toast.makeText(this@MainActivity, "操作失败：${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }

    override fun onPointLongClick() {
        if (!requireReady()) return
        val service = AccessibilityCoreService.accessibilityCoreService ?: return
        val binding = DataBindingUtil.inflate<LayoutConfirmBinding>(LayoutInflater.from(this), R.layout.layout_confirm, null, false)
        binding.closePanel.visibility = android.view.View.VISIBLE
        val session = recoveryViewModel.session
        binding.configureScheduleEditor(session?.hour ?: task?.hour ?: binding.timePicker.hour,
            session?.minute ?: task?.minute ?: binding.timePicker.minute,
            session?.days ?: task?.days ?: emptySet()) { selection ->
            if (session != null) recoveryViewModel.updateTime(selection.hour, selection.minute, selection.days)
        }
        val handler = ConfirmEventHandler(binding, lifecycleScope, controller, ::requireReady, recoveryViewModel)
        binding.confirm.setOnClickListener(handler::onConfirmClick)
        binding.cancel.setOnClickListener(handler::onDismissClick)
        binding.closePanel.setOnClickListener(handler::onDismissClick)
        confirmBinding = binding
        updateRecoveryPanel()
        service.setFloatCustomView(binding.root, scheduleEditorWidthPixels(resources))
        ViewModelMain.isShowCustomFloatWindow.value = true
    }

    private fun updateRecoveryPanel() {
        val binding = confirmBinding ?: return
        if (recoveryViewModel.session == null) return
        binding.dialogTitle.text = "恢复旧版任务"
        binding.dialogMessage.visibility = android.view.View.VISIBLE
        binding.dialogMessage.text = "确定后替换旧任务，保持停用。"
        binding.showScheduleError(recoveryViewModel.error)
        binding.setScheduleBusy(recoveryViewModel.busy, saveAllowed = !storageUnconfirmed)
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        gateViewModel.gate.settingsReturned()
        refreshTask()
        refreshGate()
        AccessibilityCoreService.accessibilityCoreService?.let { (application as AutoclickApp).attachRecording(it) }
        pointCount = AccessibilityCoreService.accessibilityCoreService?.getRecordedClickPoints()?.size ?: ClickSequenceStore(this).load().size
    }

    override fun onPause() {
        foreground = false
        super.onPause()
    }

    private fun refreshGate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            playbackCaptureReady = task?.let { MediaProjectionCaptureService.readyForPlayback(it.id) } == true
        }
        val checked = AppPermissions.read(this)
        permissions = checked
        gatePhase = gateViewModel.gate.update(checked.service, SystemClock.elapsedRealtime())
        if (!permissionsReady) {
            MediaProjectionCaptureService.stop(this)
            recoveryPrompt = false
            if (ViewModelMain.isShowFloatWindow.value == true) ViewModelMain.isShowFloatWindow.value = false
            if (ViewModelMain.isShowCustomFloatWindow.value == true) ViewModelMain.isShowCustomFloatWindow.value = false
        }
    }

    private fun requireReady(): Boolean {
        refreshGate()
        return permissionsReady
    }

    private fun openTimingSettings() {
        openPermissionSettings(exactTimingSettingsIntent(this), "闹钟和提醒")
    }

    private fun openOverlaySettings() {
        openPermissionSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", packageName, null)), "悬浮窗")
    }

    private fun openAccessibilitySettings() {
        gateViewModel.gate.settingsOpened()
        gatePhase = AccessibilityGatePhase.CHECKING
        if (!openPermissionSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "无障碍服务")) {
            gateViewModel.gate.settingsReturned()
            refreshGate()
        }
    }

    private fun openPermissionSettings(intent: Intent, permission: String): Boolean = try {
        startActivity(intent)
        true
    } catch (error: Exception) {
        Logger.e("MainActivity", "Cannot open permission settings", error)
        Toast.makeText(this, "请在系统设置中为 AutoClick 开启${permission}", Toast.LENGTH_LONG).show()
        false
    }

    override fun onDestroy() {
        confirmBinding?.apply {
            timePicker.setOnTimeChangedListener(null)
            weekdaysPicker.setOnWeekdaysChangeListener(null)
            confirm.setOnClickListener(null)
            cancel.setOnClickListener(null)
            closePanel.setOnClickListener(null)
        }
        confirmBinding = null
        store.stopObserving(preferenceListener)
        if (AccessibilityCoreService.onPointLongClickListener === this) {
            if (ViewModelMain.isShowCustomFloatWindow.value == true) {
                ViewModelMain.isShowCustomFloatWindow.value = false
                ViewModelMain.isShowFloatWindow.value = permissionsReady && !recoveryViewModel.saving
            }
            AccessibilityCoreService.onPointLongClickListener = null
        }
        super.onDestroy()
    }
}
