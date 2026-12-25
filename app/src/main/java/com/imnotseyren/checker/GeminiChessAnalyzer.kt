package com.imnotseyren.checker

import android.content.Context
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini image analysis for saved chess puzzles and practice positions.
 * API key is supplied locally through BuildConfig and must never be committed.
 */
object GeminiChessAnalyzer {
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    suspend fun bestPracticeMove(
        context: Context,
        imageUri: Uri,
        sideToMove: String
    ): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        require(apiKey.isNotBlank() && !apiKey.contains("PASTE_YOUR")) {
            "Add GEMINI_API_KEY to your local.properties file."
        }

        val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
        require(mimeType == "image/jpeg" || mimeType == "image/png" ||
                mimeType == "image/webp") {
            "Choose a JPG, PNG, or WebP chessboard image."
        }

        val bytes = context.contentResolver.openInputStream(imageUri)?.use { input ->
            input.readBytes()
        } ?: error("Could not read the selected image.")
        require(bytes.isNotEmpty() && bytes.size <= 12 * 1024 * 1024) {
            "Image is empty or larger than 12 MB."
        }

        val instruction = """
            You are analyzing a SAVED chess puzzle or offline practice position for learning.
            The side to move is $sideToMove.
            Inspect the board carefully, determine the position, and recommend one strong legal move
            for the side to move. Return only a JSON object with one string field named "move".
            The value must be standard algebraic chess notation, such as Nf6, e4, Qxd5+, O-O, or e8=Q.
            If the board or side to move cannot be determined confidently, return {"move":"UNKNOWN"}.
            Do not include explanations, markdown, or any additional fields.
        """.trimIndent()

        val imagePart = JSONObject()
            .put("mime_type", mimeType)
            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))

        val parts = JSONArray()
            .put(JSONObject().put("text", instruction))
            .put(JSONObject().put("inline_data", imagePart))

        val contents = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("parts", parts)
        )

        val requestBody = JSONObject()
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
                    .put("maxOutputTokens", 80)
            )

        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            connection.outputStream.use {
                it.write(requestBody.toString().toByteArray(Charsets.UTF_8))
            }

            val statusCode = connection.responseCode
            val responseText = (if (statusCode in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            })?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (statusCode !in 200..299) {
                val message = runCatching {
                    JSONObject(responseText)
                        .getJSONObject("error")
                        .optString("message")
                }.getOrNull().orEmpty()
                throw IllegalStateException(
                    if (message.isNotBlank()) "Gemini API: $message"
                    else "Gemini request failed (HTTP $statusCode)."
                )
            }

            val response = JSONObject(responseText)
            val text = response
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")

            val move = JSONObject(text.trim()).optString("move", "UNKNOWN").trim()
            if (move == "UNKNOWN" || !SAN_PATTERN.matches(move)) {
                throw IllegalStateException("Could not identify a confident chess move.")
            }
            move
        } finally {
            connection.disconnect()
        }
    }

    private val SAN_PATTERN = Regex(
        """(?:O-O-O|O-O|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](?:=[QRBN])?)[+#]?"""
    )
}
