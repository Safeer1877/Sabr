# Sabr for iPhone and iPad

## How it protects

iOS does not let an ordinary app filter other apps' traffic the way Android's local VPN does. Sabr uses the Apple-approved route instead:

| Layer | API | What it does |
|---|---|---|
| Adult website filter | `ManagedSettings` `webContent.blockedByFilter = .auto(...)` | Apple's own on-device classifier blocks adult websites in Safari and in every app that shows web pages. Sabr adds proxy, archive and Tor sites on top. |
| App-removal lock (optional) | `ManagedSettings` `application.denyAppRemoval` | No app, including Sabr, can be deleted until the lock is turned off through the countdown. |
| Second shield (optional) | `NEDNSSettingsManager` (DNS-over-HTTPS) | Sends DNS to CleanBrowsing's family filter, which blocks more adult domains and enforces SafeSearch on Google, Bing and YouTube. |
| Patience | Same countdown as Android | At least 7 minutes, monotonic clock, resets on reboot or when the app leaves the screen. |
| Integrity | HMAC-SHA256 with a key in the Keychain (this device only) | Edited settings fail verification and are treated as fully protected. |

Everything else in the app is the same as on Android: the floating number and its seven lights, the five places on the horizon, the welcome that asks for no permission, protection inside the settings, the Qur'an whose words light up as they are read, with translations and recitation, the thirty lanterns, a Home button that follows the day, the years with Sabr, a file for a new phone that Android and iPhone read from each other, hadiths by need as a feed of cards to like, keep and share, prayer times and the times of the user's own mosque, qibla, reminders, the adhkar, the dhikr record, the diary, and Arabic and Urdu.

What the user writes, reads and counts, and what the feed has learned, is encrypted with a key that stays in the Keychain of that phone, and it is left out of backups. The diary can also be locked with Face ID, Touch ID or the phone's code.

The app goes online only for what the user taps: a translation from quranenc.com or a recitation from everyayah.com, both through `Books/Web.swift`. With the second shield on, iPhone itself sends DNS to CleanBrowsing.

"Find me" asks iPhone once, roughly, where the phone is, and only to pick the nearest city from the list in the app. The place itself is neither kept nor sent.

If iPhone takes Sabr's Screen Time access away, Home says that something in the settings needs the user. The page of protection says what it is, its light goes out, and a button there asks for access again.

## How it is put together

```
ios/Sabr/
  Core/              Protection, countdown, prayer, Qur'an, hadith, dhikr, diary and reminders. No views.
  Window/            The Metal window: sky, light, stars and solid shapes, and how they move
  Design/            Colours, type, controls and rows
  App/               The five places, the horizon bar, pages, what is remembered
  Books/             Reading the books in the app, and the files the user downloads
  Feed/              The hadith feed: its cards, their living drawings, pictures to share, and the soft sounds
  Pages/             One file for each place and page
ios/SabrTests/       Unit tests, and PictureTests, which walks through every screen for scripts/ios-ci.sh
```

- The Qur'an, hadiths, shapes, cities, verses, credits and typefaces are the Android app's own files, listed in `project.yml`.
- Texts come from Android's `strings.xml` files and from `ios/strings.tsv`, which holds what only iPhone says. After a change to either, run `python3 scripts/ios-strings.py` and commit the three `Localizable.strings` files. CI fails if they are out of date.
- Prayer times come from adhan-swift. The tests compare them with the times the Android app gives for Makkah, Lahore and London through a year.

## What you need

1. A Mac with Xcode 15 or newer.
2. An Apple Developer Program membership ($99 a year): https://developer.apple.com/programs/
3. Apple's approval for the **Family Controls** entitlement for distribution. Request it here, describing Sabr as a self-control content filter the user turns on for themselves: https://developer.apple.com/contact/request/family-controls-distribution
   You can build and run on your own iPhone with a development profile before approval arrives. Approval is needed for TestFlight and the App Store.

## Build and run on your iPhone

```
brew install xcodegen
cd ios
xcodegen generate
open Sabr.xcodeproj
```

In Xcode:
1. Select the **Sabr** target, then **Signing & Capabilities**.
2. Choose your team. If `app.sabr.ios` is taken, change the bundle identifier to one you own (for example `com.yourname.sabr`).
3. Check that **Family Controls** and **Network Extensions → DNS Settings** appear under capabilities. They come from `Sabr/Sabr.entitlements`.
4. Connect your iPhone, choose it as the run destination and press Run.
5. On the iPhone, open Sabr, follow the welcome, tap the gear, then **Protection**, and at the end **I understand, turn it on**. Allow Screen Time access when iOS asks.

To test the filter, open Safari and try an adult website: Apple's filter page should appear.

## Release

1. In Xcode choose **Product → Archive**, then **Distribute App → App Store Connect**.
2. In App Store Connect, add a TestFlight build for your own testing first.
3. For App Store review, explain in the notes that the user turns Sabr on for themselves, that it uses the Screen Time API to enable Apple's adult content filter, and that it collects no data.

## Honest limits on iOS

- A user can remove Sabr's Screen Time access in Settings, or turn off the DNS profile, without the countdown. iOS gives apps no way to prevent this. With the app-removal lock on, Sabr itself cannot be deleted.
- Apple's filter is a classifier, not Sabr's 960,000-domain list, so results differ from Android.
- Apps that show images without web pages (for example chat apps) cannot be filtered.
- iPhone does not let Sabr look inside other apps. It cannot hide Reels and Shorts, let chosen apps rest, or blur pictures in social apps, as Sabr does on Android.
- Apple lets no app watch the settings, so there is no "Hold the door" on iPhone. A time for each day would need an extension of its own (`DeviceActivityMonitor`) with its own approval from Apple, and can only be tried on a real iPhone. It is not built.
- Single websites cannot be unlocked.
- A notification may only sound for half a minute, so only the beginning of the adhan is heard.
- iPhone keeps at most 64 planned notifications, which is several days of reminders. They are planned anew every time Sabr is opened.
