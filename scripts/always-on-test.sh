#!/usr/bin/env bash
set -euo pipefail
source "$(dirname "$0")/emulator-lib.sh"

command -v adb >/dev/null
adb shell 'command -v nc' >/dev/null || { echo "This emulator image has no nc for the web probe"; exit 1; }

set_always_on() {
  adb shell settings put secure always_on_vpn_app "$PACKAGE"
  adb shell settings put secure always_on_vpn_lockdown "$1"
  echo "Android settings: always_on_vpn_app=$(adb shell settings get secure always_on_vpn_app | tr -d '\r') always_on_vpn_lockdown=$(adb shell settings get secure always_on_vpn_lockdown | tr -d '\r')"
}

show_android_view() {
  echo "  What Android reports:"
  adb shell dumpsys connectivity | grep -i -E "lockdown|always.?on" | head -5 | sed 's/^/    /' || true
}

echo "== Control: Sabr running normally, no Always-on settings, to check the probes themselves work"
wait_for_service
wait_for_vpn_network
name_resolves example.com || { echo "PROBE INVALID: DNS probe fails without Always-on"; exit 1; }
web_page_loads || { echo "PROBE INVALID: web probe fails without Always-on, so it cannot judge lockdown"; exit 1; }
echo "CONTROL: probes work"

echo "== Scenario A: Always-on VPN on, Block connections without VPN off (what Sabr now recommends)"
set_always_on 0
reboot_and_wait
wait_for_service
wait_for_vpn_network
show_android_view
name_resolves example.com
web_page_loads
if name_resolves pornhub.com; then
  echo "A blocked domain resolved with Always-on"
  exit 1
fi
echo "RESULT A: Sabr started by Always-on, ordinary websites load, blocked domains do not resolve"

echo "== Scenario B: Always-on VPN on, Block connections without VPN on (what 0.1.0 recommended)"
set_always_on 1
reboot_and_wait
wait_for_service
wait_for_vpn_network
show_android_view
dns_alive=no
name_resolves example.com && dns_alive=yes
web_loads=no
web_page_loads && web_loads=yes
refused=no
web_connection_refused_by_android && refused=yes
echo "RESULT B: DNS through Sabr works: $dns_alive; ordinary website loads: $web_loads; Android refuses the connection (EACCES): $refused"

set_always_on 0
adb shell settings delete secure always_on_vpn_app >/dev/null

if [ "$dns_alive" = yes ] && [ "$web_loads" = no ] && [ "$refused" = yes ]; then
  echo "PROVEN: with lockdown on, DNS still goes through Sabr but Android refuses every website connection (EACCES)."
  echo "This is the Galaxy S23 Ultra outage. Sabr must not recommend lockdown while it filters DNS only."
else
  echo "NOT REPRODUCED: lockdown did not behave as the outage diagnosis predicts. Investigate before relying on it."
  exit 1
fi
