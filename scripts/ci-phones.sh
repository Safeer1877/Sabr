#!/usr/bin/env bash
# The device tests on one more Android version. The Android 14 job also covers reboot, Always-on,
# Private DNS, speed and the release build.
set -uo pipefail
mkdir -p build-logs
status=0
adb logcat -c || true
adb shell settings put global hide_error_dialogs 1
./gradlew --stacktrace :app:connectedDebugAndroidTest 2>&1 | tee build-logs/connected.txt || status=1
adb logcat -d > build-logs/logcat-tests.txt 2>&1 || true
if grep "ANR in app\.sabr" build-logs/logcat-tests.txt; then
  echo "Sabr stopped responding during the tests"
  status=1
fi
if [ "$status" -ne 0 ]; then
  grep -E "FATAL EXCEPTION|TestRunner: (failed|started)|AndroidRuntime" -A6 build-logs/logcat-tests.txt | tail -150
fi
exit $status
