#!/usr/bin/env bash
# Runs one shard of the instrumentation tests on the running emulator.
# Usage: shard.sh <index>. FULL=true adds BugHunt (reinstall and stress run in their own jobs).
S=$1
PKG=com.example.m3etvlauncher
adb shell settings put global device_provisioned 1; adb shell settings put secure user_setup_complete 1
bash .github/scripts/shizuku.sh > shizuku.log 2>&1 || true
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || touch tests_failed
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || touch tests_failed
# BugHunt runs in the heavy job, split over its own emulators.
EXTRA="-e notClass $PKG.BugHuntTest"
SHARDS="-e numShards 10 -e shardIndex $S"
# ONLY=<TestClass>: run just that class (one emulator), no perf record.
[ -n "$ONLY" ] && { EXTRA="-e class $PKG.$ONLY"; SHARDS=""; }
# With ONLY set, record the screen so the motion can be watched.
[ -n "$ONLY" ] && { adb shell screenrecord --bit-rate 8000000 /sdcard/rec.mp4 & REC=$!; sleep 1; }
# A shard takes 3-7 minutes. One that hangs says where, and fails, instead of running into the job limit.
timeout 1500 adb shell am instrument -w -r $SHARDS $EXTRA \
  $PKG.test/androidx.test.runner.AndroidJUnitRunner > instrument.txt 2>&1
if [ $? = 124 ]; then
  { echo "FAILURES: hung in"; grep "STATUS: test=" instrument.txt | tail -1; adb shell "run-as $PKG kill -3 \$(pidof $PKG)"; sleep 4; timeout 60 adb logcat -d -t 400; } > hang.txt 2>&1; cat hang.txt >> instrument.txt
fi
[ -n "$ONLY" ] && { adb shell pkill -INT screenrecord; sleep 3; kill $REC 2>/dev/null; adb pull /sdcard/rec.mp4 rec.mp4 || true; }
tail -5 instrument.txt
grep -q "^OK (" instrument.txt || touch tests_failed
adb pull /sdcard/Android/data/$PKG/files/shots shots || true
if [ "$S" = "0" ] && [ -z "$ONLY" ]; then
  # Performance record: cold start time and memory of the launcher (warns when slower than the limits).
  # Whole-app ahead-of-time compile, as the launcher does itself through Shizuku, then the median of 5 cold starts.
  adb shell cmd package compile -m speed -f $PKG >/dev/null 2>&1 || true
  TS=""
  for i in 1 2 3 4 5; do
    adb shell am force-stop $PKG; sleep 2
    TS="$TS $(adb shell am start -W -n $PKG/.MainActivity | tr -d '\r' | awk -F': ' '/TotalTime/{print $2}')"
  done
  T=$(echo $TS | tr ' ' '\n' | sort -n | sed -n 3p)
  echo "cold starts:$TS"
  sleep 5
  # Jank: frames over budget while moving through the home rows.
  adb shell dumpsys gfxinfo $PKG reset >/dev/null
  for i in 1 2 3 4 5 6; do adb shell input keyevent 20; sleep 0.4; done
  for i in 1 2 3 4 5 6; do adb shell input keyevent 19; sleep 0.4; done
  # The emulator draws in software, so "janky" counts every frame; the 90th percentile frame time says more.
  J=$(adb shell dumpsys gfxinfo $PKG | tr -d '\r' | awk '/90th percentile:/{gsub(/ms/,"",$3); print $3; exit}')
  M=$(adb shell dumpsys meminfo $PKG | tr -d '\r' | awk '/TOTAL PSS:/{print $3; exit} /^ *TOTAL /{print $2; exit}')
  echo "PERF cold_start_ms=$T pss_kb=$M frame_p90_ms=${J:-0}" | tee perf.txt
  [ -n "$T" ] && [ "$T" -gt 4000 ] && echo "::warning::cold start ${T}ms is over 4000ms"
  [ -n "$M" ] && [ "$M" -gt 350000 ] && echo "::warning::memory ${M}KB is over 350MB"
fi
adb logcat -d -s ScreensTest:* M3E:* AndroidRuntime:E > logcat.txt || true
exit 0
