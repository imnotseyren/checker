package com.imnotseyren.checker

/**
 * Separates multiple-choice options from the complete OCR transcript.
 * Non-option lines are retained as context so headings, directions, and
 * question wording are not silently discarded.
 */
internal data class ParsedPracticeScreen(
    val context: String,
    val choices: List<AnswerChoice>
)

internal object PracticeQuestionParser {
    private val optionStart = Regex(
        "^\\s*(?:\\(([A-D])\\)|([A-D]))\\s*[.)、:-]?\\s+(.+?)\\s*$",
        RegexOption.IGNORE_CASE
    )

    fun parse(ocrText: String): ParsedPracticeScreen {
        val contextLines = mutableListOf<String>()
        val choices = mutableListOf<AnswerChoice>()
        var activeChoiceIndex = -1

        ocrText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .forEach { line ->
                val match = optionStart.matchEntire(line)
                if (match != null) {
                    val letter = (match.groupValues[1].ifBlank { match.groupValues[2] }).uppercase()
                    val text = match.groupValues[3].trim()
                    val existingIndex = choices.indexOfFirst { it.letter == letter }
                    if (existingIndex >= 0) {
                        // OCR sometimes repeats a line in overlapping text regions.
                        activeChoiceIndex = existingIndex
                        if (text.isNotBlank() && !choices[existingIndex].text.contains(text, true)) {
                            choices[existingIndex] = choices[existingIndex].copy(
                                text = choices[existingIndex].text + " " + text
                            )
                        }
                    } else {
                        choices += AnswerChoice(letter, text)
                        activeChoiceIndex = choices.lastIndex
                    }
                } else if (activeChoiceIndex >= 0 && looksLikeWrappedOption(line)) {
                    val previous = choices[activeChoiceIndex]
                    choices[activeChoiceIndex] = previous.copy(text = previous.text + " " + line)
                } else {
                    contextLines += line
                    activeChoiceIndex = -1
                }
            }

        return ParsedPracticeScreen(
            context = contextLines.joinToString("\n").trim(),
            choices = choices
        )
    }

    private fun looksLikeWrappedOption(line: String): Boolean {
        // A wrapped choice is a continuation, not a fresh heading or question.
        if (line.endsWith("?") || line.endsWith(":")) return false
        if (line.matches(Regex("^[A-D]\\s*$", RegexOption.IGNORE_CASE))) return false
        // Prefer retaining an uncertain line as screen context over silently
        // attaching a heading or a second question to the previous option.
        val first = line.firstOrNull() ?: return false
        return first.isLowerCase() || first in ",;:)-–—"
    }
}
