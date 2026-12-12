#!/usr/bin/env bash
# Runs ScreenshotTest on a booted emulator in landscape and portrait, then pulls the PNGs.
set -euo pipefail
cd "$(dirname "$0")/.."
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell settings put system accelerometer_rotation 0
for rot in 1 0; do
  adb shell settings put system user_rotation "$rot"
  sleep 4
  out=$(adb shell am instrument -w -e class com.nithinyelamati.zentra.ScreenshotTest com.nithinyelamati.zentra.test/androidx.test.runner.AndroidJUnitRunner)
  echo "$out"
  echo "$out" | grep -q "^OK (" || { echo "screenshot tests failed (rotation $rot)"; exit 1; }
done
mkdir -p ../screens
# The debug app is debuggable, so run-as can read its private files directory.
for f in $(adb shell run-as com.nithinyelamati.zentra ls files/screens | tr -d '\r'); do
  adb exec-out run-as com.nithinyelamati.zentra cat "files/screens/$f" > "../screens/$f"
done
ls -la ../screens
