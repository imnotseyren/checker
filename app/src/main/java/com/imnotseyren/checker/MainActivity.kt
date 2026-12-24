package com.imnotseyren.checker

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import java.io.File
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class AnswerChoice(val letter: String, val text: String)

class MainActivity : Activity() {
    companion object {
        const val ACTION_CAPTURE_SCREEN = "com.imnotseyren.checker.CAPTURE_SCREEN"
        const val ACTION_OCR_RESULT = "com.imnotseyren.checker.OCR_RESULT"
        const val EXTRA_OCR_TEXT = "ocr_text"
        const val EXTRA_SCREEN_IMAGE_PATH = "screen_image_path"
        const val EXTRA_OCR_ERROR = "ocr_error"
        const val ACTION_SHOW_ANSWER = "com.imnotseyren.checker.SHOW_ANSWER"
        const val EXTRA_ANSWER = "answer_text"
        private const val REQUEST_SCREEN_CAPTURE = 4102
    }

    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private lateinit var questionInput: EditText
    private lateinit var choicesInput: EditText
    private lateinit var resultText: TextView
    private lateinit var solveButton: Button
    private var pendingCapture = false
    private var captureOnly = false
    private var captureRequestInFlight = false
    private var receiverRegistered = false

    private val ocrReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_OCR_RESULT) return
            val error = intent.getStringExtra(EXTRA_OCR_ERROR)
            val imagePath = intent.getStringExtra(EXTRA_SCREEN_IMAGE_PATH)
            if (!error.isNullOrBlank()) {
                resultText.text = error
                publishAnswerBubble(error)
                finishCaptureIfNeeded()
                return
            }
            if (imagePath.isNullOrBlank()) {
                val message = "No screen image was received. Try capturing again."
                resultText.text = message
                publishAnswerBubble(message)
                finishCaptureIfNeeded()
                return
            }
            val imageFile = File(imagePath)
            if (!imageFile.isFile || !imageFile.canRead()) {
                val message = "The captured image is no longer available. Please capture again."
                resultText.text = message
                publishAnswerBubble(message)
                finishCaptureIfNeeded()
                return
            }
            try {
                val imageBase64 = Base64.encodeToString(imageFile.readBytes(), Base64.NO_WRAP)
                imageFile.delete()
                resultText.text = "Sending the captured screen image to AI for visual question and choice recognition…"
                requestAnswer(imageBase64)
            } catch (_: IOException) {
                imageFile.delete()
                val message = "The captured image could not be read. Please try again."
                resultText.text = message
                publishAnswerBubble(message)
                finishCaptureIfNeeded()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        captureOnly = intent?.action == ACTION_CAPTURE_SCREEN
        super.onCreate(savedInstanceState)
        if (captureOnly) {
            questionInput = EditText(this)
            choicesInput = EditText(this)
            resultText = TextView(this)
            solveButton = Button(this)
            setContentView(android.view.View(this))
        } else {
            buildScreen()
        }
        registerOcrReceiver()
        pendingCapture = captureOnly
        if (!captureOnly) ensureOverlayPermission()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_CAPTURE_SCREEN) {
            pendingCapture = true
            if (hasWindowFocus()) startCaptureFlow()
        }
    }

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) startWidget()
        if (pendingCapture && !captureRequestInFlight) startCaptureFlow()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(ocrReceiver)
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun registerOcrReceiver() {
        val filter = IntentFilter(ACTION_OCR_RESULT)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(ocrReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(ocrReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val title = TextView(this).apply {
            text = "check"
            textSize = 30f
        }
        val subtitle = TextView(this).apply {
            text = "Practice mode · Learn and review"
            textSize = 14f
            setPadding(0, 4, 0, 20)
        }

        val captureButton = Button(this).apply {
            text = "Capture screen"
            setOnClickListener { startCaptureFlow() }
        }
        questionInput = EditText(this).apply {
            hint = "Captured question text will appear here"
            minLines = 3
            gravity = Gravity.TOP
        }
        choicesInput = EditText(this).apply {
            hint = "Choices, one per line (A. ..., B. ...)"
            minLines = 4
            gravity = Gravity.TOP
        }
        solveButton = Button(this).apply {
            text = "Check practice answer"
            setOnClickListener { requestAnswer() }
        }
        resultText = TextView(this).apply {
            text = "Tap the floating blue figure or Capture screen to begin."
            textSize = 16f
            setPadding(0, 18, 0, 0)
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(captureButton)
        root.addView(questionInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(choicesInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        root.addView(solveButton)
        root.addView(resultText)
        setContentView(root)
    }

    private fun ensureOverlayPermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ))
        } else {
            startWidget()
        }
    }

    private fun startWidget() {
        startService(Intent(this, FloatingWidgetService::class.java))
    }

    private fun startCaptureFlow() {
        if (captureRequestInFlight) return
        if (!Settings.canDrawOverlays(this)) {
            val message = "check needs its floating-widget permission. Open check to enable it."
            resultText.text = message
            publishAnswerBubble(message)
            if (captureOnly) finish() else ensureOverlayPermission()
            return
        }

        pendingCapture = false
        captureRequestInFlight = true
        resultText.text = "Waiting for Android screen-capture permission…"
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE)
    }

    @Deprecated("Uses the platform MediaProjection consent activity for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_SCREEN_CAPTURE) return

        captureRequestInFlight = false
        if (resultCode != RESULT_OK || data == null) {
            val message = "Screen capture was cancelled. Nothing was captured."
            resultText.text = message
            publishAnswerBubble(message)
            finishCaptureIfNeeded()
            return
        }

        resultText.text = "Capturing one screen frame and reading its text…"
        val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
            putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
        }
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        // Return to the app that was underneath check before the one-shot frame is read.
        moveTaskToBack(true)
    }

    private fun parseChoices(raw: String): List<AnswerChoice> {
        val pattern = Regex("^\\s*([A-D])\\s*[.)、:-]\\s*(.+?)\\s*$", RegexOption.IGNORE_CASE)
        return raw.lines().mapNotNull { line ->
            val match = pattern.matchEntire(line) ?: return@mapNotNull null
            AnswerChoice(match.groupValues[1].uppercase(), match.groupValues[2].trim())
        }.distinctBy { it.letter }
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    private fun requestAnswer(screenImageBase64: String? = null) {
        val question = questionInput.text.toString().trim()
        val rawChoices = choicesInput.text.toString().trim()
        if (screenImageBase64.isNullOrBlank() && question.isBlank()) {
            resultText.text = "Capture or enter a practice question first."
            return
        }

        val choices = parseChoices(rawChoices)
        if (screenImageBase64.isNullOrBlank() && choices.size < 2) {
            resultText.text = "I couldn't identify at least two choices. Use one per line, like A. First option."
            return
        }

        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            val message = "AI is not configured. Add the Gemini API key and rebuild check."
            resultText.text = message
            publishAnswerBubble(message)
            finishCaptureIfNeeded()
            return
        }

        solveButton.isEnabled = false
        resultText.text = "Understanding the question and checking each choice…"

        val prompt = """
            You are a careful tutor helping with practice and revision outside active tests.
            If a screenshot image is attached, analyze it directly and treat it as authoritative.
            Inspect the entire image. Identify the quiz/page title, subject context, instructions,
            current question number, actual question, and every visible answer choice with its letter.
            Distinguish question text from labels, examples, navigation, and unrelated content.
            If no image is attached, use the supplied question and choices below.
            If the question or important choices are cut off, blurry, obstructed, or ambiguous,
            do not guess: set can_answer=false and question_understood=false.
            Reason through the question and choices, then select only a choice actually provided.
            Return ONLY JSON with: can_answer, question_understood, selected_option_letter,
            selected_option_text, confidence, reason, detected_title, detected_question,
            detected_choices. detected_choices must be an array of objects with letter and text.
            Copy the selected option text accurately. Do not invent missing choices.
            QUESTION / OCR CONTEXT:
            $question
            PROVIDED CHOICES:
            $rawChoices
        """.trimIndent()

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (!screenImageBase64.isNullOrBlank()) {
            parts.put(JSONObject().put("inline_data", JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", screenImageBase64)))
        }

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", parts)
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent")
            .addHeader("x-goog-api-key", BuildConfig.GEMINI_API_KEY)
            .post(requestJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        http.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    solveButton.isEnabled = true
                    val message = "Couldn't reach AI. Check the connection and API key."
                    resultText.text = message
                    publishAnswerBubble(message)
                    finishCaptureIfNeeded()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val body = it.body?.string().orEmpty()
                    val parsed = if (it.isSuccessful) parseAndValidateAnswer(body, choices) else null
                    val failureMessage = if (!it.isSuccessful) {
                        "Gemini returned HTTP ${it.code}. Check the API key, quota, and model access."
                    } else {
                        "I couldn't verify a reliable choice. Please review the question and options."
                    }
                    runOnUiThread {
                        solveButton.isEnabled = true
                        resultText.text = parsed ?: failureMessage
                        publishAnswerBubble(parsed ?: failureMessage)
                        finishCaptureIfNeeded()
                    }
                }
            }
        })
    }

    private fun finishCaptureIfNeeded() {
        if (captureOnly && !isFinishing) finish()
    }

    private fun publishAnswerBubble(message: String) {
        if (message.isBlank()) return
        sendBroadcast(Intent(ACTION_SHOW_ANSWER).setPackage(packageName).putExtra(EXTRA_ANSWER, message))
    }

    private fun parseAndValidateAnswer(responseBody: String, choices: List<AnswerChoice>): String? {
        return try {
            val responseJson = JSONObject(responseBody)
            val text = responseJson.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start < 0 || end <= start) return null

            val answer = JSONObject(text.substring(start, end + 1))
            if (!answer.optBoolean("can_answer", false)) return null
            if (!answer.optBoolean("question_understood", false)) return null
            val letter = answer.optString("selected_option_letter").trim().uppercase()
            val selectedText = answer.optString("selected_option_text").trim()
            val confidence = answer.optDouble("confidence", 0.0)
            val detectedChoices = answer.optJSONArray("detected_choices")
            val visualChoices = if (detectedChoices != null) {
                (0 until detectedChoices.length()).mapNotNull { index ->
                    val item = detectedChoices.optJSONObject(index) ?: return@mapNotNull null
                    val choiceLetter = item.optString("letter").trim().uppercase()
                    val choiceText = item.optString("text").trim()
                    if (choiceLetter in listOf("A", "B", "C", "D") && choiceText.isNotBlank()) {
                        AnswerChoice(choiceLetter, choiceText)
                    } else null
                }.distinctBy { it.letter }
            } else emptyList()
            val validationChoices = if (visualChoices.size >= 2) visualChoices else choices
            val matchedChoice = validationChoices.firstOrNull { it.letter == letter } ?: return null
            if (normalize(selectedText) != normalize(matchedChoice.text)) return null
            if (confidence < 0.70) return null
            "$letter. ${matchedChoice.text}"
        } catch (_: Exception) {
            null
        }
    }
}
