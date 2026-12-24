package com.imnotseyren.checker

import android.app.Activity
import android.content.Intent
import android.net.Uri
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
    private val http = OkHttpClient.Builder()
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    private lateinit var questionInput: EditText
    private lateinit var choicesInput: EditText
    private lateinit var resultText: TextView
    private lateinit var solveButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        ensureOverlayPermission()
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

        questionInput = EditText(this).apply {
            hint = "Enter your practice question"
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
            text = "Your answer will appear here."
            textSize = 18f
            setPadding(0, 18, 0, 0)
        }

        root.addView(title)
        root.addView(subtitle)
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

    override fun onResume() {
        super.onResume()
        if (Settings.canDrawOverlays(this)) startWidget()
    }

    private fun startWidget() {
        startService(Intent(this, FloatingWidgetService::class.java))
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
            resultText.text = "Enter the practice question first."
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
            You must select only one choice that is actually present in the supplied list.
            If the question is incomplete, ambiguous, unreadable, has conflicting instructions,
            or no option can be justified, set can_answer to false.

            Return ONLY valid JSON with this exact shape:
            {
              "can_answer": true,
              "question_understood": "brief description of what is being asked",
              "selected_option_letter": "A",
              "selected_option_text": "exact text copied from that option",
              "confidence": 0.0,
              "reason": "brief explanation"
            }

            When unable to answer, return:
            {
              "can_answer": false,
              "question_understood": "",
              "selected_option_letter": "",
              "selected_option_text": "",
              "confidence": 0.0,
              "reason": "what is unclear or missing"
            }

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
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent")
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

                    runOnUiThread {
                        solveButton.isEnabled = true
                        resultText.text = parsed ?: "I couldn't verify a reliable choice. Please check the question and options."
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

            // Never show a letter unless its accompanying option text matches that exact choice.
            if (normalize(selectedText) != normalize(matchedChoice.text)) return null
            if (confidence < 0.70) return null

            letter
        } catch (_: Exception) {
            null
        }
    }
}
