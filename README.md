# Sabr

**Sabr helps you stay steadfast.** It filters explicit websites across your phone, can help inside your apps too, reminds you to pray, and stands with you in hard moments. It works offline, and it is free for the sake of Allah.

> "O ye who believe! Seek help in steadfastness and prayer. Lo! Allah is with the steadfast." (Qur'an 2:153, Pickthall)

You choose to turn it on. Once you do, it stays on. Turning it off isn't instant: you wait through a calm countdown first. Most urges pass within minutes, and Sabr gives you those minutes.

## What it does

- **It invites first.** The welcome asks what you hope for and needs no permission. Prayer, Qur'an, hadith and remembrance work right away. Protection waits in the settings until you want it, and asks for each permission there, with its reason.
- **Filters the whole phone.** A local, on-device VPN checks every website name against about 980,000 known adult and filter-bypass domains.
- **Enforces SafeSearch** on Google (every country domain), Bing, DuckDuckGo, Yandex and YouTube Restricted Mode.
- **Blocks the usual workarounds:** encrypted DNS (DoH and DoT) providers, translation and archive proxies, Tor and public proxy sites. Apps that hard-code a public DNS server get filtered answers instead of getting around Sabr.
- **Patience by design.** Strengthening is instant; weakening waits through a countdown of 7 to 60 minutes. While you wait, Sabr shows a Qur'anic verse, a dhikr counter and the days you have been protected.
- **Fails closed.** If the blocklist is damaged or the settings are tampered with, Sabr blocks rather than allows.
- **Sabr Guard, if you choose it.** Closes Reels and Shorts while the rest of the app keeps working, covers explicit pictures, checks the address in your browser, and lets the apps you pick rest at prayer time, at night, or after the time you give them for a day. If you ask it to, it also holds the pages of Android on which Sabr could be removed within seconds, until your countdown has passed. It uses Android's accessibility permission, decides everything on the phone and keeps nothing it sees.
- **Qur'an.** The whole Qur'an on the pages of the Madinah mushaf, with translations in more than seventy languages, thirteen reciters, words that light up as you read them, a record of every page you have read, and search by name, words or need.
- **Hadith.** About 2,300 hadiths graded authentic or good, with source, grade and explanation. Choose what you need today and read them as cards over living drawings, or ask in everyday words. Keep them, or share them as a picture. What the feed learns about you stays on your phone, and you can erase it.
- **Prayer.** Prayer times for about 31,800 cities, qibla, the Hijri date and reminders, without internet; your location only if you ask it to find your city.
- **Heart.** A calm screen for hard moments, a way back after a slip, morning and evening adhkar with their sources, and a private encrypted journal.
- **It is discreet.** Home shows the days you have come by and one good thing for now, and nothing about protection, because a phone is often seen by others.
- **It follows your day.** Home offers one thing at a time: the prayer that has begun, the morning adhkar, Al-Kahf on Friday, the pages you still wanted to read. It learns from what you take up, on your phone only.
- **Yours for life.** Your years with Sabr are counted and never taken back. An encrypted file, opened only by your password, takes everything to a new phone, also between Android and iPhone.
- **Someone you trust.** A friend can hold a code that is needed before Sabr can be weakened. Without it, the change waits 24 hours, so nobody is ever locked in.
- **A window you want to look at.** Your day floats in the middle of the screen as a lit 3D number that turns with the phone. Choose one of seven lights, or let it follow the sky from Fajr to Isha. Every day adds a star, and no star is ever taken away.
- **English, Arabic and Urdu**, on Android and iPhone.
- **Optional hardened mode** (Android Device Owner) for people who want an extra commitment.

## Private by design

- Works offline. Nothing you browse is sent anywhere by Sabr. It goes online only when you ask for a file: another translation of the Qur'an (from quranenc.com) or a recitation (from everyayah.com). Afterwards that works offline too.
- Guard reads the open app and its pictures in memory only. It never saves, logs or sends them.
- No accounts, analytics, ads or crash reporting. The app contains no network libraries; the only connections it opens forward your own DNS lookups to the resolver your phone would have used anyway, and fetch the files above when you tap for them.
- Settings are signed with a key that lives inside the Android Keystore and cannot be read out, even by Sabr.
- 100% open source under GPL-3.0, so anyone can check these promises.

## Install

Download the latest APK from [Releases](https://github.com/Safeer1877/sabr/releases), open it and allow installing from your browser or file manager. Android 8.0 or newer.

For the strongest protection, open Sabr after installing and follow its "Finish setup" steps: turn on **Always-on VPN** for Sabr, allow it to run in the background, and allow its notification. Leave **Block connections without VPN** off: Sabr only filters website names, so that setting would block every website.

## How it works

The full engineering plan, threat model and the reasoning behind every decision are in [docs/PLAN.md](docs/PLAN.md). Current status is in [docs/PROGRESS.md](docs/PROGRESS.md). Engineers continuing the work should start with [docs/HANDOFF.md](docs/HANDOFF.md).

```
core/                Pure Kotlin: DNS parsing, the compact blocklist, SafeSearch, countdown, signed state, guard rules, prayer times
blocklist-compiler/  Build-time tool: downloads pinned lists, verifies SHA-256, compiles them
app/                 Android app: VPN service, Guard, prayer, journal, widget, UI, boot restart, hardened mode
blocklists/          Pinned upstream sources and Sabr's own curated lists
tools/image-model/   Rebuilds and measures the picture model
ios/                 iPhone and iPad app (Screen Time), see docs/IOS.md
```

## Build

```
./gradlew :core:test :app:assembleDebug
```

The first build downloads the pinned blocklists and verifies their hashes. Run `scripts/detekt.sh` for static analysis.

## Credits

- [HaGeZi DNS blocklists](https://github.com/hagezi/dns-blocklists): NSFW and DoH/VPN/TOR/Proxy bypass lists, GPL-3.0
- [The Block List Project](https://github.com/blocklistproject/Lists): porn list, Unlicense
- Qur'an text: [Tanzil](https://tanzil.net) via [quran-api](https://github.com/fawazahmed0/quran-api); English translation by Marmaduke Pickthall (1930, public domain), Urdu by Fateh Muhammad Jalandhry
- Adhkar: [Seen-Arabic](https://github.com/Seen-Arabic/Morning-And-Evening-Adhkar-DB), MIT
- Prayer times: [adhan-java](https://github.com/batoulapps/adhan-java) and [adhan-swift](https://github.com/batoulapps/adhan-swift), MIT
- Compass correction on iPhone: [World Magnetic Model 2025](https://www.ncei.noaa.gov/products/world-magnetic-model), public domain
- Cities: [GeoNames](https://www.geonames.org), CC BY 4.0
- Picture check: [image-safety-classifier-xs](https://huggingface.co/OwenElliott/image-safety-classifier-xs), MIT, and [nsfw-image-detection-384](https://huggingface.co/Marqo/nsfw-image-detection-384), Apache-2.0, see [docs/IMAGE-SHIELD.md](docs/IMAGE-SHIELD.md)

The full notices are in the app under Settings, Credits and licences.

## Honest limits

No filter is perfect. The website filter works on website names, so it cannot see inside apps, and it cannot block a site visited by its bare IP address. Guard helps inside apps, with limits of its own:

- The picture check misses some explicit pictures and covers some innocent ones. A picture can show for a moment before it is covered. It needs Android 11.
- Closing Reels and Shorts depends on how those apps are built today. An app update can break it until Sabr is updated.
- Guard cannot see apps that forbid screenshots, or anything in a work profile, Secure Folder or Private Space.
- Guard can be switched off in Android's accessibility settings. Sabr then says so, and can ask for the countdown first if you turn on "Hold the door". Safe mode always gets around that, so nobody is trapped.
- A video opened inside Facebook's own feed is not recognised as a Reel. The time for a day covers it.
- Prayer times are calculated and can differ from your mosque by a few minutes. You can adjust each one.

On Android, anyone can switch a VPN off from system settings unless hardened mode is on; Sabr turns itself back on when that happens and tells you. You can always uninstall Sabr in normal mode, and a factory reset from the recovery menu is always possible.

## License

GPL-3.0. See [LICENSE](LICENSE).
