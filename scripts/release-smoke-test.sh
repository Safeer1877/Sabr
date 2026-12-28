#!/usr/bin/env bash
# Uses the shrunken release code the way a person would: set up, turn on the picture check, open another
# app. Shrinking can remove code that only the installed app needs, and the other tests run unshrunk.
set -euo pipefail
PACKAGE=app.sabr.preview
SERVICE=app.sabr.guard.SabrGuardService
SCREEN=/sdcard/sabr-screen.xml

# Prints "x y" for the middle of the first view whose text or description is exactly $1.
find_on_screen() {
  adb shell uiautomator dump "$SCREEN" > /dev/null 2>&1 || return 1
  adb shell cat "$SCREEN" | python3 -c '
import re, sys, xml.etree.ElementTree as tree
for node in tree.fromstring(sys.stdin.read()).iter("node"):
    if sys.argv[1] in (node.get("text"), node.get("content-desc")):
        left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
        print((left + right) // 2, (top + bottom) // 2)
        break
else:
    sys.exit(1)
' "$1"
}

# Taps $1, scrolling down to find it. Below $2, if given, it lies too close to the edge of the page.
EDGE=1800
tap() {
  local place lowest=${2:-9999}
  for _ in $(seq 1 12); do
    if place=$(find_on_screen "$1") && [ "${place#* }" -lt "$lowest" ]; then
      # shellcheck disable=SC2086
      adb shell input tap $place
      sleep 2
      return
    fi
    # Slowly, so that the list stops where the finger does and the place found is still right.
    adb shell input swipe 500 1500 500 900 1500
    sleep 2
  done
  echo "Not found on the screen: $1"
  adb exec-out screencap -p > build-logs/release-not-found.png
  adb shell cat "$SCREEN" || true
  exit 1
}

# Only one app can be the phone's VPN, and the tests before this one leave theirs switched on.
adb uninstall app.sabr > /dev/null 2>&1 || true
adb shell settings delete secure always_on_vpn_app
adb shell settings put global private_dns_mode off
./gradlew --quiet :app:installPreview
adb logcat -c
adb shell pm grant "$PACKAGE" android.permission.POST_NOTIFICATIONS
adb shell am start -W -n "$PACKAGE/app.sabr.ui.MainActivity"
sleep 5
# The welcome: hello, what the user hopes for, and the first day. It asks for nothing.
tap "Begin"
tap "Continue"
tap "Bismillah"
# Only now, as on a new phone: with this consent but no settings Sabr takes itself for one that lost them, and
# turns itself on again after the welcome.
adb shell appops set "$PACKAGE" ACTIVATE_VPN allow
# Protection lives in the settings: what to keep away, how long turning off takes, and Android's question.
tap "Settings"
tap "Protection"
tap "Continue"
tap "Continue"
tap "I understand, turn it on"
# Leaves what Android still has to allow for later.
tap "Back"

# Every choice comes before Guard is allowed. Reading the screen pauses Guard for a moment, Sabr then
# shows a card about it, and the rows would move between finding and tapping them.
tap "Standard" $EDGE
tap "Back"
tap "Apps that rest" $EDGE
tap "Chrome"
adb shell input swipe 500 700 500 2000 200
sleep 2
tap "Save"
tap "Back"
tap "Rest at night" $EDGE

adb shell settings put secure enabled_accessibility_services "$PACKAGE/$SERVICE"
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell am start -W -a android.settings.SETTINGS
sleep 15
adb logcat -d > build-logs/logcat-release.txt
pid=$(adb shell pidof "$PACKAGE" | tr -d '\r')
if [ -z "$pid" ]; then
  echo "The release build is not running"
  exit 1
fi
# Android writes this once the whole model is loaded and ready.
if ! grep -E " $pid +[0-9]+ I tflite +: Replacing .*XNNPack" build-logs/logcat-release.txt; then
  echo "The release build never started the picture check"
  exit 1
fi

echo "Opening Chrome at 23:30, when it should rest"
adb shell settings put global auto_time 0
adb shell su 0 date "$(adb shell date +%m%d | tr -d '\r')2330"
adb shell monkey -p com.android.chrome -c android.intent.category.LAUNCHER 1
sleep 12
adb exec-out screencap -p > build-logs/release-rest.png
adb logcat -d > build-logs/logcat-release.txt
if grep -A8 "FATAL EXCEPTION" build-logs/logcat-release.txt | grep "$PACKAGE"; then
  echo "The release build crashed"
  exit 1
fi
find_on_screen "Rest now" > /dev/null || { echo "The rest screen did not open in the release build"; exit 1; }
echo "The release build runs, starts its picture check and lets an app rest"

echo "Force-stopping Sabr. Android switches Guard off with it, and Sabr has to say so when it is back"
adb shell am force-stop "$PACKAGE"
for _ in $(seq 30); do
  adb shell settings get secure enabled_accessibility_services | grep -q "$PACKAGE/" || break
  sleep 1
done
if adb shell settings get secure enabled_accessibility_services | grep "$PACKAGE/"; then
  echo "Android did not switch Guard off after a force-stop"
  exit 1
fi
adb shell monkey -p "$PACKAGE" -c android.intent.category.LAUNCHER 1
sleep 8
adb shell dumpsys notification --noredact > build-logs/release-notices.txt
grep "Sabr Guard was switched off" build-logs/release-notices.txt || { echo "Nobody was told that Guard is off"; exit 1; }
