#!/usr/bin/env bash
# A whole task in a pretend video app whose pages come up empty and fill later, on a CI emulator:
# search, open the channel, open its newest video. Run with the app as it was before the fix (old.apk)
# and as it is now. A made-up brain takes the AI's place, so this measures only SpaceJump.
set -u
PKG=com.spacejump.app
TUBE=com.example.standintube
OUT=shots
mkdir -p $OUT
FAILED=0
result() { # result NAME PART_OF_THE_END
  local end; end=$(grep "END" "$OUT/log" | tail -1 | sed 's/.*END //')
  local pages; pages=$(grep -oE "SlowPages page [a-z]+" "$OUT/log" | cut -d' ' -f3 | tr '\n' ' ')
  echo "RESULT $1: ${end:-no answer}. Pages: $pages"
  echo "$1|$(echo "$end" | grep -oE "[0-9]+ ms" | cut -d' ' -f1)" | grep "at once" >> $OUT/times
  # The app from before is only shown, not judged: on a stalling emulator it is sometimes slow enough to be lucky.
  if [ "${1%%,*}" = before ]; then return; fi
  if echo "$end" | grep -q "$2"; then echo "CHECK ok: $1"; else echo "CHECK FAILED: $1"; FAILED=1; fi
}
run() { # run NAME EXPECT SLOW SPIN
  adb shell input keyevent KEYCODE_HOME; sleep 1
  adb shell am start -n $TUBE/.TubeActivity --ei slow "$3" --ez spin "$4" >/dev/null; sleep 2
  adb shell input keyevent KEYCODE_HOME; sleep 2
  adb logcat -c
  adb shell "am broadcast -f 0x20 -n $PKG/.toy.LandCheck --es app Slowtube --es query 'nandini kitchen' --es want 'Playing Lemon|Lemon rice|Videos|Go to channel'" >/dev/null
  for i in $(seq 70); do adb logcat -d -s LandCheck | grep -q " END" && break; sleep 1; done
  adb logcat -d -v time -s LandCheck SlowPages | sed 's/^[0-9-]* \([0-9:.]*\) I\/\([A-Za-z]*\) *([ 0-9]*): /\1 \2 /' > "$OUT/log"
  # A busy emulator sometimes can't say which app is in front, and SpaceJump then does nothing at all.
  if [ "${5:-}" != again ] && grep -q "END.*Cannot verify" "$OUT/log"; then echo "NOTE $1: once more, the emulator was too busy"; sleep 5; run "$1" "$2" "$3" "$4" again; return; fi
  echo "==== $1"; cut -c1-300 "$OUT/log"
  result "$1" "$2"
}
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
echo "ANDROID $(adb shell getprop ro.build.version.release)"
if [ "${1:-}" = real ]; then
  # The same in a real video app, where the image has one: search, open the channel. Only to look at.
  adb shell pm grant com.google.android.youtube android.permission.POST_NOTIFICATIONS
  for v in before now; do
    [ $v = before ] && app old.apk || app app/build/outputs/apk/debug/app-debug.apk
    for n in 1 2 3; do
      adb shell am force-stop com.google.android.youtube
      adb shell input keyevent KEYCODE_HOME; sleep 2; adb logcat -c
      adb shell "am broadcast -f 0x20 -n $PKG/.toy.LandCheck --es app YouTube --es query 'blender official channel' --es want 'Videos. VIDEOS|View Channel|Go to channel'" >/dev/null
      for i in $(seq 70); do adb logcat -d -s LandCheck | grep -q " END" && break; sleep 1; done
      adb logcat -d -v time -s LandCheck | sed 's/^[0-9-]* \([0-9:.]*\) I\/\([A-Za-z]*\) *([ 0-9]*): /\1 \2 /' > "$OUT/log"
      echo "==== real $v, time $n"; cut -c1-700 "$OUT/log"; echo "RESULT real $v, time $n: $(grep END "$OUT/log" | sed 's/.*END //')"
      adb exec-out screencap -p > "$OUT/real-$v-$n.png"
    done
  done
  echo 0 > $OUT/failed
  exit 0
fi
adb install -r tools/land-check/standin/build/outputs/apk/debug/standin-debug.apk >/dev/null
for v in before now; do
  [ $v = before ] && { app old.apk; slow="going in circles"; } || { app app/build/outputs/apk/debug/app-debug.apk; slow="^ok"; }
  run "$v, slow pages with a spinner" "$slow" 100 true
  run "$v, slow pages without a spinner" "$slow" 50 false
  for n in $(seq 8); do run "$v, pages that are there at once, time $n" "^ok" 0 true; done
done
for v in before now; do
  echo "RESULT $v, pages that are there at once: $(grep "^$v," $OUT/times | cut -d'|' -f2 | sort -n | tr '\n' ' ')ms"
done
echo $FAILED > $OUT/failed
exit 0
