#!/usr/bin/env bash
# Captures design-review screenshots of the debug build on a running emulator.
# Usage: scripts/android_screenshots.sh <app-debug.apk> <output-dir>
# Uses the debug-only DemoMode launch extras (android/.../ui/DemoMode.kt).
set -u
APK="$1"
OUT="$2"
mkdir -p "$OUT"
COMPONENT=com.nayal.aikeyboard/.MainActivity

adb install -r "$APK"

shoot() {
  local name="$1"; shift
  adb shell am start -S -W -n "$COMPONENT" "$@" >/dev/null
  sleep 5
  adb exec-out screencap -p > "$OUT/$name.png"
  echo "captured $name"
}

set_size() {  # <size|reset> <density|reset>
  adb shell wm size "$1"
  adb shell wm density "$2"
  sleep 2
}

# Phone (compact): every screen, light + dark.
for mode in light dark; do
  for screen in home commands activity settings provider; do
    shoot "android-$screen-$mode" --es ui_open "$screen" --es appearance "$mode"
  done
  shoot "android-onboarding-$mode" --es ui_open onboarding --es appearance "$mode"
done

# Medium (navigation rail): 800dp wide portrait.
set_size 1600x2560 320
shoot android-medium-home-light --es ui_open home --es appearance light

# Expanded (sidebar + detail panes): 1280dp wide landscape.
set_size 2560x1600 320
shoot android-expanded-commands-dark --es ui_open commands --es appearance dark
shoot android-expanded-activity-light --es ui_open activity --es appearance light

set_size reset reset

# ── End to end: trigger in another app → mock provider → in-place replacement ──────────────
# The mock runs on the runner; the emulator reaches the host at 10.0.2.2.
python3 "$(dirname "$0")/mock_llm.py" 8080 "Hello world." > "$OUT/mock-llm.log" 2>&1 &
MOCK=$!
sleep 1

adb shell am start -S -W -n "$COMPONENT" --es ui_open home --es appearance light \
  --es provider custom --es endpoint http://10.0.2.2:8080/v1/chat/completions --es model mock >/dev/null
sleep 3
adb shell settings put secure enabled_accessibility_services com.nayal.aikeyboard/com.nayal.aikeyboard.AiAccessibilityService
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell input keyevent KEYCODE_HOME

# Bounds of the first editable field on screen, as "x y" (its centre), or nothing.
find_field() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb exec-out cat /sdcard/ui.xml > "$OUT/ui.xml" 2>/dev/null
  python3 - "$OUT/ui.xml" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8", errors="ignore").read()
for node in re.findall(r"<node [^>]*>", xml):
    cls = re.search(r'class="([^"]*)"', node)
    if cls and ("EditText" in cls.group(1) or "AutoComplete" in cls.group(1)):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            break
PY
}

FIELD=""
for target in "-a android.settings.APP_SEARCH_SETTINGS" "-a android.intent.action.INSERT -t vnd.android.cursor.dir/contact"; do
  # shellcheck disable=SC2086
  adb shell am start -W $target >/dev/null 2>&1
  sleep 4
  FIELD=$(find_field)
  [ -n "$FIELD" ] && echo "e2e: text field found via '$target' at $FIELD" && break
  adb shell input keyevent KEYCODE_BACK
done

if [ -z "$FIELD" ]; then
  echo "E2E SKIPPED: no editable field found on this image"
else
  # shellcheck disable=SC2086
  adb shell input tap $FIELD
  sleep 1
  adb shell "input text 'helo%swrld%s?fix'"
  sleep 1.2
  adb exec-out screencap -p > "$OUT/android-e2e-working.png"; echo "captured android-e2e-working"
  sleep 3
  adb exec-out screencap -p > "$OUT/android-e2e-done.png"; echo "captured android-e2e-done"
  find_field >/dev/null
  if grep -q 'text="Hello world\."' "$OUT/ui.xml"; then
    echo "E2E PASS: trigger replaced in place"
  else
    echo "E2E FAIL: field text after trigger:"
    grep -o 'class="android.widget[^"]*\(EditText\|AutoComplete\)[^"]*"[^>]*' "$OUT/ui.xml" | grep -o 'text="[^"]*"' | head -3
    E2E_FAILED=1
  fi
fi
cat "$OUT/mock-llm.log"
adb logcat -d -s TypeShift:* | tail -40
kill $MOCK 2>/dev/null
rm -f "$OUT/ui.xml"
[ -z "${E2E_FAILED:-}" ]
