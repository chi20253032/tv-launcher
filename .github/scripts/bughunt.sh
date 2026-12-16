#!/usr/bin/env bash
# BugHunt on its own emulator. Usage: bughunt.sh walk<i> (one quarter of the random remote walk) or bughunt.sh bughunt (the rest).
PKG=com.example.m3etvlauncher
C=$PKG.BugHuntTest
case "$1" in
  walk*) A="-e class $C#randomRemoteWalkOnEveryScreen -e walkParts 4 -e walkPart ${1#walk}" ;;
  bughunt*) A="-e class $C -e notClass $C#randomRemoteWalkOnEveryScreen -e numShards 2 -e shardIndex ${1#bughunt}" ;;
esac
adb shell am instrument -w -r $A $PKG.test/androidx.test.runner.AndroidJUnitRunner > instrument.txt 2>&1
grep -E "FAILURES|^OK|Tests run|INSTRUMENTATION_STATUS: stack|shortMsg" -A12 instrument.txt | head -200
adb logcat -d -s BugHunt:* AndroidRuntime:E | tail -200 || true
grep -q "^OK (" instrument.txt
