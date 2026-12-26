#!/usr/bin/env bash
# Who gets sound when an accessibility service listens beside another app that records.
set -u
R=com.example.miccheck.rec; E=com.example.miccheck.ear
adb install -r app/build/outputs/apk/rec/debug/app-rec-debug.apk >/dev/null
adb install -r app/build/outputs/apk/ear/debug/app-ear-debug.apk >/dev/null
for p in $R $E; do adb shell pm grant $p android.permission.RECORD_AUDIO; done
adb shell settings put secure enabled_accessibility_services $E/com.example.miccheck.EarService
adb shell settings put secure accessibility_enabled 1
for i in $(seq 30); do adb logcat -d -s MicCheck | grep -q "EAR ready" && break; sleep 1; done
echo "ANDROID $(adb shell getprop ro.build.version.release)"
ear() { adb shell am broadcast -a mic.EAR -p $E "$@" >/dev/null; }
rec() { adb shell am broadcast -a mic.REC -p $R "$@" >/dev/null; }
record() { adb shell am start -n $R/com.example.miccheck.RecActivity "$@" >/dev/null 2>&1; sleep 1; }
tell() { adb logcat -c; ear; rec; sleep 1; echo "RESULT $1: $(adb logcat -d -s MicCheck | grep -o 'EAR .*\|REC .*' | tr '\n' ';')"; }
clean() { ear --es stop 1; rec --es stop 1; adb shell input keyevent KEYCODE_HOME; sleep 1; }
clean
ear --ei src 6; sleep 1; tell "ear alone"; clean
for esrc in 6 7; do
  for src in 1 5 6 7 9; do
    ear --ei src $esrc; sleep 1; record --ei src $src; tell "ear$esrc first, recorder$src on top"
    adb shell input keyevent KEYCODE_HOME; sleep 1; tell "ear$esrc first, recorder$src behind"
    clean
    record --ei src $src; adb shell input keyevent KEYCODE_HOME; sleep 1; ear --ei src $esrc; sleep 1; tell "recorder$src behind first, then ear$esrc"
    rec --es stop 1; sleep 1; tell "recorder$src stopped, ear$esrc"
    clean
  done
done
ear --ei src 6; record --ei src 7 --es call 1; tell "ear6, call on top"; adb shell input keyevent KEYCODE_HOME; sleep 1; tell "ear6, call behind"; clean
