#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/emulator-lib.sh"

./gradlew --quiet :app:installDebug :app:installDebugAndroidTest
adb shell am instrument -w -e class app.sabr.RebootPreparationTest "$PACKAGE.test/androidx.test.runner.AndroidJUnitRunner" | tee /tmp/prepare.txt
grep -q "OK (1 test)" /tmp/prepare.txt

echo "Opening Sabr once, as a user would, because finishing instrumentation force-stops the app"
adb shell am start -W -n "$PACKAGE/.ui.MainActivity"
wait_for_service
wait_for_vpn_network
adb shell input keyevent KEYCODE_HOME
echo "Waiting for Android to save package state, as on a phone in normal use"
sleep 30

reboot_and_wait
wait_for_service
wait_for_vpn_network
if name_resolves pornhub.com; then
  echo "A blocked domain resolved after reboot"
  exit 1
fi
echo "Protection resumed after reboot"
