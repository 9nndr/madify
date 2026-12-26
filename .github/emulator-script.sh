#!/usr/bin/env bash
# Emulator walkthrough for Madify. Runs as one process (the workflow's script: block runs
# each line separately, which breaks variables and if-blocks, so the body lives here).
# Usage: bash .github/emulator-script.sh [previous-release-tag]
set -x
PREV="${1:-v1.2.1-127}"
APK=app-release.apk

dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml > uidump.txt 2>&1 || true
  adb pull /sdcard/ui.xml /tmp/ui.xml >> uidump.txt 2>&1 || true
  ls -l /tmp/ui.xml >> uidump.txt 2>&1 || true
}

# centre of the first node whose text contains $1 -> sets TX TY, returns 1 when absent
# (uiautomator writes the whole tree as ONE line, so this parses the XML instead of grepping it)
find_text() {
  dump_ui
  local out
  out=$(python3 .github/find-node.py "$1" /tmp/ui.xml) || return 1
  TX=${out% *}; TY=${out#* }
  echo "found '$1' at $TX $TY"
  return 0
}

# the app must actually be the focused window before we touch it
ensure_foreground() {
  for i in 1 2 3 4 5 6; do
    if adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus.*madify"; then return 0; fi
    adb shell am start -W -n com.madify.browser/.MainActivity >/dev/null 2>&1
    sleep 6
  done
  echo "ensure_foreground: the app never took the focus"
  return 1
}

tap_text() {
  if find_text "$1"; then adb shell input tap "$TX" "$TY"; return 0; fi
  echo "tap_text: '$1' not on screen"
  return 1
}

echo "=== 0a. wait for the system to settle ==="
adb wait-for-device
for i in $(seq 1 30); do
  [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ] && break
  sleep 2
done
adb shell input keyevent 82 >/dev/null 2>&1 || true
# the system keeps settling long after boot_completed: setup wizard, launcher restarts, dexopt
sleep 45
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true

echo "=== 0. the build he already has: $PREV ==="
curl -sSL -o prev.apk "https://github.com/${GITHUB_REPOSITORY}/releases/download/${PREV}/madify.apk"
ls -l prev.apk
adb install -r prev.apk || exit 1
# grant before the process exists: changing this appop kills a running app
adb shell appops set com.madify.browser REQUEST_INSTALL_PACKAGES allow || true
adb shell am start -W -n com.madify.browser/.MainActivity
sleep 12
ensure_foreground || true
adb shell screencap -p /sdcard/00-previous.png
adb shell dumpsys package com.madify.browser | grep -m3 -E "versionCode|versionName|firstInstallTime|lastUpdateTime" || true

echo "=== 0b. does the installed build show an update card? ==="
if find_text 'تحديث متاح'; then
  echo "UPDATE CARD FOUND"
  ensure_foreground || true
  if find_text '=تحديث'; then
    echo "tapping the card's button"
    adb shell input tap "$TX" "$TY"
  else
    echo "card button not found, tapping the card body"
    find_text 'تحديث متاح' && adb shell input tap "$TX" "$TY"
  fi
  sleep 8
  if ! adb shell dumpsys activity activities | grep -q "ResumedActivity.*madify"; then
    echo "the app lost the foreground after the tap - relaunching and retrying once"
    adb shell am start -W -n com.madify.browser/.MainActivity
    sleep 10
    if find_text 'تحديث متاح' && find_text '=تحديث'; then adb shell input tap "$TX" "$TY"; fi
    sleep 8
  fi
  adb shell screencap -p /sdcard/00b-update-tap.png
  sleep 30
  adb shell screencap -p /sdcard/00c-update-ready.png
  adb shell input keyevent 4; sleep 2
else
  echo "NO UPDATE CARD in the UI tree - tapping where the card's button sits (1080x2340)"
  adb shell input tap 119 349
  for i in 1 2 3 4 5 6; do
    sleep 5
    adb shell screencap -p /sdcard/00b-update-tap-$i.png
    {
      echo "--- t+$((i*5))s"
      echo "pid: $(adb shell pidof com.madify.browser)"
      adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" || true
      adb shell dumpsys activity activities | grep -E "ResumedActivity" | head -2 || true
      adb logcat -d -v threadtime | grep -iE "MadifyUpdater|packageinstaller|INSTALL_FAILED|SecurityException" | tail -8
    } >> tap-trace.txt 2>&1
  done
  sleep 20
  adb shell screencap -p /sdcard/00c-update-ready.png
  adb shell dumpsys window | grep -E "mCurrentFocus" || true
  if find_text '=Update' || find_text '=Install'; then
    echo "the system installer is up - pressing its button"
    adb shell input tap "$TX" "$TY"
    sleep 15
    adb shell screencap -p /sdcard/00d-installed.png
    adb shell dumpsys package com.madify.browser | grep -m2 versionCode || true
  else
    echo "no system installer on screen"
  fi
  adb shell input keyevent 4; sleep 2
fi
adb logcat -d -v threadtime | grep -i madifyupdater > updater-prev.txt || true
cat updater-prev.txt || true

echo "=== 1. install the new build over it, no uninstall ==="
adb install -r "$APK" || exit 1
adb shell appops set com.madify.browser REQUEST_INSTALL_PACKAGES allow || true
adb shell dumpsys package com.madify.browser | grep -m3 -E "versionCode|versionName|firstInstallTime|lastUpdateTime" || true
adb shell dumpsys package com.madify.browser | grep -q versionCode || exit 1
adb shell am force-stop com.madify.browser

echo "=== 1. cold launch to the home screen ==="
adb shell am start -W -n com.madify.browser/.MainActivity
sleep 12
adb shell screencap -p /sdcard/01-home.png

echo "=== 2. cold start with a VIEW intent ==="
adb shell am force-stop com.madify.browser
adb shell am start -W -a android.intent.action.VIEW -d "https://example.com/" -n com.madify.browser/.MainActivity
sleep 18
adb shell screencap -p /sdcard/02-page.png

echo "=== 3. the menu sheet, and Settings > About ==="
adb shell input tap 65 215
sleep 4
adb shell screencap -p /sdcard/03-menu.png
if ! tap_text 'الإعدادات'; then
  echo "settings tile not in the UI tree - tapping its known position"
  adb shell input tap 168 1696
fi
if true; then
  sleep 5
  adb shell screencap -p /sdcard/13a-settings.png
  found=0
  for i in 1 2 3 4; do
    if find_text 'حول'; then found=1; break; fi
    if find_text 'المظهر'; then adb shell input swipe 150 "$TY" 950 "$TY" 400; sleep 2; else break; fi
  done
  if [ "$found" = "0" ]; then
    # The accessibility dump is unreliable here (the app keeps the UI busy with its clock), so
    # fall back to the geometry of the chip row: swipe it fully in RTL, then tap the last chip,
    # which ends up at the left edge of the row.
    for i in 1 2 3; do adb shell input swipe 150 988 950 988 400; sleep 1; done
    adb shell screencap -p /sdcard/13b-tabs.png
    adb shell input tap 60 988
    sleep 4
    adb shell screencap -p /sdcard/13-about.png
    found=2
  fi
  if [ "$found" = "2" ]; then
    echo "ABOUT TAB TAPPED BY POSITION"
    adb shell input swipe 540 1500 540 900 400; sleep 2
    adb shell screencap -p /sdcard/14-about-scrolled.png
  elif [ "$found" = "1" ]; then
    adb shell input tap "$TX" "$TY"
    sleep 4
    adb shell screencap -p /sdcard/13-about.png
    # scroll the About body a little, in case the version card sits below the fold
    adb shell input swipe 540 1500 540 900 400; sleep 2
    adb shell screencap -p /sdcard/14-about-scrolled.png
  else
    echo "ABOUT TAB NOT REACHED"
  fi
  adb shell input keyevent 4; sleep 2
fi
adb shell input keyevent 4; sleep 2

echo "=== 3b. extensions sheet from the bottom bar ==="
adb shell input tap 460 2150
sleep 4
adb shell screencap -p /sdcard/05-extensions.png
adb shell input keyevent 4
sleep 2

echo "=== 3d. Pro Toolbox from the bottom bar ==="
adb shell input tap 460 2150
sleep 4
adb shell screencap -p /sdcard/07-protoolbox.png
adb shell input keyevent 4
sleep 2

echo "=== 3e. Media Hub from the bottom bar ==="
adb shell input tap 632 2150
sleep 4
adb shell screencap -p /sdcard/08-mediahub.png
adb shell input keyevent 4
sleep 2

echo "=== 4. warm VIEW intent while the app is already running ==="
adb shell am start -W -a android.intent.action.VIEW -d "https://example.org/" -n com.madify.browser/.MainActivity
sleep 10
adb shell screencap -p /sdcard/04-warm-intent.png

echo "=== state ==="
adb shell dumpsys activity activities | grep -E "ResumedActivity" | head -3
adb logcat -d -v threadtime > logcat.txt
echo "=== crash markers ==="
if grep -E "FATAL EXCEPTION|ANR in com.madify" logcat.txt; then echo "CRASH OR ANR PRESENT"; else echo "none"; fi
echo "=== process ==="
adb shell pidof com.madify.browser || echo "process not running"

cp /tmp/ui.xml ui.xml 2>/dev/null || true
for f in 00-previous tap-trace.txt 00b-update-tap-1 00b-update-tap-2 00b-update-tap-3 00b-update-tap-4 00b-update-tap-5 00b-update-tap-6 00c-update-ready 00d-installed 01-home 02-page 03-menu 13a-settings 13b-tabs 13-about 14-about-scrolled 05-extensions 07-protoolbox 08-mediahub 04-warm-intent; do
  adb pull /sdcard/$f.png $f.png || true
done
ls -l *.png || true
echo "=== done ==="
