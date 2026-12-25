#!/usr/bin/env bash
# What another app or Android itself can still see of SpaceJump after its switch went off for a payment
# app: compared with the phone before the switch was ever on, for this build and an older one.
set -u
PKG=com.spacejump.app
SERVICE=$PKG/$PKG.service.SpaceJumpService
PAY=com.example.standinpay
OUT=shots
mkdir -p $OUT
seen() { # seen FILE
  {
    for t in secure system global; do adb shell settings list $t | grep -iE "accessib|spacejump|input_method|assist|touch_expl|button_target|shortcut" | sed "s/^/$t /"; done
    adb shell dumpsys accessibility | grep -iE "services:|shortcut|button target|touchExploration|isEnabled|attributes" | sed 's/^ */a11y /'
    adb shell dumpsys window windows | grep -E "Window #.*($PKG|SpaceJump|pilot)" | sed 's/{[0-9a-f]* /{/; s/#[0-9]*/#/; s/^ */window /'
    adb shell dumpsys activity services $PKG | grep -E "ServiceRecord|isForeground|ConnectionRecord" | sed 's/{[0-9a-f]* /{/; s/^ */service /'
    adb shell dumpsys notification --noredact | grep -E "NotificationRecord.*$PKG" | grep -oE "id=[0-9]+" | sed 's/^/notice /'
    adb shell dumpsys input_method | grep -iE "$PKG|AccessibilityInputMethod.*[1-9]" | sed 's/^ */ime /' | head
    adb shell dumpsys audio | grep -E "rec.*pack:$PKG" | sed 's/^ */audio /' | tail -3
    adb shell cmd appops get $PKG | grep -iE "ACCESS|ALERT|RECORD|PROJECT|FOREGROUND|running" | sed 's/^/appop /'
    echo "process $(adb shell pidof $PKG >/dev/null && echo running || echo none)"
  } | tr -d '\r' | sort -u > $OUT/$1
}
check() { # check NAME APK SESSION
  adb uninstall $PKG >/dev/null 2>&1
  adb shell am force-stop $PAY
  adb install -r "$2" >/dev/null
  adb shell pm grant $PKG android.permission.RECORD_AUDIO
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
  adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 5
  adb shell input keyevent KEYCODE_HOME; sleep 2
  seen "$1-before"
  adb shell settings put secure enabled_accessibility_services $SERVICE
  adb shell settings put secure accessibility_enabled 1; sleep 6
  seen "$1-on"
  if [ "$3" = session ]; then
    adb shell am broadcast -f 0x20 -n $PKG/.toy.ToyCheck --es do say --es say what_is_on_this_screen >/dev/null; sleep 6
  fi
  adb logcat -c
  adb shell am start -n $PAY/.PayActivity >/dev/null; sleep 6
  adb logcat -d -s PayCheck | grep PayCheck | sed "s/.*PayCheck *: /PAY $1: /"
  seen "$1-after"
  echo "==== $1: what changed between never switched on and switched off again"
  diff $OUT/$1-before $OUT/$1-after && echo "(nothing)"
  echo "==== $1: what the switch itself adds while on"
  diff $OUT/$1-before $OUT/$1-on
  echo "==== $1: all of it after"
  cat $OUT/$1-after
}
echo "ANDROID $(adb shell getprop ro.build.version.release)"
adb install -r tools/pay-check/standin/build/outputs/apk/debug/standin-debug.apk >/dev/null
check build23 old.apk idle
check now app/build/outputs/apk/debug/app-debug.apk idle
check now-session app/build/outputs/apk/debug/app-debug.apk session
echo "==== build 23 and now, after"
diff $OUT/build23-after $OUT/now-after && echo "(the same)"
echo 0 > $OUT/failed
exit 0
