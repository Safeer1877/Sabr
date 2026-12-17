#!/usr/bin/env bash
set -euo pipefail
JOB="$1"
OUT="$(mktemp -d)"
for path in build-logs build/reports core/build/reports core/build/test-results blocklist-compiler/build/reports \
  app/build/reports app/build/outputs/androidTest-results app/build/outputs/connected_android_test_additional_output \
  benchmark/build/outputs/connected_android_test_additional_output benchmark/build/outputs/androidTest-results; do
  if [ -d "$path" ]; then
    mkdir -p "$OUT/$path"
    cp -r "$path/." "$OUT/$path/"
  fi
done
if [ -d app/build/outputs/apk/release ]; then
  mkdir -p "$OUT/apk"
  cp app/build/outputs/apk/release/*.apk "$OUT/apk/" 2>/dev/null || true
fi
cat > "$OUT/RESULT.md" <<SUMMARY
job: $JOB
status: ${JOB_STATUS:-unknown}
commit: ${GITHUB_SHA:-unknown}
run: ${GITHUB_SERVER_URL:-}/${GITHUB_REPOSITORY:-}/actions/runs/${GITHUB_RUN_ID:-}
SUMMARY
cd "$OUT"
git init -q
git checkout -q -b "ci/$JOB"
git add -A
git -c user.name="sabr-ci" -c user.email="sabr-ci@users.noreply.github.com" commit -q -m "CI $JOB ${JOB_STATUS:-unknown} for ${GITHUB_SHA:-unknown}"
git push -q -f "https://x-access-token:${GITHUB_TOKEN}@github.com/${GITHUB_REPOSITORY}.git" "ci/$JOB"
