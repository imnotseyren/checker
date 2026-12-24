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

private data class AnswerChoice(val letter: String, val text: String)

class MainActivity : Activity() {
    companion object {
        const val ACTION_CAPTURE_SCREEN = "com.imnotseyren.checker.CAPTURE_SCREEN"
        const val ACTION_OCR_RESULT = "com.imnotseyren.checker.OCR_RESULT"
        const val EXTRA_OCR_TEXT = "ocr_text"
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
    private var captureRequestInFlight = false
    private var receiverRegistered = false

    private val ocrReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_OCR_RESULT) return
            val error = intent.getStringExtra(EXTRA_OCR_ERROR)
            val recognizedText = intent.getStringExtra(EXTRA_OCR_TEXT).orEmpty()
            if (!error.isNullOrBlank()) {
                resultText.text = error
                return
            }
            if (recognizedText.isBlank()) {
                resultText.text = "No readable text was found. Try capturing a clearer screen."
                return
            }
            val choicePattern = Regex("^\\s*([A-D])\\s*[.)、:-]\\s*(.+?)\\s*$", RegexOption.IGNORE_CASE)
            val lines = recognizedText.lines()
            val detectedChoices = lines.mapNotNull { line ->
                val match = choicePattern.matchEntire(line) ?: return@mapNotNull null
                AnswerChoice(match.groupValues[1].uppercase(), match.groupValues[2].trim())
            }.distinctBy { it.letter }
            if (detectedChoices.size >= 2) {
                val choiceLines = detectedChoices.map { "${it.letter}. ${it.text}" }.toSet()
                val remainingQuestion = lines.filter { line ->
                    val match = choicePattern.matchEntire(line)
                    match == null || "${match.groupValues[1].uppercase()}. ${match.groupValues[2].trim()}" !in choiceLines
                }.joinToString("\n").trim()
                questionInput.setText(remainingQuestion)
                choicesInput.setText(detectedChoices.joinToString("\\n") { "${it.letter}. ${it.text}" })
                resultText.text = "Captured. I found ${detectedChoices.size} choices. Checking this practice question…"
                requestAnswer()
            } else {
                questionInput.setText(recognizedText)
                resultText.text = "Captured the screen text. I couldn't confidently separate the choices, so check or enter them below."
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        registerOcrReceiver()
        pendingCapture = intent?.action == ACTION_CAPTURE_SCREEN
        ensureOverlayPermission()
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
            text = "Tap the floating C or Capture screen to begin."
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
            resultText.text = "Allow the floating-widget permission first, then tap Capture screen again."
            ensureOverlayPermission()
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
            resultText.text = "Screen capture was cancelled. Nothing was captured."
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

    private fun requestAnswer() {
        val question = questionInput.text.toString().trim()
        val rawChoices = choicesInput.text.toString().trim()
        if (question.isBlank()) {
            resultText.text = "Capture or enter a practice question first."
            return
        }

        val choices = parseChoices(rawChoices)
        if (choices.size < 2) {
            resultText.text = "I couldn't identify at least two choices. Use one per line, like A. First option."
            return
        }

        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            resultText.text = "Gemini is not configured yet. Add GEMINI_API_KEY to local.properties."
            return
        }

        solveButton.isEnabled = false
        resultText.text = "Understanding the question and checking each choice…"

        val choiceJson = JSONArray()
        choices.forEach { choice ->
            choiceJson.put(JSONObject().put("letter", choice.letter).put("text", choice.text))
        }

        val prompt = """
            You are a careful tutor helping with practice and revision outside active tests.
            Do not guess from the position, frequency, or visual proximity of a letter.
            First understand what the question is asking. Then evaluate each supplied choice by
            its meaning. Finally map the selected choice's exact text back to its supplied letter.
            The choices below are structured data. Their letters are labels, not clues.
            Select only one choice actually present in the list. If the question is incomplete,
            ambiguous, unreadable, or no option can be justified, set can_answer to false.
            Return ONLY JSON with: can_answer, question_understood, selected_option_letter,
            selected_option_text, confidence, reason. Copy the selected option text exactly.
            QUESTION:
            $question
            CHOICES:
            $choiceJson
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.0)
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
                    resultText.text = "Could not reach Gemini. Check your connection and API key."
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
                        if (parsed != null) {
                            sendBroadcast(
                                Intent(ACTION_SHOW_ANSWER)
                                    .setPackage(packageName)
                                    .putExtra(EXTRA_ANSWER, "Practice answer: $parsed")
                            )
                        }
                    }
                }
            }
        })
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
            val letter = answer.optString("selected_option_letter").trim().uppercase()
            val selectedText = answer.optString("selected_option_text").trim()
            val confidence = answer.optDouble("confidence", 0.0)
            val matchedChoice = choices.firstOrNull { it.letter == letter } ?: return null
            if (normalize(selectedText) != normalize(matchedChoice.text)) return null
            if (confidence < 0.70) return null
            "$letter. ${matchedChoice.text}"
        } catch (_: Exception) {
            null
        }
    }
}
