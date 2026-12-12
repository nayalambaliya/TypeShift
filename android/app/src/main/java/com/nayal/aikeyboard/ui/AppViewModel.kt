package com.nayal.aikeyboard.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nayal.aikeyboard.AiAccessibilityService
import com.nayal.aikeyboard.container
import com.nayal.aikeyboard.domain.ActivityItem
import com.nayal.aikeyboard.domain.CustomCommandRecord
import com.nayal.aikeyboard.domain.ProviderPreset
import com.nayal.aikeyboard.domain.TransformRequest
import com.nayal.aikeyboard.service.ProviderError
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Destination(val title: String) { Home("Home"), Commands("Commands"), Activity("Activity"), Settings("Settings") }

/** A pushed screen on top of a destination (back gesture pops it). */
enum class SubScreen { Provider, Diagnostics }

/**
 * UI state holder for the whole app. Repositories are the source of truth; this exposes them
 * and owns navigation + transient UI state (toasts, playground, connection tests).
 */
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application.container
    val settings = app.settings
    val commands = app.commands
    val activity = app.activity
    val log = app.log
    val engine = app.engineState

    var destination by mutableStateOf(Destination.Home)
    var subScreen by mutableStateOf<SubScreen?>(null)
    var serviceEnabled by mutableStateOf(false)
        private set

    // Toast
    var toast by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null

    fun navigate(to: Destination) {
        subScreen = null
        destination = to
    }

    /** Back: pop a sub-screen, else return Home; false when the system should handle it. */
    fun back(): Boolean = when {
        subScreen != null -> { subScreen = null; true }
        destination != Destination.Home -> { destination = Destination.Home; true }
        else -> false
    }

    fun refreshServiceState() {
        serviceEnabled = isServiceEnabled()
    }

    private fun isServiceEnabled(): Boolean {
        val ctx = getApplication<Application>()
        val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(ctx, AiAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        toast = message
        toastJob = viewModelScope.launch {
            delay(2200)
            toast = null
        }
    }

    fun copy(text: String, label: String) {
        getApplication<Application>().getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
        showToast("Copied $label")
    }

    // ── Playground / in-app transforms ───────────────────────────────────────

    /** Runs a transform for in-app text (playground). Throws [ProviderError] on failure. */
    suspend fun preview(request: TransformRequest, text: String): String {
        val started = System.nanoTime()
        try {
            val result = app.transformService.run(request, text, settings.activeConfig)
            activity.add(ActivityItem(
                commandId = request.commandId, commandTitle = request.title, appLabel = "TypeShift",
                source = ActivityItem.Source.Playground, original = text, result = result,
                durationMs = (System.nanoTime() - started) / 1_000_000,
            ))
            return result
        } catch (e: ProviderError) {
            log.warning("Playground ${request.title} failed: ${e.short}")
            throw e
        }
    }

    suspend fun testConnection(preset: ProviderPreset): Result<Long> = runCatching {
        app.providerClient.testConnection(settings.config(preset))
    }.onSuccess { log.info("Provider test OK (${preset.name}, $it ms)") }
        .onFailure { log.warning("Provider test failed (${preset.name}): ${(it as? ProviderError)?.short ?: it.javaClass.simpleName}") }

    fun saveCommand(record: CustomCommandRecord) {
        commands.save(record)
        showToast("Saved ${record.trigger}")
    }

    fun deleteCommand(id: String) {
        val name = commands.command(id)?.trigger
        commands.delete(id)
        showToast("Deleted ${name ?: "command"}")
    }

    fun completeOnboarding() {
        settings.setOnboardingCompleted(true)
        log.info("Onboarding completed")
    }
}
