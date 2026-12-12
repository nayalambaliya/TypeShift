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
