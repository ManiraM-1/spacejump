#!/usr/bin/env bash
# Opens a pretend payment app in every state SpaceJump can be in, on a CI emulator, and measures how
# long SpaceJump's Accessibility switch stays on. It has to go off by itself every time.
set -u
GROUP=${1:?which group: open, session, crash or phone}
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

# stays NAME: an ordinary app opens, and the switch must stay on.
stays() {
  sleep 5
  adb shell settings get secure enabled_accessibility_services | grep -q $PKG && bound && ok "$1" || { bad "$1"; state; adb logcat -d -s SpaceJump:I | tail -8; }
}
kill9() { adb shell "kill -9 \$(pidof $PKG)"; }
segv() { adb shell "kill -SEGV \$(pidof $PKG)"; }

echo "ANDROID $(adb shell getprop ro.build.version.release)"
adb root >/dev/null 2>&1; sleep 3; adb wait-for-device
adb install -r $APK >/dev/null
adb install -r tools/pay-check/standin/build/outputs/apk/debug/standin-debug.apk >/dev/null
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 6

case $GROUP in
open)
  for n in 1 2 3; do switch_on; pay "idle, time $n" 800; done
  switch_on; pay "idle, payment app starts slowly" 800 -n $PAY/.PayActivity --ei busy 4000
  switch_on; pay "idle, opened by a UPI link" 800 -a android.intent.action.VIEW -d "upi://pay?pa=a@b"
  switch_on; pay "idle, a payment sheet over another app" 800 -n $PAY/.SheetActivity
  switch_on; pay "idle, a payment sheet that starts slowly" 800 -n $PAY/.SheetActivity --ei busy 4000
  # Switched on again while the payment app is still open in the background.
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell settings put secure enabled_accessibility_services $SERVICE; sleep 4
  pay "back to a payment app that stayed open" 800
  # Switched on again while the payment app is in front.
  adb shell settings put secure enabled_accessibility_services $SERVICE; sleep 4
  adb shell settings get secure enabled_accessibility_services | grep -q $PKG && bad "switched on inside a payment app" || ok "switched on inside a payment app"
  switch_on; adb shell am start -a android.settings.SETTINGS >/dev/null; stays "Settings opens"
  adb shell am start -a android.intent.action.VIEW -d content://com.android.contacts/contacts >/dev/null; stays "Contacts opens"
  ;;
session)
  switch_on; say wake on; sleep 2; pay "Wake by name on" 800; say wake off
  switch_on; say say what_is_on_this_screen; sleep 1; pay "a session is just starting" 800
  for n in 1 2; do switch_on; say say open_settings; sleep 6; pay "during a session, time $n" 800; done
  switch_on; say say open_settings; sleep 6; pay "during a session, payment app starts slowly" 800 -n $PAY/.PayActivity --ei busy 4000
  switch_on; say say open_settings; sleep 6; pay "during a session, a payment sheet that starts slowly" 800 -n $PAY/.SheetActivity --ei busy 4000
  switch_on; say say open_settings; sleep 6; say stop; sleep 1; pay "after a session" 800
  switch_on; say say open_settings; sleep 6; stays "a session in Settings"
  ;;
crash)
  switch_on; adb shell am crash $PKG; sleep 8; pay "after a crash" 800
  switch_on; adb shell am crash $PKG; sleep 5; adb shell am crash $PKG 2>/dev/null; sleep 10; pay "after two crashes in a row" 800
  switch_on; say say open_settings; sleep 6; say crash main; sleep 3; pay "after an error in a session" 800
  switch_on; say crash other; sleep 3; pay "after an error on another thread" 800
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3
  switch_on; adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; say crash main; sleep 3; pay "after an error with SpaceJump open" 800
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3
  switch_on; segv; sleep 8; pay "after a native crash" 800
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3
  switch_on; segv; sleep 8; segv; sleep 12; pay "after two native crashes in a row" 800
  # Turned on again by hand after an error: it stays on.
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 3
  switch_on; stays "turned on again after an error"
  ;;
phone)
  # The phone kills the process. Android starts it again, a little later each time.
  switch_on; kill9; pay "right after the process was killed" 20000
  switch_on; kill9; sleep 8; stays "back by itself after a kill"; pay "after the process was killed" 800
  switch_on; say say open_settings; sleep 6; kill9; sleep 8; pay "after it was killed in a session" 800
  switch_on; for i in 1 2 3 4; do kill9; sleep 4; done; pay "right after four kills" 20000
  # An update over the running app.
  switch_on; adb install -r $APK >/dev/null; pay "right after an update" 20000
  switch_on; adb install -r $APK >/dev/null; sleep 8; stays "back by itself after an update"; pay "after an update" 800
  # The phone froze the process to save battery, or slept.
  switch_on; adb shell am freeze $PKG 2>&1 | head -2; pay "while the phone froze SpaceJump" 5000
  adb shell am unfreeze $PKG >/dev/null 2>&1
  switch_on; adb shell input keyevent KEYCODE_SLEEP; adb shell dumpsys deviceidle force-idle >/dev/null; sleep 5
  adb shell dumpsys deviceidle unforce >/dev/null; adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 1
  pay "after the phone slept" 800
  ;;
esac

echo "$FAILED" > $OUT/failed
exit 0
