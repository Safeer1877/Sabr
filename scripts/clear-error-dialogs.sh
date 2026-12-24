#!/usr/bin/env bash
# The emulator's own home screen sometimes stops responding while the emulator starts, and Android's
# message about it then covers the app under test. Run before Sabr is installed, so it can only close
# messages about other apps. Sabr's own freezes are looked for in the log after the tests.
adb shell settings put global hide_error_dialogs 1
for _ in $(seq 1 10); do
  frozen=$(adb shell dumpsys window windows | tr -d '\r' | grep -oE "Application (Not Responding|Error): [A-Za-z0-9._]+" | awk '{print $NF}' | sort -u)
  [ -z "$frozen" ] && break
  for app in $frozen; do
    echo "Closing the message about $app"
    adb shell am force-stop "$app"
  done
  sleep 3
done
