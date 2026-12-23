#!/usr/bin/env bash
set -uo pipefail
mkdir -p build-logs
status=0
adb logcat -c || true
# The emulator's own home screen sometimes stops responding, and Android's message about it then covers
# the app under test. Sabr's own freezes are looked for in the log below.
adb shell settings put global hide_error_dialogs 1
./gradlew --stacktrace :app:connectedDebugAndroidTest 2>&1 | tee build-logs/connected.txt || status=1
adb logcat -d > build-logs/logcat-tests.txt 2>&1 || true
if grep "ANR in app\.sabr" build-logs/logcat-tests.txt; then
  echo "Sabr stopped responding during the tests"
  status=1
fi
# On-device benchmarks (release, non-debuggable). Results land in build-logs/benchmark.txt and as JSON in
# benchmark/build/outputs/connected_android_test_additional_output.
./gradlew --stacktrace :benchmark:connectedReleaseAndroidTest 2>&1 | tee build-logs/benchmark.txt || status=1
adb logcat -d -s Benchmark:I > build-logs/benchmark-logcat.txt 2>&1 || true
bash scripts/reboot-test.sh 2>&1 | tee build-logs/reboot.txt || status=1
adb logcat -d > build-logs/logcat-reboot.txt 2>&1 || true
bash scripts/always-on-test.sh 2>&1 | tee build-logs/always-on.txt || status=1
adb logcat -d > build-logs/logcat-always-on.txt 2>&1 || true
bash scripts/private-dns-test.sh 2>&1 | tee build-logs/private-dns.txt || status=1
bash scripts/release-smoke-test.sh 2>&1 | tee build-logs/release.txt || status=1
exit $status
