# TypeShift — TODO

---

## Phase 0 — DONE ✅

- [x] Initial Android app with AccessibilityService trigger detection
- [x] Groq API integration (`llama-3.3-70b-versatile`)
- [x] 17 built-in trigger commands
- [x] Android Instagram-style 4-tab UI (Home, Commands, Explore, Settings)
- [x] Custom user-defined commands (Android)
- [x] AI temperature slider (all platforms)
- [x] Aurora glassmorphism UI redesign — Android v1.3
- [x] `?joke` and `?simplify` commands (Android)
- [x] macOS menu bar app with NSMenuBarExtra
- [x] macOS 4-tab settings window (TabView)
- [x] macOS custom commands + temperature
- [x] macOS ⌃⇧Space hotkey
- [x] macOS three-strategy AX text reading (native → parameterized range → clipboard)
- [x] Windows WPF app built (untested)
- [x] GitHub Actions: Android APK workflow
- [x] GitHub Actions: Windows EXE workflow (self-contained, no .NET required)
- [x] Repo cleanup (removed legacy icons, added Gradle artifacts to .gitignore)
- [x] CONTEXT.md, AGENTS.md, tasks/ handover files

---

## v2.0 rebuild — DONE ✅ (2026-12-12)

- [x] Shared spec (`shared/tokens.json`, `commands.json`, `providers.json`) + `scripts/gen_shared.py` codegen with CI drift check
- [x] "Lens" design system doc (`docs/design-system.md`): roles, states, layer model, motion, performance tiers
- [x] macOS 2.0 on macOS 26: Liquid Glass UI (Home, Commands, Activity, Providers, Settings, menu bar, onboarding, HUD), event-tap engine with verified AX replacement, multi-provider
- [x] Android 2.0: Compose adaptive UI (tab bar / rail / sidebar), AGSL glass tiers, overlay pill, verified SET_TEXT replacement, multi-provider
- [x] Unit tests mirrored on both platforms (parser, validation, prompt builder, catalog)
- [x] CI screenshots for design review (macOS XCUITest, Android emulator) printed into job logs
- [x] Android emulator end-to-end test: trigger in another app → mock provider → in-place replacement
- [x] Android editorial redesign: hero rewrite demo, bundled Instrument Serif + DM Sans, flat content surfaces (2026-12-17)

## Next 📋

- [ ] **Install + test macOS 2.0 on a real Mac** — engine e2e can't run on hosted runners (no Accessibility grant)
- [ ] **Test Android 2.0 on a real phone** — Gboard/Samsung keyboard, WhatsApp, Gmail, Chrome fields; check paste fallback on apps that reject SET_TEXT
- [ ] **Verify signed release** — run `release.yml` (tag) and confirm the APK installs over v1.3 keeping the Groq key
- [ ] **macOS: move API keys to Keychain** once a Developer ID signature exists
- [ ] **Android screenshot coverage** — commands detail sheet, command editor, diagnostics, overlay failure state
- [ ] **Accessibility pass on device** — TalkBack/VoiceOver walkthrough, font scale 200%, contrast check of glass-over-photo backgrounds
- [ ] **Windows** — frozen at v1; decide whether to rebuild on the shared spec or drop it

---

## Archive — v1 backlog (superseded by the rebuild unless noted)

## Phase 1 — Current 🔨

- [ ] **Test Windows end-to-end** — install on actual Windows 10/11 machine, verify trigger → Groq → replacement works
- [x] **Port `?simplify` to macOS** — add to `TextMonitor.triggers` array + `SettingsView.swift` built-in list
- [x] **Port `?joke` to macOS** — same as above
- [ ] **Port `?simplify` and `?joke` to Windows** — add to `MainWindow.xaml.cs` `BuiltinCommands` array + `TextProcessor.cs` triggers dict
- [x] **Restore signed Android release APK** — reactivated `assembleRelease` in `release-android.yml` with `KEYSTORE_BASE64` decode
- [x] **Fix missing launcher icons** — adaptive icon (gradient bg + T› foreground + monochrome) in `mipmap-anydpi-v26`; manifest references now resolve
- [x] **Add splash screen** — `core-splashscreen` + `Theme.AIKeyboard.Starting` + `installSplashScreen()`
- [x] **Fix versionCode/versionName** — now driven by CI from tag (`VERSION_NAME`) + run number (`VERSION_CODE`)
- [x] **macOS CI workflow** (release.yml builds it; `macos-build-check.yml` compiles on branches) — add `.github/workflows/release-macos.yml`: `xcodegen generate` + `xcodebuild archive` + zip + upload to release
- [x] **Fix "Improve returns unrelated text" (Android)** — instruction now in `system` message + body built with `JSONObject` (was manual string escaping that broke on quotes/tabs/newlines)
- [x] **Multi-provider support (Android)** — `Providers.kt` with Groq/OpenAI/OpenRouter/Together/DeepSeek/Mistral/Local/Custom; provider picker + per-provider key/model/endpoint in Settings; one OpenAI-compatible code path; cleartext enabled for local servers

---

## Phase 2 — Next 📋

- [ ] **Port multi-provider to macOS + Windows** — same provider model; backs the CV "configurable AI provider support" claim across all platforms
- [ ] **`?undo` on Windows** — verify TextProcessor.cs correctly stores and restores original text
- [ ] **Windows tray: show processing indicator** — currently no visual feedback while Groq processes
- [ ] **Android Play Protect submission** — submit to Google's accessibility app whitelist to avoid "harmful app" warning on debug builds
- [ ] **Unify macOS prompt structure with Android** — both now use `role: system` for instruction; verify consistency
- [ ] **`?translate:XX` test on all platforms** — verify the regex-based detection works correctly on macOS and Windows
- [ ] **Error handling on Windows** — TextProcessor.cs has no UI feedback when Groq fails; add tray notification or balloon tip
- [ ] **macOS: `?undo` store per-field** — currently `lastOriginal` is a single string; concurrent edits across fields could corrupt it

---

## Phase 3 — Future 💡

- [ ] **Web browser extension** — Chrome/Firefox extension to inject trigger detection without needing OS-level accessibility
- [ ] **iOS version** — was removed; could be revisited as a keyboard extension
- [ ] **Streaming responses** — show Groq response token-by-token as it arrives (would need rethinking the in-place replacement model)
- [ ] **Usage stats** — track how often each command is used per platform
- [ ] **Command marketplace** — share custom commands between users
- [ ] **Offline fallback** — local model (Ollama) when internet is unavailable
- [ ] **Monetization** — Pro tier with more commands or a managed Groq key