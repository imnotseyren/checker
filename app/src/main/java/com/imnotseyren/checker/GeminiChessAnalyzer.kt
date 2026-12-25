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
 * Gemini vision analysis for a captured chessboard image.
 * The model is external; CHECKER does not bundle or train an AI model.
 */
object GeminiChessAnalyzer {
    private const val MODEL = "gemini-3.8-flash"
    private const val ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"

    suspend fun bestMoveForImage(context: Context, imageBytes: ByteArray, sideToMove: String): String =
        withContext(Dispatchers.IO) {
            val apiKey = requireNotNull(GeminiKeyStore.read(context)) {
                "Save your Gemini API key in CHECKER setup first."
            }
            require(apiKey.isNotBlank()) { "Saved Gemini API key is empty." }
            require(imageBytes.isNotEmpty() && imageBytes.size <= 12 * 1024 * 1024) {
                "Captured image is empty or too large."
            }

            val prompt = """
                Analyze this chessboard image and recommend one strong legal move for $sideToMove.
                This request is for chess learning and analysis. Identify the board position and whose
                turn it is using the supplied side-to-move instruction. Return ONLY a JSON object
                with exactly one string field named "move". The value must be standard algebraic
                notation, such as Nf6, e4, Qxd5+, O-O, or e8=Q.
                If the board is unclear, pieces cannot be identified, or no reliable legal move can
                be determined, return {"move":"UNKNOWN"}. Do not include explanations or markdown.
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
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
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

                val candidateText = JSONObject(responseText)
                    .getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim()

                val move = JSONObject(candidateText).optString("move", "UNKNOWN").trim()
                if (move == "UNKNOWN" || !SAN_PATTERN.matches(move)) {
                    throw IllegalStateException("Board unclear. Capture the full board and try again.")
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
