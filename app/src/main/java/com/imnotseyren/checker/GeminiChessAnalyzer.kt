package com.imnotseyren.checker

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Reads a saved practice-board image with Gemini, then requests a cached
 * Stockfish evaluation from Lichess. This does not inspect live screens or
 * provide assistance during active matches.
 */
object GeminiChessAnalyzer {
    private const val MODEL = "gemini-3.8-flash"
    private const val GEMINI_ENDPOINT =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent"
    private const val LICHESS_ENDPOINT = "https://lichess.org/api/cloud-eval"

    suspend fun analyzeSavedPosition(context: Context, imageBytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            val apiKey = requireNotNull(GeminiKeyStore.read(context)) {
                "Save your Gemini API key in CHECKER setup first."
            }
            require(apiKey.isNotBlank()) { "Saved Gemini API key is empty." }
            require(imageBytes.isNotEmpty() && imageBytes.size <= 12 * 1024 * 1024) {
                "Selected image is empty or too large."
            }

            val fen = recognizeFen(apiKey, imageBytes)
            validateFenShape(fen)
            evaluateWithLichess(fen)
        }

    private fun recognizeFen(apiKey: String, imageBytes: ByteArray): String {
        val prompt = """
            This is a saved chess puzzle, study position, or position from a completed game.
            It is for learning and review, not assistance during a live match.
            Read the complete board carefully and return its FEN in a JSON object with
            exactly one string field named "fen". The FEN must contain all six fields.
            Determine piece placement and side to move only when clearly supported by
            the image. For castling rights and en-passant state, do not guess: if the
            image does not establish them, use "-" for those fields. Use "UNKNOWN"
            if the board is cropped, unclear, or any piece cannot be identified reliably.
            Do not recommend a move.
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
                    .put("properties", JSONObject().put("fen",
                        JSONObject().put("type", "STRING")))
                    .put("required", JSONArray().put("fen"))
                    .put("propertyOrdering", JSONArray().put("fen")))
                .put("maxOutputTokens", 120))

        val connection = (URL(GEMINI_ENDPOINT).openConnection() as HttpURLConnection).apply {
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
                .getJSONArray("candidates").getJSONObject(0)
            val finishReason = candidate.optString("finishReason")
            if (finishReason == "SAFETY" || finishReason == "RECITATION") {
                throw IllegalStateException("Gemini could not read this board.")
            }
            val text = candidate.getJSONObject("content")
                .getJSONArray("parts").getJSONObject(0).getString("text").trim()
            val fen = JSONObject(text).optString("fen", "UNKNOWN").trim()
            if (fen == "UNKNOWN" || fen.isBlank()) {
                throw IllegalStateException("Board unclear. Choose a clearer saved image.")
            }
            return fen
        } finally {
            connection.disconnect()
        }
    }

    private fun validateFenShape(fen: String) {
        val fields = fen.trim().split(Regex("\\s+"))
        require(fields.size == 6) { "The recognized board did not produce a complete FEN." }
        val ranks = fields[0].split("/")
        require(ranks.size == 8) { "The recognized FEN does not contain eight ranks." }
        ranks.forEach { rank ->
            var squares = 0
            rank.forEach { symbol ->
                when {
                    symbol in '1'..'8' -> squares += symbol.digitToInt()
                    symbol in "pnbrqkPNBRQK" -> squares += 1
                    else -> throw IllegalStateException("The recognized FEN contains an invalid piece.")
                }
            }
            require(squares == 8) { "The recognized FEN has an incomplete rank." }
        }
        require(fields[1] == "w" || fields[1] == "b") {
            "The recognized FEN has an invalid side-to-move field."
        }
        require(fields[2] == "-" || fields[2].all { it in "KQkq" }) {
            "The recognized FEN has invalid castling notation."
        }
        require(fields[3] == "-" || Regex("[a-h][36]").matches(fields[3])) {
            "The recognized FEN has invalid en-passant notation."
        }
        require(fields[4].toIntOrNull()?.let { it >= 0 } == true &&
            fields[5].toIntOrNull()?.let { it >= 1 } == true) {
            "The recognized FEN has invalid move counters."
        }
        require(fields[0].count { it == 'K' } == 1 && fields[0].count { it == 'k' } == 1) {
            "The recognized board must contain exactly one king of each color."
        }
    }

    private fun evaluateWithLichess(fen: String): String {
        val encodedFen = URLEncoder.encode(fen, "UTF-8")
        val url = URL("$LICHESS_ENDPOINT?fen=$encodedFen&multiPv=3&variant=standard")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "CHECKER Android chess practice analyzer")
        }

        try {
            val code = connection.responseCode
            if (code == 404) {
                throw IllegalStateException(
                    "No cached Stockfish analysis exists for this exact position. " +
                    "Try a different saved study position. The app will not invent a best move."
                )
            }
            if (code == 429) {
                throw IllegalStateException("Lichess analysis is temporarily rate-limited. Try again later.")
            }
            val responseText = (if (code in 200..299) connection.inputStream
                else connection.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                throw IllegalStateException("Chess analysis service returned HTTP $code.")
            }

            val data = JSONObject(responseText)
            val variations = data.optJSONArray("pvs")
                ?: throw IllegalStateException("The chess service returned no analysis lines.")
            if (variations.length() == 0) {
                throw IllegalStateException("No engine variations are available for this position.")
            }

            val best = variations.getJSONObject(0)
            val moves = best.optString("moves").trim().split(Regex("\\s+"))
            val firstMove = moves.firstOrNull().orEmpty()
            require(UCI_PATTERN.matches(firstMove)) {
                "The engine response did not contain a valid move notation."
            }

            val score = when {
                best.has("mate") -> "Mate in ${best.getInt("mate")}"
                best.has("cp") -> formatCentipawns(best.getInt("cp"), fen.split(Regex("\\s+"))[1])
                else -> "Evaluation unavailable"
            }
            val depth = data.optInt("depth", 0)
            val nodes = data.optLong("knodes", 0L)
            val lines = buildString {
                append("Best cached engine move: ").append(firstMove).append("\\n")
                append("Evaluation: ").append(score).append("\\n")
                if (depth > 0) append("Analysis depth: ").append(depth).append("\\n")
                if (nodes > 0) append("Nodes searched: ").append(nodes).append("k\\n")
                append("\\nTop engine line:\\n")
                append(moves.take(8).joinToString(" "))
                if (variations.length() > 1) {
                    append("\\n\\nOther candidate lines:")
                    for (index in 1 until minOf(variations.length(), 3)) {
                        val line = variations.getJSONObject(index).optString("moves")
                        if (line.isNotBlank()) append("\\n").append(index + 1).append(". ").append(line)
                    }
                }
            }
            return "Recognized FEN:\\n$fen\\n\\n$lines\\n\\n" +
                "Source: Lichess cached Stockfish analysis. This is a cached evaluation, " +
                "not a fresh on-device engine search. Check the board orientation and " +
                "position details, especially castling and en-passant rights."
        } finally {
            connection.disconnect()
        }
    }

    private fun formatCentipawns(cp: Int, sideToMove: String): String {
        val whiteScore = if (sideToMove == "w") cp else -cp
        val sign = if (whiteScore > 0) "+" else ""
        return sign + String.format(java.util.Locale.US, "%.2f", whiteScore / 100.0)
    }

    private val UCI_PATTERN = Regex("[a-h][1-8][a-h][1-8][qrbn]?")
}
