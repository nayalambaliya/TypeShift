package com.nayal.aikeyboard.ui

import android.content.Intent
import com.nayal.aikeyboard.BuildConfig
import com.nayal.aikeyboard.data.AppearancePreference
import com.nayal.aikeyboard.data.SettingsRepository
import com.nayal.aikeyboard.domain.ActivityItem
import com.nayal.aikeyboard.generated.CommandCatalog

/**
 * Debug-only launch hook for CI design-review screenshots (the Android twin of the macOS
 * `--ui-testing` flag). Release builds ignore it entirely.
 *
 *   adb shell am start -S -n com.nayal.aikeyboard/.MainActivity \
 *       --es ui_open commands --es appearance dark
 *
 * ui_open: onboarding | home | commands | activity | settings | provider | diagnostics
 * provider + endpoint + model (optional): point the engine at a test server, e.g. the CI mock.
 */
object DemoMode {
    fun apply(intent: Intent?, vm: AppViewModel) {
        if (!BuildConfig.DEBUG) return
        val open = intent?.getStringExtra("ui_open") ?: return

        when (intent.getStringExtra("appearance")) {
            "light" -> vm.settings.setAppearance(AppearancePreference.Light)
            "dark" -> vm.settings.setAppearance(AppearancePreference.Dark)
        }
        vm.settings.setOnboardingCompleted(open != "onboarding")
        intent.getStringExtra("provider")?.let { id ->
            val preset = SettingsRepository.preset(id)
            vm.settings.setProvider(preset.id)
            intent.getStringExtra("endpoint")?.let { vm.settings.setEndpoint(preset, it) }
            intent.getStringExtra("model")?.let { vm.settings.setModel(preset, it) }
        }
        vm.activity.seed(samples())
        vm.subScreen = null
        when (open) {
            "commands" -> vm.navigate(Destination.Commands)
            "activity" -> vm.navigate(Destination.Activity)
            "settings" -> vm.navigate(Destination.Settings)
            "provider" -> { vm.navigate(Destination.Settings); vm.subScreen = SubScreen.Provider }
            "diagnostics" -> { vm.navigate(Destination.Settings); vm.subScreen = SubScreen.Diagnostics }
            else -> vm.navigate(Destination.Home)
        }
    }

    private fun samples(): List<ActivityItem> {
        val now = System.currentTimeMillis()
        val rows = listOf(
            Sample("fix", "i think we shud meet tmrw to discus the plan", "I think we should meet tomorrow to discuss the plan.", "Slack", 4 * 60, 412),
            Sample("formal", "hey can u send me the report by tmrw thx", "Could you please send me the report by tomorrow? Thank you.", "Gmail", 38 * 60, 655),
            Sample("shorter", "I wanted to reach out and let you know that unfortunately I won't be able to make it to the meeting that we had scheduled for Thursday afternoon.", "Sorry, I can't make Thursday afternoon's meeting.", "Keep", 3 * 3600, 530),
            Sample("emoji", "Launch went great, thanks everyone", "Launch went great 🚀 thanks everyone 🙌", "Slack", 5 * 3600, 388),
            Sample("improve", "Our app make writing more faster for people", "Our app helps people write faster.", "Chrome", 26 * 3600, 702),
            Sample("tldr", "The quarterly review covered revenue growth of 12%, two new hires on the platform team, and a plan to migrate the billing service by March.", "Revenue +12%, two platform hires, billing migration by March.", "Notion", 27 * 3600, 811),
        )
        return rows.mapNotNull { s ->
            val command = CommandCatalog.builtins.firstOrNull { it.id == s.id } ?: return@mapNotNull null
            ActivityItem(
                timestamp = now - s.agoSeconds * 1000L,
                commandId = command.id, commandTitle = command.title, appLabel = s.app,
                source = ActivityItem.Source.Typed, original = s.original, result = s.result, durationMs = s.ms,
            )
        }
    }

    private data class Sample(val id: String, val original: String, val result: String, val app: String, val agoSeconds: Long, val ms: Long)
}
