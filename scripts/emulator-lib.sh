#!/usr/bin/env bash
PACKAGE=app.sabr
SERVICE="$PACKAGE/.vpn.SabrVpnService"

reboot_and_wait() {
  echo "Rebooting the emulator gracefully"
  adb shell svc power reboot test 2>/dev/null || true
  sleep 10
  for attempt in $(seq 1 120); do
    adb wait-for-device 2>/dev/null || true
    if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
      echo "Emulator booted again"
      return 0
    fi
    sleep 2
  done
  echo "Emulator did not finish booting"
  return 1
}

wait_for_service() {
  for attempt in $(seq 1 60); do
    if adb shell dumpsys activity services "$SERVICE" | grep -q "ServiceRecord"; then
      echo "Sabr's VPN service is running (attempt $attempt)"
      return 0
    fi
    sleep 2
  done
  echo "Sabr's VPN service is not running"
  return 1
}

wait_for_vpn_network() {
  for attempt in $(seq 1 60); do
    if adb shell dumpsys connectivity | grep -q "sessionId=Sabr focus"; then
      echo "Android reports Sabr's VPN network (attempt $attempt)"
      return 0
    fi
    sleep 1
  done
  echo "Android does not report Sabr's VPN network"
  return 1
}

web_connection_refused_by_android() {
  local reply
  reply=$( (adb shell 'nc -w 10 example.com 80 < /dev/null' 2>&1 || true) | head -1 | tr -d '\r')
  echo "  connection probe (example.com:80): ${reply:-connected}"
  [[ "$reply" == *"Permission denied"* ]]
}

web_page_loads() {
  local reply
  reply=$( (adb shell '(printf "HEAD / HTTP/1.0\r\nHost: example.com\r\n\r\n"; sleep 6) | nc -w 10 example.com 80' 2>&1 || true) | head -1 | tr -d '\r')
  echo "  web probe (example.com:80): ${reply:-no reply}"
  [[ "$reply" == HTTP/* ]]
}

name_resolves() {
  local reply
  reply=$( (adb shell "ping -c 1 -W 2 $1" 2>&1 || true) | head -1 | tr -d '\r')
  echo "  DNS probe ($1): $reply"
  [[ -n "$reply" && "$reply" != *"unknown host"* && "$reply" != *"bad address"* ]]
}
