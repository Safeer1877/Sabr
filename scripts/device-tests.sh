#!/usr/bin/env bash
# The device tests, all of them or only those named in TESTS (app.sabr.WalkTest, app.sabr.WalkTest#name).
# What happened is still known when the phone itself dies: its log is written down while it speaks, and a run
# that hangs ends in time to keep what it found.
set -uo pipefail
mkdir -p build-logs
status=0
adb logcat -c || true
bash scripts/clear-error-dialogs.sh
adb logcat > build-logs/logcat-tests.txt 2>&1 &
log=$!
# In a run of chosen tests somebody is looking for something: a debugger stands beside the emulated phone, and
# writes down where it was if it dies.
if [ -n "${TESTS:-}" ]; then
  command -v gdb > /dev/null || (sudo apt-get update -q && sudo apt-get install -y -q gdb) > /dev/null 2>&1
  phone=$(pgrep -f qemu-system | head -1)
  sudo gdb -p "$phone" -batch \
    -ex "handle SIGUSR1 SIGUSR2 SIGPIPE SIGALRM SIGCHLD SIG32 SIG33 SIG34 SIG35 nostop noprint pass" \
    -ex "catch syscall exit_group" -ex continue \
    -ex "info registers" -ex "x/6i \$pc" -ex "bt 40" -ex "thread apply all bt 12" > build-logs/debugger.txt 2>&1 &
fi
only=()
if [ -n "${TESTS:-}" ]; then only=("-Pandroid.testInstrumentationRunnerArguments.class=$TESTS"); fi
timeout --kill-after=1m "${MINUTES:-30}m" ./gradlew --stacktrace :app:connectedDebugAndroidTest "${only[@]}" 2>&1 \
  | tee build-logs/connected.txt
result=${PIPESTATUS[0]}
if [ "$result" -ne 0 ]; then status=1; fi
if [ "$result" -eq 124 ] || [ "$result" -eq 137 ]; then
  echo "The device tests did not come to an end. The phone, and what it was doing:"
  {
    ps aux --sort=-rss | head -8 | cut -c1-180
    free -m
    phone=$(pgrep -f qemu-system | head -1)
    command -v gdb && timeout 120 sudo gdb -p "$phone" -batch -ex "thread apply all bt 14" 2>/dev/null | tail -900
    sudo dmesg | tail -20
    timeout 30 adb devices
    timeout 30 adb shell 'dumpsys activity processes | grep -E "app.sabr|ANR" | head -20; top -b -n 1 | head -20'
    timeout 30 adb shell 'su 0 sh -c "kill -3 $(pidof app.sabr)"; sleep 5; su 0 sh -c "cat /data/anr/* | head -400"'
  } 2>&1 | tee build-logs/hanging.txt
fi
kill "$log" 2>/dev/null || true
# When the emulated phone itself died, its own report says where: in its graphics, or in something else.
if [ "$status" -ne 0 ]; then
  mkdir -p build-logs/emulator-crash
  find /tmp/android-runner /tmp/android-* -name "*.dmp" -exec cp {} build-logs/emulator-crash/ \; 2>/dev/null || true
  sudo dmesg | grep -iE "segfault|killed|trap|oom" | tail -20 | tee build-logs/emulator-crash/kernel.txt
fi
if grep "ANR in app\.sabr" build-logs/logcat-tests.txt; then
  echo "Sabr stopped responding during the tests"
  status=1
fi
exit $status
