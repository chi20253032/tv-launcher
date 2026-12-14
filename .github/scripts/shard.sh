#!/usr/bin/env bash
# Runs one shard of the instrumentation tests on the running emulator.
# Usage: shard.sh <index>. FULL=true adds BugHunt (reinstall and stress run in their own jobs).
S=$1
PKG=com.example.m3etvlauncher
adb shell settings put global device_provisioned 1; adb shell settings put secure user_setup_complete 1
bash .github/scripts/shizuku.sh > shizuku.log 2>&1 || true
adb install -r -g app/build/outputs/apk/debug/app-debug.apk || touch tests_failed
adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || touch tests_failed
EXTRA=""
[ "$FULL" = "true" ] || EXTRA="-e notClass $PKG.BugHuntTest"
SHARDS="-e numShards 16 -e shardIndex $S"
# ONLY=<TestClass>: run just that class (one emulator), no perf record.
[ -n "$ONLY" ] && { EXTRA="-e class $PKG.$ONLY"; SHARDS=""; }
# With ONLY set, record the screen so the motion can be watched.
[ -n "$ONLY" ] && { adb shell screenrecord --bit-rate 8000000 /sdcard/rec.mp4 & REC=$!; sleep 1; }
adb shell am instrument -w -r $SHARDS $EXTRA \
  $PKG.test/androidx.test.runner.AndroidJUnitRunner > instrument.txt 2>&1
[ -n "$ONLY" ] && { adb shell pkill -INT screenrecord; sleep 3; kill $REC 2>/dev/null; adb pull /sdcard/rec.mp4 rec.mp4 || true; }
tail -5 instrument.txt
grep -q "^OK (" instrument.txt || touch tests_failed
adb pull /sdcard/Android/data/$PKG/files/shots shots || true
if [ "$S" = "0" ] && [ -z "$ONLY" ]; then
  # Performance record: cold start time and memory of the launcher (warns when slower than the limits).
  adb shell am force-stop $PKG; sleep 2
  T=$(adb shell am start -W -n $PKG/.MainActivity | tr -d '\r' | awk -F': ' '/TotalTime/{print $2}')
  sleep 5
  M=$(adb shell dumpsys meminfo $PKG | tr -d '\r' | awk '/TOTAL PSS:/{print $3; exit} /^ *TOTAL /{print $2; exit}')
  echo "PERF cold_start_ms=$T pss_kb=$M" | tee perf.txt
  [ -n "$T" ] && [ "$T" -gt 4000 ] && echo "::warning::cold start ${T}ms is over 4000ms"
  [ -n "$M" ] && [ "$M" -gt 350000 ] && echo "::warning::memory ${M}KB is over 350MB"
fi
adb logcat -d -s ScreensTest:* M3E:* AndroidRuntime:E > logcat.txt || true
exit 0
