# Sabr

**Sabr helps you stay steadfast.** It quietly filters adult and explicit content across your phone, in every browser and app, so you can protect your gaze, your time and your heart.

> "O ye who believe! Seek help in steadfastness and prayer. Lo! Allah is with the steadfast." (Qur'an 2:153, Pickthall)

You choose to turn it on. Once you do, it stays on. Turning it off isn't instant: you wait through a calm countdown first. Most urges pass within minutes, and Sabr gives you those minutes.

## What it does

- **Filters the whole phone.** A local, on-device VPN checks every website name against about 980,000 known adult and filter-bypass domains.
- **Enforces SafeSearch** on Google (every country domain), Bing, DuckDuckGo, Yandex and YouTube Restricted Mode.
- **Blocks the usual workarounds:** encrypted DNS (DoH and DoT) providers, translation and archive proxies, Tor and public proxy sites. Apps that hard-code a public DNS server get filtered answers instead of getting around Sabr.
- **Patience by design.** Strengthening is instant; weakening waits through a countdown of 7 to 60 minutes. While you wait, Sabr shows a Qur'anic verse, a dhikr counter and your streak.
- **Fails closed.** If the blocklist is damaged or the settings are tampered with, Sabr blocks rather than allows.
- **Optional hardened mode** (Android Device Owner) for people who want an extra commitment.

## Private by design

- Works fully offline. Nothing you browse is sent anywhere by Sabr.
- No accounts, analytics, ads or crash reporting. The app contains no network libraries; the only sockets it opens forward your own DNS lookups to the resolver your phone would have used anyway.
- Settings are signed with a key that lives inside the Android Keystore and cannot be read out, even by Sabr.
- 100% open source under GPL-3.0, so anyone can check these promises.

## Install

Download the latest APK from [Releases](https://github.com/Safeer1877/sabr/releases), open it and allow installing from your browser or file manager. Android 8.0 or newer.

For the strongest protection, open Sabr after installing and follow its "Finish setup" steps: turn on **Always-on VPN** for Sabr, allow it to run in the background, and allow its notification. Leave **Block connections without VPN** off: Sabr only filters website names, so that setting would block every website.

## How it works

The full engineering plan, threat model and the reasoning behind every decision are in [docs/PLAN.md](docs/PLAN.md). Current status is in [docs/PROGRESS.md](docs/PROGRESS.md). Engineers continuing the work should start with [docs/HANDOFF.md](docs/HANDOFF.md).

```
core/                Pure Kotlin: DNS parsing, the compact blocklist, SafeSearch, countdown, signed state
blocklist-compiler/  Build-time tool: downloads pinned lists, verifies SHA-256, compiles them
app/                 Android app: VPN service, UI, Quick Settings tile, boot restart, hardened mode
blocklists/          Pinned upstream sources and Sabr's own curated lists
ios/                 iPhone and iPad app (Screen Time), see docs/IOS.md
```

## Build

```
./gradlew :core:test :app:assembleDebug
```

The first build downloads the pinned blocklists and verifies their hashes. Run `scripts/detekt.sh` for static analysis.

## Blocklist credits

- [HaGeZi DNS blocklists](https://github.com/hagezi/dns-blocklists): NSFW and DoH/VPN/TOR/Proxy bypass lists, GPL-3.0
- [The Block List Project](https://github.com/blocklistproject/Lists): porn list, Unlicense
- Qur'an text: [Tanzil](https://tanzil.net) via [quran-api](https://github.com/fawazahmed0/quran-api); English translation by Marmaduke Pickthall (1930, public domain)

## Honest limits

No filter is perfect. Sabr works on website names, so it cannot see inside apps you allow (for example images in a chat), and it cannot block a site visited by its bare IP address. On Android, anyone can switch a VPN off from system settings unless hardened mode is on; Sabr turns itself back on when that happens and tells you. You can always uninstall Sabr in normal mode, and a factory reset from the recovery menu is always possible.

## License

GPL-3.0. See [LICENSE](LICENSE).
