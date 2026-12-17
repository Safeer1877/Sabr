# Sabr 0.1.3: smoother and more reliable

## What's new
- **Smoother app.** Starting, stopping and repairing the filter, and saving settings, all happen in the background instead of on the screen's thread.
- **Protected from the first moment.** At start-up, Sabr captures DNS straight away and holds lookups until its blocklist is ready, so nothing slips through and no ordinary site is wrongly marked "not found".
- **Fewer repeated lookups.** Blocked answers now tell your phone to remember them for 60 seconds.
- **Hotel and café Wi-Fi.** With *Extra filtering* on, Sabr uses the network's own DNS until you've signed in to the Wi-Fi login page, then switches back by itself. The same applies on IPv6-only mobile networks. Sabr's own blocklists and SafeSearch stay on throughout.
- **More honest status.** Sabr only says it's running once Android confirms its filter is in place.

## Tested in CI on an Android 14 emulator
- 74 unit tests and 26 on-device tests pass.
- After a reboot, protection comes back by itself.
- With *Always-on VPN* on, websites load and blocked sites stay blocked.
- With *Block connections without VPN* on, every website fails. This is why Sabr asks you to leave it off.
- With *Private DNS* set to a provider, nothing gets around Sabr, but ordinary websites also stop loading. This is why Sabr warns you to turn it off.

Run: https://github.com/Safeer1877/Sabr/actions/runs/50004599037

## Verify
Signing certificate SHA-256 (unchanged):
`E0:7F:02:C3:72:17:CB:80:69:5D:7A:A7:D1:81:1F:89:6A:38:E0:64:5E:60:B6:6F:E5:8C:BE:40:09:73:91:8C`

APK SHA-256: `43b73a80b07e318b38240532c6a0afc8a06190bcc021977c5931cf7fbacd93f1`

Built by CI from commit eeaecb7, where every job passed.
