package com.imnotseyren.checker

import android.app.Service
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class FloatingWidgetService : Service() {
    private lateinit var windowManager: WindowManager
    private var widget: View? = null
    private var widgetParams: WindowManager.LayoutParams? = null
    private var answerBubble: View? = null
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

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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

    /** Small transparent hit area with a blue stick figure drawn directly on the screen. */
    private inner class StickFigureView(context: Context) : View(context) {
        private val blue = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF258BFF.toInt()
            strokeWidth = dp(3).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val headRadius = w * 0.13f
            val headY = h * 0.20f
            val shoulderY = h * 0.39f
            val hipY = h * 0.68f
            canvas.drawCircle(cx, headY, headRadius, blue)
            canvas.drawLine(cx, headY + headRadius, cx, hipY, blue)
            canvas.drawLine(cx, shoulderY, w * 0.18f, h * 0.57f, blue)
            canvas.drawLine(cx, shoulderY, w * 0.82f, h * 0.57f, blue)
            canvas.drawLine(cx, hipY, w * 0.23f, h * 0.94f, blue)
            canvas.drawLine(cx, hipY, w * 0.77f, h * 0.94f, blue)
        }
    }

    private fun showWidget() {
        if (widget != null) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val figure = StickFigureView(this).apply {
            contentDescription = "check floating practice helper. Tap to capture a practice screen."
            elevation = dp(8).toFloat()
        }

        val params = WindowManager.LayoutParams(
            dp(56),
            dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(8)
            y = dp(220)
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var dragged = false

        figure.setOnTouchListener { view, event ->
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
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) dragged = true
                    params.x = (startX - dx).coerceAtLeast(0)
                    params.y = (startY + dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        // Android's MediaProjection consent must be shown by the system.
                        // MainActivity immediately sends the user back to the underlying app
                        // after that one-time capture session is approved.
                        // Use a separate translucent activity alias for system capture consent.
                        // The normal check control-center screen is never brought to the foreground.
                        val launch = Intent().apply {
                            setClassName(packageName, "$packageName.CaptureActivity")
                            action = MainActivity.ACTION_CAPTURE_SCREEN
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                        }
                        startActivity(launch)
                    }
                    true
                }
                else -> false
            }
        }

        widget = figure
        widgetParams = params
        windowManager.addView(figure, params)
    }

    private fun showAnswerBubble(answer: String) {
        removeAnswerBubble()
        val anchor = widgetParams ?: return
        val letter = Regex("^\\s*([A-D])(?:[.): -]|$)", RegexOption.IGNORE_CASE)
            .find(answer)?.groupValues?.getOrNull(1)?.uppercase().orEmpty()
        val detail = if (letter.isNotBlank()) answer.substringAfter(". ", answer) else answer

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                setColor(0xF5222935.toInt())
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), 0xFF258BFF.toInt())
            }
            elevation = dp(12).toFloat()
            contentDescription = if (letter.isNotBlank()) "Practice result: option $letter" else "Practice result"
        }
        if (letter.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = letter
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF69B1FF.toInt())
                gravity = Gravity.CENTER
                setPadding(0, 0, dp(10), 0)
            })
        }
        card.addView(TextView(this).apply {
            text = detail
            textSize = 12f
            maxWidth = dp(190)
            maxLines = 3
            setTextColor(0xFFFFFFFF.toInt())
        })

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = anchor.x + dp(62)
            y = anchor.y + dp(8)
        }
        try {
            windowManager.addView(card, params)
            answerBubble = card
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (Settings.canDrawOverlays(this) && widget == null) showWidget()
        return START_STICKY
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
