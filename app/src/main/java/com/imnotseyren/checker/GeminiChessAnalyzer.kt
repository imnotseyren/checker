package com.imnotseyren.checker

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini vision analysis for a user-selected, saved chess practice image.
 * This deliberately does not accept screen-capture frames or operate over live matches.
 */
object GeminiChessAnalyzer {
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    suspend fun analyzeSavedPosition(context: Context, imageBytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val apiKey = requireNotNull(GeminiKeyStore.read(context)) {
                "Save your Gemini API key in CHECKER setup first."
            }
            require(apiKey.isNotBlank()) { "Saved Gemini API key is empty." }
            require(imageBytes.isNotEmpty() && imageBytes.size <= 12 * 1024 * 1024) {
                "Selected image is empty or too large."
            }

            val prompt = """
                This is a saved chess puzzle, study position, or position from a completed game.
                Analyze it as a learning exercise, not as assistance during a live match.
                Identify the board orientation and position. If a reliable best move can be
                determined, return only a JSON object with one string field named "move",
                containing standard algebraic notation (examples: Nf6, e4, Qxd5+, O-O).
                If the board is unclear, pieces cannot be identified, or no reliable move can
                be determined, return {"move":"UNKNOWN"}.
                Do not invent a move. Do not include markdown or explanations.
            """.trimIndent()

            val imagePart = JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", Base64.encodeToString(imageBytes, Base64.NO_WRAP))
            val parts = JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(JSONObject().put("inline_data", imagePart))
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("parts", parts)))
                .put("generationConfig", JSONObject()
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", JSONObject()
                        .put("type", "OBJECT")
                        .put("properties", JSONObject().put("move",
                            JSONObject().put("type", "STRING")))
                        .put("required", JSONArray().put("move"))
                        .put("propertyOrdering", JSONArray().put("move")))
                    .put("maxOutputTokens", 80))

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
                    it.write(body.toString().toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val responseText = (if (code in 200..299) connection.inputStream
                    else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()

                if (code !in 200..299) {
                    val message = runCatching {
                        JSONObject(responseText).getJSONObject("error").optString("message")
                    }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        if (message.isNotBlank()) message else "Gemini request failed (HTTP $code)."
                    )
                }

                val candidate = JSONObject(responseText)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                val finishReason = candidate.optString("finishReason")
                if (finishReason == "SAFETY" || finishReason == "RECITATION") {
                    throw IllegalStateException("Gemini could not complete this analysis.")
                }
                val candidateText = candidate.getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()
                val move = JSONObject(candidateText).optString("move", "UNKNOWN").trim()

                if (move == "UNKNOWN" || !SAN_PATTERN.matches(move)) {
                    throw IllegalStateException("Board unclear. Choose a clearer saved image.")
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
