package com.example.service

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.ScreenPulseApp
import com.example.data.live.LiveSessionManager
import com.example.data.model.CaptureStatus
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Foreground service hosting MediaProjection screen capture on Android 14/15+.
 *
 * Key Android 14/15+ rules followed here:
 * - Calls ServiceCompat.startForeground() with MEDIA_PROJECTION | DATA_SYNC BEFORE getMediaProjection().
 * - Registers MediaProjection.Callback BEFORE createVirtualDisplay().
 * - Handles Service.onTimeout() gracefully for Android 15+ dataSync rolling quotas.
 * - Throttles frames (default 1 FPS), respects Pause & Privacy Shield, and resizes/JPEG-compresses.
 */
class ScreenCaptureService : Service() {

    private lateinit var sessionManager: LiveSessionManager
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    @Volatile
    private var isPaused = false

    @Volatile
    private var lastFrameSentAtMs = 0L

    @Volatile
    private var isRunning = false

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system or user.")
            teardownCaptureAndStop()
        }
    }

    override fun onCreate() {
        super.onCreate()
        sessionManager = (application as ScreenPulseApp).container.liveSessionManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                // Mandatory: elevate to foreground BEFORE calling getMediaProjection().
                promoteToForeground(isPaused = false)

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    Log.w(TAG, "Missing valid MediaProjection consent result.")
                    teardownCaptureAndStop()
                    return START_NOT_STICKY
                }

                startCapture(resultCode, resultData)
            }

            ACTION_PAUSE -> {
                isPaused = true
                sessionManager.onCaptureStatusChanged(CaptureStatus.PAUSED)
                updateNotification(isPaused = true)
            }

            ACTION_RESUME -> {
                isPaused = false
                val nextStatus = if (sessionManager.settings.value.privacyShieldActive) {
                    CaptureStatus.PRIVACY_SHIELD
                } else {
                    CaptureStatus.CAPTURING
                }
                sessionManager.onCaptureStatusChanged(nextStatus)
                updateNotification(isPaused = false)
            }

            ACTION_TOGGLE_PRIVACY -> {
                sessionManager.togglePrivacyShield()
                updateNotification(isPaused = isPaused)
            }

            ACTION_STOP -> {
                teardownCaptureAndStop()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout triggered by OS (type=$fgsType). Stopping gracefully.")
        teardownCaptureAndStop()
    }

    override fun onDestroy() {
        releaseMediaProjectionResources()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun promoteToForeground(isPaused: Boolean) {
        val notification = buildNotification(isPaused)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        releaseMediaProjectionResources()
        isPaused = false
        isRunning = true

        val projectionManager = getSystemService(MediaProjectionManager::class.java)
        val projection = try {
            projectionManager.getMediaProjection(resultCode, data)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException obtaining MediaProjection", e)
            teardownCaptureAndStop()
            return
        }

        if (projection == null) {
            Log.e(TAG, "MediaProjection returned null.")
            teardownCaptureAndStop()
            return
        }

        mediaProjection = projection

        val thread = HandlerThread("ScreenPulseCapture").apply { start() }
        val handler = Handler(thread.looper)
        captureThread = thread
        captureHandler = handler

        // Mandatory on Android 14+: register callback BEFORE createVirtualDisplay().
        projection.registerCallback(projectionCallback, handler)

        val (displayWidth, displayHeight, densityDpi) = readCaptureDimensions()
        val reader = ImageReader.newInstance(displayWidth, displayHeight, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        reader.setOnImageAvailableListener({ r ->
            handleFrame(r)
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "ScreenPulseDisplay",
            displayWidth,
            displayHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )

        val status = if (sessionManager.settings.value.privacyShieldActive) {
            CaptureStatus.PRIVACY_SHIELD
        } else {
            CaptureStatus.CAPTURING
        }
        sessionManager.onCaptureStatusChanged(status)
        sessionManager.startSession()
    }

    private fun readCaptureDimensions(): Triple<Int, Int, Int> {
        val windowManager = getSystemService(WindowManager::class.java)
        val metrics = DisplayMetrics()
        val (rawWidth, rawHeight, dpi) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            val density = resources.displayMetrics.densityDpi
            Triple(bounds.width().coerceAtLeast(360), bounds.height().coerceAtLeast(640), density)
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            Triple(
                metrics.widthPixels.coerceAtLeast(360),
                metrics.heightPixels.coerceAtLeast(640),
                metrics.densityDpi
            )
        }

        // Capture directly at a moderate downscaled resolution to save memory and battery.
        val maxEdge = sessionManager.settings.value.maxFrameWidth.coerceIn(360, 1080)
        val scale = if (rawWidth > maxEdge) maxEdge.toFloat() / rawWidth.toFloat() else 1f
        val targetW = ((rawWidth * scale).roundToInt() / 2) * 2
        val targetH = ((rawHeight * scale).roundToInt() / 2) * 2
        return Triple(targetW.coerceAtLeast(240), targetH.coerceAtLeast(320), dpi)
    }

    private fun handleFrame(reader: ImageReader) {
        val image = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            Log.w(TAG, "Failed acquiring latest frame", e)
            null
        } ?: return

        try {
            if (!isRunning || isPaused) return

            val settings = sessionManager.settings.value
            if (settings.privacyShieldActive) {
                sessionManager.onCaptureStatusChanged(CaptureStatus.PRIVACY_SHIELD)
                return
            }

            val intervalMs = (1000f / settings.frameRateFps.coerceIn(0.5f, 3.0f)).toLong()
            val now = System.currentTimeMillis()
            if (now - lastFrameSentAtMs < intervalMs) {
                return
            }
            lastFrameSentAtMs = now

            val plane = image.planes.firstOrNull() ?: return
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width

            val rawBitmapWidth = image.width + rowPadding / pixelStride
            val paddedBitmap = Bitmap.createBitmap(
                rawBitmapWidth,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            paddedBitmap.copyPixelsFromBuffer(buffer)

            val croppedBitmap = if (rawBitmapWidth != image.width) {
                Bitmap.createBitmap(paddedBitmap, 0, 0, image.width, image.height).also {
                    paddedBitmap.recycle()
                }
            } else {
                paddedBitmap
            }

            val maxWidth = settings.maxFrameWidth.coerceIn(360, 1080)
            val resizedBitmap = if (croppedBitmap.width > maxWidth) {
                val ratio = maxWidth.toFloat() / croppedBitmap.width.toFloat()
                val newHeight = (croppedBitmap.height * ratio).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(croppedBitmap, maxWidth, newHeight, true).also {
                    if (it !== croppedBitmap) croppedBitmap.recycle()
                }
            } else {
                croppedBitmap
            }

            val thumb = Bitmap.createScaledBitmap(resizedBitmap, 16, 16, true)
            val lumGrid = IntArray(16 * 16)
            for (y in 0 until 16) {
                for (x in 0 until 16) {
                    val px = thumb.getPixel(x, y)
                    lumGrid[y * 16 + x] =
                        (Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000
                }
            }
            thumb.recycle()

            val outStream = ByteArrayOutputStream()
            resizedBitmap.compress(Bitmap.CompressFormat.JPEG, settings.jpegQuality, outStream)
            val jpegBytes = outStream.toByteArray()
            val finalW = resizedBitmap.width
            val finalH = resizedBitmap.height
            resizedBitmap.recycle()

            ScreenControlBridge.latestMediaProjectionFrame = CapturedFrame(
                jpegBytes = jpegBytes,
                width = finalW,
                height = finalH,
                luminanceGrid = lumGrid
            )
            sessionManager.onCompressedFrame(jpegBytes, finalW, finalH)
        } catch (e: Exception) {
            Log.e(TAG, "Frame processing failed", e)
        } finally {
            image.close()
        }
    }

    private fun releaseMediaProjectionResources() {
        isRunning = false
        try {
            imageReader?.setOnImageAvailableListener(null, null)
            virtualDisplay?.release()
            virtualDisplay = null
            imageReader?.close()
            imageReader = null
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
            mediaProjection = null
            captureThread?.quitSafely()
            captureThread = null
            captureHandler = null
            ScreenControlBridge.latestMediaProjectionFrame = null
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing MediaProjection resources", e)
        }
    }

    private fun teardownCaptureAndStop() {
        releaseMediaProjectionResources()
        sessionManager.onCaptureStatusChanged(CaptureStatus.OFF)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ScreenPulse Screen Sharing",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active indicator and quick controls while sharing your screen with ScreenPulse Live."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun updateNotification(isPaused: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(isPaused))
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, ScreenCaptureService::class.java).apply {
                action = if (isPaused) ACTION_RESUME else ACTION_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            102,
            stopIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val privacyActive = sessionManager.settings.value.privacyShieldActive
        val title = when {
            privacyActive -> "Privacy Shield active"
            isPaused -> "Screen sharing paused"
            else -> "Sharing screen with ScreenPulse Live"
        }
        val content = when {
            privacyActive -> "Frames are withheld until Privacy Shield is turned off."
            isPaused -> "Tap Resume to continue sending compressed frames."
            else -> "Sending throttled frames (${sessionManager.settings.value.frameRateFps} FPS)."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (isPaused) "Resume" else "Pause",
                pauseOrResumeIntent
            )
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "ScreenCaptureService"
        private const val CHANNEL_ID = "screenpulse_capture"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.example.action.CAPTURE_START"
        const val ACTION_PAUSE = "com.example.action.CAPTURE_PAUSE"
        const val ACTION_RESUME = "com.example.action.CAPTURE_RESUME"
        const val ACTION_TOGGLE_PRIVACY = "com.example.action.CAPTURE_TOGGLE_PRIVACY"
        const val ACTION_STOP = "com.example.action.CAPTURE_STOP"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        fun startIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, ScreenCaptureService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }

        fun pauseIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).apply { action = ACTION_PAUSE }

        fun resumeIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).apply { action = ACTION_RESUME }

        fun stopIntent(context: Context): Intent =
            Intent(context, ScreenCaptureService::class.java).apply { action = ACTION_STOP }
    }
}
