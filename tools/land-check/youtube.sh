#!/usr/bin/env bash
# How the real YouTube app brings up its pages on a CI emulator: what SpaceJump would read, and when.
set -u
PKG=com.spacejump.app
OUT=shots
mkdir -p $OUT
step() {
  adb logcat -c
  adb shell "am broadcast -f 0x20 -n $PKG/.toy.LandCheck --es step '$1'" >/dev/null
  for i in $(seq 30); do adb logcat -d -s LandCheck | grep -q " END" && break; sleep 1; done
  adb logcat -d -s LandCheck | sed 's/.*LandCheck *: //'
  adb exec-out screencap -p > "$OUT/$2.png"
}
adb shell pm list packages | grep -E "youtube|maps|vending|chrome"
adb shell dumpsys package com.google.android.youtube | grep -m1 versionName
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null
adb shell pm grant $PKG android.permission.RECORD_AUDIO
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell pm grant com.google.android.youtube android.permission.POST_NOTIFICATIONS || true
adb shell am start -W -n $PKG/.ui.MainActivity >/dev/null; sleep 6
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.SpaceJumpService
adb shell settings put secure accessibility_enabled 1
sleep 8
adb shell am broadcast -f 0x20 -n $PKG/.toy.ToyCheck --es do say --es say open_settings >/dev/null
sleep 8
step "search|YouTube|blender_channel_latest_video" 1-results
step "search|YouTube|blender_official_channel" 2-results-again
step "tap|subscribers" 3-channel
step "tap|videos" 4-videos
step "back" 5-back
exit 0
