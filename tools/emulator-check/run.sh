#!/usr/bin/env bash
# The emulator check: installs the combined test app on a CI emulator and walks through the
# first run as a user would. Screenshots and the session log are kept as an artifact.
set -u
pip install --quiet pillow >/dev/null 2>&1 || true
PKG=com.spacejump.app.combinedtest
UI="python3 tools/emulator-check/ui.py"
mkdir -p shots
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put secure enabled_accessibility_services $PKG/com.spacejump.app.service.SpaceJumpService
adb shell settings put secure accessibility_enabled 1
# Let the emulator finish starting its own apps before the check begins.
sleep 30
adb logcat -c
adb shell am start -n $PKG/com.spacejump.app.ui.MainActivity
sleep 6
$UI shot 01-main
$UI tap settings
$UI shot 02-settings
# On-device speech: the offer shows (the download itself was checked in earlier runs).
$UI tap "On-device speech"
$UI shot 03-speech-offer
adb shell input keyevent KEYCODE_BACK
sleep 1
# Free Google brain dialog.
$UI tap "Free Google AI brain"
$UI shot 05-free-brain
$UI tap Cancel
# A made-up OpenRouter key, so a session can start and the 401 path shows.
$UI tap "OpenRouter key"
$UI tap class:android.widget.EditText
adb shell input text "sk-or-v1-emulatorcheck0000"
$UI shot 06a-key-typed
$UI tap Save
$UI shot 06-key-saved
main_screen() {
  # NEW_TASK + CLEAR_TOP: closes Settings and brings the main screen itself to the front.
  adb shell am start -W -f 0x14000000 -n $PKG/com.spacejump.app.ui.MainActivity
  sleep 2
  adb shell dumpsys activity activities | grep "ResumedActivity" | head -3
}
typed() {
  main_screen
  $UI tap type_field --wait 10
  sleep 1
  adb shell input text "$1"
  sleep 1
  adb shell input keyevent KEYCODE_ENTER
}
# 1. Search inside an app with no search link, without the AI: Settings has a search bar.
typed "search%sfor%swifi%sin%ssettings"
sleep 15
$UI shot 07-in-app-search
# 2. A longer request ending with an app: the app opens first, then the AI is asked (made-up key: 401).
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell am start -n $PKG/com.spacejump.app.ui.MainActivity
sleep 3
typed "I%swant%sto%scheck%sthe%sbattery%sin%ssettings"
sleep 20
$UI shot 07b-opened-first
# What the app writes to its session log, as a user would see it in Settings > Session log.
adb logcat -d -s SpaceJump:I | tail -40
adb shell am start -n $PKG/com.spacejump.app.ui.MainActivity
sleep 3
$UI shot 08-main-live
adb logcat -d -s SpaceJump:I > shots/session-log.txt
PID=$(adb shell pidof $PKG || true)
echo "---- app log (pid $PID)"; [ -n "$PID" ] && adb logcat -d --pid "$PID" | grep -v "^--" | tail -150
adb logcat -d | grep -E "FATAL EXCEPTION" -A 25 > shots/crashes.txt || true
echo "---- session log"; cat shots/session-log.txt
echo "---- crashes"; cat shots/crashes.txt
