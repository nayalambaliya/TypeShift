import Foundation
import Observation
import SwiftUI

nonisolated enum AppearancePreference: String, CaseIterable, Identifiable, Sendable {
    case system, light, dark
    var id: String { rawValue }
    var title: String {
        switch self {
        case .system: "Match System"
        case .light: "Light"
        case .dark: "Dark"
        }
    }
    var colorScheme: ColorScheme? {
        switch self {
        case .system: nil
        case .light: .light
        case .dark: .dark
        }
    }
}

/// Everything the user configures, persisted in UserDefaults.
///
/// API keys also live here (not the Keychain) on purpose: the app is ad-hoc signed, and every
/// rebuild changes its code signature, which makes Keychain items prompt on each update.
/// Move keys to the Keychain once the app ships with a stable Developer ID signature.
@Observable
final class SettingsStore {
    private enum Key {
        static let provider = "provider_id"
        static let temperature = "ai_temperature"       // v1 name — keep
        static let scope = "trigger_scope"
        static let hotkey = "hotkey_enabled"
        static let hud = "hud_enabled"
        static let sounds = "sounds_enabled"
        static let appearance = "appearance"
        static let onboarding = "onboarding_completed_v2"
        static let engineEnabled = "engine_enabled"
        static let excluded = "excluded_bundle_ids"
        static func apiKey(_ id: String) -> String { ProviderCatalog.legacyKeyNames[id] ?? "api_key_\(id)" }
        static func model(_ id: String) -> String { "model_\(id)" }
        static func endpoint(_ id: String) -> String { "endpoint_\(id)" }
    }

    @ObservationIgnored private let defaults: UserDefaults
    /// Bumped whenever per-provider values change so views observing them refresh.
    private var providerRevision = 0

    var providerID: String { didSet { defaults.set(providerID, forKey: Key.provider) } }
    var temperature: Double { didSet { defaults.set(temperature, forKey: Key.temperature) } }
    var triggerScope: TriggerScope { didSet { defaults.set(triggerScope.rawValue, forKey: Key.scope) } }
    var hotkeyEnabled: Bool { didSet { defaults.set(hotkeyEnabled, forKey: Key.hotkey) } }
    var showsHUD: Bool { didSet { defaults.set(showsHUD, forKey: Key.hud) } }
    var playsSounds: Bool { didSet { defaults.set(playsSounds, forKey: Key.sounds) } }
    var appearance: AppearancePreference { didSet { defaults.set(appearance.rawValue, forKey: Key.appearance) } }
    var onboardingCompleted: Bool { didSet { defaults.set(onboardingCompleted, forKey: Key.onboarding) } }
    var engineEnabled: Bool { didSet { defaults.set(engineEnabled, forKey: Key.engineEnabled) } }
    var excludedBundleIDs: [String] { didSet { defaults.set(excludedBundleIDs, forKey: Key.excluded) } }

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
        providerID = defaults.string(forKey: Key.provider) ?? ProviderCatalog.defaultProviderID
        temperature = defaults.object(forKey: Key.temperature) as? Double ?? ProviderCatalog.temperatureDefault
        triggerScope = TriggerScope(rawValue: defaults.string(forKey: Key.scope) ?? "") ?? .paragraph
        hotkeyEnabled = defaults.object(forKey: Key.hotkey) as? Bool ?? true
        showsHUD = defaults.object(forKey: Key.hud) as? Bool ?? true
        playsSounds = defaults.object(forKey: Key.sounds) as? Bool ?? false
        appearance = AppearancePreference(rawValue: defaults.string(forKey: Key.appearance) ?? "") ?? .system
        onboardingCompleted = defaults.bool(forKey: Key.onboarding)
        engineEnabled = defaults.object(forKey: Key.engineEnabled) as? Bool ?? true
        excludedBundleIDs = defaults.stringArray(forKey: Key.excluded) ?? []
        if !ProviderCatalog.all.contains(where: { $0.id == providerID }) { providerID = ProviderCatalog.defaultProviderID }
    }

    // MARK: Providers

    var activeProvider: ProviderPreset { ProviderCatalog.preset(id: providerID) }

    func apiKey(for provider: ProviderPreset) -> String {
        _ = providerRevision
        return defaults.string(forKey: Key.apiKey(provider.id)) ?? ""
    }

    func setAPIKey(_ value: String, for provider: ProviderPreset) {
        defaults.set(value.trimmingCharacters(in: .whitespacesAndNewlines), forKey: Key.apiKey(provider.id))
        providerRevision += 1
    }

    func model(for provider: ProviderPreset) -> String {
        _ = providerRevision
        let stored = defaults.string(forKey: Key.model(provider.id)) ?? ""
        // Ignore models the provider has shut down, so a saved retired id falls back to the default.
        let retired = ProviderCatalog.retiredModels[provider.id] ?? []
        return stored.isEmpty || retired.contains(stored) ? provider.model : stored
    }

    func setModel(_ value: String, for provider: ProviderPreset) {
        defaults.set(value.trimmingCharacters(in: .whitespacesAndNewlines), forKey: Key.model(provider.id))
        providerRevision += 1
    }

    func endpoint(for provider: ProviderPreset) -> String {
        _ = providerRevision
        let stored = defaults.string(forKey: Key.endpoint(provider.id)) ?? ""
        return stored.isEmpty ? provider.endpoint : stored
    }

    func setEndpoint(_ value: String, for provider: ProviderPreset) {
        defaults.set(value.trimmingCharacters(in: .whitespacesAndNewlines), forKey: Key.endpoint(provider.id))
        providerRevision += 1
    }

    func config(for provider: ProviderPreset) -> ProviderConfig {
        ProviderConfig(
            providerName: provider.name,
            endpoint: endpoint(for: provider),
            model: model(for: provider),
            apiKey: apiKey(for: provider),
            needsKey: provider.needsKey,
            temperature: temperature
        )
    }

    var activeConfig: ProviderConfig { config(for: activeProvider) }

    /// Whether the active provider has what it needs to make a request.
    var isProviderReady: Bool { activeConfig.missingRequirement == nil }

    func isConfigured(_ provider: ProviderPreset) -> Bool { config(for: provider).missingRequirement == nil }
}
