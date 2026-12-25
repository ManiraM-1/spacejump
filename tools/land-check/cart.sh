#!/usr/bin/env bash
# Adds a dish to the cart in a pretend menu whose Add button is only drawn inside the dish's card, on a
# CI emulator, with the app as it was before (old.apk) and as it is now. A made-up brain takes the AI's
# place, and gets only the text a real one gets.
set -u
PKG=com.spacejump.app
TUBE=com.example.standintube
OUT=shots
mkdir -p $OUT
FAILED=0
app() { # app APK
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r "$1" >/dev/null
  adb shell pm grant $PKG android.permission.RECORD_AUDIO
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 6
  adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.SpaceJumpService
  adb shell settings put secure accessibility_enabled 1; sleep 6
  adb shell am broadcast -f 0x20 -n $PKG/.toy.ToyCheck --es do say --es say open_settings >/dev/null; sleep 8
}
run() { # run NAME MODE
  adb shell am force-stop $TUBE
  adb shell am start -W -n $TUBE/.MenuActivity >/dev/null; sleep 3
  adb logcat -c
  adb shell "am broadcast -f 0x20 -n $PKG/.toy.LandCheck --es cart $2" >/dev/null
  for i in $(seq 70); do adb logcat -d -s LandCheck | grep -q " END" && break; sleep 1; done
  sleep 1
  adb logcat -d -v time -s LandCheck SlowPages | sed 's/^[0-9-]* \([0-9:.]*\) I\/\([A-Za-z]*\) *([ 0-9]*): /\1 \2 /' > "$OUT/log"
  if [ "${3:-}" != again ] && grep -q "END.*Cannot verify" "$OUT/log"; then echo "NOTE $1: once more, the emulator was too busy"; sleep 5; run "$1" "$2" again; return; fi
  echo "==== $1"; cut -c1-300 "$OUT/log"
  local n end
  n=$(grep -c "SlowPages added Pani puri" "$OUT/log"); end=$(grep "END" "$OUT/log" | tail -1 | sed 's/.*END //')
  echo "RESULT $1: added $n times, ${end:-no answer}"
  adb exec-out screencap -p > "$OUT/cart.png"
  case "$1" in before*) return;; esac
  if [ "$n" = 1 ] && echo "$end" | grep -q "^ok"; then echo "CHECK ok: $1"; else echo "CHECK FAILED: $1"; FAILED=1; fi
}
echo "ANDROID $(adb shell getprop ro.build.version.release)"
adb install -r tools/land-check/standin/build/outputs/apk/debug/standin-debug.apk >/dev/null
for v in before now; do
  [ $v = before ] && app old.apk || app app/build/outputs/apk/debug/app-debug.apk
  for n in 1 2; do
    run "$v, button by its id, time $n" ids
    run "$v, button seen in the picture, time $n" picture
  done
done
echo $FAILED > $OUT/failed
exit 0
