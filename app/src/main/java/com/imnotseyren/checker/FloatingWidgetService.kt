package com.imnotseyren.checker

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import kotlin.math.abs

class FloatingWidgetService : Service() {
    private lateinit var windowManager: WindowManager
    private var pawnView: TextView? = null
    private var pawnParams: WindowManager.LayoutParams? = null
    private var resultBubble: TextView? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideResult = Runnable { removeResultBubble() }
    private var receiverRegistered = false

    private val moveReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ScreenCaptureService.ACTION_SHOW_MOVE) return
            val move = intent.getStringExtra(ScreenCaptureService.EXTRA_MOVE).orEmpty()
            if (move.isNotBlank()) showMove(move)
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val filter = IntentFilter(ScreenCaptureService.ACTION_SHOW_MOVE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(moveReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(moveReceiver, filter)
        }
        receiverRegistered = true
        if (Settings.canDrawOverlays(this)) showPawn()
    }

    private fun showPawn() {
        if (pawnView != null) return
        val pawn = TextView(this).apply {
            text = "♟"
            textSize = 30f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xEE202938.toInt())
                setStroke(dp(2), 0xFF70A9FF.toInt())
            }
            elevation = dp(8).toFloat()
            contentDescription = "CHECKER pawn. Tap to analyze the current chess position."
        }

        val params = WindowManager.LayoutParams(
            dp(58),
            dp(58),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(210)
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false

        pawn.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) dragged = true
                    params.x = (startX - dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) requestAnalysis()
                    true
                }
                else -> false
            }
        }

        pawnView = pawn
        pawnParams = params
        windowManager.addView(pawn, params)
    }

    private fun requestAnalysis() {
        val side = getSharedPreferences("checker_settings", MODE_PRIVATE)
            .getString("side_to_move", "White") ?: "White"
        val captureActive = getSharedPreferences("checker_settings", MODE_PRIVATE)
            .getBoolean("capture_active", false)
        if (!captureActive) {
            showMove("Start capture")
            return
        }
        showMove("…")
        sendBroadcast(
            Intent(ScreenCaptureService.ACTION_CAPTURE_FRAME)
                .setPackage(packageName)
                .putExtra(ScreenCaptureService.EXTRA_SIDE_TO_MOVE, side)
        )
    }

    private fun showMove(move: String) {
        removeResultBubble()
        val anchor = pawnParams ?: return
        val bubble = TextView(this).apply {
            text = move
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(dp(15), dp(9), dp(15), dp(9))
            background = GradientDrawable().apply {
                setColor(0xF0212733.toInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), 0xFF70A9FF.toInt())
            }
            elevation = dp(12).toFloat()
            contentDescription = "Recommended practice move: $move"
        }
        val bubbleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = anchor.x + dp(68)
            y = anchor.y + dp(8)
        }
        try {
            windowManager.addView(bubble, bubbleParams)
            resultBubble = bubble
            handler.removeCallbacks(hideResult)
            handler.postDelayed(hideResult, 3500L)
        } catch (_: Exception) {
            resultBubble = null
        }
    }

    private fun removeResultBubble() {
        handler.removeCallbacks(hideResult)
        resultBubble?.let {
            try { windowManager.removeView(it) } catch (_: Exception) { }
        }
        resultBubble = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Settings.canDrawOverlays(this) && pawnView == null) showPawn()
        return START_STICKY
    }

    override fun onDestroy() {
        removeResultBubble()
        pawnView?.let {
            try { windowManager.removeView(it) } catch (_: Exception) { }
        }
        pawnView = null
        pawnParams = null
        if (receiverRegistered) {
            unregisterReceiver(moveReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
