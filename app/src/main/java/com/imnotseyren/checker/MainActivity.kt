package com.imnotseyren.checker

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.graphics.Typeface
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * CHECKER: Gemini-powered chess puzzle/practice analyzer.
 * Images are selected from saved offline practice positions.
 */
class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var move: TextView
    private lateinit var preview: ImageView
    private lateinit var analyzeButton: Button
    private var selectedImage: Uri? = null
    private var sideToMove = "White"

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedImage = uri
            preview.setImageURI(uri)
            preview.visibility = View.VISIBLE
            move.text = "—"
            status.text = "Practice position ready"
            analyzeButton.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
        }

        val title = TextView(this).apply {
            text = "♟  CHECKER"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(title)

        status = TextView(this).apply {
            text = "CHESS PRACTICE ANALYSIS"
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 12)
        }
        root.addView(status)

        val sideLabel = TextView(this).apply {
            text = "SIDE TO MOVE"
            textSize = 12f
            gravity = Gravity.CENTER
        }
        root.addView(sideLabel)

        val sideRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val whiteButton = Button(this).apply { text = "White" }
        val blackButton = Button(this).apply { text = "Black" }
        sideRow.addView(whiteButton)
        sideRow.addView(blackButton)
        root.addView(sideRow)

        fun refreshSideButtons() {
            whiteButton.isEnabled = sideToMove != "White"
            blackButton.isEnabled = sideToMove != "Black"
        }
        whiteButton.setOnClickListener {
            sideToMove = "White"
            refreshSideButtons()
            move.text = "—"
        }
        blackButton.setOnClickListener {
            sideToMove = "Black"
            refreshSideButtons()
            move.text = "—"
        }
        refreshSideButtons()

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
            textSize = 42f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
        }
        root.addView(move)

        val chooseButton = Button(this).apply {
            text = "Choose practice image"
            setOnClickListener { imagePicker.launch("image/*") }
        }
        root.addView(chooseButton)

        analyzeButton = Button(this).apply {
            text = "Analyze position"
            isEnabled = false
            setOnClickListener { analyzeSelectedPosition() }
        }
        root.addView(analyzeButton)

        val footer = TextView(this).apply {
            text = "For saved chess puzzles and offline practice positions."
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 0)
        }
        root.addView(footer)

        setContentView(root)
    }

    private fun analyzeSelectedPosition() {
        val uri = selectedImage ?: return
        analyzeButton.isEnabled = false
        move.text = "…"
        status.text = "Analyzing"

        lifecycleScope.launch {
            try {
                val bestMove = GeminiChessAnalyzer.bestPracticeMove(
                    this@MainActivity,
                    uri,
                    sideToMove
                )
                move.text = bestMove
                status.text = " "
            } catch (error: Exception) {
                move.text = "—"
                status.text = error.message ?: "Analysis failed. Try again."
            } finally {
                analyzeButton.isEnabled = selectedImage != null
            }
        }
    }
}
