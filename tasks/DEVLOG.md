# TypeShift — Dev Log
> Newest entry at top. Agents: append entries, never edit existing ones.

---

## 2026-12-17 · Claude Opus 5.5 · Android: pill off, new icon, beta.4, editorial redesign

**Mode:** Mixed (Builder + design)
**Did:**
- Progress pill off by default (`SettingsRepository` key `overlay_enabled_v2`, default false); `TransformEngine.notify()` falls back to a toast for errors/info only. User found the pill glitchy.
- New launcher icon (I-beam caret + AI sparkle on the indigo gradient): `ic_launcher_background/foreground/monochrome.xml`, splash icon background.
- PR #9 merged into `claude/loving-ride-xqbbcs`; released **v2.0.0-beta.4** (run 50122793741): https://github.com/nayalambaliya/TypeShift/releases/tag/v2.0.0-beta.4
- Redesign after "looks boxy, no effect" feedback (frontend-design skill):
  - `design/RewriteDemo.kt` (new): Home's signature moment — messy line + trigger is struck through, the clean line types in under a caret; cycles ?fix/?formal/?shorter; static with Remove animations.
  - Home hero = brand gradient panel (`Modifier.heroSurface`) carrying the demo + engine status/next action (`ButtonKind.OnHero`).
  - Type: Instrument Serif (display/title) + DM Sans (UI), bundled in `res/font` (OFL, latin subset, converted from Fontsource woff2). Android display 44sp / title 30sp, weight 400.
  - Fewer boxes: `ContentCard`/`PressableSurface(Subtle)` are flat fills without rims; stats are plain numerals; popular commands are trigger pills; Commands is a list under serif category headings; `TriggerChip` is accent text (no mono chip); small `CommandGlyph`s are bare icons, large ones use the hero gradient; tab bar selection is the hero gradient.
  - Background: one soft hero-coloured glow instead of three colour pools.
**State:** Android — redesign on `claude/type-shift-discussion-r8mz2t`, CI green (build, unit tests, emulator e2e + screenshots). macOS — only gained 4 unused palette tokens. Windows — untouched.
**Decided:** New shared tokens `heroStart/heroEnd/onHero/mark` (added to both palettes so macOS can adopt them later) rather than hard-coding the icon gradient. Glass (AGSL) kept for navigation chrome only; content is flat so the hero is the one loud element.
**Next:** User review of screenshots → PR into `claude/loving-ride-xqbbcs` → beta.5 if approved. Consider serif section headings in Settings; macOS adoption of the hero tokens.
**Modified:** `shared/tokens.json`, generated `Tokens.kt`/`Tokens.swift`, `android/.../design/{Components,Theme,RewriteDemo}.kt`, `android/.../ui/Shell.kt`, `android/.../ui/screens/{Home,Commands,Onboarding}Screen.kt`, `android/app/src/main/res/font/*.ttf`, `android/.../engine/TransformEngine.kt`, `android/.../data/SettingsRepository.kt`, `android/app/src/main/res/drawable/ic_launcher_*.xml`, `android/app/src/main/res/values/themes.xml`, `tasks/DEVLOG.md`, `tasks/todo.md`

---

## 2026-12-14 · Claude Opus 5.5 · Ignore saved retired models (beta.2 still 404'd)

**Mode:** Researcher + Builder
**Did:**
- beta.2 still failed with "model does not exist" on the user's phone. Root cause: v1's Settings screen pre-filled the model field with the default and `saveModel()` stored it, so upgraded installs have `model_groq = llama-3.3-70b-versatile`. v2 treated that as a user choice and it overrode the new default.
- `shared/providers.json`: new `retiredModels` map (Groq models confirmed shut down). `gen_shared.py` emits `ProviderCatalog.retiredModels` for Swift and Kotlin.
- Android `SettingsRepository.model()` and macOS `SettingsStore.model(for:)`: a saved model that is blank or retired falls back to the preset default.
- Tests (both platforms): no preset's default model may be on the retired list.
**State:** Fix on branch; release pending CI.
**Decided:** Ignore rather than delete the stored value (getter stays side-effect free); the edit field then shows blank and saving writes blank. Left `llama-3.1-8b-instant` off the list — not confirmed retired, and a user may have picked it deliberately.
**Published:** v2.0.0-beta.3 (run 49340818741, tag on `ee014f3`): https://github.com/nayalambaliya/TypeShift/releases/tag/v2.0.0-beta.3
**Next:** Confirm on the user's phone.
**Modified:** `shared/providers.json`, `scripts/gen_shared.py`, generated `ProviderCatalog.swift`/`.kt`, `android/.../data/SettingsRepository.kt`, `macos/TypeShift/Data/SettingsStore.swift`, `android/app/src/test/.../PromptBuilderTest.kt`, `macos/TypeShiftTests/TriggerParserTests.swift`, `tasks/DEVLOG.md`, `tasks/lessons.md`

---

## 2026-12-14 · Claude Opus 5.5 · Groq default model → openai/gpt-oss-120b

**Mode:** Researcher + Builder
**Did:**
- User's first real-phone test of v2.0.0-beta.1 failed with "Server error 404: The model `llama-3.3-70b-versatile` does not exist or you do not have access to it".
- Cause: Groq shut that model down for free/developer tiers on 2026-08-16 (Groq deprecations page); its listed replacements are `openai/gpt-oss-120b` and `qwen/qwen3.6-27b` (preview).
- `shared/providers.json`: Groq default model → `openai/gpt-oss-120b`; regenerated `ProviderCatalog.swift` / `ProviderCatalog.kt`.
**State:** macOS + Android get the new default on the next build. Existing installs pick it up too: both apps store the model as blank unless the user typed a different one. Windows (frozen v1) still uses the retired model.
**Decided (model change):** `openai/gpt-oss-120b` — Groq's first-listed replacement, not a preview model, and on the free tier. It's a reasoning model; Groq returns reasoning in `message.reasoning`, so `content` is just the rewrite. No `max_tokens` is sent, so reasoning can't truncate the answer. Didn't add `reasoning_effort: low` — Groq rejects it on non-reasoning models, and users can override the model.
**Published:** v2.0.0-beta.2 pre-release (run 49336286079, tag on `5427ee0`) at the user's request: https://github.com/nayalambaliya/TypeShift/releases/tag/v2.0.0-beta.2
**Next:** Measure latency vs. the old model on device; decide whether to fix Windows.
**Modified:** `shared/providers.json`, `macos/TypeShift/Generated/ProviderCatalog.swift`, `android/.../generated/ProviderCatalog.kt`, `CONTEXT.md`, `tasks/DEVLOG.md`

---

## 2026-12-14 · Claude Opus 5.5 · v2.0.0-beta.1 pre-release

**Mode:** Builder
**Did:**
- User couldn't install the CI debug APK on their phone (Play Protect: "App can't be installed / might be harmful" — Accessibility Service apps sideloaded from a browser; see L-006) and asked for a GitHub download.
- `release.yml`: suffixed tags (`v2.0.0-beta.1`) publish as pre-releases; macOS `MARKETING_VERSION` strips the suffix (must be numeric); `target_commitish: github.sha` so a manual run tags the commit it built; release notes now cover Play Protect, "Allow restricted settings" and upgrading from v1.x.
- Tag pushes are refused from cloud sessions, so the release was started with `workflow_dispatch` (`tag_name=v2.0.0-beta.1`) on `claude/loving-ride-xqbbcs`. Run 49331654739 ✅.
- Published https://github.com/nayalambaliya/TypeShift/releases/tag/v2.0.0-beta.1 (pre-release, tag on `783a885`): signed `TypeShift-android.apk`, `TypeShift-macOS.zip`, `TypeShift-windows.exe` (v1, frozen).
**State:** Android signed release APK built from v2 code; still untested on a physical phone. macOS/Windows unchanged.
**Decided:** Pre-release (not "latest") until 2.0 is verified on hardware; v1.8 stays the latest stable release.
**Next:** User installs the release APK (same signing key as v1.x, so it should update in place); verify triggers in real apps; then publish a stable v2.0.0.
**Modified:** `.github/workflows/release.yml`, `tasks/DEVLOG.md`

---

## 2026-12-12 · Claude Opus 5.5 · Unwrapped CI downloads

**Mode:** Researcher + Builder
**Did:**
- User's Archive Utility refused the `TypeShift-macOS` artifact ("unsupported format"): the download was GitHub's zip wrapping our `ditto` zip.
- `macos-build-check.yml` / `android-build-check.yml`: `actions/upload-artifact@v7` with `archive: false`, so the downloads are `TypeShift-macOS.zip` and `TypeShift-android-debug.apk` themselves; emulator job uses `download-artifact@v8`. Screenshot uploads moved to v7 too (Node 20 deprecation warning).
**State:** macOS/Android code unchanged; CI packaging only.
**Decided:** Keep the `ditto` zip on macOS (preserves the bundle's symlinks and permissions, which raw artifact uploads lose).
**Next:** User installs from the unwrapped zip; then real-hardware testing as in the previous entry.
**Modified:** `.github/workflows/macos-build-check.yml`, `.github/workflows/android-build-check.yml`, `CONTEXT.md`, `tasks/lessons.md`, `tasks/DEVLOG.md`

---

## 2026-12-12 · Claude Opus 5.5 · TypeShift 2.0 — full rebuild (shared spec, macOS 26, Android)

**Mode:** Mixed (Strategic → Builder → Researcher on CI output)

**Did:**
- User asked to restart the app from scratch with a Liquid Glass design system. Decisions (user): native SwiftUI + Compose with a shared JSON spec, macOS 26+ only, Windows frozen, own AGSL glass on Android (no new dependency).
- Shared spec: `shared/tokens.json`, `commands.json`, `providers.json`; `scripts/gen_shared.py` generates Swift + Kotlin (`--check` in CI). Design doc `docs/design-system.md` ("Lens": roles, states, layers, motion, tiers).
- macOS: deleted `macos/TypeShiftMac*`; new `macos/TypeShift/` app (App, Domain, Data, Services, Engine, DesignSystem, UI, Generated). Event tap + AX engine with verified replacement and paste fallback, ⌃⇧Space on selection, HUD panel, menu bar panel, onboarding, multi-provider, activity history, diagnostics. Swift Testing unit tests + XCUITest screenshots.
- Android: deleted the v1 single-file app; new layered Compose app (domain/data/service/engine/design/ui) with adaptive shell, overlay pill, AGSL lens (Full/Reduced/Solid tiers), multi-provider, JVM unit tests. Debug-only `DemoMode` launch extras.
- CI: `macos-build-check.yml` (macos-26: drift check, tests, release zip, screenshots); new `android-build-check.yml` (build, unit tests, emulator screenshots in 3 width classes, end-to-end trigger test against `scripts/mock_llm.py`). Screenshots printed as base64 in job logs (L-012).
- Fixes from screenshot review: brand tint on macOS, non-wrapping trigger chips, honest provider status; Android AGSL size uniform (L-013), light-mode status bar icons, glass rim fading to nothing in dark, header action alignment, overlay pill covering the edited text and showing focus rings (L-014), async history load overwriting new items.
- Docs: rewrote `CONTEXT.md`; updated `AGENTS.md` (xcodeproj now generated + gitignored, scheme `TypeShift`, shared spec rules), `tasks/todo.md`, `tasks/lessons.md` (L-011…L-014); corrected design-doc claims that weren't implemented.

**State:**
- macOS: ✅ builds on macos-26 with zero Swift warnings, 20 unit tests pass, screenshots reviewed. ❌ Not run on a real Mac; engine e2e untested (needs an Accessibility grant).
- Android: ✅ builds, unit tests pass, emulator screenshots reviewed, **e2e PASS** (Settings search field: `helo wrld ?fix` → mock provider → "Hello world." in place, Working + Success pills captured). ❌ Not run on a physical phone.
- Windows: 🧊 unchanged v1.

**Decided:**
- Groq default model unchanged (`llama-3.3-70b-versatile`).
- All v1 storage keys kept (`gemini_api_key`, `groq_api_key`, `ai_temperature`, `custom_commands`, bundle id, package) so upgrades keep settings; new keys are additive.
- macOS keys stay in UserDefaults until a stable signature exists (Keychain would prompt after every ad-hoc rebuild).
- `macos/TypeShift.xcodeproj` is no longer committed; CI runs `xcodegen generate`.
- Removed the unused google-fonts dependency on Android; no dependencies added.
- History: `ec38ce1` accidentally carried the staged Android deletions; not rewritten (pushed). See L-011.

**Next:**
- Install macOS 2.0 on the user's Mac (`xattr -cr`, re-grant Accessibility) and test real apps.
- Install the Android debug/release APK on a phone; test common keyboards/apps.
- Tag a release once both are verified on hardware.

**Modified:**
- `shared/*` (new), `scripts/gen_shared.py`, `scripts/gen_icon.py`, `scripts/android_screenshots.sh`, `scripts/mock_llm.py`
- `macos/project.yml`, `macos/TypeShift/**` (new), `macos/TypeShiftTests/**`, `macos/TypeShiftUITests/**`; removed `macos/TypeShiftMac/**`, `macos/TypeShiftMac.xcodeproj`
- `android/app/build.gradle.kts`, `AndroidManifest.xml`, `res/values*/`, `res/xml/accessibility_service_config.xml`, `android/app/src/main/java/com/nayal/aikeyboard/**` (rewritten), `android/app/src/test/**`; removed v1 sources, IME resources, example tests
- `.github/workflows/macos-build-check.yml`, `.github/workflows/android-build-check.yml` (new), `.github/workflows/release.yml`, `.gitignore`
- `docs/design-system.md`, `docs/icon-preview.png`, `CONTEXT.md`, `AGENTS.md`, `tasks/todo.md`, `tasks/lessons.md`, `tasks/DEVLOG.md`

---

## 2026-12-12 · Claude Opus 5.5 · macOS bug sweep + ?simplify/?joke parity

**Mode:** Researcher + Builder

**Did:**
- User asked to install on their Mac, find bugs, fix and reinstall. Mac was not connected to the cloud session, so did a code review + CI compile instead; install left to the user.
- `TextMonitor.onKey`: replaced leading throttle (dropped the last key of fast-typed triggers → `?fix` sometimes never fired) with a trailing debounce (generation counter, 120 ms).
- `TextMonitor.replaceLastChars`: now takes the replaced string; AX range selection uses UTF-16 length (Character count selected the wrong span when text had emoji).
- Hotkey/menu flows set `isProcessing` up front so the typing monitor can't race the synthetic Cmd+A/C/V; all early-exit paths reset it.
- ⌃⇧Space hotkey now honours custom commands; `lastActiveApp` seeded at launch so menu commands work before any app switch; synthetic key-up events carry modifier flags.
- `GroqAPI.swift`: strict "transformer" system prompt ported from Android; `friendlyError()` gives specific status (invalid key / rate limit / timeout / offline).
- Ported `?simplify` and `?joke` to macOS (`TextMonitor.triggers`, menu bar, Settings list).
- New `.github/workflows/macos-build-check.yml`: compile-only check on non-main branch pushes touching `macos/`. Run 49004721308 ✅.

**State:**
- macOS: ✅ Compiles in CI. Not yet run on a real Mac after these changes.
- Android/Windows: untouched. Windows still lacks `?simplify`/`?joke`.

**Decided:**
- Compile-only branch CI for macOS since cloud-session agents can't build Swift/Cocoa on Linux.
- Left pre-existing Swift warnings (unused `activate()` result, Sendable mutation in workspace observer) — harmless in Swift 5 mode.

**Next:**
- User to install + test on Mac (Accessibility permission must be re-granted after replacing the binary — L-003).
- Port `?simplify`/`?joke` to Windows; multi-provider for macOS/Windows.

**Modified:**
- `macos/TypeShiftMac/TextMonitor.swift`, `GroqAPI.swift`, `TypeShiftMacApp.swift`, `SettingsView.swift`
- `.github/workflows/macos-build-check.yml` (new)
- `CONTEXT.md`, `tasks/todo.md`, `tasks/DEVLOG.md`

---

## 2026-06-17 · Claude Opus 4.8 · Fix recurring release failures + Windows compile errors

**Mode:** Researcher + Builder

**Did:**
- **Root-caused the "release fails every time" problem:** three separate workflows (`release-android.yml`, `release-macos.yml`, `release-windows.yml`) all triggered on the same `v*` tag and raced to create the *same* GitHub Release. Concurrent release creation returned HTML error pages ("Unexpected error fetching GitHub release for tag…"), so one job won and the others failed. The builds themselves were fine.
- **Fixed it:** merged all three into one `release.yml` — `build-android`/`build-macos`/`build-windows` run in parallel and upload artifacts; a single `release` job (`needs:` all three, `if: always()`) publishes everything in one `action-gh-release` call. No more race.
- **Fixed the Windows compile errors** (the app was written but never actually compiled before): `CS0104` ambiguous references because the project enables both WPF and WinForms — aliased `Color/FontFamily/Brushes/Orientation/Button/HorizontalAlignment/VerticalAlignment` to WPF in `MainWindow.xaml.cs`, `Application` to WPF in `TextProcessor.cs`; fixed `Settings.Default.X` → `Settings.X` (`CS0117`).
- v1.7 release built **all three platforms green** and attached APK + macOS zip + Windows EXE. Cleaned up partial v1.4/v1.5/v1.6 releases.

**State:**
- CI: ✅ One consolidated workflow, all three platforms passing.
- Windows: ✅ Now actually compiles + publishes a self-contained EXE (first successful Windows build).

**Decided:**
- One release workflow with a fan-in `release` job is the correct pattern — never have multiple workflows write to the same release/tag concurrently.

**Next:**
- Port multi-provider to macOS + Windows
- Optional: bump action versions off deprecated Node 20

**Modified:**
- `.github/workflows/release.yml` (new, replaces the three)
- deleted `release-android.yml`, `release-macos.yml`, `release-windows.yml`
- `windows/MainWindow.xaml.cs`, `windows/Core/TextProcessor.cs`

---

## 2026-06-17 · Claude Opus 4.8 · AI prompt fix + multi-provider support (Android)

**Mode:** Builder

**Did:**
- **Fixed the "Improve returns unrelated text" bug** in `AiAccessibilityService.callAI`: instruction now sent as a `system` message (was folded into the user turn), and the request body is built with `JSONObject`/`JSONArray` (was hand-built string with manual escaping that corrupted on quotes/tabs/newlines/unicode). Improves every command, not just `?improve`.
- **Added multi-provider support** (the CV's "configurable AI provider support with custom API keys and local models" claim, now real):
  - New `Providers.kt`: `AiProvider` model + presets (Groq, OpenAI, OpenRouter, Together, DeepSeek, Mistral, Local Ollama/LM Studio, Custom) + SharedPreferences helpers. Key insight — all are OpenAI-compatible `/chat/completions`, so one network path serves all.
  - `callAI` now resolves endpoint/model/key from the selected provider; Authorization header only sent when a key exists (local needs none).
  - Settings UI: replaced `ApiKeyCard` with `ProviderCard` (provider chips + per-provider key/model, plus Server URL for local/custom). `ModelInfoCard` + Home `StatsRow` reflect the selected provider.
  - Groq key keeps legacy pref name `gemini_api_key` (L-001) so existing users keep their key.
  - Manifest: `usesCleartextTraffic="true"` so local HTTP LLM servers on LAN work.
- Verified with `./gradlew assembleDebug` → BUILD SUCCESSFUL.

**State:**
- Android: ✅ Builds. AI quality fix + full multi-provider live in code (not yet released/tagged).
- macOS/Windows: still Groq-only — multi-provider not yet ported.

**Decided:**
- OpenAI-compatible-only provider set for v1 (covers Groq/OpenAI/OpenRouter/Together/DeepSeek/Mistral/local). Anthropic + Gemini use different schemas — deferred (would need per-provider adapters).
- Model field editable for every provider, not just custom.

**Next:**
- Port multi-provider to macOS + Windows for parity
- Optional: tag a release to ship the signed APK with these changes
- Still open from audit: R8/minification, EncryptedSharedPreferences

**Modified:**
- `android/app/src/main/java/com/nayal/aikeyboard/Providers.kt` (new)
- `android/app/src/main/java/com/nayal/aikeyboard/AiAccessibilityService.kt`
- `android/app/src/main/java/com/nayal/aikeyboard/MainActivity.kt`
- `android/app/src/main/AndroidManifest.xml`

---

## 2026-06-13 · Claude Opus 4.8 · Critical fixes — icons, signed release, versioning

**Mode:** Builder

**Did:**
- **Root-caused the missing launcher icons:** manifest referenced `@mipmap/ic_launcher` but no mipmap resources existed (cleanup commit `c3bbcd7` removed `.webp` + adaptive XMLs; `.png` were already gone). Build was broken.
- Created adaptive icon set (minSdk 26 → vector-only, no PNG buckets):
  - `drawable/ic_launcher_background.xml` — #3D2BFF→#7B61FF diagonal gradient
  - `drawable/ic_launcher_foreground.xml` — white "T›" stroke wordmark, inside safe zone
  - `drawable/ic_launcher_monochrome.xml` — Android 13 themed-icon layer
  - `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml`
- Added splash: `core-splashscreen:1.0.1`, `Theme.AIKeyboard.Starting`, `installSplashScreen()` in MainActivity, manifest activity theme switched to `.Starting`
- **Fixed Play Protect root cause:** `release-android.yml` now decodes `KEYSTORE_BASE64` and runs `assembleRelease` (was debug-signed)
- **Fixed versioning:** `build.gradle.kts` reads `VERSION_NAME` (from tag, `v` stripped) + `VERSION_CODE` (from `github.run_number`); CI injects both
- Added `*.jks` / `*.keystore` to `.gitignore`
- Verified with `./gradlew assembleDebug` → BUILD SUCCESSFUL

**State:**
- Android: ✅ Builds clean. Icons render. Next signed release will be a proper release-signed APK with correct version.

**Decided:**
- Vector-only adaptive icons (no density PNGs) — justified by minSdk 26
- Version driven by CI, not hardcoded — prevents the "every release is v1.0" bug recurring

**Next (from the audit, not yet done):**
- HIGH: fix AI prompt structure (system prompt + JSONObject body) — the "Improve returns unrelated text" bug
- HIGH: enable R8 + proguard rules
- HIGH: EncryptedSharedPreferences for API key
- Note: template audit Parts 2 (camera/mic/location perms), Scoped Storage, FileProvider, Room/SQL are N/A — app only declares INTERNET

**Modified:**
- `android/app/src/main/res/drawable/ic_launcher_background.xml` (new)
- `android/app/src/main/res/drawable/ic_launcher_foreground.xml` (new)
- `android/app/src/main/res/drawable/ic_launcher_monochrome.xml` (new)
- `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` (new)
- `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` (new)
- `android/app/src/main/res/values/themes.xml`
- `android/app/src/main/AndroidManifest.xml`
- `android/app/src/main/java/com/nayal/aikeyboard/MainActivity.kt`
- `android/app/build.gradle.kts`
- `.github/workflows/release-android.yml`
- `.gitignore`

---

## 2026-06-13 · Claude Sonnet 4.6 · Handover — full project onboarding + repo cleanup

**Mode:** Researcher + Builder

**Did:**
- Audited full codebase across all three platforms
- Created `CONTEXT.md`, `AGENTS.md`, `tasks/DEVLOG.md`, `tasks/todo.md`, `tasks/lessons.md`
- Cleaned repo: removed 14 legacy `.webp` launcher icons, 4 legacy adaptive icon XMLs, added Gradle build artifacts (`IDLE`, `Task`, `:app:installDebug`) to `.gitignore`
- Confirmed Android CI switched to debug build (bypassing keystore)
- Identified `?simplify` and `?joke` as Android-only (not on macOS/Windows)
- Confirmed macOS uses different prompt structure (system message) vs Android (user message only)
- Confirmed Windows built but never run end-to-end on real Windows

**State:**
- Android: ✅ Shipping v1.3 (Aurora glassmorphism UI, 19 triggers, custom commands, temperature)
- macOS: ✅ Shipping (17 triggers, custom commands, temperature, menu bar)
- Windows: ⚠️ Code complete, untested on real Windows machine
- CI: Android builds debug APK; Windows builds self-contained EXE; no macOS CI

**Decided:**
- Documented `"gemini_api_key"` as a hard constraint — cannot rename without breaking user data
- Windows platform classified as "built, untested" not "shipped"

**Next:**
- Test Windows end-to-end on a real Windows machine
- Port `?simplify` and `?joke` to macOS and Windows
- Restore signed release APK in Android CI (reactivate `assembleRelease` + keystore secrets)
- Add macOS CI workflow (xcodegen + xcodebuild + zip artifact)

**Modified:**
- `CONTEXT.md` (new)
- `AGENTS.md` (new)
- `tasks/DEVLOG.md` (new)
- `tasks/todo.md` (new)
- `tasks/lessons.md` (new)
- `.gitignore` (added Gradle artifacts)
- `android/app/src/main/res/` (removed legacy icon files)

---

## 2026-06-13 · Claude Sonnet 4.6 · Windows WPF app — complete build

**Mode:** Builder

**Did:**
- Built entire Windows platform from scratch: `TypeShift.csproj`, `App.xaml/cs`, `MainWindow.xaml/cs`, `CommandDialog.xaml/cs`, `Core/KeyboardHook.cs`, `Core/TextProcessor.cs`, `Core/GroqApi.cs`, `Core/Settings.cs`, `Models/CustomCommand.cs`
- Added `release-windows.yml` GitHub Actions workflow with `workflow_dispatch` support and `permissions: contents: write`
- Committed and pushed all Windows files to `origin/main`

**State:**
- Windows: Code complete. Never compiled or run on actual Windows.

**Next:** Test on real Windows machine.

**Modified:** All files in `windows/`, `.github/workflows/release-windows.yml`

---

## 2026-06-13 · Claude Sonnet 4.6 · macOS parity — custom commands + temperature + TabView fix

**Mode:** Builder

**Did:**
- Rewrote `SettingsView.swift` as 4-tab TabView (Home, Commands, Explore, Settings)
- Added custom commands CRUD to macOS (UserDefaults JSON storage)
- Added temperature slider to macOS settings
- Fixed `NavigationSplitView` not rendering sidebar in `Settings` scene — switched to `TabView`
- Updated menu bar dropdown to show custom commands under "MY COMMANDS" section
- Added `processCustomCommand()` to `TextMonitor.swift` for menu bar clicks

**State:**
- macOS: ✅ Parity with Android features. Deployed to `/Applications/TypeShift.app`.

**Modified:** `macos/TypeShiftMac/SettingsView.swift`, `macos/TypeShiftMac/TextMonitor.swift`, `macos/TypeShiftMac/TypeShiftMacApp.swift`, `macos/TypeShiftMac/GroqAPI.swift`

---

## 2026-06-XX · Claude Sonnet 4.6 · Android Aurora redesign v1.3

**Mode:** Builder

**Did:**
- Full Aurora glassmorphism UI redesign (4-tab bottom nav, Aurora palette)
- Added `?joke` and `?simplify` commands (Android only)
- Custom commands with add/edit/delete
- Temperature slider (0.0–1.5)
- Signed release APK workflow (later switched to debug due to CI issues)

**State:**
- Android: ✅ Shipping v1.3

**Modified:** `android/app/src/main/java/com/nayal/aikeyboard/MainActivity.kt`, `android/app/src/main/java/com/nayal/aikeyboard/AiAccessibilityService.kt`