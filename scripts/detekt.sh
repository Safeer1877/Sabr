#!/usr/bin/env bash
set -euo pipefail
DETEKT_VERSION=1.23.8
CLI_SHA256=2ce2ff952e150baf28a29cda70a363b0340b3e81a55f43e51ec5edffc3d066c1
FORMATTING_SHA256=a18a3f680d232ad746ccec3d5a251776ce39131b395c455b92e1bb0a9e8fb6ba
TOOLS_DIR="${DETEKT_TOOLS_DIR:-$HOME/.cache/sabr-detekt}"
mkdir -p "$TOOLS_DIR"
fetch() {
  local name="$1" url="$2" sha="$3"
  [ -f "$TOOLS_DIR/$name" ] || curl -fsSL -o "$TOOLS_DIR/$name" "$url"
  echo "$sha  $TOOLS_DIR/$name" | sha256sum --check --quiet
}
fetch detekt-cli.jar "https://github.com/detekt/detekt/releases/download/v$DETEKT_VERSION/detekt-cli-$DETEKT_VERSION-all.jar" "$CLI_SHA256"
fetch detekt-formatting.jar "https://github.com/detekt/detekt/releases/download/v$DETEKT_VERSION/detekt-formatting-$DETEKT_VERSION.jar" "$FORMATTING_SHA256"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
java -jar "$TOOLS_DIR/detekt-cli.jar" \
  --config "$ROOT/config/detekt/detekt.yml" \
  --build-upon-default-config \
  --plugins "$TOOLS_DIR/detekt-formatting.jar" \
  --input "${DETEKT_INPUT:-$ROOT/core/src,$ROOT/blocklist-compiler/src,$ROOT/app/src,$ROOT/benchmark/src}" \
  --report "txt:$ROOT/build/reports/detekt.txt" \
  "$@"
