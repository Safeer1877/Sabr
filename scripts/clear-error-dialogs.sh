#!/usr/bin/env bash
# The emulator's own home screen sometimes stops responding while the emulator starts, and Android's
# message about it then covers the app under test. Run before Sabr is installed, so it can only close
# messages about other apps. Sabr's own freezes are looked for in the log after the tests.
adb shell settings put global hide_error_dialogs 1
# The message can appear a second after a look that found nothing, so only three quiet looks in a row count.
quiet=0
for _ in $(seq 1 15); do
  frozen=$(adb shell dumpsys window windows | tr -d '\r' | grep -oE "Application (Not Responding|Error): [A-Za-z0-9._]+" | awk '{print $NF}' | sort -u)
  if [ -z "$frozen" ]; then
    quiet=$((quiet + 1))
    [ "$quiet" -ge 3 ] && break
    sleep 3
    continue
  fi
  quiet=0
  for app in $frozen; do
    echo "Closing the message about $app"
    adb shell am force-stop "$app"
  done
  sleep 3
done
