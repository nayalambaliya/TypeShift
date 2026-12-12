package com.nayal.aikeyboard.domain

import com.nayal.aikeyboard.generated.CommandCatalog

/**
 * Finds `?trigger` as the last token of a text. Same rules as the macOS parser
 * (macos/TypeShift/Domain/TriggerParser.swift) so both platforms behave identically.
 */
class TriggerParser(private val commands: List<Command>) {

    fun match(text: String, scope: TriggerScope): TriggerMatch? {
        val length = text.length
        if (length <= 1) return null

        var end = length
        while (end > 0 && isWhitespace(text[end - 1])) end--
        if (end == 0) return null

        var tokenStart = end
        while (tokenStart > 0 && !isWhitespace(text[tokenStart - 1])) tokenStart--
        val q = text.lastIndexOf('?', startIndex = end - 1)
        if (q < tokenStart) return null

        val trigger = text.substring(q, end).lowercase()

        if (trigger == CommandCatalog.undoInfo.trigger) {
            return TriggerMatch(
                action = TriggerAction.Undo, body = "", bodyStart = q, bodyEnd = q,
                replaceStart = q, replaceEnd = length, replacedText = text.substring(q),
            )
        }

        val request: TransformRequest = when {
            trigger.startsWith(CommandCatalog.translateInfo.trigger) -> {
                val language = trigger.removePrefix(CommandCatalog.translateInfo.trigger)
                if (!isLanguageToken(language)) return null
                val name = PromptBuilder.languageName(language)
                TransformRequest("translate", "Translate to $name", PromptBuilder.translateInstruction(name))
            }
            else -> {
                val command = commands.firstOrNull { it.trigger.lowercase() == trigger } ?: return null
                TransformRequest(command.id, command.title, command.instruction)
            }
        }

        var bodyEnd = q
        while (bodyEnd > 0 && isWhitespace(text[bodyEnd - 1])) bodyEnd--
        var bodyStart = if (scope == TriggerScope.Paragraph && bodyEnd > 0) lastBlankLineEnd(text, bodyEnd) else 0
        while (bodyStart < bodyEnd && isWhitespace(text[bodyStart])) bodyStart++
        if (bodyEnd <= bodyStart) return null

        return TriggerMatch(
            action = TriggerAction.Transform(request),
            body = text.substring(bodyStart, bodyEnd),
            bodyStart = bodyStart, bodyEnd = bodyEnd,
            replaceStart = bodyStart, replaceEnd = length,
            replacedText = text.substring(bodyStart),
        )
    }

    /** True when the text ends in something that could still become a trigger (`?fi`, `?translate:`). */
    fun endsWithPartialTrigger(text: String): Boolean {
        val trimmed = text.trimEnd()
        val q = trimmed.lastIndexOf('?')
        if (q < 0 || trimmed.substring(q).any { isWhitespace(it) }) return false
        val partial = trimmed.substring(q).lowercase()
        return commands.any { it.trigger.startsWith(partial) } ||
            CommandCatalog.translateInfo.trigger.startsWith(partial) ||
            partial.startsWith(CommandCatalog.translateInfo.trigger)
    }

    private fun lastBlankLineEnd(text: String, before: Int): Int {
        var i = before - 1
        while (i > 0) {
            if (isNewline(text[i])) {
                var j = i - 1
                while (j >= 0 && isHorizontalSpace(text[j])) j--
                if (j >= 0 && isNewline(text[j])) return i + 1
            }
            i--
        }
        return 0
    }

    private fun isLanguageToken(s: String): Boolean =
        s.length in 2..24 && s.first().isLetter() && s.all { it.isLetter() || it == '-' }

    private fun isWhitespace(c: Char) = isNewline(c) || isHorizontalSpace(c)
    private fun isNewline(c: Char) = c == '\n' || c == '\r' || c == ' ' || c == ' '
    private fun isHorizontalSpace(c: Char) = c == ' ' || c == '\t' || c == ' '
}

sealed interface TriggerValidation {
    data class Valid(val trigger: String) : TriggerValidation
    data class Invalid(val message: String) : TriggerValidation

    companion object {
        fun validate(raw: String, existing: List<Command>, editingId: String?): TriggerValidation {
            var t = raw.trim().lowercase()
            if (!t.startsWith("?")) t = "?$t"
            val word = t.drop(1)
            if (word.length < 2) return Invalid("Use at least two characters after “?”.")
            if (word.length > 24) return Invalid("Keep it under 24 characters.")
            if (!word.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return Invalid("Use letters, numbers, - or _ only.")
            if (t == CommandCatalog.undoInfo.trigger || t.startsWith(CommandCatalog.translateInfo.trigger)) return Invalid("“$t” is reserved.")
            existing.firstOrNull { it.trigger.lowercase() == t && it.id != editingId }?.let {
                return Invalid("“$t” is already used by ${it.title}.")
            }
            return Valid(t)
        }
    }
}
