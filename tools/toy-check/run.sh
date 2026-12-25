#!/usr/bin/env bash
# The little pilot on a CI emulator: its moves drawn by the app itself, then a real session with it.
# Pictures, a screen recording and the logs are kept as an artifact, and the pictures also go to the log.
set -u
PKG=com.spacejump.app
OUT=shots
mkdir -p $OUT
FAILED=0
ok() { echo "CHECK ok: $1"; }
bad() { echo "CHECK FAILED: $1"; FAILED=1; }
toy() { adb shell am broadcast -f 0x20 -n $PKG/.toy.ToyCheck --es do "$1" --es say "${2:-}" >/dev/null; }
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
windows() { adb shell dumpsys window windows | grep -c "Window{.* $PKG\$\|Window #.*$PKG}" ; }

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null
sleep 8
adb logcat -c
toy draw
for i in $(seq 40); do adb logcat -d -s ToyCheck | grep -q "drawn\|failed" && break; sleep 2; done
adb pull /sdcard/Android/data/$PKG/files/toy $OUT/moves >/dev/null 2>&1
[ "$(ls $OUT/moves/*.png 2>/dev/null | wc -l)" = 8 ] && ok "eight moves drawn by the app" || bad "moves drawn"

adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.SpaceJumpService
adb shell settings put secure accessibility_enabled 1
sleep 12
adb shell input keyevent KEYCODE_HOME
sleep 2
( adb shell screenrecord --bit-rate 6000000 --time-limit 60 /sdcard/toy.mp4 ) &
REC=$!
sleep 1
# 1. A task that works: opening an app needs no AI.
toy say "open_settings"
sleep 1.2; shot live-1-working
for i in $(seq 12); do sleep 0.35; shot "live-2-after-$(printf %02d $i)"; done
sleep 4
adb shell dumpsys window windows > $OUT/windows.txt
adb shell dumpsys input > $OUT/input.txt
# 2. Pick it up and put it somewhere else.
SIZE=$(adb shell wm size | grep -o "[0-9]*x[0-9]*" | tail -1); W=${SIZE%x*}; H=${SIZE#*x}
read -r GX GY <<< "$(python3 tools/toy-check/where.py $OUT/windows.txt $PKG)"
echo "the pilot stands at $GX $GY on a $W by $H screen"
if [ -n "${GX:-}" ]; then
  adb shell input swipe $GX $GY $((W / 3)) $((H / 2)) 1800 & sleep 1.1; shot live-3-carried; wait $!
  sleep 1.5; shot live-4-put-down
  adb shell dumpsys window windows > $OUT/windows-after.txt
  read -r NX NY <<< "$(python3 tools/toy-check/where.py $OUT/windows-after.txt $PKG)"
  echo "and now at $NX $NY"
  [ $((NX < GX - W / 5)) = 1 ] && ok "a drag moves it and it stays there" || bad "a drag moves it"
  # A tap on it is its own.
  adb shell input tap $NX $NY; sleep 0.55; shot live-5-tapped
  sleep 2
else
  bad "the pilot's window is there"
fi
# 3. What the AI sees: no pilot in it.
toy shot
sleep 3
adb pull /sdcard/Android/data/$PKG/files/toy/ai-sees.jpg $OUT/ai-sees.jpg >/dev/null 2>&1 && ok "took the AI's picture" || bad "the AI's picture"
# 4. A task that fails: the made-up key is refused.
toy say "what_is_on_this_screen"
for i in $(seq 14); do sleep 0.5; shot "live-6-fail-$(printf %02d $i)"; done
wait $REC
adb pull /sdcard/toy.mp4 $OUT/live.mp4 >/dev/null 2>&1
adb shell dumpsys gfxinfo $PKG | sed -n 1,40p > $OUT/gfx.txt
adb shell top -b -n 2 -d 5 -p "$(adb shell pidof $PKG)" | tail -4 | tee $OUT/cpu.txt
# 5. An excluded app opens: SpaceJump turns off and the pilot is gone.
BEFORE=$(adb shell dumpsys window windows | grep -c "Window #.*$PKG}")
toy exclude com.android.contacts
sleep 2
toy say "open_settings"
sleep 5
WITH=$(adb shell dumpsys window windows | grep -c "Window #.*$PKG}")
adb shell am start -a android.intent.action.VIEW -d content://com.android.contacts/contacts >/dev/null
sleep 4
shot live-7-excluded-app
AFTER=$(adb shell dumpsys window windows | grep -c "Window #.*$PKG}")
ON=$(adb shell settings get secure enabled_accessibility_services)
echo "windows: $BEFORE in the session, $WITH before the excluded app, $AFTER after it; accessibility: '$ON'"
[ "$WITH" -ge 3 ] && [ "$AFTER" -le 1 ] && ! echo "$ON" | grep -q $PKG && ok "gone with the turn-off for excluded apps" || bad "gone with the turn-off"
adb logcat -d -s SpaceJump:I ToyCheck:I | tail -90 | tee $OUT/session-log.txt
adb logcat -d | grep -E "FATAL EXCEPTION|signal 11" -A 25 > $OUT/crashes.txt || true
[ -s $OUT/crashes.txt ] && { bad "no crash"; cat $OUT/crashes.txt; } || ok "no crash"
echo "$FAILED" > $OUT/failed
exit 0
