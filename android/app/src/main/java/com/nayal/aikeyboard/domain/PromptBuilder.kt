package com.nayal.aikeyboard.domain

import com.nayal.aikeyboard.generated.CommandCatalog
import java.util.Locale

object PromptBuilder {
    fun systemPrompt(instruction: String): String =
        CommandCatalog.SYSTEM_PROMPT_TEMPLATE.replace("{instruction}", instruction)

    fun translateInstruction(language: String): String =
        CommandCatalog.TRANSLATE_INSTRUCTION_TEMPLATE.replace("{language}", language)

    /** "fr" → "French", "pt-br" → "Portuguese (Brazil)", "hindi" → "Hindi". */
    fun languageName(token: String): String {
        if (token.length <= 3 || token.contains('-')) {
            val locale = Locale.forLanguageTag(token)
            val name = locale.getDisplayName(Locale.ENGLISH)
            if (name.isNotBlank() && !name.equals(token, ignoreCase = true) && locale.language.isNotEmpty()) return name
        }
        return token.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
    }

    /** Removes wrapping the model sometimes adds: code fences, a "Here's …:" line, surrounding quotes. */
    fun cleanOutput(raw: String, input: String): String {
        var s = raw.trim()
        if (s.startsWith("```") && s.endsWith("```") && s.length > 6) {
            s = s.substring(3, s.length - 3)
            val nl = s.indexOf('\n')
            if (nl >= 0 && !s.substring(0, nl).contains(' ')) s = s.substring(nl + 1)
            s = s.trim()
        }
        val lines = s.split("\n", limit = 2)
        if (lines.size == 2) {
            val first = lines[0].lowercase()
            val preambles = listOf("here's", "here is", "sure", "certainly", "okay", "ok,")
            if (first.endsWith(":") && preambles.any { first.startsWith(it) }) s = lines[1].trim()
        }
        val pairs = listOf('"' to '"', '“' to '”', '\'' to '\'', '«' to '»')
        val trimmedInput = input.trim()
        for ((open, close) in pairs) {
            if (s.length >= 2 && s.first() == open && s.last() == close) {
                val inner = s.substring(1, s.length - 1)
                if (trimmedInput.firstOrNull() != open && !inner.contains(close)) s = inner.trim()
                break
            }
        }
        return s
    }
}
