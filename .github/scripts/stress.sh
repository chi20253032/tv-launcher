#!/usr/bin/env bash
# Performance numbers and a random-input (monkey) run against the launcher.
PKG=com.example.m3etvlauncher
set -x
# Stop Shizuku so random input cannot reboot the emulator or disable launchers through it.
adb shell pkill -f shizuku_server || true
adb shell settings put global window_animation_scale 1; adb shell settings put global transition_animation_scale 1

echo "== cold start (ms) =="
for i in 1 2 3 4 5; do
  adb shell am force-stop $PKG; sleep 1
  adb shell am start -W -n $PKG/.MainActivity | grep -E "TotalTime|WaitTime"
done

echo "== frame stats while scrolling home =="
adb shell dumpsys gfxinfo $PKG reset >/dev/null
for i in $(seq 1 20); do adb shell input keyevent KEYCODE_DPAD_DOWN; adb shell input keyevent KEYCODE_DPAD_RIGHT; done
for i in $(seq 1 20); do adb shell input keyevent KEYCODE_DPAD_UP; adb shell input keyevent KEYCODE_DPAD_LEFT; done
adb shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile"

echo "== memory =="
adb shell dumpsys meminfo $PKG | grep -E "TOTAL PSS|TOTAL RSS|Java Heap|Native Heap" | head -6

echo "== monkey =="
adb logcat -c; adb logcat -b crash -c
adb shell monkey -p $PKG --pct-syskeys 0 --pct-appswitch 0 --throttle 120 -s 4242 -v 2500 > monkey.txt 2>&1
tail -5 monkey.txt
adb logcat -d -b crash > crash.txt
if grep -qE "^// CRASH: $PKG |^// NOT RESPONDING: $PKG |ANR in $PKG" monkey.txt || grep -q "Process: $PKG" crash.txt; then
  echo "MONKEY FOUND A PROBLEM"; grep -E -A20 "^// CRASH|NOT RESPONDING|ANR in" monkey.txt | head -60; cat crash.txt | head -80
  exit 1
fi
echo "monkey OK"
