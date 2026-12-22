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
# On-device speech: offer, then download.
$UI tap "On-device speech"
$UI shot 03-speech-offer
$UI tap Download
for i in $(seq 1 60); do
  sleep 10
  if $UI has "On-device speech" --wait 2 >/dev/null && adb shell uiautomator dump /sdcard/ui.xml >/dev/null && adb shell cat /sdcard/ui.xml | grep -q 'text="On"'; then break; fi
done
$UI shot 04-speech-done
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
adb shell am start -n $PKG/com.spacejump.app.ui.MainActivity
sleep 3
# Type a command on the main screen: it starts a session.
$UI tap type_field
adb shell input text "open%sthe%scalculator"
$UI tap type_send
sleep 25
$UI shot 07-after-typed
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
