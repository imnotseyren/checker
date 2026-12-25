package com.imnotseyren.checker

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/**
 * CHECKER practice build.
 *
 * This first milestone accepts a saved chess puzzle/position image.
 * It deliberately does not capture another app's live screen or float
 * move recommendations over an active game.
 */
class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var move: TextView
    private lateinit var preview: ImageView

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        preview.setImageURI(uri)
        preview.visibility = View.VISIBLE
        status.text = "Practice image selected"
        move.text = "—"
        // AI provider integration is intentionally pending provider selection.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 36, 28, 28)
        }

        val title = TextView(this).apply {
            text = "♟  CHECKER"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        status = TextView(this).apply {
            text = "CHESS PRACTICE"
            textSize = 13f
            setPadding(0, 24, 0, 18)
        }
        root.addView(status)

        preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
        }
        root.addView(preview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        move = TextView(this).apply {
            text = "—"
            textSize = 38f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 22, 0, 22)
        }
        root.addView(move)

        val choose = Button(this).apply {
            text = "Choose practice position"
            setOnClickListener { imagePicker.launch("image/*") }
        }
        root.addView(choose)

        val note = TextView(this).apply {
            text = "Select a saved puzzle or practice-board image. AI analysis will be connected after an AI provider is selected."
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 0)
        }
        root.addView(note)

        setContentView(root)
    }
}
