#!/usr/bin/env bash
set -uo pipefail
mkdir -p build-logs
PROJECT=ios/Sabr.xcodeproj
DERIVED=build/ios
xcodebuild -version | tee build-logs/xcode-version.txt
SIMULATOR=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
devices = json.load(sys.stdin)["devices"]
print(next(d["udid"] for runtime, entries in sorted(devices.items(), reverse=True) if "iOS" in runtime for d in entries if d["name"].startswith("iPhone")))
')
echo "Simulator: $SIMULATOR"
status=0

xcodebuild -project "$PROJECT" -scheme Sabr -destination "id=$SIMULATOR" -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO test > build-logs/ios-test.txt 2>&1 || status=1
grep -E "error:|warning: .*Sabr/|Test Case .*(passed|failed)|Executed [0-9]+ test|\*\* (TEST|BUILD) " build-logs/ios-test.txt | tail -60

APP=$(find "$DERIVED/Build/Products" -path "*iphonesimulator/Sabr.app" -maxdepth 3 | head -1)
if [ -n "$APP" ]; then
  xcrun simctl boot "$SIMULATOR" 2>/dev/null || true
  xcrun simctl bootstatus "$SIMULATOR" -b
  xcrun simctl install "$SIMULATOR" "$APP"
  xcrun simctl launch "$SIMULATOR" app.sabr.ios
  sleep 8
  mkdir -p build-logs/screenshots
  xcrun simctl io "$SIMULATOR" screenshot build-logs/screenshots/ios-onboarding.png || true
fi

xcodebuild -project "$PROJECT" -scheme Sabr -sdk iphoneos -configuration Release -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO build > build-logs/ios-device-build.txt 2>&1 || status=1
grep -E "error:|\*\* BUILD " build-logs/ios-device-build.txt | tail -30
exit $status
