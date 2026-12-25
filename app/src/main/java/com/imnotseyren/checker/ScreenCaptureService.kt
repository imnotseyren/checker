package com.imnotseyren.checker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.PixelFormat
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
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        const val EXTRA_SIDE_TO_MOVE = "side_to_move"
        const val ACTION_CAPTURE_FRAME = "com.imnotseyren.checker.CAPTURE_FRAME"
        const val ACTION_SHOW_MOVE = "com.imnotseyren.checker.SHOW_MOVE"
        const val EXTRA_MOVE = "move_text"
        private const val CHANNEL_ID = "checker_capture"
        private const val NOTIFICATION_ID = 410
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var worker: Handler? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val frameLock = Any()
    private var latestFrame: Bitmap? = null
    private var lastFrameAt = 0L
    @Volatile private var analyzing = false
    private var captureReceiverRegistered = false

    private val captureReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_CAPTURE_FRAME) return
            val side = intent.getStringExtra(EXTRA_SIDE_TO_MOVE) ?: "White"
            analyzeLatestFrame(side)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        workerThread = HandlerThread("checker-screen-reader").also { it.start() }
        worker = Handler(workerThread!!.looper)
        val filter = IntentFilter(ACTION_CAPTURE_FRAME)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(captureReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(captureReceiver, filter)
        }
        captureReceiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        @Suppress("DEPRECATION")
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        startCaptureForeground()
        if (resultCode == 0 || resultData == null) {
            publishMove("Capture permission required")
            stopSelf()
            return START_NOT_STICKY
        }


        getSharedPreferences("checker_settings", MODE_PRIVATE).edit()
            .putBoolean("capture_active", true).apply()
        startProjection(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun startCaptureForeground() {
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("CHECKER screen capture active")
            .setContentText("Tap the pawn widget to analyze a practice position.")
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "CHECKER screen analysis",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notice while screen analysis is enabled."
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun startProjection(resultCode: Int, resultData: Intent) {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)

            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)

            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                val now = SystemClock.elapsedRealtime()
                if (now - lastFrameAt < 450L) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                val bitmap = imageToBitmap(image)
                image.close()
                if (bitmap != null) {
                    synchronized(frameLock) {
                        latestFrame?.recycle()
                        latestFrame = bitmap
                        lastFrameAt = now
                    }
                }
            }, worker)

            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSelf()
                }
            }, worker)

            virtualDisplay = projection?.createVirtualDisplay(
                "checker-screen",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                worker
            )
            check(virtualDisplay != null) { "Android could not create the screen display." }
        } catch (error: Exception) {
            publishMove("Capture unavailable")
            getSharedPreferences("checker_settings", MODE_PRIVATE).edit()
                .putBoolean("capture_active", false).apply()
            stopSelf()
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? = try {
        val plane = image.planes[0]
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * image.width
        val paddedWidth = image.width + rowPadding / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        padded.copyPixelsFromBuffer(plane.buffer)
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        if (cropped !== padded) padded.recycle()
        cropped
    } catch (_: Exception) {
        null
    }

    private fun analyzeLatestFrame(side: String) {
        if (analyzing) return
        val snapshot = synchronized(frameLock) {
            latestFrame?.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (snapshot == null) {
            publishMove("Wait for screen")
            return
        }

        analyzing = true
        publishMove("…")
        scope.launch {
            try {
                val bytes = ByteArrayOutputStream().use { output ->
                    snapshot.compress(Bitmap.CompressFormat.JPEG, 82, output)
                    output.toByteArray()
                }
                snapshot.recycle()
                val move = GeminiChessAnalyzer.bestMoveForImage(this@ScreenCaptureService, bytes, side)
                publishMove(move)
            } catch (error: Exception) {
                publishMove("Try again")
            } finally {
                analyzing = false
            }
        }
    }

    private fun publishMove(move: String) {
        sendBroadcast(
            Intent(ACTION_SHOW_MOVE)
                .setPackage(packageName)
                .putExtra(EXTRA_MOVE, move)
        )
    }

    override fun onDestroy() {
        synchronized(frameLock) {
            latestFrame?.recycle()
            latestFrame = null
        }
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        projection?.stop()
        projection = null
        workerThread?.quitSafely()
        workerThread = null
        scope.cancel()
        if (captureReceiverRegistered) {
            unregisterReceiver(captureReceiver)
            captureReceiverRegistered = false
        }
        getSharedPreferences("checker_settings", MODE_PRIVATE).edit()
            .putBoolean("capture_active", false).apply()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
