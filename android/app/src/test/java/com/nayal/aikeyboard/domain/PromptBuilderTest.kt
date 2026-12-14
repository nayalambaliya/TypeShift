package com.nayal.aikeyboard.domain

import com.nayal.aikeyboard.generated.CommandCatalog
import com.nayal.aikeyboard.generated.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class PromptBuilderTest {
    @Test fun systemPromptEmbedsInstruction() {
        val p = PromptBuilder.systemPrompt("Fix grammar.")
        assertTrue(p.contains("Fix grammar."))
        assertFalse(p.contains("{instruction}"))
    }

    @Test fun languageNames() {
        assertEquals("French", PromptBuilder.languageName("fr"))
        assertEquals("Hindi", PromptBuilder.languageName("hindi"))
        assertTrue(PromptBuilder.languageName("pt-br").startsWith("Portuguese"))
    }

    @Test fun cleansWrapping() {
        assertEquals("Hello.", PromptBuilder.cleanOutput("```\nHello.\n```", "hello"))
        assertEquals("Hello.", PromptBuilder.cleanOutput("```text\nHello.\n```", "hello"))
        assertEquals("Hello.", PromptBuilder.cleanOutput("Here's the corrected text:\nHello.", "helo"))
        assertEquals("Hello.", PromptBuilder.cleanOutput("\"Hello.\"", "helo"))
        assertEquals("\"Hello.\"", PromptBuilder.cleanOutput("\"Hello.\"", "\"helo\""))
        assertEquals("Plain answer", PromptBuilder.cleanOutput("  Plain answer \n", "x"))
    }
}

class CatalogTest {
    @Test fun triggersAreUniqueAndWellFormed() {
        val triggers = CommandCatalog.builtins.map { it.trigger }
        assertEquals(triggers.size, triggers.toSet().size)
        for (t in triggers) assertTrue(t, t.startsWith("?") && t == t.lowercase())
    }

    @Test fun legacyTriggersPreserved() {
        val triggers = CommandCatalog.builtins.map { it.trigger }.toSet()
        for (t in listOf("?fix", "?improve", "?formal", "?casual", "?shorter", "?longer", "?emoji", "?reply", "?tweet", "?bullet", "?hinglish")) {
            assertTrue(t, t in triggers)
        }
    }

    @Test fun providersAreValid() {
        assertTrue(ProviderCatalog.all.any { it.id == ProviderCatalog.DEFAULT_PROVIDER_ID })
        for (p in ProviderCatalog.all.filter { !it.editableEndpoint }) {
            assertEquals(p.id, "https", URI(p.endpoint).scheme)
        }
        // A default model must never be one the provider has shut down.
        for (p in ProviderCatalog.all) {
            assertFalse(p.id, p.model in ProviderCatalog.retiredModels[p.id].orEmpty())
        }
        // The Groq key keeps its v1 SharedPreferences name so existing users stay signed in.
        assertEquals("gemini_api_key", ProviderCatalog.legacyKeyNames["groq"])
    }
}
