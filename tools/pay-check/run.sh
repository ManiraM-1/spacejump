#!/usr/bin/env bash
# Opens a pretend payment app in every state SpaceJump can be in, on a CI emulator, and measures how
# long SpaceJump's Accessibility switch stays on. It has to go off by itself every time.
set -u
PKG=com.spacejump.app
SERVICE=$PKG/$PKG.service.SpaceJumpService
PAY=com.example.standinpay
APK=app/build/outputs/apk/debug/app-debug.apk
OUT=shots
mkdir -p $OUT
FAILED=0
ok() { echo "CHECK ok: $1"; }
bad() { echo "CHECK FAILED: $1"; FAILED=1; }
say() { adb shell am broadcast -f 0x20 -n $PKG/.toy.ToyCheck --es do "$1" --es say "${2:-none}" >/dev/null; }
bound() { adb shell dumpsys accessibility | grep -i "Bound services" | grep -q "SpaceJump"; }
state() { adb shell dumpsys accessibility | grep -iE "Bound services|Binding services|Crashed services|Enabled services" | tr -s ' \n' ' ' | cut -c1-420; }
switch_on() {
  adb shell am force-stop $PAY
  adb shell input keyevent KEYCODE_HOME
  adb shell settings put secure enabled_accessibility_services '""'; sleep 2
  adb shell settings put secure enabled_accessibility_services $SERVICE
  adb shell settings put secure accessibility_enabled 1
  for i in $(seq 20); do bound && break; sleep 0.5; done
  bound || echo "NOTE the service isn't bound: $(state)"
  sleep 3
}
# pay NAME LIMIT_MS [am start arguments]
pay() {
  local name=$1 limit=$2; shift 2
  [ $# = 0 ] && set -- -n $PAY/.PayActivity
  adb logcat -c
  adb shell am start "${@}" >/dev/null 2>&1
  for i in $(seq 50); do adb logcat -d -s PayCheck | grep -q "switch off after\|STILL ON\|switch off,.*not running" && break; sleep 0.5; done
  sleep 0.5
  local log took
  log=$(adb logcat -d -s PayCheck | grep PayCheck | sed 's/.*PayCheck *: //' | tr '\n' ';')
  took=$(echo "$log" | grep -o "switch off after [0-9]*" | grep -o "[0-9]*$" | head -1)
  echo "RESULT $name: ${log:-the payment app did not open}"
  if [ -n "$took" ] && [ "$took" -le "$limit" ]; then ok "$name (${took} ms)"; else bad "$name"; state; adb logcat -d -s SpaceJump:I | tail -8; fi
}

echo "ANDROID $(adb shell getprop ro.build.version.release)"
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb install -r $APK >/dev/null
adb install -r tools/pay-check/standin/build/outputs/apk/debug/standin-debug.apk >/dev/null
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 6

switch_on; pay "idle" 1000
switch_on; pay "idle, payment app starts slowly" 1000 -n $PAY/.PayActivity --ei busy 4000
switch_on; pay "idle, opened by a UPI link" 1000 -a android.intent.action.VIEW -d "upi://pay?pa=a@b"
switch_on; pay "idle, a payment sheet over another app" 1000 -n $PAY/.SheetActivity
switch_on; pay "idle, a payment sheet that starts slowly" 1000 -n $PAY/.SheetActivity --ei busy 4000

switch_on; say say open_settings; sleep 1
pay "during a session" 1000
switch_on; say say open_settings; sleep 6
pay "during a session, payment app starts slowly" 1000 -n $PAY/.PayActivity --ei busy 4000
switch_on; say say open_settings; sleep 6; say stop; sleep 1
pay "after a session" 1000

# Switched on again while the payment app is still open in the background.
switch_on; pay "first time" 1000
adb shell input keyevent KEYCODE_HOME; sleep 1
adb shell settings put secure enabled_accessibility_services $SERVICE; sleep 4
pay "back to a payment app that stayed open" 1000

# The phone kills SpaceJump's process.
kill9() { adb shell "kill -9 \$(pidof $PKG)"; }
switch_on; kill9; pay "right after the process was killed" 20000
switch_on; kill9; sleep 8; echo "8 s after a kill: $(state)"; pay "8 s after the process was killed" 1000
switch_on; say say open_settings; sleep 6; kill9; sleep 8; pay "8 s after it was killed in a session" 1000
switch_on; for i in 1 2 3 4; do kill9; sleep 4; done; sleep 4; echo "after 4 kills: $(state)"; pay "after four kills" 20000

# SpaceJump crashes.
crash() { adb shell am crash $PKG; }
switch_on; crash; sleep 8; echo "8 s after a crash: $(state)"; pay "8 s after a crash" 1000
switch_on; crash; sleep 5; crash; sleep 15; echo "15 s after a second crash: $(state)"; pay "after two crashes in a row" 1000
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3
switch_on; adb shell "kill -SEGV \$(pidof $PKG)"; sleep 8; adb shell "kill -SEGV \$(pidof $PKG)"; sleep 15
echo "after two native crashes: $(state)"; pay "after two native crashes in a row" 1000
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3

# An update over the running app.
switch_on; adb install -r $APK >/dev/null; pay "right after an update" 20000
switch_on; adb install -r $APK >/dev/null; sleep 10; echo "10 s after an update: $(state)"; pay "10 s after an update" 1000

# The phone froze the process to save battery.
switch_on; PID=$(adb shell pidof $PKG); adb shell am freeze $PKG 2>&1 | head -2
echo "frozen: $(state)"; pay "while the phone froze SpaceJump" 20000
adb shell am unfreeze $PKG >/dev/null 2>&1

# The screen was off for a while and the phone slept.
switch_on; adb shell input keyevent KEYCODE_SLEEP; adb shell dumpsys deviceidle force-idle >/dev/null; sleep 5
adb shell dumpsys deviceidle unforce >/dev/null; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 1
pay "after the phone slept" 1000

echo "$FAILED" > $OUT/failed
exit 0
