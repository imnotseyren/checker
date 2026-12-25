package com.imnotseyren.checker

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.ScrollView
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {
    private lateinit var status: TextView
    private lateinit var keyField: EditText
    private lateinit var analyzeButton: Button
    private lateinit var imagePreview: ImageView
    private lateinit var progress: ProgressBar
    private lateinit var result: TextView
    private var selectedImage: Bitmap? = null

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) {
            status.text = "No image selected."
            return@registerForActivityResult
        }
        try {
            val decoded = decodeSelectedImage(uri)
            selectedImage?.recycle()
            selectedImage = decoded
            imagePreview.setImageBitmap(decoded)
            imagePreview.visibility = View.VISIBLE
            analyzeButton.isEnabled = true
            result.text = "Ready to analyze your saved practice position."
            status.text = "Image loaded. Check that the entire chessboard is visible."
        } catch (error: Exception) {
            status.text = error.message ?: "Could not load that image."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 24, 24, 24)
        }

        root.addView(TextView(this).apply {
            text = "♟  CHECKER"
            textSize = 28f
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "CHESS PRACTICE ANALYZER"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 16)
        })

        root.addView(TextView(this).apply {
            text = "GEMINI API KEY"
            textSize = 12f
            gravity = Gravity.CENTER
        })
        keyField = EditText(this).apply {
            hint = if (GeminiKeyStore.hasKey(this@MainActivity)) {
                "Key saved securely on this device"
            } else {
                "Paste your Gemini API key"
            }
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        root.addView(keyField, fullWidthParams())

        root.addView(Button(this).apply {
            text = "Save Gemini key"
            setOnClickListener {
                try {
                    GeminiKeyStore.save(this@MainActivity, keyField.text.toString().trim())
                    keyField.text.clear()
                    keyField.hint = "Key saved securely on this device"
                    status.text = "Gemini key saved."
                } catch (error: Exception) {
                    status.text = error.message ?: "Could not save the key."
                }
            }
        }, fullWidthParams())

        root.addView(Button(this).apply {
            text = "Clear saved key"
            setOnClickListener {
                try {
                    GeminiKeyStore.clear(this@MainActivity)
                    keyField.hint = "Paste your Gemini API key"
                    status.text = "Saved key cleared."
                } catch (_: Exception) {
                    status.text = "Could not clear the saved key."
                }
            }
        }, fullWidthParams())

        root.addView(TextView(this).apply {
            text = "Choose an image of a saved puzzle, study position, or completed game. CHECKER does not capture your live screen or provide moves during an active match."
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 12)
        })

        root.addView(Button(this).apply {
            text = "Choose saved chessboard image"
            setOnClickListener { imagePicker.launch("image/*") }
        }, fullWidthParams())

        imagePreview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = View.GONE
            contentDescription = "Selected saved chessboard image"
        }
        root.addView(imagePreview, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(260)
        ))

        analyzeButton = Button(this).apply {
            text = "Analyze practice position"
            isEnabled = false
            setOnClickListener { analyzeSelectedImage() }
        }
        root.addView(analyzeButton, fullWidthParams())

        progress = ProgressBar(this).apply { visibility = View.GONE }
        root.addView(progress)

        result = TextView(this).apply {
            text = "Your analysis result will appear here."
            textSize = 21f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 12)
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        root.addView(result)

        status = TextView(this).apply {
            text = "Save your Gemini key, then choose a saved practice image."
            textSize = 12f
            gravity = Gravity.CENTER
        }
        root.addView(status)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(scroll)
    }

    private fun decodeSelectedImage(uri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        } ?: throw IllegalArgumentException("Could not read the selected image.")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("The selected file is not a supported image.")
        }
        val sample = calculateInSampleSize(bounds, 1400, 1400)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: throw IllegalArgumentException("That image could not be decoded.")
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        requestedWidth: Int,
        requestedHeight: Int
    ): Int {
        var sample = 1
        var width = options.outWidth
        var height = options.outHeight
        while (width / 2 >= requestedWidth && height / 2 >= requestedHeight) {
            width /= 2
            height /= 2
            sample *= 2
        }
        return sample
    }

    private fun analyzeSelectedImage() {
        val bitmap = selectedImage ?: run {
            status.text = "Choose a saved chessboard image first."
            return
        }
        if (!GeminiKeyStore.hasKey(this)) {
            status.text = "Save your Gemini API key first."
            return
        }

        analyzeButton.isEnabled = false
        progress.visibility = View.VISIBLE
        result.text = "Analyzing…"
        status.text = "Sending the selected image securely to Google Gemini."

        val bytes = ByteArrayOutputStream().use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)
            output.toByteArray()
        }

        lifecycleScope.launch {
            try {
                result.text = GeminiChessAnalyzer.analyzeSavedPosition(this@MainActivity, bytes)
                status.text = "Analysis complete. Verify the move on a chessboard before using it."
            } catch (error: Exception) {
                result.text = "No reliable move"
                status.text = error.message ?: "Analysis failed. Check your connection and API key."
            } finally {
                progress.visibility = View.GONE
                analyzeButton.isEnabled = selectedImage != null
            }
        }
    }

    private fun fullWidthParams() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        selectedImage?.recycle()
        selectedImage = null
        super.onDestroy()
    }
}
