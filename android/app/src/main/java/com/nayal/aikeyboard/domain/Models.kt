package com.nayal.aikeyboard.domain

import androidx.compose.runtime.Immutable
import java.util.UUID

@Immutable
data class CommandCategory(val id: String, val title: String) {
    companion object {
        val Custom = CommandCategory(id = "custom", title = "My Commands")
    }
}

/** A transformation the user can trigger. Built-ins come from shared/commands.json (generated). */
@Immutable
data class Command(
    val id: String,
    val trigger: String,
    val categoryId: String,
    val title: String,
    val subtitle: String,
    val instruction: String,
    val isCustom: Boolean,
)

@Immutable
data class SpecialCommandInfo(val trigger: String, val title: String, val subtitle: String)

/**
 * Persisted custom command. JSON schema (`id`, `trigger`, `name`, `prompt`) is shared with
 * v1 and with macOS, so existing users keep their commands.
 */
@Immutable
data class CustomCommandRecord(
    val id: String = UUID.randomUUID().toString(),
    val trigger: String,
    val name: String,
    val prompt: String,
) {
    fun toCommand() = Command(
        id = id, trigger = trigger, categoryId = CommandCategory.Custom.id,
        title = name, subtitle = prompt, instruction = prompt, isCustom = true,
    )
}

@Immutable
data class ProviderPreset(
    val id: String,
    val name: String,
    val endpoint: String,
    val model: String,
    val keyHint: String,
    val keyUrl: String,
    val needsKey: Boolean,
    val editableEndpoint: Boolean,
    val tagline: String,
)

/** Everything needed for one request. */
@Immutable
data class ProviderConfig(
    val providerName: String,
    val endpoint: String,
    val model: String,
    val apiKey: String,
    val needsKey: Boolean,
    val temperature: Float,
) {
    /** Why this config can't be used yet, or null when it's ready. */
    val missingRequirement: String?
        get() = when {
            endpoint.isBlank() -> "Add a server URL for $providerName"
            model.isBlank() -> "Choose a model for $providerName"
            needsKey && apiKey.isBlank() -> "Add your $providerName API key"
            else -> null
        }
}

enum class TriggerScope(val title: String, val detail: String) {
    /** Text since the last blank line: typing ?fix at the end of a long document never rewrites all of it. */
    Paragraph("Current paragraph", "Only the text since the last blank line"),
    /** Everything before the trigger in the field. */
    Field("Entire text field", "Everything before the trigger"),
}

@Immutable
data class TransformRequest(val commandId: String, val title: String, val instruction: String)

sealed interface TriggerAction {
    data class Transform(val request: TransformRequest) : TriggerAction
    data object Undo : TriggerAction
}

/** A trigger found at the end of a text. Ranges are UTF-16 indices (`String` indices on the JVM). */
@Immutable
data class TriggerMatch(
    val action: TriggerAction,
    /** The text to transform (trimmed). Empty for undo. */
    val body: String,
    val bodyStart: Int,
    val bodyEnd: Int,
    /** Replaced region: body + trigger + trailing whitespace up to the end of the text. */
    val replaceStart: Int,
    val replaceEnd: Int,
    val replacedText: String,
)

@Immutable
data class ActivityItem(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val commandId: String,
    val commandTitle: String,
    val appLabel: String?,
    val source: Source,
    val original: String,
    val result: String?,
    val errorMessage: String? = null,
    val durationMs: Long? = null,
) {
    enum class Source(val title: String) { Typed("Typed command"), Playground("Playground") }

    val succeeded: Boolean get() = result != null
}
