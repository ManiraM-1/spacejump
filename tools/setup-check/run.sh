#!/usr/bin/env bash
# Installs SpaceJump from a file the way a user does, on a CI emulator, so Android blocks its
# Accessibility switch, then follows SpaceJump's own steps to allow it. Pictures go to the log.
set -u
PKG=com.spacejump.app
APK=app/build/outputs/apk/debug/app-debug.apk
UI="python3 tools/emulator-check/ui.py"
mkdir -p shots
FAILED=0
ok() { echo "CHECK ok: $1"; }
bad() { echo "CHECK FAILED: $1"; FAILED=1; $UI shot "failed-$(echo "$1" | tr -c 'a-z0-9\n' - | cut -c1-40)"; }
has() { $UI has "$1" --wait "${2:-8}" >/dev/null; }
see() { has "$1" "${3:-8}" && ok "$2" || bad "$2"; }
gone() { sleep 2; has "$1" 1 && bad "$2" || ok "$2"; }
op() { adb shell cmd appops get $PKG ACCESS_RESTRICTED_SETTINGS | tr '\n' ' '; }
facts() { echo "FACTS $1: source $(adb shell dumpsys package $PKG | grep -m1 -o 'packageSource=[0-9]*'); block: $(op); switched on: $(adb shell settings get secure enabled_accessibility_services)"; }
front() { adb shell am start -n $PKG/.ui.MainActivity >/dev/null; sleep 3; $UI tap settings >/dev/null; sleep 2; }

echo "ANDROID $(adb shell getprop ro.build.version.release)"
from_file() {
  adb push $APK /sdcard/Download/spacejump.apk >/dev/null
  ID=""
  for i in $(seq 10); do
    adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null
    sleep 2
    ID=$(adb shell content query --uri content://media/external/file --projection _id:_data | grep "Download/spacejump.apk" | grep -o "_id=[0-9]*" | tail -1 | cut -d= -f2)
    [ -n "$ID" ] && break
  done
  echo "file id ${ID:-none}"
  adb shell am start -a android.intent.action.VIEW -d "content://media/external/file/$ID" -t application/vnd.android.package-archive --grant-read-uri-permission 2>&1 | tail -2
  sleep 3; $UI shot "installer-$1"
  if $UI tap "$1" --wait 6; then
    for i in $(seq 25); do has "$2" 1 && break; sleep 2; done
    $UI shot "installed-$1"
  else
    echo "NOTE the installer's screen didn't work here, so adb installs it"
    adb push $APK /data/local/tmp/s.apk >/dev/null
    if ! adb shell pm install -r --package-source 3 /data/local/tmp/s.apk 2>/dev/null | grep -q Success; then
      adb install -r $APK
      adb shell cmd appops set $PKG ACCESS_RESTRICTED_SETTINGS deny
    fi
  fi
  adb shell input keyevent KEYCODE_HOME; sleep 4
}
named() { adb shell dumpsys package $PKG | grep -q "packageSource=[34]"; }
from_file Install "App installed."
facts "after the install"
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS

front
named || echo "NOTE this installer doesn't say the app came from a file"
see "Allow restricted settings" "the row is there after the install"
$UI shot 1-settings
$UI tap "Allow restricted settings"; $UI shot 2-step-one
see "Try the switch once" "the row opens the steps"
$UI tap "Open Accessibility"
sleep 2; $UI tap SpaceJump; sleep 1; $UI shot 3-blocked-by-android
facts "after the try"
adb shell input keyevent KEYCODE_BACK; sleep 1
for i in 1 2 3; do has "Allow it in App info" 1 || has "See how" 1 && break; adb shell input keyevent KEYCODE_BACK; sleep 1; done
has "See how" 1 && ! has "Allow it in App info" 1 && $UI tap "Allow restricted settings"
see "Allow it in App info" "back at the steps after the try"
$UI shot 4-step-two
$UI tap "Open App info"; sleep 2; $UI tap "More options"; $UI shot 5-app-info-menu
$UI tap "Allow restricted settings"; sleep 2; $UI shot 6-allowed
facts "after allowing it"
adb shell input keyevent KEYCODE_BACK; sleep 2
see "Turn the switch on" "back at the steps after App info"
$UI shot 7-step-three
$UI tap "Open Accessibility"; sleep 2; $UI tap SpaceJump; sleep 1; $UI tap "Use SpaceJump"; sleep 1; $UI tap Allow; sleep 3; $UI shot 8-switched-on
adb shell settings get secure enabled_accessibility_services | grep -q $PKG && ok "the switch is on" || bad "the switch is on"
for i in 1 2 3; do has "See how" 1 && break; adb shell input keyevent KEYCODE_BACK; sleep 1; done
see "See how" "back in Settings after the switch went on"
gone "Try the switch once" "the steps close by themselves once the switch is on"
front
see "Allow restricted settings" "the row is there while the switch is on"
$UI shot 9-settings-on
$UI tap "Allow restricted settings"
see "Try the switch once" "the steps open while the switch is on"
sleep 3; see "Try the switch once" "the steps stay open while the switch is on"
$UI shot 9-steps-while-on
$UI tap "Open Accessibility"; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 2
see "Try the switch once" "still open after a look at Accessibility"
$UI tap Close; gone "Try the switch once" "Close closes them"

adb shell settings put secure enabled_accessibility_services '""'; sleep 3
front
see "Allow restricted settings" "the row is there when it's switched off again"
$UI shot 9-settings-off-again

adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.SpaceJumpService; sleep 3
from_file Update "App installed."
facts "after an update from a file"
adb shell settings put secure enabled_accessibility_services '""'; sleep 3
front
see "Allow restricted settings" "the row is there after an update"

SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
for i in 1 2 3 4; do has Privacy 1 && break; adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 400; sleep 1; done
$UI tap Privacy; $UI shot 10-privacy
see "Got it" "the Privacy box opens with its button on the screen"
for i in 1 2 3 4 5; do adb shell input swipe $((W / 2)) $((H * 2 / 3)) $((W / 2)) $((H / 3)) 400; sleep 1; done
see "Delete what's saved" "the Privacy box scrolls to its end"
$UI shot 11-privacy-end
$UI tap "Got it"; gone "Got it" "Got it closes it"
adb logcat -d | grep -E "FATAL EXCEPTION" -A 25 > shots/crashes.txt || true
grep -q "Process: $PKG" shots/crashes.txt && { bad "no crash"; cat shots/crashes.txt; } || ok "no crash"
echo "$FAILED" > shots/failed
exit 0
