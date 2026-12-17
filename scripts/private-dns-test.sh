#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/emulator-lib.sh"

restore() {
  adb shell settings put global private_dns_mode opportunistic >/dev/null 2>&1 || true
  adb shell settings delete global private_dns_specifier >/dev/null 2>&1 || true
}
trap restore EXIT

echo "== Private DNS Strict mode with a provider (dns.google) while Sabr is running"
wait_for_service
wait_for_vpn_network
adb shell settings put global private_dns_specifier dns.google
adb shell settings put global private_dns_mode hostname
echo "Android settings: private_dns_mode=$(adb shell settings get global private_dns_mode | tr -d '\r') private_dns_specifier=$(adb shell settings get global private_dns_specifier | tr -d '\r')"
sleep 20
echo "  What Android reports:"
adb shell dumpsys connectivity | grep -i -E "private ?dns|PrivateDns" | head -8 | sed 's/^/    /' || true

blocked_resolves=no
name_resolves pornhub.com && blocked_resolves=yes
ordinary_resolves=no
name_resolves example.com && ordinary_resolves=yes
web_loads=no
web_page_loads && web_loads=yes
echo "RESULT C: blocked domain resolves: $blocked_resolves; ordinary domain resolves: $ordinary_resolves; ordinary website loads: $web_loads"

if [ "$blocked_resolves" = yes ]; then
  echo "UNSAFE: Private DNS Strict mode lets a blocked domain resolve around Sabr"
  exit 1
fi
if [ "$web_loads" = yes ]; then
  echo "SAFE AND WORKING: blocked domains stay blocked and ordinary websites still load"
else
  echo "SAFE BUT BROKEN: nothing gets around Sabr, but ordinary websites stop loading. Sabr's warning card is the right guidance."
fi
