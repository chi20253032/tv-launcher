#!/usr/bin/env bash
# Uninstalls and reinstalls the app, then checks that the backup made before is restored.
set -x
adb uninstall com.example.m3etvlauncher
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am instrument -w -e reinstall true -e class com.example.m3etvlauncher.DeviceTest#backupRestoresAfterReinstall \
  com.example.m3etvlauncher.test/androidx.test.runner.AndroidJUnitRunner | tee reinstall.txt
grep -q "OK (1 test)" reinstall.txt
