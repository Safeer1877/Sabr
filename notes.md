# Sabr 0.1.1: easier setup and self-healing

Thanks to the first real-phone test on a Galaxy S23 Ultra.

## What's new
- **Guided setup in plain language.** A "Finish setup" card walks you through each step with one button that opens the right screen. Technical warnings only appear when something actually needs your attention.
- **Self-healing filter.** If the filter hits an error, it rebuilds itself within seconds instead of leaving your internet blocked.
- **Restart protection button** on the home screen whenever the filter isn't running.
- **Notification when Sabr turns itself back on** after being switched off in system settings, so you can set it to stay on again.
- **Diagnostics** (in About): a private log of when protection starts and stops. It never includes websites. Copy it to report a problem.

## Update
Download **Sabr-0.1.1.apk** below and open it. It installs over 0.1.0 and keeps your settings and streak.

## Verify
Signing certificate SHA-256 (same as 0.1.0):
`E0:7F:02:C3:72:17:CB:80:69:5D:7A:A7:D1:81:1F:89:6A:38:E0:64:5E:60:B6:6F:E5:8C:BE:40:09:73:91:8C`

APK SHA-256: `0b01b931db696f8dbae720d3b7832dfa7d79d31f9149d733c55839e9a4867cdc`

Built by CI from commit 498157e, where the build, lint, 68 unit tests, 26 emulator tests, the reboot test and the iOS build all passed.
