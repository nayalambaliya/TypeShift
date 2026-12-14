# TypeShift — Project Context

**What it is:** A cross-platform AI writing assistant that rewrites text in place inside any app.
Type text, end it with a trigger such as `?fix`, and the text is replaced by the AI's rewrite —
no copy/paste, no app switching. Works with any OpenAI-compatible provider (Groq by default).

**Version:** 2.0 (full rebuild, December 2026). v1 code is gone; git history before `d4b4f22` is the reference.

---

## Platform Matrix

| Platform | Status | Entry point | Trigger mechanism | Min OS |
|---|---|---|---|---|
| macOS | ✅ v2.0 | SwiftUI `MenuBarExtra` + main window | `CGEventTap` (listen-only) + AX read/write; ⌃⇧Space hotkey on a selection | macOS 26 Tahoe |
| Android | ✅ v2.0 | `AiAccessibilityService` + Compose app | `TYPE_VIEW_TEXT_CHANGED` | Android 8.0 (API 26) |
| Windows | 🧊 Frozen at v1 | System tray (WPF) | `SetWindowsHookEx` WH_KEYBOARD_LL | Windows 10 |
| iOS | ❌ Removed | — | — | — |

Windows is intentionally frozen (decision 2026-12-12): it keeps v1 code and the v1 command set,
and is still built by `release.yml`. It does not use the shared spec.

---

## Architecture

**Shared spec → generated code → native presentation.** No cross-platform UI runtime.

```
shared/
  tokens.json      design tokens: palette (light/dark), type, space, radii, elevation, motion, glass roles
  commands.json    built-in commands, categories, system prompt, translate template
  providers.json   provider presets, timeouts, temperature default, legacy key names
scripts/gen_shared.py   → macos/TypeShift/Generated/*.swift, android/.../generated/*.kt
                          (--check fails CI if generated files are stale)
```

Edit the JSON, run `python3 scripts/gen_shared.py`, and commit both. Never edit `Generated/` by hand.

Both apps use the same layers:

| Layer | macOS (`macos/TypeShift/`) | Android (`android/app/src/main/java/com/nayal/aikeyboard/`) |
|---|---|---|
| Domain (pure, unit-tested) | `Domain/` TriggerParser, PromptBuilder, Command | `domain/` TriggerParser, PromptBuilder, Models |
| Data | `Data/` SettingsStore, CommandLibrary, ActivityStore, DiagnosticsLog | `data/` SettingsRepository, CommandRepository, ActivityRepository, DiagnosticsLog |
| Service | `Services/ProviderClient.swift` (URLSession) | `service/ProviderClient.kt` (HttpURLConnection) |
| Engine | `Engine/` KeyEventTap, AXElement, TextReplacer, TransformEngine, GlobalHotKey | `engine/` TransformEngine, TextReplacer, OverlayController/OverlayPill |
| Design system | `DesignSystem/` Glass (system `glassEffect`), Motion, components | `design/` Glass (AGSL lens), Motion, Theme, Components |
| UI | `UI/` Home, Commands, Activity, Providers, Settings, MenuBar, Onboarding, HUD | `ui/` Shell (adaptive), screens/, AppViewModel |
| Wiring | `App/AppModel.swift` | `TypeShiftApplication.kt` (`AppContainer`, manual DI) |

The trigger parsers are line-for-line ports of each other, and their unit tests mirror each other
(`macos/TypeShiftTests/TriggerParserTests.swift`, `android/app/src/test/.../TriggerParserTest.kt`).
Ranges are UTF-16 on both platforms.

**Replacement strategy:**
- macOS: AX `kAXSelectedTextRange` + `kAXSelectedText` write, verified by reading back → fallback select + ⌘V paste with pasteboard restore → result copied.
- Android: `ACTION_SET_TEXT` + caret, verified → select + `ACTION_PASTE` with clipboard restore → result copied.

**Undo:** typing `?undo` right after a transform restores the original; the HUD/pill also has an Undo button.

---

## AI Provider Integration

- OpenAI-compatible `POST …/chat/completions`, non-streaming.
- Presets (`shared/providers.json`): Groq (default), OpenAI, OpenRouter, Together, DeepSeek, Mistral, Local (Ollama/LM Studio), Custom.
- Default model: Groq `openai/gpt-oss-120b` (since 2026-12-14). Groq shut down `llama-3.3-70b-versatile` for free/developer tiers on 2026-08-16; requests to it return 404 "model does not exist". Groq returns gpt-oss reasoning in a separate `reasoning` field, so `content` stays clean.
- Timeouts: connect 15 s, request 30 s (both platforms, from the spec).
- Prompt: system message = `commands.json` `systemPrompt` with `{instruction}`; user message = the text. Output is cleaned (code fences, "Here's…:" preambles, wrapping quotes) by `PromptBuilder.cleanOutput`.

**Storage (keys kept from v1 so upgrades keep settings):**

| | macOS (`UserDefaults.standard`) | Android (`SharedPreferences "ai_keyboard_prefs"`) |
|---|---|---|
| Groq API key | `groq_api_key` | `gemini_api_key` ⚠️ legacy name — never rename |
| Other providers' keys | `api_key_<id>` | `key_<id>` |
| Model / endpoint overrides | `model_<id>`, `endpoint_<id>` | `model_<id>`, `endpoint_<id>` |
| Selected provider | `provider_id` | `selected_provider` |
| Temperature | `ai_temperature` (Double, 0.7) | `ai_temperature` (Float, 0.7) |
| Custom commands | `custom_commands` (JSON Data) | `custom_commands` (JSON string) |
| Trigger scope | `trigger_scope` | `trigger_scope` |
| Onboarding done | `onboarding_completed_v2` | `onboarding_completed_v2` |
| Activity history | `~/Library/Application Support/TypeShift/activity.json` | `filesDir/activity.json` |

macOS keys are in UserDefaults, not the Keychain, on purpose: the app is ad-hoc signed, and each
rebuild changes the signature, which would make Keychain items prompt on every update.

Custom command JSON (same on every platform): `[{"id":"…","trigger":"?foo","name":"Foo","prompt":"…"}]`.

---

## Command Registry

Source of truth: `shared/commands.json`. Trigger strings are user-facing — never change them.

| Trigger | Title | macOS | Android | Windows (v1) |
|---|---|---|---|---|
| `?fix` | Fix | ✅ | ✅ | ✅ |
| `?improve` | Improve | ✅ | ✅ | ✅ |
| `?simplify` | Simplify | ✅ | ✅ | ❌ |
| `?shorter` | Shorten | ✅ | ✅ | ✅ |
| `?longer` | Expand | ✅ | ✅ | ✅ |
| `?formal` | Formal | ✅ | ✅ | ✅ |
| `?casual` | Casual | ✅ | ✅ | ✅ |
| `?human` | Humanize | ✅ | ✅ | ✅ |
| `?hinglish` | Hinglish | ✅ | ✅ | ✅ |
| `?emoji` | Emojify | ✅ | ✅ | ✅ |
| `?reply` | Reply | ✅ | ✅ | ✅ |
| `?tweet` | Post | ✅ | ✅ | ✅ |
| `?bullet` | Bullets | ✅ | ✅ | ✅ |
| `?subject` | Subject line | ✅ | ✅ | ✅ |
| `?headline` | Headline | ✅ | ✅ | ✅ |
| `?tldr` | Summarize | ✅ | ✅ | ✅ |
| `?eli5` | Explain simply | ✅ | ✅ | ✅ |
| `?roast` | Roast | ✅ | ✅ | ✅ |
| `?joke` | Joke | ✅ | ✅ | ❌ |
| `?undo` | Undo last | ✅ | ✅ | ✅ |
| `?translate:XX` | Translate (code or name, e.g. `fr`, `hindi`) | ✅ | ✅ | ✅ |

**Intentional divergences:**
- Windows lacks `?simplify` and `?joke` (frozen at v1).
- macOS-only: ⌃⇧Space transforms the current selection; menu-bar quick commands.
- Trigger scope ("current paragraph" vs "entire field") is a v2 setting; Windows keeps its v1 behaviour.

---

## Design System — "Lens" (v2)

Full spec: [`docs/design-system.md`](docs/design-system.md). Tokens: `shared/tokens.json`.

- Layer model: background (atmosphere) → content (never glass) → glass layer (navigation, toolbars, sheets) → floating (HUD/pill).
- Glass roles: `subtle`, `secondary` (content layer, no lensing) and `primary`, `elevated`, `navigation`, `floating`, `modal` (lensing).
- macOS 26: system Liquid Glass (`glassEffect`, `.glass`/`.glassProminent` buttons, `GlassEffectContainer`).
- Android tiers: **Full** = API 33+ blur + AGSL edge lens; **Reduced** = API 31–32 or Battery Saver, blur only; **Solid** = API ≤ 30, tinted fill.
  The overlay pill over other apps is always tinted (Android can't sample another app's pixels).
- Motion: springs from tokens; "Reduce motion" (macOS) / "Remove animations" (Android) switch to short fades.
- Accent: `#5B4BF5` light / `#8E80FF` dark.

---

## Build Instructions

### macOS
```bash
cd macos
xcodegen generate          # REQUIRED: TypeShift.xcodeproj is generated and gitignored
xcodebuild -project TypeShift.xcodeproj -scheme TypeShift -configuration Release build
```
Requires Xcode 26 and XcodeGen (`brew install xcodegen`). The app needs macOS 26.

Distribution is unsigned (ad-hoc, `CODE_SIGN_IDENTITY: "-"`): `xattr -cr TypeShift.app` or Right-click → Open.
After installing a new build, re-grant Accessibility (System Settings → Privacy & Security → Accessibility:
remove the old TypeShift entry, add the new one). A changed signature invalidates the old grant.

### Android
```bash
cd android
./gradlew assembleDebug testDebugUnitTest   # no keystore needed
./gradlew assembleRelease                   # needs KEYSTORE_* env vars
```
Requires JDK 21 + Android SDK (not available in Claude cloud sessions — use CI).

### Windows (frozen)
`dotnet build windows/TypeShift.csproj -c Release` — Windows or GitHub Actions only.

---

## CI/CD

| Workflow | Trigger | What it does |
|---|---|---|
| `macos-build-check.yml` | push (non-main) touching `macos/`, `shared/`, codegen | spec drift check, unit tests (Swift Testing), Release build + zip, XCUITest screenshots printed as base64 JPEG in the log |
| `android-build-check.yml` | push (non-main) touching `android/`, `shared/`, codegen, scripts | spec drift check, `assembleDebug`, JVM unit tests, emulator screenshots (compact / medium / expanded) and an **end-to-end trigger test** against a mock provider (`scripts/mock_llm.py`) |
| `release.yml` | `v*` tags, `workflow_dispatch` | signed Android release APK, macOS zip, Windows EXE → GitHub Release |

Branch builds download unwrapped: `TypeShift-macOS.zip` and `TypeShift-android-debug.apk` (upload-artifact v7, `archive: false`).

Screenshots are printed between `=====SHOT-BEGIN name=====` / `=====SHOT-END name=====` markers in the
job log, because artifact downloads are blocked from Claude cloud sessions. Fetch with
`gh api repos/nayalambaliya/TypeShift/actions/jobs/<job-id>/logs`.

**UI test hooks (screenshots only):**
- macOS: launch argument `--ui-testing` plus `-ui_open main|onboarding`, `-ui_section`, `-appearance` (demo data in memory).
- Android (debug builds only): `am start … --es ui_open home|commands|activity|settings|provider|diagnostics|onboarding --es appearance light|dark` and optional `--es provider/endpoint/model` (`ui/DemoMode.kt`).

GitHub secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (used by `release.yml`).

---

## Known Issues / Open Items

1. **Android glass over other apps is not real glass** — the overlay pill uses the tinted fallback.
2. **macOS API keys are in UserDefaults**, not the Keychain (see above). Move them once there is a Developer ID signature.
3. **macOS engine is not tested end-to-end in CI** — no way to grant Accessibility on hosted runners. Android has an emulator e2e test.
4. **Windows frozen at v1** — untested end-to-end, lacks `?simplify`/`?joke`, and still hard-codes the retired `llama-3.3-70b-versatile` (`windows/Core/GroqApi.cs`), so it no longer works on Groq free/developer accounts.
5. **Android release signing** — `release.yml` builds a signed APK from secrets; not re-verified since v2.
6. **Accessibility grant after macOS updates** — ad-hoc signing means users must re-grant after each install.

---

## Hard Constraints

- Never rename Android SharedPreferences key `"gemini_api_key"` or package `com.nayal.aikeyboard`.
- Never change the macOS bundle id `com.nayal.typeshift.mac` (it keeps users' UserDefaults).
- Never change trigger strings.
- Never commit keystores, `.env`, or API keys.
- Changing the default Groq model requires a DEVLOG note.
- Generated code comes only from `scripts/gen_shared.py`.
