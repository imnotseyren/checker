package com.imnotseyren.checker

import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.text.InputType
import android.widget.EditText
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private var sideToMove = "White"

    private val projectionConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            startCaptureSession(result.resultCode, data)
        } else {
            status.text = "Screen-capture permission was not granted."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sideToMove = getSharedPreferences("checker_settings", MODE_PRIVATE)
            .getString("side_to_move", "White") ?: "White"
        buildSetupScreen()
    }

    override fun onResume() {
        super.onResume()
        if (::status.isInitialized && !Settings.canDrawOverlays(this)) {
            status.text = "Allow CHECKER to display over other apps, then return here."
        } else if (::status.isInitialized &&
            getSharedPreferences("checker_settings", MODE_PRIVATE)
                .getBoolean("capture_active", false)) {
            status.text = "Capture session active. The pawn widget is ready."
        }
    }

    private fun buildSetupScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 32, 24, 24)
        }

        root.addView(TextView(this).apply {
            text = "♟  CHECKER"
            textSize = 28f
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
        })

        root.addView(TextView(this).apply {
            text = "Floating chess-position analysis"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 24)
        })

        root.addView(TextView(this).apply {
            text = "GEMINI API KEY"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 4)
        })

        val apiKeyField = EditText(this).apply {
            hint = if (GeminiKeyStore.hasKey(this@MainActivity)) {
                "Gemini key saved securely on this device"
            } else {
                "Paste your Gemini API key"
            }
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        root.addView(apiKeyField, fullWidthParams())

        val saveKey = Button(this).apply {
            text = "Save Gemini key"
            setOnClickListener {
                try {
                    GeminiKeyStore.save(this@MainActivity, apiKeyField.text.toString().trim())
                    apiKeyField.text.clear()
                    apiKeyField.hint = "Gemini key saved securely on this device"
                    status.text = "Gemini key saved on this device."
                } catch (error: Exception) {
                    status.text = error.message ?: "Could not save the Gemini key."
                }
            }
        }
        root.addView(saveKey, fullWidthParams())

        val clearKey = Button(this).apply {
            text = "Clear saved key"
            setOnClickListener {
                try {
                    GeminiKeyStore.clear(this@MainActivity)
                    apiKeyField.hint = "Paste your Gemini API key"
                    status.text = "Saved Gemini key cleared."
                } catch (_: Exception) {
                    status.text = "Could not clear the saved key."
                }
            }
        }
        root.addView(clearKey, fullWidthParams())

        root.addView(TextView(this).apply {
            text = "SIDE YOU ARE PLAYING"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 0)
        })

        val sideRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val white = Button(this).apply { text = "White" }
        val black = Button(this).apply { text = "Black" }
        fun updateSideButtons() {
            white.isEnabled = sideToMove != "White"
            black.isEnabled = sideToMove != "Black"
        }
        white.setOnClickListener {
            sideToMove = "White"
            saveSide()
            updateSideButtons()
        }
        black.setOnClickListener {
            sideToMove = "Black"
            saveSide()
            updateSideButtons()
        }
        sideRow.addView(white)
        sideRow.addView(black)
        root.addView(sideRow)
        updateSideButtons()

        val enableOverlay = Button(this).apply {
            text = "Allow floating pawn"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    startWidget()
                    status.text = "Floating pawn permission is ready."
                }
            }
        }
        root.addView(enableOverlay, fullWidthParams())

        val start = Button(this).apply {
            text = "Start capture session"
            setOnClickListener { beginCaptureSetup() }
        }
        root.addView(start, fullWidthParams())

        val stop = Button(this).apply {
            text = "Stop CHECKER"
            setOnClickListener {
                stopService(Intent(this@MainActivity, ScreenCaptureService::class.java))
                stopService(Intent(this@MainActivity, FloatingWidgetService::class.java))
                getSharedPreferences("checker_settings", MODE_PRIVATE)
                    .edit().putBoolean("capture_active", false).apply()
                status.text = "CHECKER stopped."
            }
        }
        root.addView(stop, fullWidthParams())

        status = TextView(this).apply {
            text = "Allow the floating pawn, choose your side, then start a capture session."
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 0)
        }
        root.addView(status)

        root.addView(TextView(this).apply {
            text = "Your Gemini key is encrypted with Android Keystore on this device. Android requires screen-capture consent for each new capture session; one approval keeps it active while you use the pawn. Reopen CHECKER and press Stop CHECKER to end it."
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 0)
        })

        setContentView(root)
    }

    private fun fullWidthParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun saveSide() {
        getSharedPreferences("checker_settings", MODE_PRIVATE)
            .edit().putString("side_to_move", sideToMove).apply()
    }

    private fun beginCaptureSetup() {
        if (!GeminiKeyStore.hasKey(this)) {
            status.text = "Save your Gemini API key first."
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            status.text = "First allow CHECKER to display over other apps."
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }

        val active = getSharedPreferences("checker_settings", MODE_PRIVATE)
            .getBoolean("capture_active", false)
        if (active) {
            startWidget()
            status.text = "Capture session is already active. Return to your chessboard."
            moveTaskToBack(true)
            return
        }

        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionConsent.launch(manager.createScreenCaptureIntent())
    }

    private fun startCaptureSession(resultCode: Int, data: Intent) {
        saveSide()
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        try {
            ContextCompat.startForegroundService(this, serviceIntent)
            startWidget()
            status.text = "CHECKER is active. Return to your chessboard and tap ♟."
            moveTaskToBack(true)
        } catch (error: Exception) {
            status.text = error.message ?: "Could not start the capture session."
        }
    }

    private fun startWidget() {
        startService(Intent(this, FloatingWidgetService::class.java))
    }
}
