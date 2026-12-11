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
import android.os.SystemClock
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.OverlayStyle
import com.example.data.preferences.SettingsRepository
import com.example.engine.ScreenTranslationCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ScreenTranslatorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var overlayController: OverlayHudController? = null
    private var observerJob: Job? = null
    private var settingsJob: Job? = null

    private var captureWidth = 1080
    private var captureHeight = 2400
    private var screenDensityDpi = 420
    private var lastFrameTimestampMs = 0L

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopProjectionAndService()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0 && (width != captureWidth || height != captureHeight)) {
                captureWidth = width
                captureHeight = height
                recreateImageReaderAndResizeDisplay(width, height)
                ScreenTranslationCoordinator.onCaptureResized(width, height)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val settingsRepo = SettingsRepository(applicationContext)
        settingsJob = serviceScope.launch {
            settingsRepo.settingsFlow.collect { latest ->
                ScreenTranslationCoordinator.updateSettings(latest)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProjectionAndService()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                val nextPaused = !ScreenTranslationCoordinator.sessionState.value.isPaused
                ScreenTranslationCoordinator.setPaused(nextPaused)
                updateNotification(nextPaused)
                return START_STICKY
            }
            ACTION_SCAN_NOW -> {
                ScreenTranslationCoordinator.requestForceScan()
                lastFrameTimestampMs = 0L
                return START_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenTranslationCoordinator.onServiceError("لم يتم منح إذن مشاركة الشاشة")
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundProjection(resultCode, resultData)
            }
        }
        return START_STICKY
    }

    private fun startForegroundProjection(resultCode: Int, resultData: Intent) {
        val notification = buildNotification(isPaused = false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val metrics = resources.displayMetrics
        screenDensityDpi = metrics.densityDpi
        val windowMetricsBounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            wm.maximumWindowMetrics.bounds
        } else {
            null
        }
        captureWidth = (windowMetricsBounds?.width() ?: metrics.widthPixels).coerceAtLeast(360)
        captureHeight = (windowMetricsBounds?.height() ?: metrics.heightPixels).coerceAtLeast(640)

        val mpManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mpManager.getMediaProjection(resultCode, resultData)
        if (projection == null) {
            ScreenTranslationCoordinator.onServiceError("تعذر بدء جلسة مشاركة الشاشة")
            stopSelf()
            return
        }

        mediaProjection = projection
        captureThread = HandlerThread("TurjumanCaptureThread").apply { start() }
        captureHandler = Handler(captureThread!!.looper)

        // Mandatory on Android 14+: register callback BEFORE createVirtualDisplay
        projection.registerCallback(projectionCallback, captureHandler)

        setupImageReader(captureWidth, captureHeight)
        virtualDisplay = projection.createVirtualDisplay(
            "TurjumanScreenCapture",
            captureWidth,
            captureHeight,
            screenDensityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            imageReader!!.surface,
            null,
            captureHandler
        )

        setupOverlayController()
        ScreenTranslationCoordinator.onServiceStarted(captureWidth, captureHeight)
    }

    private fun setupImageReader(width: Int, height: Int) {
        imageReader?.close()
        imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2).apply {
            setOnImageAvailableListener({ reader ->
                val now = SystemClock.elapsedRealtime()
                val interval = ScreenTranslationCoordinator.settings.value.scanIntervalMs
                val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
                try {
                    if (now - lastFrameTimestampMs < interval) {
                        return@setOnImageAvailableListener
                    }
                    lastFrameTimestampMs = now
                    val bitmap = imageToBitmap(image, width, height) ?: return@setOnImageAvailableListener
                    ScreenTranslationCoordinator.onNewScreenFrame(bitmap)
                } finally {
                    image.close()
                }
            }, captureHandler)
        }
    }

    private fun recreateImageReaderAndResizeDisplay(width: Int, height: Int) {
        setupImageReader(width, height)
        virtualDisplay?.resize(width, height, screenDensityDpi)
        virtualDisplay?.surface = imageReader?.surface
    }

    private fun imageToBitmap(image: android.media.Image, width: Int, height: Int): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * width
        val fullWidth = width + rowPadding / pixelStride

        val rawBitmap = Bitmap.createBitmap(fullWidth, height, Bitmap.Config.ARGB_8888)
        rawBitmap.copyPixelsFromBuffer(buffer)
        return if (fullWidth != width) {
            val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, width, height)
            rawBitmap.recycle()
            cropped
        } else {
            rawBitmap
        }
    }

    private fun setupOverlayController() {
        val repo = SettingsRepository(applicationContext)
        overlayController?.detach()
        overlayController = OverlayHudController(
            context = this,
            onTogglePause = {
                val next = !ScreenTranslationCoordinator.sessionState.value.isPaused
                ScreenTranslationCoordinator.setPaused(next)
                updateNotification(next)
            },
            onForceScan = {
                lastFrameTimestampMs = 0L
                ScreenTranslationCoordinator.requestForceScan()
            },
            onToggleStyle = {
                val current = ScreenTranslationCoordinator.settings.value
                val nextStyle = if (current.overlayStyle == OverlayStyle.IN_PLACE_BADGES) {
                    OverlayStyle.FLOATING_DOCK
                } else {
                    OverlayStyle.IN_PLACE_BADGES
                }
                serviceScope.launch { repo.updateOverlayStyle(nextStyle) }
            },
            onStopService = {
                stopProjectionAndService()
            }
        ).also { it.attach() }

        observerJob?.cancel()
        observerJob = serviceScope.launch {
            combine(
                ScreenTranslationCoordinator.sessionState,
                ScreenTranslationCoordinator.settings
            ) { state, settings ->
                state to settings
            }.collect { (state, settings) ->
                overlayController?.render(state, settings)
            }
        }
    }

    private fun stopProjectionAndService() {
        observerJob?.cancel()
        overlayController?.detach()
        overlayController = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { imageReader?.close() }
        imageReader = null

        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null

        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null

        ScreenTranslationCoordinator.onServiceStopped()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        observerJob?.cancel()
        settingsJob?.cancel()
        overlayController?.detach()
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        runCatching { captureThread?.quitSafely() }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun updateNotification(isPaused: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(isPaused))
    }

    private fun buildNotification(isPaused: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseIntent = Intent(this, ScreenTranslatorService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val pausePending = PendingIntent.getService(
            this,
            1,
            pauseIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenTranslatorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(
                if (isPaused) "متوقف مؤقتاً — اضغط استئناف للمتابعة"
                else getString(R.string.notification_body)
            )
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                getString(if (isPaused) R.string.action_resume_service else R.string.action_pause_service),
                pausePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.action_stop_service),
                stopPending
            )
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_SCREEN_TRANSLATOR"
        const val ACTION_STOP = "com.example.action.STOP_SCREEN_TRANSLATOR"
        const val ACTION_TOGGLE_PAUSE = "com.example.action.TOGGLE_PAUSE"
        const val ACTION_SCAN_NOW = "com.example.action.SCAN_NOW"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val CHANNEL_ID = "turjuman_live_screen_channel"
        private const val NOTIFICATION_ID = 4041

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenTranslatorService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenTranslatorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, ScreenTranslatorService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            context.startService(intent)
        }

        fun scanNow(context: Context) {
            val intent = Intent(context, ScreenTranslatorService::class.java).apply {
                action = ACTION_SCAN_NOW
            }
            context.startService(intent)
        }
    }
}
