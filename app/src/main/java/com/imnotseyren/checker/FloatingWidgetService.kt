package com.imnotseyren.checker

import android.app.Service
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.graphics.PixelFormat
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class FloatingWidgetService : Service() {
    private lateinit var windowManager: WindowManager
    private var widget: View? = null
    private var widgetParams: WindowManager.LayoutParams? = null
    private var answerBubble: TextView? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val dismissBubble = Runnable { removeAnswerBubble() }
    private var answerReceiverRegistered = false

    private val answerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != MainActivity.ACTION_SHOW_ANSWER) return
            val answer = intent.getStringExtra(MainActivity.EXTRA_ANSWER).orEmpty()
            if (answer.isNotBlank()) showAnswerBubble(answer)
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Settings.canDrawOverlays(this)) showWidget()
        val filter = IntentFilter(MainActivity.ACTION_SHOW_ANSWER)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(answerReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(answerReceiver, filter)
        }
        answerReceiverRegistered = true
    }

    private fun showWidget() {
        if (widget != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val bubble = TextView(this).apply {
            text = "C"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF263238.toInt())
            elevation = 12f
            contentDescription = "Open check practice assistant"
            setPadding(18, 12, 18, 12)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 220
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragged = false

        bubble.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 5 || abs(dy) > 5) dragged = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        val launch = Intent(this, MainActivity::class.java)
                            .setAction(MainActivity.ACTION_CAPTURE_SCREEN)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        startActivity(launch)
                    }
                    true
                }
                else -> false
            }
        }

        widget = bubble
        widgetParams = params
        windowManager.addView(bubble, params)
    }

    private fun showAnswerBubble(answer: String) {
        removeAnswerBubble()
        val anchor = widgetParams ?: return
        val bubble = TextView(this).apply {
            text = answer
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(16, 10, 16, 10)
            background = GradientDrawable().apply {
                setColor(0xEE263238.toInt())
                cornerRadius = 18f
            }
            elevation = 16f
            contentDescription = "Practice answer: $answer"
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = anchor.x
            y = anchor.y + 64
        }
        try {
            windowManager.addView(bubble, params)
            answerBubble = bubble
            mainHandler.removeCallbacks(dismissBubble)
            mainHandler.postDelayed(dismissBubble, 3000L)
        } catch (_: Exception) {
            answerBubble = null
        }
    }

    private fun removeAnswerBubble() {
        mainHandler.removeCallbacks(dismissBubble)
        answerBubble?.let {
            try { windowManager.removeView(it) } catch (_: Exception) { }
        }
        answerBubble = null
    }

    override fun onDestroy() {
        removeAnswerBubble()
        widget?.let {
            try { windowManager.removeView(it) } catch (_: Exception) { }
        }
        widget = null
        widgetParams = null
        if (answerReceiverRegistered) {
            unregisterReceiver(answerReceiver)
            answerReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
