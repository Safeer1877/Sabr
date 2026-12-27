#!/usr/bin/env bash
# The device tests on one more Android version. The Android 14 job also covers reboot, Always-on,
# Private DNS, speed and the release build.
set -uo pipefail
mkdir -p build-logs
status=0
bash scripts/device-tests.sh || status=1
if [ "$status" -ne 0 ]; then
  grep -E "FATAL EXCEPTION|TestRunner: (failed|started)|AndroidRuntime" -A6 build-logs/logcat-tests.txt | tail -150
fi
exit $status
