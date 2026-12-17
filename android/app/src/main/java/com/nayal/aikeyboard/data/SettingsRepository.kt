package com.nayal.aikeyboard.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import com.nayal.aikeyboard.domain.ProviderConfig
import com.nayal.aikeyboard.domain.ProviderPreset
import com.nayal.aikeyboard.domain.TriggerScope
import com.nayal.aikeyboard.generated.ProviderCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppearancePreference(val title: String) { System("System"), Light("Light"), Dark("Dark") }

@Immutable
data class Settings(
    val providerId: String,
    val temperature: Float,
    val triggerScope: TriggerScope,
    val overlayEnabled: Boolean,
    val hapticsEnabled: Boolean,
    val appearance: AppearancePreference,
    val onboardingCompleted: Boolean,
    val engineEnabled: Boolean,
    /** Bumped whenever a key/model/endpoint changes, so derived state recomputes. */
    val providerRevision: Int,
)

/**
 * All preferences live in the v1 file `ai_keyboard_prefs` under their v1 names, so upgrading
 * keeps every user's provider, keys, temperature and custom commands. In particular the Groq key
 * stays under `gemini_api_key` (a legacy name that must never change).
 */
class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read(0))
    val state: StateFlow<Settings> = _state.asStateFlow()

    // Held strongly: SharedPreferences keeps listeners in a weak map.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        _state.value = read(_state.value.providerRevision + 1)
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    private fun read(revision: Int) = Settings(
        providerId = (prefs.getString(K_PROVIDER, null) ?: ProviderCatalog.DEFAULT_PROVIDER_ID)
            .takeIf { id -> ProviderCatalog.all.any { it.id == id } } ?: ProviderCatalog.DEFAULT_PROVIDER_ID,
        temperature = prefs.getFloat(K_TEMPERATURE, ProviderCatalog.TEMPERATURE_DEFAULT),
        triggerScope = TriggerScope.entries.firstOrNull { it.name == prefs.getString(K_SCOPE, null) } ?: TriggerScope.Paragraph,
        overlayEnabled = prefs.getBoolean(K_OVERLAY, false),
        hapticsEnabled = prefs.getBoolean(K_HAPTICS, true),
        appearance = AppearancePreference.entries.firstOrNull { it.name == prefs.getString(K_APPEARANCE, null) } ?: AppearancePreference.System,
        onboardingCompleted = prefs.getBoolean(K_ONBOARDING, false),
        engineEnabled = prefs.getBoolean(K_ENGINE, true),
        providerRevision = revision,
    )

    // ── Simple settings ──────────────────────────────────────────────────────
    fun setProvider(id: String) = prefs.edit { putString(K_PROVIDER, id) }
    fun setTemperature(value: Float) = prefs.edit { putFloat(K_TEMPERATURE, value) }
    fun setTriggerScope(value: TriggerScope) = prefs.edit { putString(K_SCOPE, value.name) }
    fun setOverlayEnabled(value: Boolean) = prefs.edit { putBoolean(K_OVERLAY, value) }
    fun setHapticsEnabled(value: Boolean) = prefs.edit { putBoolean(K_HAPTICS, value) }
    fun setAppearance(value: AppearancePreference) = prefs.edit { putString(K_APPEARANCE, value.name) }
    fun setOnboardingCompleted(value: Boolean) = prefs.edit { putBoolean(K_ONBOARDING, value) }
    fun setEngineEnabled(value: Boolean) = prefs.edit { putBoolean(K_ENGINE, value) }

    // ── Providers ────────────────────────────────────────────────────────────
    val activeProvider: ProviderPreset get() = preset(_state.value.providerId)

    fun apiKey(p: ProviderPreset): String = prefs.getString(keyName(p), "") ?: ""
    fun setApiKey(p: ProviderPreset, value: String) = prefs.edit { putString(keyName(p), value.trim()) }

    /**
     * The saved model, unless it's blank or one the provider has shut down. v1 saved the default
     * model explicitly, so upgraded installs would otherwise stay pinned to a retired one.
     */
    fun model(p: ProviderPreset): String {
        val stored = prefs.getString("model_${p.id}", "") ?: ""
        val retired = ProviderCatalog.retiredModels[p.id].orEmpty()
        return if (stored.isBlank() || stored in retired) p.model else stored
    }
    fun setModel(p: ProviderPreset, value: String) = prefs.edit { putString("model_${p.id}", value.trim()) }

    /** On a phone `localhost` is the phone itself, so the Local preset has no default address. */
    fun endpoint(p: ProviderPreset): String {
        val stored = prefs.getString("endpoint_${p.id}", "") ?: ""
        return stored.ifBlank { if (p.id == "local") "" else p.endpoint }
    }
    fun setEndpoint(p: ProviderPreset, value: String) = prefs.edit { putString("endpoint_${p.id}", value.trim()) }

    fun config(p: ProviderPreset) = ProviderConfig(
        providerName = p.name, endpoint = endpoint(p), model = model(p),
        apiKey = apiKey(p), needsKey = p.needsKey, temperature = _state.value.temperature,
    )

    val activeConfig: ProviderConfig get() = config(activeProvider)
    fun isConfigured(p: ProviderPreset) = config(p).missingRequirement == null

    companion object {
        const val PREFS = "ai_keyboard_prefs"
        private const val K_PROVIDER = "selected_provider"   // v1
        private const val K_TEMPERATURE = "ai_temperature"   // v1
        private const val K_SCOPE = "trigger_scope"
        private const val K_OVERLAY = "overlay_enabled_v2"   // new key: the pill is off for everyone until turned on
        private const val K_HAPTICS = "haptics_enabled"
        private const val K_APPEARANCE = "appearance"
        private const val K_ONBOARDING = "onboarding_completed_v2"
        private const val K_ENGINE = "engine_enabled"

        fun preset(id: String): ProviderPreset =
            ProviderCatalog.all.firstOrNull { it.id == id } ?: ProviderCatalog.all.first()

        private fun keyName(p: ProviderPreset) = ProviderCatalog.legacyKeyNames[p.id] ?: "key_${p.id}"
    }
}
