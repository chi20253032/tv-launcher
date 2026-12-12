#!/usr/bin/env bash
# Installs and starts Shizuku on the emulator so the tests can exercise the real Shizuku paths.
set -x
adb install -r -g shizuku.apk || exit 0
P=$(adb shell pm path moe.shizuku.privileged.api | head -1 | sed 's/package://;s/base.apk//' | tr -d '\r')
adb shell ls -R "$P" | head -30
L=""
for abi in x86 x86_64; do
  if adb shell "test -f ${P}lib/$abi/libshizuku.so && echo y" | grep -q y; then L="${P}lib/$abi/libshizuku.so"; fi
done
if [ -n "$L" ]; then
  adb shell "$L" || true
else
  adb shell monkey -p moe.shizuku.privileged.api -c android.intent.category.LAUNCHER 1 || true
  sleep 8
  adb shell sh /storage/emulated/0/Android/data/moe.shizuku.privileged.api/start.sh || true
fi
sleep 5
adb shell ps -A | grep -i shizuku || echo "SHIZUKU NOT RUNNING"
adb shell am force-stop moe.shizuku.privileged.api || true
adb shell input keyevent KEYCODE_HOME || true
