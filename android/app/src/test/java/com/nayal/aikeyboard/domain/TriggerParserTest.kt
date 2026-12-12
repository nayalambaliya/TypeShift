package com.nayal.aikeyboard.domain

import com.nayal.aikeyboard.generated.CommandCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirrors macos/TypeShiftTests/TriggerParserTests.swift so both parsers stay identical. */
class TriggerParserTest {
    private val parser = TriggerParser(CommandCatalog.builtins)

    private fun commandId(m: TriggerMatch?): String? = (m?.action as? TriggerAction.Transform)?.request?.commandId

    @Test fun matchesTrailingTrigger() {
        val m = assertNotNull(parser.match("helo wrld ?fix", TriggerScope.Field))
        assertEquals("fix", commandId(m))
        assertEquals("helo wrld", m.body)
        assertEquals(0, m.replaceStart)
        assertEquals(14, m.replaceEnd)
        assertEquals("helo wrld ?fix", m.replacedText)
    }

    @Test fun toleratesTrailingWhitespace() {
        val text = "hello ?formal  \n"
        val m = assertNotNull(parser.match(text, TriggerScope.Field))
        assertEquals("formal", commandId(m))
        assertEquals("hello", m.body)
        assertEquals(text.length, m.replaceEnd - m.replaceStart)
    }

    @Test fun isCaseInsensitive() {
        assertEquals("fix", commandId(parser.match("hello ?FIX", TriggerScope.Field)))
    }

    @Test fun ignoresUnknownTriggersAndQuestions() {
        assertNull(parser.match("is this ok?", TriggerScope.Field))
        assertNull(parser.match("hello ?nope", TriggerScope.Field))
        assertNull(parser.match("?fix", TriggerScope.Field))
        assertNull(parser.match("fix this ?fix later", TriggerScope.Field))
    }

    @Test fun paragraphScopeStopsAtBlankLine() {
        val text = "First paragraph stays.\n\nsecond one has erors ?fix"
        val m = assertNotNull(parser.match(text, TriggerScope.Paragraph))
        assertEquals("second one has erors", m.body)
        assertEquals("second one has erors ?fix", text.substring(m.replaceStart, m.replaceEnd))

        val whole = assertNotNull(parser.match(text, TriggerScope.Field))
        assertTrue(whole.body.startsWith("First paragraph"))
    }

    @Test fun singleNewlineIsNotAParagraphBreak() {
        val m = assertNotNull(parser.match("line one\nline two ?fix", TriggerScope.Paragraph))
        assertEquals("line one\nline two", m.body)
    }

    @Test fun rangesAreUtf16() {
        val text = "👋🏽 héllo ?fix"
        val m = assertNotNull(parser.match(text, TriggerScope.Field))
        assertEquals(text.length, m.replaceEnd)
        assertEquals("👋🏽 héllo", text.substring(m.bodyStart, m.bodyEnd))
    }

    @Test fun undo() {
        val m = assertNotNull(parser.match("Some text ?undo", TriggerScope.Paragraph))
        assertEquals(TriggerAction.Undo, m.action)
        assertEquals("?undo", m.replacedText)
    }

    @Test fun translate() {
        val m = assertNotNull(parser.match("good morning ?translate:fr", TriggerScope.Field))
        val request = (m.action as TriggerAction.Transform).request
        assertEquals("translate", request.commandId)
        assertEquals("Translate to French", request.title)
        assertEquals("good morning", m.body)
        assertNull(parser.match("x ?translate:", TriggerScope.Field))
        assertNull(parser.match("x ?translate:1", TriggerScope.Field))
    }

    @Test fun customCommands() {
        val custom = CustomCommandRecord(trigger = "?pirate", name = "Pirate", prompt = "Talk like a pirate").toCommand()
        val p = TriggerParser(CommandCatalog.builtins + custom)
        assertEquals(custom.id, commandId(p.match("hello there ?pirate", TriggerScope.Field)))
    }

    @Test fun everyBuiltinTriggerMatches() {
        for (c in CommandCatalog.builtins) {
            assertEquals(c.trigger, c.id, commandId(parser.match("some text ${c.trigger}", TriggerScope.Field)))
        }
    }

    @Test fun partialTriggers() {
        assertTrue(parser.endsWithPartialTrigger("hello ?fi"))
        assertTrue(parser.endsWithPartialTrigger("hello ?translate:"))
        assertFalse(parser.endsWithPartialTrigger("hello ?zzz"))
        assertFalse(parser.endsWithPartialTrigger("is it ? no"))
    }

    private fun <T> assertNotNull(value: T?): T {
        org.junit.Assert.assertNotNull(value)
        return value!!
    }
}

class TriggerValidationTest {
    @Test fun normalizes() {
        assertEquals(TriggerValidation.Valid("?pirate"), TriggerValidation.validate(" Pirate ", emptyList(), null))
        assertEquals(TriggerValidation.Valid("?ok-2"), TriggerValidation.validate("?ok-2", emptyList(), null))
    }

    @Test fun rejects() {
        assertTrue(TriggerValidation.validate("?a", emptyList(), null) is TriggerValidation.Invalid)
        assertTrue(TriggerValidation.validate("?no spaces", emptyList(), null) is TriggerValidation.Invalid)
        assertTrue(TriggerValidation.validate("?undo", emptyList(), null) is TriggerValidation.Invalid)
        assertTrue(TriggerValidation.validate("?fix", CommandCatalog.builtins, null) is TriggerValidation.Invalid)
    }

    @Test fun allowsKeepingOwnTrigger() {
        val record = CustomCommandRecord(trigger = "?mine", name = "Mine", prompt = "x")
        assertEquals(TriggerValidation.Valid("?mine"), TriggerValidation.validate("?mine", listOf(record.toCommand()), record.id))
    }
}
