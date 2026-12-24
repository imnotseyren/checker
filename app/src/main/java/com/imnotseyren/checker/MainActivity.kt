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

    private fun requestAnswer() {
        val question = questionInput.text.toString().trim()
        val choices = choicesInput.text.toString().trim()
        if (question.isBlank() || choices.isBlank()) {
            resultText.text = "Enter a question and its choices first."
            return
        }
        if (BuildConfig.GEMINI_API_KEY.isBlank()) {
            resultText.text = "Gemini is not configured yet. Add GEMINI_API_KEY to local.properties."
            return
        }

        solveButton.isEnabled = false
        resultText.text = "Working…"

        val prompt = """
            You are helping a student practise and review outside an active test.
            Read the question and choices carefully. Reason it out.
            Reply with only the correct choice letter (A, B, C, or D).
            If the choices use other labels or the answer is unclear, reply with ?.
            Question:
            $question

            Choices:
            $choices
        """.trimIndent()

        val requestJson = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().put("temperature", 0.1))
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
                    val answer = if (it.isSuccessful) {
                        try {
                            JSONObject(body)
                                .getJSONArray("candidates")
                                .getJSONObject(0)
                                .getJSONObject("content")
                                .getJSONArray("parts")
                                .getJSONObject(0)
                                .getString("text")
                                .trim()
                                .uppercase()
                                .firstOrNull { char -> char in "ABCD?" }
                                ?.toString() ?: "?"
                        } catch (_: Exception) {
                            "?"
                        }
                    } else {
                        "?"
                    }
                    runOnUiThread {
                        solveButton.isEnabled = true
                        resultText.text = if (answer == "?") {
                            "No clear choice returned. Check the question and choices."
                        } else {
                            answer
                        }
                    }
                }
            }
        })
    }
}
