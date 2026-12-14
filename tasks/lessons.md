# TypeShift — Lessons Learned

---

## L-016 · Never persist a default as if the user chose it

**Problem:** Changing Groq's default model didn't fix upgraded installs: v1 had saved the old default into `model_groq`, which v2 read as a user override.
**Fix:** `retiredModels` in `shared/providers.json`; saved values on that list fall back to the current default.
**Prevention rule:** Store user overrides only (blank = "use default"). When a provider retires a model, add it to `retiredModels` in the same change that updates the default.

---

## L-015 · Don't ship zip-in-zip artifacts

**Problem:** macOS Archive Utility said "unsupported format" for the downloaded `TypeShift-macOS.zip` artifact.
**Root cause:** `upload-artifact` zipped our already-zipped `.app`; users got GitHub's wrapper zip.
**Fix / rule:** Upload single files with `actions/upload-artifact@v7` + `archive: false`. Keep `ditto -c -k --keepParent` for `.app` bundles (raw uploads drop symlinks and executable bits). In Terminal, `ditto -x -k file.zip dest/` opens either form.

---

## L-011 · Check the index before every commit

**Problem:** A macOS CI commit (`ec38ce1`) also deleted all old Android sources, because their `git rm` was already staged for the upcoming Android rebuild.
**Root cause:** `git add <file>` + `git commit` commits everything in the index, not just the files just added.
**Fix:** The next Android commit restored a building app; history was left as is (already pushed).
**Prevention rule:** Run `git diff --cached --stat` right before `git commit`. Stage destructive changes (`git rm`) only in the same step as the commit they belong to.

---

## L-012 · Screenshots and test evidence go through the job log

**Problem:** Claude cloud sessions can't download Actions artifacts (blob storage host is blocked), and UI-test runners can't write files to arbitrary paths.
**Fix:** macOS exports attachments from the `.xcresult`; Android captures with `adb screencap`. Both print base64 JPEGs between `=====SHOT-BEGIN name=====` / `=====SHOT-END name=====` markers; decode from `gh api …/actions/jobs/<id>/logs`.
**Prevention rule:** Keep images small (JPEG, long side ≤1400 px) — large base64 PNGs got corrupted in the log. ImageMagick is not on `ubuntu-latest`; use ffmpeg.

---

## L-013 · Android glass needs the real surface geometry

**Problem:** The AGSL lens refracted nothing: its `size` uniform was a fixed 4096 px, so the edge band never reached real pixels.
**Fix:** Build the RenderEffect in `drawWithCache` with the surface's size, corner radius and density.
**Prevention rule:** Anything shape-dependent in a shader comes from `drawWithCache`/`onSizeChanged`, never constants. Check effects in screenshots, not just compile output.

---

## L-014 · Overlay windows must never take focus

**Problem:** After key events (non-touch mode) the overlay pill's buttons showed focus highlights; in a focusable window they could also steal input from the field being typed in.
**Fix:** `FLAG_NOT_FOCUSABLE` on the window plus `focusProperties { canFocus = false }` on its buttons. Semantics still expose them to TalkBack.
**Prevention rule:** Anything drawn over another app must be non-focusable and must never cover the field it reports on (above → below → under the status bar).

---

## L-009 · Never let multiple workflows write to the same GitHub Release

**Problem:** Releases failed intermittently — "Unexpected error fetching GitHub release for tag…" (HTML error page instead of JSON).
**Root cause:** Three separate workflows (android/macos/windows) fired on the same `v*` tag and raced to create the *same* release. Concurrent `action-gh-release` calls collide.
**Fix:** One workflow; each platform builds in parallel and uploads an artifact; a single fan-in `release` job (`needs:` all, `if: always()`) publishes once.
**Prevention rule:** Only ONE job may create/update a given release/tag. Use parallel build jobs + one release job — never multiple workflows targeting the same tag.

---

## L-010 · Windows project enables WPF + WinForms → type-name clashes

**Problem:** Windows build failed with ~40 `CS0104` "ambiguous reference" errors (Color, Button, FontFamily, Brushes, Orientation, Application…).
**Root cause:** `<UseWPF>` and `<UseWindowsForms>` are both true (WinForms needed for the tray `NotifyIcon`), so common type names exist in both `System.Windows.*` and `System.Drawing`/`System.Windows.Forms`, pulled in via ImplicitUsings.
**Fix:** Per-file `using X = System.Windows...X;` aliases in the WPF code-behind files. Also `Settings.Default.X` → `Settings.X` (the Settings class is a hand-rolled static, not generated).
**Prevention rule:** In any `.cs` mixing WPF + WinForms, alias clashing types to the WPF namespace at the top of the file. WPF cannot be compiled on macOS — rely on CI to verify.

---

## L-001 · Android SharedPreferences key is "gemini_api_key" not "groq_api_key"

**Problem:** The Android app stores the Groq API key under `"gemini_api_key"` in SharedPreferences.
**Root cause:** Originally built for Gemini; switched to Groq but the key name was never updated.
**Prevention rule:** NEVER rename this key. Any rename silently wipes the API key for all existing users. The macOS and Windows platforms correctly use `"groq_api_key"` — this divergence is intentional and permanent.

---

## L-002 · NavigationSplitView silently fails inside a macOS Settings scene

**Problem:** Used `NavigationSplitView` in the macOS `Settings {}` scene expecting a sidebar + detail layout. App showed only the detail view — no sidebar rendered.
**Root cause:** SwiftUI `Settings` scene does not support `NavigationSplitView`'s sidebar column in macOS 13/14 — it silently falls back to detail-only.
**Fix:** Replaced with `TabView` inside the Settings scene.
**Prevention rule:** In macOS `Settings {}` scenes, always use `TabView` for multi-section layout. Never use `NavigationSplitView`.

---

## L-003 · macOS app update requires killing the old process and clearing quarantine

**Problem:** After replacing `/Applications/TypeShift.app` with a new build, the old version kept running.
**Root cause:** macOS caches running processes; `cp -R` merges rather than replaces app bundles.
**Fix:** `pkill TypeShift && rm -rf /Applications/TypeShift.app && cp -R <new build> /Applications/ && xattr -cr /Applications/TypeShift.app`
**Prevention rule:** Always `rm -rf` the old app before copying. Always `xattr -cr` after copying. Always `pkill` first.

---

## L-004 · Android CI release signing replaced by debug build

**Problem:** `assembleRelease` failed in CI because the keystore env var decoding was flaky, and the release workflow had no `permissions: contents: write`.
**Root cause:** Two issues: (1) keystore base64 decode path issue on ubuntu runner; (2) GitHub Actions default token lacks `contents: write` for creating releases.
**Fix:** Temporarily switched to `assembleDebug` to unblock releases. Added `permissions: contents: write` to both workflow files.
**Prevention rule:** Every workflow that uploads to GitHub Releases needs `permissions: contents: write` at the job or workflow level. When restoring release signing, test the keystore decode step in isolation first.

---

## L-005 · WPF cannot be compiled on macOS

**Problem:** Tried to build the Windows app from a Mac.
**Root cause:** `<UseWPF>true</UseWPF>` in the `.csproj` requires the Windows SDK. `dotnet build` on macOS fails with "WPF is not supported on this platform."
**Prevention rule:** Windows builds must happen on Windows or via GitHub Actions `windows-latest` runner. Never attempt `dotnet publish` for the Windows target on macOS.

---

## L-006 · GitHub Actions "harmful app" / Play Protect on debug APK

**Problem:** Users downloading the debug APK from GitHub Releases get a Play Protect "harmful app" warning because it accesses AccessibilityService.
**Root cause:** AccessibilityService apps are flagged by Play Protect unless the app is on Google's whitelist or is a signed production release distributed via Play Store.
**Prevention rule:** The long-term fix is submitting to Google's accessibility app whitelist. Short-term: instruct users to dismiss the warning in Play Protect settings. When restoring signed release builds, a properly signed APK reduces (but does not eliminate) the warning.

---

## L-007 · macOS AX reading needs three fallback strategies

**Problem:** A single AX reading strategy doesn't work across all apps — native apps expose `kAXValueAttribute`, but VS Code and browsers don't.
**Root cause:** Each app framework exposes different AX attributes. VS Code/Electron only exposes `kAXStringForRangeParameterizedAttribute`. Some apps expose neither.
**Fix:** TextMonitor uses three strategies in order: (1) direct `kAXValueAttribute`, (2) parameterized range read (`kAXStringForRangeParameterizedAttribute`), (3) `kAXSelectedTextAttribute` fallback.
**Prevention rule:** Never remove or reorder these three strategies. If adding a new reading method, add it as a fourth fallback, not a replacement.

---

## L-008 · Browser clipboard update is slower than native apps

**Problem:** On macOS, the clipboard wasn't populated after `Cmd+C` in Chrome/Brave before the code tried to read it.
**Root cause:** Chromium browsers update the clipboard asynchronously with a longer delay than native AppKit apps.
**Fix:** TextMonitor waits 350ms after `Cmd+C` before reading clipboard (vs ~50ms for native apps). Also clears clipboard before `Cmd+C` so stale content is detectable.
**Prevention rule:** Never reduce the 350ms clipboard read delay. If adding a new browser workaround, document the delay value and the browser it was tested on.