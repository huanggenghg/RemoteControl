package com.lumostech.autoclick.screenshot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.WindowManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Holds an explicitly authorized API 24–29 recording or one playback session. */
class MediaProjectionCaptureService : Service() {
    private var projection: MediaProjection? = null
    private var playbackTaskId: String? = null
    private var reader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var handlerThread: HandlerThread? = null
    @Volatile private var pendingCapture: CancellableContinuation<Bitmap>? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val resultData = projectionResultData(intent)
        if (resultCode == 0 || resultData == null) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        playbackTaskId = intent?.getStringExtra(EXTRA_PLAYBACK_TASK)
        startForegroundCompat()
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val activeProjection = runCatching { manager.getMediaProjection(resultCode, resultData) }.getOrNull()
        if (activeProjection == null) {
            ready.completeExceptionally(SecurityException("Screen capture permission was not granted"))
            stopSelf(startId)
            return START_NOT_STICKY
        }
        runCatching { startProjection(activeProjection) }.onFailure { failure ->
            ready.completeExceptionally(failure)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private fun startProjection(activeProjection: MediaProjection) {
        projection = activeProjection
        handlerThread = HandlerThread("autoclick-projection").apply { start() }
        val handler = Handler(handlerThread!!.looper)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader!!.setOnImageAvailableListener(::onImageAvailable, handler)
        activeProjection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                failPending(SecurityException("Screen capture permission was revoked"))
                clearProjection()
                stopSelf()
            }
        }, handler)
        virtualDisplay = activeProjection.createVirtualDisplay(
            "AutoClick screenshot", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler
        )
        if (virtualDisplay == null) {
            ready.completeExceptionally(IllegalStateException("Unable to start screen capture"))
            stopSelf()
        } else ready.complete(Unit)
    }

    private fun onImageAvailable(source: ImageReader) {
        val image = source.acquireLatestImage() ?: return
        val continuation = pendingCapture
        if (continuation == null || !continuation.isActive) {
            image.close()
            return
        }
        pendingCapture = null
        try {
            val bitmap = imageToBitmap(image)
            continuation.resume(bitmap) { _, frame, _ -> frame.recycle() }
        } catch (failure: Exception) {
            continuation.resumeWithException(failure)
        } finally {
            image.close()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes.firstOrNull() ?: throw IllegalStateException("No screenshot pixels")
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val paddedWidth = rowStride / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        val buffer: ByteBuffer = plane.buffer
        padded.copyPixelsFromBuffer(buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        if (cropped !== padded) padded.recycle()
        return cropped
    }

    private suspend fun captureFrame(): Bitmap = suspendCancellableCoroutine { continuation ->
        if (projection == null || reader == null) {
            continuation.resumeWithException(SecurityException("Screen capture permission is unavailable"))
            return@suspendCancellableCoroutine
        }
        val handler = handlerThread?.looper?.let { Handler(it) }
        if (handler == null) {
            continuation.resumeWithException(SecurityException("Screen capture service stopped"))
            return@suspendCancellableCoroutine
        }
        continuation.invokeOnCancellation { handler.post { if (pendingCapture === continuation) pendingCapture = null } }
        handler.post {
            if (!continuation.isActive) return@post
            if (pendingCapture != null) {
                continuation.resumeWithException(IllegalStateException("A screenshot is already being captured"))
                return@post
            }
            reader?.acquireLatestImage()?.close()
            pendingCapture = continuation
        }
    }

    private fun failPending(failure: Exception) {
        pendingCapture?.let { if (it.isActive) it.resumeWithException(failure) }
        pendingCapture = null
    }

    private fun clearProjection() {
        virtualDisplay?.release(); virtualDisplay = null
        reader?.close(); reader = null
        projection = null
        handlerThread?.quitSafely(); handlerThread = null
        if (instance === this) instance = null
    }

    @Suppress("DEPRECATION")
    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "AutoClick screen capture", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(this, CHANNEL_ID) else Notification.Builder(this)
        val title = if (playbackTaskId == null) "AutoClick 正在录制屏幕" else "AutoClick 已开启执行截屏"
        val notification = builder.setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(title).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        failPending(SecurityException("Screen capture service stopped"))
        projection?.stop()
        clearProjection()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    private fun projectionResultData(intent: Intent?): Intent? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        else intent?.getParcelableExtra(EXTRA_RESULT_DATA)

    companion object {
        private const val CHANNEL_ID = "autoclick_screenshot_capture"
        private const val NOTIFICATION_ID = 4207
        private const val EXTRA_RESULT_CODE = "projection_result_code"
        private const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val EXTRA_PLAYBACK_TASK = "playback_task"
        @Volatile private var ready = CompletableDeferred<Unit>()
        @Volatile private var instance: MediaProjectionCaptureService? = null

        fun start(context: Context, resultCode: Int, resultData: Intent, playbackTaskId: String? = null) {
            ready = CompletableDeferred()
            val serviceIntent = Intent(context, MediaProjectionCaptureService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode).putExtra(EXTRA_RESULT_DATA, resultData)
                .putExtra(EXTRA_PLAYBACK_TASK, playbackTaskId)
            ContextCompat.startForegroundService(context, serviceIntent)
        }

        suspend fun awaitReady() = withTimeout(8_000L) { ready.await() }

        fun isActive(): Boolean = instance?.projection != null

        fun readyForPlayback(taskId: String): Boolean = isActive() && instance?.playbackTaskId == taskId

        fun stopPlayback(context: Context) {
            if (instance?.playbackTaskId != null) stop(context)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MediaProjectionCaptureService::class.java))
        }

        suspend fun capture(): Bitmap {
            awaitReady()
            return checkNotNull(instance) { "Screen capture service is unavailable" }.captureFrame()
        }

    }
}
