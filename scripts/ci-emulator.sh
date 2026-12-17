#!/usr/bin/env bash
set -uo pipefail
mkdir -p build-logs
status=0
adb logcat -c || true
./gradlew --stacktrace :app:connectedDebugAndroidTest 2>&1 | tee build-logs/connected.txt || status=1
adb logcat -d > build-logs/logcat-tests.txt 2>&1 || true
bash scripts/reboot-test.sh 2>&1 | tee build-logs/reboot.txt || status=1
adb logcat -d > build-logs/logcat-reboot.txt 2>&1 || true
exit $status
