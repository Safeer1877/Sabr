#!/usr/bin/env bash
set -euo pipefail
PACKAGE=app.sabr
SERVICE="$PACKAGE/.vpn.SabrVpnService"

./gradlew --quiet :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w -e class app.sabr.RebootPreparationTest "$PACKAGE.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/prepare.txt
grep -q "OK (1 test)" /tmp/prepare.txt

echo "Opening Sabr once, as a user would, because finishing instrumentation force-stops the app"
adb shell am start -W -n "$PACKAGE/.ui.MainActivity"
for attempt in $(seq 1 30); do
  adb shell dumpsys activity services "$SERVICE" | grep -q "ServiceRecord" && break
  sleep 1
done
adb shell dumpsys activity services "$SERVICE" | grep -q "ServiceRecord"
adb shell input keyevent KEYCODE_HOME
echo "Waiting for Android to save package state, as on a phone in normal use"
sleep 30

echo "Rebooting the emulator gracefully"
adb shell svc power reboot test 2>/dev/null || true
sleep 10
booted=0
for attempt in $(seq 1 120); do
  adb wait-for-device 2>/dev/null || true
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
    booted=1
    break
  fi
  sleep 2
done
[ "$booted" = 1 ] || { echo "Emulator did not finish booting"; exit 1; }
echo "Emulator booted again"

for attempt in $(seq 1 60); do
  if adb shell dumpsys activity services "$SERVICE" | grep -q "ServiceRecord"; then
    echo "Protection resumed after reboot (attempt $attempt)"
    adb shell dumpsys connectivity | grep -i -m 3 "VPN" || true
    adb shell ping -c 1 -W 2 pornhub.com || true
    exit 0
  fi
  sleep 2
done

echo "Protection did not resume after reboot"
exit 1
