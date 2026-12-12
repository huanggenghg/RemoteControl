package com.lumostech.autoclick

import android.app.Application
import com.lumostech.accessibilitybase.utils.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.Deferred
import com.lumostech.accessibilitycore.AccessibilityCoreService
import com.lumostech.autoclick.screenshot.ClickRecordingCoordinator

class AutoclickApp : Application() {
    internal val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private lateinit var startup: Deferred<Unit>
    @Volatile private var recordingCoordinator: ClickRecordingCoordinator? = null
    internal suspend fun awaitStartup() { startup.await() }

    @Synchronized
    internal fun attachRecording(service: AccessibilityCoreService) {
        val coordinator = recordingCoordinator ?: ClickRecordingCoordinator(this, appScope).also {
            recordingCoordinator = it
        }
        service.setClickRecordingTransaction(coordinator)
    }

    override fun onCreate() {
        super.onCreate()
        Logger.isEnabled = BuildConfig.DEBUG
        Logger.tagPrefix = "Autoclick"
        startup = startupScope.async {
            try {
                ClickTaskController(this@AutoclickApp).reconcile()
            } catch (e: Exception) {
                Logger.e("AutoclickApp", "Schedule recovery failed", e)
            }
        }
    }
}
