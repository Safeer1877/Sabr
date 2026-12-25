#!/usr/bin/env bash
# Builds and tests the iPhone app on a macOS runner, and photographs every screen.
set -uo pipefail
mkdir -p build-logs/screenshots
PROJECT=ios/Sabr.xcodeproj
DERIVED=build/ios
PICTURES=/tmp/sabr-pictures
status=0

python3 scripts/ios-strings.py --check || status=1
xcodebuild -version | tee build-logs/xcode-version.txt

# The newest simulator whose name begins with $1.
simulator() {
  xcrun simctl list devices available -j | NAME="$1" python3 -c '
import json, os, sys
devices = json.load(sys.stdin)["devices"]
version = lambda runtime: [int(part) for part in runtime.split("iOS-")[-1].split("-")]
found = [d["udid"] for r, entries in sorted(((r, e) for r, e in devices.items() if ".iOS-" in r), key=lambda p: version(p[0]), reverse=True)
         for d in entries if d["name"].startswith(os.environ["NAME"])]
print(found[0] if found else "")
'
}

report() {
  grep -E "error:|warning: .*Sabr/|Test Case .*(passed|failed|skipped)|Executed [0-9]+ test|\*\* " "$1" | sort -u | tail -"${2:-60}"
}

# Takes picture $2 of device $1. On a busy runner simctl can hang for minutes, longer than the walk waits.
take() {
  local try
  for try in 1 2 3 4 5 6 7 8; do
    perl -e 'alarm shift; exec @ARGV' 25 xcrun simctl io "$1" screenshot "$2" > /dev/null 2>&1 && return
    echo "The camera was stuck or failed (try $try): $2"
  done
}

# Runs the picture walk on device $1 in language $2 and region $3; pictures get the prefix $4.
photograph() {
  local device=$1 language=$2 region=$3 prefix=$4 log="build-logs/ios-pictures-$4$2.txt"
  rm -rf "$PICTURES" && mkdir -p "$PICTURES"
  xcrun simctl bootstatus "$device" -b > /dev/null
  xcrun simctl status_bar "$device" override --time 9:41 --batteryState charged --batteryLevel 100 || true
  xcodebuild -project "$PROJECT" -scheme Sabr -destination "id=$device" -derivedDataPath "$DERIVED" CODE_SIGNING_ALLOWED=NO \
    -testLanguage "$language" -testRegion "$region" -only-testing:SabrTests/PictureTests test-without-building > "$log" 2>&1 &
  local walk=$!
  while kill -0 "$walk" 2> /dev/null; do
    for wanted in "$PICTURES"/*.wanted; do
      [ -e "$wanted" ] || continue
      local name
      name=$(basename "$wanted" .wanted)
      take "$device" "build-logs/screenshots/$prefix$name.png"
      rm "$wanted" && touch "$PICTURES/$name.done"
    done
    sleep 0.1
  done
  wait "$walk" || status=1
  report "$log" 15
  # The cards to share, which the walk paints itself.
  for painted in "$PICTURES"/*.png; do
    [ -e "$painted" ] && mv "$painted" "build-logs/screenshots/$prefix$(basename "$painted")"
  done
  rm -rf "$PICTURES"
}

SIMULATOR=$(simulator "iPhone")
SMALL=$(simulator "iPhone SE")
# The smallest iPad: a large one has so many pixels to paint without a graphics chip that the camera gives up.
PAD=$(simulator "iPad mini")
[ -n "$PAD" ] || PAD=$(simulator "iPad")
echo "Simulators: $SIMULATOR, small $SMALL, iPad $PAD"
if [ -z "$SMALL" ]; then
  SMALL=$(xcrun simctl create "Sabr small" "iPhone SE (3rd generation)")
fi

xcodebuild -project "$PROJECT" -scheme Sabr -destination "id=$SIMULATOR" -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO build-for-testing > build-logs/ios-build.txt 2>&1 || status=1
report build-logs/ios-build.txt 120
if [ "$status" -ne 0 ]; then
  exit 1
fi

rm -rf "$PICTURES"
xcodebuild -project "$PROJECT" -scheme Sabr -destination "id=$SIMULATOR" -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO test-without-building > build-logs/ios-test.txt 2>&1 || status=1
report build-logs/ios-test.txt 80

APP=$(find "$DERIVED/Build/Products" -path "*iphonesimulator/Sabr.app" -maxdepth 3 | head -1)
xcrun simctl boot "$SIMULATOR" 2> /dev/null || true
xcrun simctl bootstatus "$SIMULATOR" -b > /dev/null
xcrun simctl install "$SIMULATOR" "$APP"
xcrun simctl launch "$SIMULATOR" app.sabr.ios
sleep 8
xcrun simctl io "$SIMULATOR" screenshot build-logs/screenshots/first-launch.png || true
xcrun simctl terminate "$SIMULATOR" app.sabr.ios || true

# Before the pictures: they take longest, and on a slow day the runner's time may end during them.
xcodebuild -project "$PROJECT" -scheme Sabr -sdk iphoneos -configuration Release -derivedDataPath "$DERIVED" \
  CODE_SIGNING_ALLOWED=NO build > build-logs/ios-device-build.txt 2>&1 || status=1
report build-logs/ios-device-build.txt 30

photograph "$SIMULATOR" en US ""
photograph "$SIMULATOR" ar SA ""
photograph "$SIMULATOR" ur PK ""
photograph "$SMALL" en US "small-"
if [ -n "$PAD" ]; then photograph "$PAD" en US "pad-"; fi
# Half the size is plenty to judge a screen by, and keeps the results quick to fetch.
for picture in build-logs/screenshots/*.png; do
  sips -Z 1400 "$picture" > /dev/null
done

exit $status
