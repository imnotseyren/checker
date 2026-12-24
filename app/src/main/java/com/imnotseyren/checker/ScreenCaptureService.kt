package com.imnotseyren.checker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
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

class ScreenCaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val CHANNEL_ID = "screen_capture"
        private const val NOTIFICATION_ID = 41
        private const val CAPTURE_TIMEOUT_MS = 7000L
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var workerThread: HandlerThread? = null
    private var worker: Handler? = null
    private var finished = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        workerThread = HandlerThread("check-screen-capture").also { it.start() }
        worker = Handler(workerThread!!.looper)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        @Suppress("DEPRECATION")
        val resultData = if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode == 0 || resultData == null) {
            sendFailure("Android did not provide screen-capture permission.")
            stopSelf()
            return START_NOT_STICKY
        }

        startCaptureForeground()
        beginCapture(resultCode, resultData)
        return START_NOT_STICKY
    }

    private fun startCaptureForeground() {
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("check is capturing one frame")
                .setContentText("Preparing your requested practice screenshot")
                .setOngoing(true)
                .build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentTitle("check is capturing one frame")
                .setContentText("Preparing captured screenshot")
                .build()
        }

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
                "Screen capture",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Visible notice while check reads one user-requested screen frame."
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun beginCapture(resultCode: Int, resultData: Intent) {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)

            val width = metrics.widthPixels.coerceAtLeast(1)
            val height = metrics.heightPixels.coerceAtLeast(1)
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
            projection?.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopSelf()
                }
            }, worker!!)

            // Register the listener before creating the virtual display so its first frame
            // cannot be lost while the consent activity is transitioning away.
            var acceptFrames = false
            imageReader?.setOnImageAvailableListener({ reader ->
                val image = reader.acquireLatestImage() ?: return@setOnImageAvailableListener
                if (finished || !acceptFrames) {
                    image.close()
                    return@setOnImageAvailableListener
                }
                val bitmap = imageToBitmap(image)
                image.close()
                if (bitmap == null) {
                    finishWithError("The screen frame could not be decoded. Try again.")
                } else {
                    prepareScreenshot(bitmap)
                }
            }, worker)

            virtualDisplay = projection?.createVirtualDisplay(
                "check-one-shot-capture",
                width,
                height,
                metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                imageReader?.surface,
                null,
                worker
            )

            // Give Android time to return to the previously visible app before accepting a frame.
            worker?.postDelayed({ acceptFrames = true }, 900L)
            worker?.postDelayed({
                if (!finished) finishWithError("Screen capture timed out. Please try again.")
            }, CAPTURE_TIMEOUT_MS)
        } catch (_: SecurityException) {
            finishWithError("Android denied screen capture. Tap the widget and approve the system prompt.")
        } catch (_: Exception) {
            finishWithError("Could not start screen capture on this device.")
        }
    }

    private fun imageToBitmap(image: Image): Bitmap? {
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val paddedWidth = image.width + rowPadding / pixelStride
            val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            padded.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
            if (cropped !== padded) padded.recycle()
            cropped
        } catch (_: Exception) {
            null
        }
    }

    private fun prepareScreenshot(bitmap: Bitmap) {
        try {
            // Send the captured screenshot itself. The vision model performs OCR,
            // layout understanding, question detection, and choice extraction.
            val imageBytes = ByteArrayOutputStream().use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)
                output.toByteArray()
            }
            bitmap.recycle()
            if (imageBytes.isEmpty()) {
                finishWithError("The screen image could not be encoded. Please try again.")
                return
            }
            // Keep image bytes out of the broadcast Intent. Large Base64 extras can
            // exceed Android's Binder transaction limit on high-resolution screens.
            cacheDir.listFiles()
                ?.filter { it.name.startsWith("check_capture_") && it.name.endsWith(".jpg") }
                ?.forEach { it.delete() }
            val imageFile = File(cacheDir, "check_capture_" + System.currentTimeMillis() + ".jpg")
            FileOutputStream(imageFile).use { it.write(imageBytes) }
            if (!finished) {
                finished = true
                val result = Intent(MainActivity.ACTION_OCR_RESULT)
                    .setPackage(packageName)
                    .putExtra(MainActivity.EXTRA_SCREEN_IMAGE_PATH, imageFile.absolutePath)
                sendBroadcast(result)
                stopSelf()
            }
        } catch (_: Exception) {
            if (!bitmap.isRecycled) bitmap.recycle()
            finishWithError("Could not prepare the screen image for AI analysis.")
        }
    }

    private fun sendFailure(message: String) {
        val result = Intent(MainActivity.ACTION_OCR_RESULT)
            .setPackage(packageName)
            .putExtra(MainActivity.EXTRA_OCR_ERROR, message)
        sendBroadcast(result)
    }

    private fun finishWithError(message: String) {
        if (finished) return
        finished = true
        sendFailure(message)
        stopSelf()
    }

    override fun onDestroy() {
        finished = true
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        projection?.stop()
        projection = null
        workerThread?.quitSafely()
        workerThread = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
