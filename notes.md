# Sabr 0.1.2: fixes "no internet" with Block connections without VPN

**Please update.** Earlier versions asked you to turn on *Block connections without VPN*. With Sabr that setting blocks every website, because Sabr only filters website names and Android then refuses all other connections. This caused the "Your internet access is blocked" problem.

## What changed
- Setup now asks for **Always-on VPN only** and tells you to leave *Block connections without VPN* off.
- If that setting is on, Sabr shows a warning and a button that takes you straight to it.
- The message after turning Sabr off now matches your actual settings.
- Lock Sabr (advanced) keeps Sabr always on without that setting.

## After updating
Open Sabr. If you see "A VPN setting is stopping websites from loading", tap **Open settings**, tap the gear next to Sabr, and turn off *Block connections without VPN*. Keep *Always-on VPN* on.

## How this was proven
CI reboots an Android 14 emulator with Always-on set, with and without that setting:
- Always-on only: Sabr starts by itself, websites load, blocked sites stay blocked.
- With *Block connections without VPN*: DNS still goes through Sabr, but Android refuses every website connection (permission denied), which is exactly the reported outage.

Run: https://github.com/Safeer1877/Sabr/actions/runs/49997986101

## Verify
Signing certificate SHA-256 (unchanged):
`E0:7F:02:C3:72:17:CB:80:69:5D:7A:A7:D1:81:1F:89:6A:38:E0:64:5E:60:B6:6F:E5:8C:BE:40:09:73:91:8C`

APK SHA-256: `b96b400beac89b5f1a0ac0c89eac57a0ba001f779413955840af9a8159a4de22`

Built by CI from commit 4e0ce45, where the build, lint, 68 unit tests, 26 emulator tests, the reboot test, the Always-on and lockdown test, and the iOS build all passed.
