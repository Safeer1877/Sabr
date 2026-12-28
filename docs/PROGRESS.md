# Progress log

## 1.0.0, preview 12

Preview 11 with three corrections in Guard. The checks found the first two on slow emulators, on Android 13 ([run 52171689056](https://github.com/Safeer1877/Sabr/actions/runs/52171689056)) and Android 15 ([run 52182221432](https://github.com/Safeer1877/Sabr/actions/runs/52182221432)). Preview 11 was never released on GitHub.

**Fixed**
- "Hold the door" and resting apps: if a page or an app stayed open after the first try, Sabr pressed Home and then opened the reason. On a busy phone the key arrived last and covered it. Both now take the same way through Android, which keeps their order.
- "Hold the door": Sabr pressed Back and opened the reason a quarter of a second later. On a busy phone the key arrived in the reason and closed it. The reason now opens when Sabr sees that the page is gone.

In both cases the page was closed as asked, but nobody was told why.

- A force-stop ends Sabr before it can speak, and Android switches Guard off with it. The web filter could then start again without a word about Guard, until somebody opened the app. Sabr now writes down that Guard was on, and says at its next start that it is gone (invariant S3). Whoever never switched it on hears nothing.

**A failure that was not Sabr's**

A short video stayed open on Android 13 in three runs ([52189203924](https://github.com/Safeer1877/Sabr/actions/runs/52189203924), [52191379263](https://github.com/Safeer1877/Sabr/actions/runs/52191379263), [52198140810](https://github.com/Safeer1877/Sabr/actions/runs/52198140810)). The first explanation, that Guard looks too early at a new page, was wrong, and the extra looks made for it are out again: without them all 960 short videos of [four](https://github.com/Safeer1877/Sabr/actions/runs/52199766888) [measuring](https://github.com/Safeer1877/Sabr/actions/runs/52199769182) [runs](https://github.com/Safeer1877/Sabr/actions/runs/52199771474) [on slowed-down phones](https://github.com/Safeer1877/Sabr/actions/runs/52199773741) were closed.

Guard was switched off at that moment, by Android. The test tool force-stops Sabr before each test, and a phone that has just started takes the guard of a stopped app away up to 14 seconds late, when the test had already switched it on again. A stand-in that is switched on after its force-stop is taken away in the same way ([run 52205524989](https://github.com/Safeer1877/Sabr/actions/runs/52205524989)). The test now waits until Android is done.

**Checked**

[The complete run](https://github.com/Safeer1877/Sabr/actions/runs/52219996899) passed on Android 8, 9, 11, 13, 14, 15 and 16, with the attack and reboot tests, and with a force-stop of the release build after which Sabr said that Guard is off. The guard and screenshot tests passed 18 more times next to it ([1](https://github.com/Safeer1877/Sabr/actions/runs/52219998921), [2](https://github.com/Safeer1877/Sabr/actions/runs/52220001088), [3](https://github.com/Safeer1877/Sabr/actions/runs/52220003267)).

## 1.0.0, preview 11 (v40)

What the owner found with preview 10, what was decided, and what the walk through the app found: [V40.md](V40.md).

**Fixed**
- Choosing Post or Story a few times could crash Sabr.
- The ayah of Home, and other texts, were shared as text only. Every ayah and hadith is now a picture, with a look chosen by chance.
- The language is changed inside Sabr, at once, on Android and iPhone.
- iPhone was told what to filter from two threads at once when Screen Time access was given. That could crash Sabr, and an older, weaker wish could have arrived last.
- On a slow start Android showed an empty screen until the picture in 3D was ready.
- The last button of the page for sharing could lie under the phone's own buttons.
- Leaving Sabr waited until the 3D picture in progress was done. On a slow phone Android could take it for stuck and close it. It no longer waits, and pages show their number sooner.

**New**
- The light of the Qur'an is led by a thumb on a bar at the bottom of the phone. It walks from word to word, goes on alone while the thumb rests, and the page rises by itself.
- The tasbih has a page of its own, and the whole page counts.

**How it is tested now**
- Two tests use Sabr from beginning to end like a person does, on every Android version, with a picture of each step. A phone that hangs or dies during the tests now leaves a record of where it was.

Android 8, 9, 11, 13, 14 and 16 ([run 52152858914](https://github.com/Safeer1877/Sabr/actions/runs/52152858914), commit 119b8c7): every test on each of them, with the reboot, always-on, Private DNS and the release build on Android 14. On Android 15 two of the 52 tests were left, because the test library waited without end for a page that had closed. The test was corrected, and the whole walk then passed on all six phones ([run 52159702059](https://github.com/Safeer1877/Sabr/actions/runs/52159702059), the same app).

iPhone ([run 52162186271](https://github.com/Safeer1877/Sabr/actions/runs/52162186271), commit eed2ab4): the unit tests, the pages in English, Arabic and Urdu, on a small iPhone and an iPad, large letters, and the Release build for a real iPhone. It has not run on a real iPhone.

## 1.0.0, preview 10 (v31)

What was asked, decided and why: [V31.md](V31.md).

**Changed**
- Home shows the days one came by, the days in a row, the week, the words of today and one button. The status and the switch are gone from it.
- The welcome asks for no permission: what one hopes for (prayer, Qur'an, remembrance), a city for whoever wants to pray on time, and the first day.
- A gear in all five places leads to the settings, where protection comes first. Whoever opens it for the first time is led through it, and every permission is asked for there.
- Turning protection off stands at the end of that page. The hold and the wait are the same as before.
- The home screen widget shows the days and the next prayer, and nothing about protection.
- Android and iPhone alike.
- The words of today on Home are for every age and every eye. An ayah about unlawful desire could stand there before.

**Fixed**
- "Hold the door": on a busy phone its own step back could close the page that gives the reason.
- Android: on a slow phone the first screen could show its light without the word in it, and a change that came while a picture was being drawn could be missed.
- iPhone: a long button kept only its first words at large letter sizes, and the arches reached into the title of their page.

**Proven in CI** ([run 51875939354](https://github.com/Safeer1877/Sabr/actions/runs/51875939354), commit 6e69fdf): Android 8, 9, 11, 13, 15 and 16, the restart and always-on tests, and a walk through the shrunken release: the welcome, turning protection on from the settings, the picture check, and an app that rests at night. Not proven, because only a real phone can show it: how the new way feels, and updating over preview 9 with one's own data.

iPhone ([run 51876011183](https://github.com/Safeer1877/Sabr/actions/runs/51876011183), commit ab3bc01): the unit tests, the pages in English, Arabic and Urdu, on a small iPhone and an iPad in English, large letters, and the Release build for a real iPhone. A button whose words need two lines at large letter sizes now grows with them. It has not run on a real iPhone.

After preview 10, for the next one:
- The window behind every screen takes a change from any thread. A test on Android 15 once handed it one from a background thread, which phones do not do ([run 51903153083](https://github.com/Safeer1877/Sabr/actions/runs/51903153083)).

## 1.0.0, preview 9 (v30)

What was reviewed, decided and left out, and why: [V30.md](V30.md).

**Fixed**
- There was no way to take anything to a new phone, and days older than three years were dropped together with their totals.
- Guard could be switched off, or Sabr removed, on Android's own pages without a wait, and nobody was told.
- Choosing a need taught the feed nothing. "What is hard for me" counted notes from years ago.
- At large letter sizes words broke apart, and help for a hard moment on Heart could be pushed out of view.
- The morning adhkar ended at noon by the clock, although midday can be after one o'clock.

**New**
- Home has one button, and what it offers follows the hour, the day, and what the user takes up.
- Your years with Sabr: the days one came by, stations from the first day to ten years, a picture to share with only the number on it.
- A file for a new phone, locked with the user's own password. Android and iPhone open each other's.
- Android: "Hold the door", a time for each day for chosen apps, a notice when Guard was switched off.
- "Talk about it" under every ayah and hadith: an invitation for a group people already have.

**Proven in CI** ([run 51824261031](https://github.com/Safeer1877/Sabr/actions/runs/51824261031), commit 56d6f71): Android 8, 9, 11, 13, 15 and 16, and the restart and always-on tests. Not proven, because only a real phone can show it: "Hold the door" on Samsung's own settings pages, the daily limit inside the real social apps, and moving between two real phones.

## 1.0.0, preview 8 (v20)

What was decided and why: [V20.md](V20.md).

**Fixed**
- The word sabr stood behind the text of the last welcome page.
- Android refuses the Guard permission to an app installed from a file. Sabr now leads through the way out in three steps, and comes back to the right one.
- A Guard switch looked on without that permission, while Reels and TikTok stayed open. It now says that it is waiting, and leads to the permission.
- On Friday the beginning of Dhuhr was shown as if Jumu'ah were prayed then. Both are shown: when the time begins, and when the user's own mosque prays.
- A hadith with one very long sentence could run over the edge of its picture. Its letters now become smaller until it fits.
- The sign ﷺ came from whatever typeface the phone had, and could run into the lines around it. Sabr's own typeface now has it, from Amiri Quran.
- The places overwrote each other's room for the floating object, so it could hang at the wrong height after a swipe.

**New**
- Five places: Home, Prayer, Qur'an, Hadith, Heart. Guard and settings are inside Heart, which begins with "I'm struggling right now". The moment of the day leads on Home.
- One language of touch through the whole app, off, gentle or full.
- Prayer: the times of the user's own mosque, high latitudes, more methods, "Find me". Calculated times are compared with independent implementations for places all over the world.
- Qur'an: scroll or turn pages; words light up under the finger or by themselves, and the last one is the bookmark; a page counts only when its end was reached; thirty lanterns, a daily goal and the week on a page of their own.
- Hadith: choose one or several needs, then a feed of cards with living drawings; like, keep, share as a picture or as text; it learns on the phone, encrypted, visible and erasable; it rests after twelve cards; four calculated sounds without instruments, off until chosen.

**Proven in CI** ([run 51767816129](https://github.com/Safeer1877/Sabr/actions/runs/51767816129), commit 426b26c): Android 8, 9, 11, 13, 15 and 16, the restart and always-on tests, and a walk through the shrunken release with its picture check. Not proven, because only a real phone can show it: how the sounds and the touch feel, Guard inside the real social apps, "Find me", and sharing into other apps.

iPhone ([run 51787928496](https://github.com/Safeer1877/Sabr/actions/runs/51787928496), commit b2a3f49): the unit tests, that nothing is cut short for want of room, every page and the cards to share in English, Arabic and Urdu, every page on a small iPhone and a selection on an iPad mini in English, and the Release build for a real iPhone. It has not run on a real iPhone.

After preview 8, for the next one (Android in [run 51787895749](https://github.com/Safeer1877/Sabr/actions/runs/51787895749)):
- The feed for chosen needs opens at once. It read every hadith first, which kept the loading sign up for seconds on iPhone in Arabic and Urdu.
- iPhone: the first search is quicker, the feed and the search can no longer build the word index at the same moment, and the number of a hadith is written as 3298, not 3,298.

## 1.0.0, preview 7

**Fixed**
- In lists a long ayah was cut wherever the line ended, even within a word. It now ends only where the signs of the mushaf allow a pause, checked for all 6236 ayahs. A hadith or a translation is never broken off within a sentence.
- Arabic: two words of the diary were too literal.

**Proven in CI** ([run 51669629496](https://github.com/Safeer1877/Sabr/actions/runs/51669629496), commit 9c8f9d4): everything listed for preview 4, and that a file which cannot be read is never written over.

iPhone ([run 51682740146](https://github.com/Safeer1877/Sabr/actions/runs/51682740146), commit d40c35b): the unit tests, that no verse, meaning or hadith is cut short for want of room, every page in English, Arabic and Urdu, every page on a small iPhone in English, the five places and a few pages on an iPad in English, and the Release build for a real iPhone. It has not run on a real iPhone.

## 1.0.0, preview 6

**Fixed**
- The diary and the record of worship can no longer be lost when the phone does not hand over the key for a moment. Sabr took a file it could not read for an empty one, and the next change wrote over it. Now the changes wait, are added to what the file holds, and a file that stays closed is put aside, never written over.
- iPhone: what Sabr remembers is read when there is something to show, not while the phone may still be locked. A running countdown no longer starts again when iPhone corrects its clock.
- Android: a key that the phone refuses for a moment is asked for again, and no longer shown as tampering.
- On the smallest phones the object in the window no longer reaches into the row at the top.

**Proven in CI** ([run 51654711088](https://github.com/Safeer1877/Sabr/actions/runs/51654711088), commit d44eade): everything listed for preview 4, and that a file which cannot be read is never written over.

## 1.0.0, preview 5

**Fixed**
- In the Qur'an and the verses, a sign where to pause hung below a word of the line above and seemed to belong to it. The lines now have the height the typeface was drawn for. Every earlier preview with Qur'an text had this.
- The arches of the welcome stay below the lights of the steps, and one breathing word goes before the next comes.

**Proven in CI** ([run 51641125733](https://github.com/Safeer1877/Sabr/actions/runs/51641125733), commit cde5e56): everything listed for preview 4.

## 1.0.0, preview 4

**Added**
- The Qur'an: read by surah, part or page, with translations to download, recitation by ayah, bookmarks, and a record of the reading that the 3D book itself shows. Hadith from HadeethEnc, found by describing a problem.
- A daily moment, dhikr that remembers what was said and how often, and a diary in place of the journal.
- Reminders that people choose: silent, a soft sound or the adhan for each prayer, a notice before it, and three small daily ones that stay away when they are not needed or not answered.
- A welcome in five steps that sets Sabr up, and one page for each permission with a moving picture of what to tap.
- Any waiting time. Before turning off, Sabr asks what is happening and offers help that fits the answer.
- The picture check finds pictures by itself in any app and asks a second model when in doubt, see [IMAGE-SHIELD.md](IMAGE-SHIELD.md).

**Changed**
- Holding the switch on Home sends water over everything on the screen. Home fits without scrolling. The countdown moves out of the way of the text.
- The bar at the bottom has a fifth place and a low hill of light under the one the user is in.
- Erasing anything personal asks first.
- The iPhone app has everything above except the picture check, which iPhone does not allow. Its own limits are in [IOS.md](IOS.md).

**Fixed**
- Two pictures that touch were judged as one, so a harmless one could be covered with its explicit neighbour.
- On Android 11 to 13 the picture check kept looking at its own covers.

**Proven in CI** ([run 51621961438](https://github.com/Safeer1877/Sabr/actions/runs/51621961438), commit 4ff426f)
- All device tests on emulators with Android 8, 9, 11, 13, 14, 15 and 16, and the reboot, Always-on, Private DNS and release smoke tests.

**Not proven**
- The adhan and the reminders on a real phone, where the maker's battery rules may delay them.
- The sounds were checked by their spectrum and, for the adhan, by transcription. A person should listen.
- The picture finder in real apps. It was tried on drawn screens only.

## 1.0.0 (built, not released)

**Added**
- Guard, an optional accessibility service: closes Reels and Shorts, checks the browser's address, covers explicit pictures, rests chosen apps at prayer time and at night.
- Prayer times, qibla, Hijri date and reminders, all offline.
- Heart: a way back after a slip, morning and evening adhkar with sources, an encrypted journal.
- A trusted person's code. Without it, weakening Sabr takes 24 hours.
- Arabic and Urdu, four tabs, a home screen widget.
- A new look, the same on Android and iPhone: a window with a lit 3D number that floats in the middle, turns with the phone and answers the finger. Seven lights, from Fajr's indigo to a near-white pearl, three materials, and a choice to follow the sky through the day. The tabs stand on a horizon that rises under the finger.
- A star for every day. Turning focus off starts a new count but never takes a star away.
- iPhone: prayer times, qibla, reminders, Heart, the journal, Arabic and Urdu.
- "This is a mistake" on a covered page, and a choice of apps the picture check leaves alone. Both wait through the countdown.
- The key icon is explained at setup and in Settings, with one tap to where Sabr's own icon can be hidden.

**Fixed**
- The city search stayed empty for up to twenty seconds on a slow phone, because it first took 30,000 cities apart.
- The picture check had no limit on busy screens. It now takes at most about a fifth of the time, and a tenth on battery saver, a low battery or a hot phone.
- On a small phone the switch on Home was half hidden behind the tabs, and the countdown's clock was below the first view.
- On Android 8 shadows were cut off in squares.
- Hiding the lasting notice also hid the warnings, because they shared a channel.
- The block counter wrote to storage on every blocked lookup. It now writes in batches.
- With the phone's animations off, the hold on the off switch lasted no time, and the breathing circle looped without pause.
- On a slow phone, Guard closed its own rest screen by pressing Home a second time.
- Tab labels in apps drawn with Compose and similar toolkits could never match a short-video rule.
- Lookups cut short by the DNS server were passed on as they were. Sabr now asks again over TCP.

**Proven in CI** (first full pass: [run 51466142316](https://github.com/Safeer1877/Sabr/actions/runs/51466142316), commit fedb73c)
- 167 `core` tests, 27 blocklist tests and 74 app tests on the JVM.
- 34 device tests on emulators with Android 8, 9, 11, 13, 14, 15 and 16. Android 8 runs on a small screen with little memory ([run 51517665107](https://github.com/Safeer1877/Sabr/actions/runs/51517665107), commit 6b662d4).
- `GuardTest`: the real service, over a second app, closes short-video screens, found by view name and by selected tab, and leaves an ordinary one alone, covers a blocked page and keeps the address bar free, covers one picture and not the other, and rests an app at night. It leaves an app out of the picture check when asked, "This is a mistake" only opens the unlock page, and the model does not keep running on a screen that is still. The short-video rule and the picture scorer are stand-ins.
- `ImageClassifierTest`: the shipped model gives the reference scores on a device.
- `scripts/release-smoke-test.sh`: the shrunken build sets up, starts the picture model, and lets the real Chrome rest at night.
- The iPhone app builds and passes its tests with the new verse file.
- Reboot, Always-on and Private DNS results are unchanged from 0.1.3.

**Not proven**
- The Reels and Shorts rules on the real Instagram, YouTube, Facebook and Snapchat apps.
- How many explicit pictures the model catches, see [IMAGE-SHIELD.md](IMAGE-SHIELD.md).
- Any real phone and real battery use. The pace of the picture check is tested, its effect on a battery is not.
- Reboot, Always-on, Private DNS and the release build on Android versions other than 14.
- Apps that do their own lookups on Android 9, see [HANDOFF.md](HANDOFF.md).
- The iPhone app on a real iPhone.
- How smooth the window is on real phones. Emulators and simulators show what it draws, not how fast.
- Arabic and Urdu interface texts and the Urdu meanings of the short dhikr. A native speaker and a person of knowledge should read them.

**Next**
1. Try the preview build on real phones, with the real apps, and correct `assets/guard/short-video.txt`.
2. Review of the Arabic, the Urdu and the religious texts.
3. Sign and release with the owner's key.
4. Run the iPhone app on a real iPhone. It needs an Apple developer account and the Family Controls approval, see [IOS.md](IOS.md).

## Also in 1.0.0: public-suffix guard and "must never block" check
- Bug fixed (invariant L1): the adult list contained public suffixes such as `co.cz`, `tochigi.jp`, `in.net` and `dynu.net`. Because Sabr also blocks every name under a listed one, whole namespaces of ordinary sites were blocked.
- The compiler now pins the Public Suffix List by commit and SHA-256 in `blocklists/sources.txt` and refuses any entry that is a public suffix unless `blocklists/curated/public-suffix-decisions.txt` records `keep` or `drop` for that exact category and name. An undecided suffix fails the build and names it.
- Decisions: 10 open namespaces dropped from adult; `sex.hu`, `szex.hu`, `sex.pl` (registry-designated adult namespaces) and 3 single EC2 machine names kept; 12 tunnel and proxy namespaces kept in bypass (`ngrok.*`, `localtonet.com`, `tunnelmole.net`, `torproject.net`, `translate.goog`, one EC2 name).
- The guard runs before parent/child de-duplication, so the 79 individual sites the lists name under dropped suffixes are now blocked one by one (adult: 962,705 to 962,784 entries).
- Every build reads the compiled `.gcs` sets back as the app does and fails if any name in `blocklists/curated/must-never-block.txt` would be blocked, which also catches hash collisions for those names.
- Tests: 27 new `blocklist-compiler` unit tests (run by `:blocklist-compiler:build` in CI). Negative controls run locally against the real pinned lists: removing the `co.cz` decision fails the build; changing it to `keep` fails the must-never-block check.
- Not done yet (Step 3): the collision check against a large top-sites corpus and the two-tier allowlist.

## v0.1.3: threading and DNS reliability (commit eeaecb7)
Run: https://github.com/Safeer1877/Sabr/actions/runs/50004599037
- One session thread owns the tunnel; disk writes use commit() on one background writer; health checks are event-driven; the 1 s ticker only runs during a countdown.
- The tunnel is established first and the packet loop holds queries until the blocklist is loaded. The first attempt (load before establish) widened the boot window and the reboot test caught a blocked domain resolving; fixed in eeaecb7.
- 'Running' now requires Android to report Sabr's VPN network (VpnRouteWatcher), with a logged 10 s fallback.
- NXDOMAIN and NODATA carry an RFC 2308 SOA (TTL and MINIMUM 60 s).
- Extra filtering falls back to the network resolver on captive, unvalidated and IPv6-only/NAT64 networks (`UpstreamChoice`, unit-tested).
- Private DNS Strict (dns.google) measured in CI: Android applies it to the VPN network as well and marks it PrivateDnsBroken. Nothing resolves, including blocked domains. Safe, but websites break, so the warning card is correct guidance.
- Watch: the on-device lookup measurement varied from 73 to 202 µs per query in the debug build on CI, against a 250 µs threshold. Measure the release build before tightening or relying on it.

## v0.1.2: lockdown outage fixed and proven (commit 4e0ce45)
- Root cause of the Galaxy S23 Ultra outage: "Block connections without VPN" (lockdown) refuses all traffic not routed into the VPN. Sabr routes only DNS, so every website connection failed with EACCES while DNS kept working.
- Fix: setup recommends Always-on only; lockdown is detected (API 29+) and flagged; hardened mode no longer sets lockdown.
- Proof: `scripts/always-on-test.sh` reboots the emulator with Always-on, with and without lockdown, after a control run that validates the probes. Run: https://github.com/Safeer1877/Sabr/actions/runs/49997986101
- `hardcodedPlainDnsResolversAreFilteredInsteadOfBypassingSabr` failed once (a real answer from 8.8.8.8) before passing in every other run. The test now waits for Android to report the 8.8.8.8 route and prints the active routes on failure. Watch for recurrence: it would mean a start-up window where hard-coded DNS bypasses Sabr.

## Next (agreed sequence)
2. Threading: state signing and `commit()` on a single background writer; session work off the main thread; event-driven health checks.
3. Trust: curated and user allowlists, "must never block" CI check, release-build smoke test, fault injection, `pm clear` and Private DNS Strict tests.
4. Hardened mode: experimental flag, ADB block as a separate opt-in, crash-loop emergency exit in a `:recovery` process, Device Owner CI test.
5. DNS edge cases and distribution: SOA on NXDOMAIN, EDNS clamp and TCP/53, captive-portal and NAT64 handling, Play closed testing, F-Droid, iOS privacy manifest and shared test vectors.

Updated as work happens, so anyone, including a later work session, can see exactly where things stand.

## v0.1.0: done and proven in CI

Run: https://github.com/Safeer1877/Sabr/actions/runs/49972773499 (commit e4433bd)

| Check | Result |
|---|---|
| Detekt with ktlint formatting rules, zero issues allowed | Pass |
| Android Lint, warnings as errors | Pass |
| `core` unit tests | 68 / 68 pass |
| Instrumented tests on an Android 14 emulator | 24 / 24 pass |
| Reboot test: protection resumes by itself after a real reboot | Pass (the system shell then gets `unknown host pornhub.com`) |
| iOS: build, unit tests in the simulator, device build | Pass |
| Release APK: R8-shrunk, signed (v2 + v3) | 4.6 MB |

Measured:
- Blocklist: 962,705 adult and 15,253 bypass domains, 3.4 MB, memory-mapped (near-zero heap)
- Lookup: about 4 µs per query on a desktop JVM; 73–89 µs on the emulator's debug build (unoptimised, so a ceiling rather than a typical figure)

## CI results branches
- `ci/build`, `ci/emulator` and `ci/ios` hold the latest logs, test reports and screenshots for each job.
- `release-assets` holds the signed APK and its checksum. The Release workflow verifies the checksum, then publishes it when a `v*` tag is pushed.

## Next
1. Test on real phones, especially Xiaomi, Samsung and Oppo, for background survival.
2. Arabic and Urdu translations of the interface.
3. iOS: sign with the owner's Apple Developer account and request the Family Controls distribution entitlement (docs/IOS.md).
4. Optional full-tunnel mode to block sites visited by bare IP address.
5. On-device image classifier for browsers (research item; heavy on battery).
