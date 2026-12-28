# Sabr: engineering handoff

You are taking over Sabr from the engineer who designed and built everything up to v0.1.3. Read this document fully before touching code. It is written by that engineer, who also acted as the project's technical supervisor. Treat it as your brief, your operating manual and your first assignment.

---

## 1. Mission

Sabr ("patience", "steadfastness") is an opt-in, offline, open-source filter for explicit content. People turn it on for themselves, often in their weakest moments. The goal is to make it **the best app of its kind in the world for Muslims, and genuinely good for anyone of any faith or none**, who wants help guarding their gaze, time and heart.

Three things make Sabr different, and you must protect all three:
1. **Patience by design.** Strengthening protection is instant; weakening it waits through a calm countdown (7–60 minutes) with a Qur'anic verse, a dhikr counter and the user's streak. Most urges pass within minutes, and Sabr gives people those minutes.
2. **Private by design.** Offline, no accounts, no analytics, no ads, no browsing history, GPL-3.0. Anyone can verify every promise in the code.
3. **Honest.** It never overclaims what it blocks, never traps the user, and tells them plainly what it cannot do.

**The owner** (GitHub `Safeer1877`) is building this as sadaqah for the ummah. He is **not a developer**. Talk to him in plain, warm, non-technical language, explain trade-offs simply, never hide problems, and never claim something works unless a test proved it. A separate supervising engineer sometimes sends technical reviews through the owner. Answer those with exact file paths and honest gaps.

**Users are non-technical.** Every screen must be understandable by someone who has never heard of DNS or VPNs. If a feature needs a settings change, the app must take the user to the exact screen with one tap and say exactly what to switch.

---

## 2. Invariants you must never violate

Check every change against these. If a change weakens one, stop and tell the owner.

| # | Invariant | Meaning |
|---|---|---|
| S1 | **Fail closed on filter failure** | A missing, corrupt or unloaded blocklist must never let a query through unfiltered. (Today: the packet loop holds queries until the list loads; an `Unavailable` list blocks everything.) |
| S2 | **Weakening always waits** | No path may weaken protection without a completed countdown on a monotonic clock in the same boot. Settings are signed; anything unverifiable is treated as fully protected. |
| S3 | **No silent unfiltered state that the user can't see** | If protection isn't running, the app must say so and offer a one-tap restart. |
| L1 | **Liveness: never break the internet** | Sabr must never block ordinary websites as a side effect. (The v0.1.0 lockdown outage broke this. See §5.) |
| N1 | **Never trap the user** | Normal mode: uninstall always works. Hardened mode: the countdown exit must always be reachable, and a recovery-mode factory reset can never be blocked. |
| P1 | **Privacy** | No network calls except forwarding the user's own DNS and, since preview 4, files the user asks for by tapping: a translation (`quranenc.com`) or a recitation (`everyayah.com`). Only `content/Web.kt` may open such a connection. It asks only those two hosts, over HTTPS, and sends nothing about the user. Nothing is ever fetched or sent by itself. No logs, lists or tests that record which sites a user visited or tried to visit. A local list of adult domains the user tried is a relapse trigger as well as a privacy leak. Diagnostics record event types only. |
| H1 | **Honesty** | Release notes, README and in-app text claim only what CI proved. |

---

## 3. Current state

### Version 1.0.0 (built, not released)

Everything in "v0.1.3" below still holds. Added on top, see [PROGRESS.md](PROGRESS.md) for what is proven:

```
core/
  guard/             GuardSettings, ShortVideoRules, WebAddress, SearchTerms, ShieldPolicy, PictureFinder, RegionPlanner, Alertness, Lingering, CheckPace, PauseSchedule, Door (Android's pages about Sabr), DayUse (time for a day)
  reminder/          ReminderPlan and Courtesy: which reminder is due, and when to stay quiet
  prayer/            PrayerSettings, PrayerCalculator (adhan-java), CityDirectory, HijriDate
  journey/           The private journal's model
  practice/          Dhikr, pages read, the word where the reader stopped, what was kept; NextStep and Habits (the one button of Home), Story (the years)
  move/              Luggage (what goes to a new phone, as text) and MoveFile (the lock around it)
  quran/, hadith/    The texts, search, allowed pauses (Beginning), the light along the words (ReadingTrail), the thirty parts (QuranWay)
  feed/              HadithFeed (what comes next), HadithTaste (what was learned), DailyCards (the moment of the day)
  touch/             Feelings: what everything feels like, for both apps
  protection/        AllyLock (PBKDF2 code of a trusted person), 24-hour wait without it
app/
  guard/             SabrGuardService (accessibility) -> GuardEngine -> ShortVideoGuard, PageGuard, DoorGuard, RestGuard, ImageShield (PhoneStrain), PauseController
  prayer/            PrayerStore
  reminder/          ReminderScheduler (exact alarms, no location), ReminderNotifier (channels, chime, adhan)
  journey/           JourneyStore (AES-GCM, key in AndroidKeyStore)
  move/              Mover: writes and opens the file for a new phone where the user puts it
  content/           The books: verses, translations, hadiths, adhkar and their sources, from assets
  recitation/, sound/ The reciter (files the user tapped for), and the quiet sounds under the feed
  widget/            Home screen widget
  ui/window/         The window behind every screen: sky, light, 3D shapes, stars (OpenGL ES 3)
  ui/design/         Controls and motion, all drawn from the light's own colours
  ui/reading/        Qur'an and hadith pages; ReadingLight and LitAyahs are the words that light up
  ui/feed/           The feed: LivingScene (drawings by code), FeedCardView, PicturePainter (pictures to share)
  ui/screens/        The five places (Places, Horizon) and the pages one step further in
scripts/signs/       Draws the signs of the needs (assets/hadith/signs.tsv)
scripts/sounds/      Calculates the quiet sounds (res/raw/bed_*.ogg)
scripts/window/      Builds assets/window/shapes.bin (numbers, arch, moon, beads, needle, the word)
tools/image-model/   Rebuilds and measures the picture model, see IMAGE-SHIELD.md
```

Rules for this part:
- **Guard keeps nothing.** Screen text and pictures live in memory for one check. Never log an address, a text or an app name.
- **Guard never holds anyone.** A resting app sends the user Home. Calls, messages, alarms, settings and Sabr itself can never be chosen to rest.
- **The picture check follows the phone.** `CheckPace` makes it rest after each check in proportion to the check's cost, and longer when `PhoneStrain` says the phone is saving, low or hot. Never start a check around it.
- **Leaving an app out of the picture check is a weakening**, and it waits. The "This is a mistake" button only fills in the unlock page. It never unlocks.
- **A reminder is always chosen, never pushed.** Everything is off until the user turns it on, a silent phone stays silent, and `Courtesy` keeps the daily ones away when they are not needed or not answered. Do not add one that comes unasked.
- **A new settings field needs a new state format** in `SignedStateCodec`, a decoder for the old one and a test with the old text. The current one is `sabr-state-5`.
- **Opening a file from another phone only adds.** Protection becomes the stronger of the two and nothing on this phone is lost (`strengthen`, `joined`). Opening it twice is the same as once. A field that is added to `Luggage` is added on both phones, and `core/src/test/resources/move/preview-9.sabr` must always open.
- **The door holds only pages about Sabr**, and only while its switch is on. The switch goes off through the countdown, the words are in `assets/guard/door.txt`, and safe mode always gets around it (N1). Google Play does not allow this use of the accessibility permission: leave the switch out of a build for Play, or ask Google first.
- **Time for a day follows the phone's date.** Changing the date gives the time of a new day. Known, and not claimed otherwise.
- **Android 9 and Sabr's network.** Lookups through Android are filtered there, but `activeNetwork` still names Wi-Fi, because Sabr does not carry all traffic. An app that reads that network's DNS servers and asks them itself, as a browser with its own resolver may, is not filtered. "Check my browser" covers this. Do not fix it by sending all traffic through Sabr (L1).
- **Look at the small phone too.** On a short screen (`isShortScreen`) the button on Home and the countdown's clock must be seen without scrolling.
- **Tests only strengthen settings.** There is no way around the countdown in the code, not even for tests.
- **Never use an explicit picture in a test.** `GuardTest` uses a stand-in scorer that calls red stripes explicit.
- **The window is one picture behind the app, not a view per screen.** Screens say what it should show through `Scene`; they never draw 3D themselves. When nothing moves it draws nothing, and on battery saver the light stops drifting. If the phone's graphics fail, a painted sky takes its place and every screen still works.
- **A new light needs its contrast tested.** Every text colour on every light must reach 4.5 to 1 (`LightTest`).
- **Stars decorate, days protect.** `StarStore` is not signed and must never decide anything about protection.
- **Home does not speak of protection.** No status, no switch, no name of what is kept away, because others see the screen too. If something needs the user, Home says that the settings need them and the gear has a light (`isBroken`, `ProtectionModel.needsUser`). It must say at least that much (S3). The words of the day there come from `DailyCards.forHome`: nothing about desire, marriage or alcohol, because a child may be looking, and because such a verse tells others what someone fights with.
- **The welcome asks for no permission.** Every permission is asked for in the settings, where it is needed, with its reason. "Never turned on" is a state of its own (`hasBegun`), and the welcome writes it only when Android or iPhone does not already let Sabr filter (S1).
- **The light on the page of protection is honest.** It goes out when Sabr is not filtering, also when the phone is the reason.
- **The city list is searched, not read.** `scripts/build-cities.py` folds the spellings; `CityDirectory` folds only what the user types, the same way. Change both together (`CityDirectoryTest`).
- **Android and iPhone share** shapes, cities, verses, texts and the typeface. Change the Android file, then run `scripts/ios-strings.py`.
- **Compose animations finish at once when the phone's animations are off.** Never use one as a timer.
- **The feed must send people back into their day.** It rests after twelve cards and never goes on by itself. What it learns stays on the phone, encrypted (`TasteStore`), can be seen and erased, and never leaves in a log or a backup.
- **A shared picture holds the whole hadith and its source.** A text that is too long goes on in another picture, cut only at the end of a sentence (`inParts`).
- **Punishments, warfare and detailed rulings are never shown in the feed** to someone who did not ask (`apart` in `subjects.tsv`). They can be found by searching.
- **No living being is ever drawn, and no instrument is ever heard.** No sound plays together with the Qur'an.
- **Only `cache/shared_pictures` can be read by another app**, one file at a time, when the user shares it.
- **Qur'an, hadith and adhkar come only from verified, licensed sources**, never from memory.

### Version 0.1.3 (commit `eeaecb7`, released)

Releases: https://github.com/Safeer1877/Sabr/releases (signed APKs v0.1.0–v0.1.3).

**What is proven in CI** (run https://github.com/Safeer1877/Sabr/actions/runs/50004599037):
- **Static checks:** detekt with ktlint formatting rules, zero issues allowed; Android Lint with warnings as errors.
- **`core` unit tests:** 74.
- **On-device tests:** 26 instrumented tests on an Android 14 emulator.
- **Reboot:** protection resumes after a real reboot.
- **Always-on / lockdown matrix** (`scripts/always-on-test.sh`), after a control run that validates the probes:
  - Always-on alone: Sabr starts by itself, websites load, blocked sites are blocked.
  - Always-on with lockdown: DNS works but Android refuses every connection (EACCES).
- **Private DNS Strict** (`scripts/private-dns-test.sh`): Android applies it to the VPN network too and marks it `PrivateDnsBroken`. Nothing resolves (safe, but websites break), so the in-app warning is the correct guidance.
- **iOS** (as it was then): builds, passes its unit tests in the simulator, and runs (onboarding screenshot).

**What is not proven:**
- the minified (R8) release build that users actually install (since 1.0.0: `scripts/release-smoke-test.sh`)
- hardened mode (Device Owner)
- Android below 14
- real Samsung/Xiaomi/Oppo background killing
- battery use
- captive portals and NAT64 on real networks
- TCP DNS and responses larger than the MTU
- iOS on a real device

### Architecture

```
core/                Pure Kotlin/JVM, no Android. All trust-critical logic. JUnit 4.
  dns/               DomainName, DnsMessageReader, DnsMessageWriter (NXDOMAIN/NODATA + RFC 2308 SOA 60 s), DnsMessage
  packet/            UdpPacketCodec (IPv4/IPv6 UDP only; TCP and fragments dropped), InternetChecksum
  blocklist/         GolombCodedSet (+Format, +Writer), DomainHash (FNV-1a + Murmur fmix), DomainMatcher
  filter/            DnsQueryDecider (fail-closed), DnsResponder (forward, SafeSearch rewrite, CNAME check), SafeSearchRules
  cooldown/          Cooldown (elapsedRealtime + boot count)
  protection/        ProtectionState/Policy, ProtectionStateMachine, SignedStateCodec, Streak
  network/           IpRoute, UpstreamChoice (family resolver vs network DNS: captive, unvalidated, IPv6-only)
blocklist-compiler/  Build-time tool: downloads lists pinned by commit + SHA-256, normalises, dedupes, writes .gcs assets
app/                 Android (Kotlin, Compose, Material 3 dynamic colour, minSdk 26, target 36)
  vpn/               SabrVpnService (one session thread), DnsTunnel (poll loop; holds queries until filter ready),
                     UpstreamDnsResolver (per-query protected socket), UnderlyingNetworkMonitor, VpnRouteWatcher
  protection/        ProtectionRepository (in-memory first, signed commit() on one background writer),
                     KeystoreStateSigner (HMAC key in AndroidKeyStore), SharedPreferencesStateStore, AndroidMonotonicClock
  system/            BootReceiver, ProtectionTileService, ProtectionNotifier, DeviceHealthInspector (setup steps + problems),
                     EventLog (private diagnostics), BlockCounter, BypassAppDetector, OemBackgroundGuide
  hardened/          HardenedModeController (Device Owner; Always-on without lockdown), SabrDeviceAdminReceiver
  ui/                MainActivity, MainViewModel, SabrApp, screens/ (Onboarding, Home, SetupCard, Cooldown, Calm,
                     Hardened, Diagnostics, AlwaysOnReminderDialog)
ios/                 SwiftUI + Screen Time (FamilyControls .individual, ManagedSettings web filter, optional
                     denyAppRemoval, optional CleanBrowsing DoH via NEDNSSettingsManager). Metal window. XcodeGen
                     project.yml. See IOS.md.
blocklists/          sources.txt (pinned), curated/{bypass,social,safesearch,resolver-routes}.txt
docs/                PLAN.md (design + threat model), PROGRESS.md (log), IOS.md, HANDOFF.md (this file)
scripts/             detekt.sh, ci-emulator.sh, emulator-lib.sh, reboot-test.sh, always-on-test.sh,
                     private-dns-test.sh, ios-ci.sh, publish-ci-results.sh
```

**Blocklist numbers:**
- adult: 962,705 domains, 3.43 MB; Rice parameter 26 bits, blocks of 64; false positives about 1/2^26 per probe
- bypass: 15,253 domains
- social: 15 domains
- the file is memory-mapped from the APK, so heap use is about 0
- lookup speed: about 4 µs per query on a desktop JVM; 73–202 µs on the CI emulator's debug build (unexplained; see Phase 0, area 4)

---

## 4. How to work in this environment (read carefully; these cost hours to learn)

**Try a local build first:** set `ANDROID_HOME` and run `./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assemblePreview`. It worked in the session that built 1.0.0. There is no emulator locally (no KVM), so device tests run only in CI.

Some earlier sessions could not reach Google Maven, Maven Central, the Gradle plugin portal or `dl.google.com`. If yours cannot either, use the tools below.

**Local tools** (reinstall in a fresh session):
```
mkdir -p /opt/tools && cd /opt/tools
curl -sL -o kc.zip https://github.com/JetBrains/kotlin/releases/download/v2.1.21/kotlin-compiler-2.1.21.zip && unzip -q kc.zip
mkdir -p ~/.cache/sabr-detekt
curl -sL -o ~/.cache/sabr-detekt/detekt-cli.jar https://github.com/detekt/detekt/releases/download/v1.23.8/detekt-cli-1.23.8-all.jar
curl -sL -o ~/.cache/sabr-detekt/detekt-formatting.jar https://github.com/detekt/detekt/releases/download/v1.23.8/detekt-formatting-1.23.8.jar
curl -sL -o uber-apk-signer.jar https://github.com/patrickfav/uber-apk-signer/releases/download/v1.3.0/uber-apk-signer-1.3.0.jar
```
JUnit 4.13.2 and Hamcrest 1.3 jars ship inside the local Gradle distribution (`/opt/gradle-*/lib/`); find them with `find / -name "junit-4*.jar"`.

**Run the `core` tests locally** (from `core/`, because the tests read `../blocklists`):
```
kotlinc src/main/kotlin -Werror -jvm-target 17 -d /tmp/kc/main
kotlinc src/test/kotlin -Xfriend-paths=/tmp/kc/main -cp /tmp/kc/main:$JUNIT -jvm-target 17 -d /tmp/kc/test
java -cp /tmp/kc/main:/tmp/kc/test:$JUNIT:$HAMCREST:/opt/tools/kotlinc/lib/kotlin-stdlib.jar org.junit.runner.JUnitCore <test classes>
```

**Always run `scripts/detekt.sh` (add `--auto-correct` first) before every push.** One unlinted push already cost a CI cycle. The auto-formatter sometimes reflows code, so re-read the file before scripted edits.

**Android code is compiled and tested only by GitHub Actions** (`.github/workflows/ci.yml`; about 5 min for the build job, about 25 min for the emulator job):
- Kotlin and Java warnings are errors (`allWarningsAsErrors`). Deprecated APIs fail the build; use version checks or a narrowly scoped `@Suppress` with a reason.
- **Two device tests use Sabr like a person does**, `WalkTest` and `UseTest`, with a picture of every step in `walk/` of each phone's results. To run only them, or any others, start the workflow by hand with `only` set to `android` and `tests` set to for example `app.sabr.WalkTest,app.sabr.UseTest#anAyahIsOpenedKeptSharedAndHeard`. A step that Compose cannot finish by itself hangs for ever, so scroll with `Scroller`, not with `performScrollTo`.
- **The emulated phones draw with `swangle_indirect`.** With `swiftshader_indirect` the emulator itself dies now and then in Android's own gradients, and the log then simply stops in the middle of a test.
- **You cannot read Actions logs through the API (blocked).** Every job force-pushes its logs, reports, screenshots and the unsigned release APK to the `ci/build`, `ci/emulator` and `ci/ios` branches. Read them with:
  ```
  git fetch origin +refs/heads/ci/emulator:refs/remotes/origin/ci/emulator
  git show origin/ci/emulator:RESULT.md
  git show origin/ci/emulator:build-logs/connected.txt
  ```
- Check status with `gh api repos/Safeer1877/Sabr/commits/<sha>/check-runs --jq '.check_runs[] | {name, status, conclusion}'`.

**Releases:** the session cannot create releases or push tags (HTTP 403). The working path:
1. Take `apk/app-release-unsigned.apk` from `ci/build` for the exact green commit.
2. Sign it with `uber-apk-signer` and the owner's keystore.
3. Push the APK, `SHA256SUMS`, `notes.md`, `VERSION` and `TARGET_COMMIT` to the **`release-assets`** branch. Its own workflow (`.github/workflows/publish.yml` on that branch) verifies the hash and creates the tagged release with GitHub's token.
4. Download the published APK and compare hashes.

Release only commits where **every** CI job is green.

**The signing keystore is not in the repo and must never be.** The owner holds `sabr-release.jks` and `sabr-release-keystore.txt`. Ask him to provide them when you need to sign, and keep them out of git. The certificate SHA-256 is `E0:7F:02:C3:72:17:CB:80:69:5D:7A:A7:D1:81:1F:89:6A:38:E0:64:5E:60:B6:6F:E5:8C:BE:40:09:73:91:8C`. Every update must use this key, or users must uninstall to update.

**Commits** use `-c user.name="Safeer1877" -c user.email="Safeer1877@users.noreply.github.com"`, with conventional-commit messages that explain *why*.

**Avoid web fetches to new domains.** A single WebFetch once waited 6½ hours for an approval nobody saw. Prefer GitHub sources and `git ls-remote`.

---

## 5. Lessons already paid for (do not repeat these)

1. **Lockdown ("Block connections without VPN") is incompatible with a DNS-only VPN.** Android refuses all traffic not routed into the tunnel, and Sabr only routes DNS. v0.1.0 recommended it and broke the owner's Galaxy S23 Ultra. It is now detected and discouraged, and proven in CI. Only a full local tunnel would make lockdown usable.
2. **An emulator with faked consent hides system-setting interactions.** Write CI scenarios that set the real Android settings through `adb shell settings put …`, reboot where Android only reads them at boot, **always include a control run that proves the probe works**, and assert on Android's own view (`dumpsys connectivity`).
3. **Probe semantics matter:**
   - `ping` exits with an error when ICMP fails even though the name resolved.
   - Under lockdown, "Do you want to ping broadcast?" means the *send* was refused after resolution succeeded.
   - Android's `nc` closes the connection before the reply arrives unless stdin stays open.
4. **Instrumentation force-stops the app when it finishes**, and Android saves the "stopped" flag lazily. Reboot tests must open the app like a user, wait, then reboot gracefully (`svc power reboot`). It also switches Guard off, and right after a start Android does that up to 14 seconds late: `GuardTest.letAndroidCatchUp` waits for it.
5. **Threading changes can open boot windows.** Loading the blocklist before `establish()` let a blocked domain resolve right after reboot. The reboot test caught it. Keep that test and don't weaken it.
6. **Never rerun a flaky security test until it goes green.** Instrument it so the next failure explains itself. (The 8.8.8.8 hard-coded DNS test failed once and now waits for Android to report the route and prints the routes on failure.)
7. **The VPN owner's own UID is exempt from lockdown,** so lockdown effects must be probed from another UID (the shell).
8. **Never use `performScrollTo` in a test with `StandardTestDispatcher()`.** It asks the page to move and looks again at once, the page waits for the clock, and the test hangs without an end. `Walker` and `Scroller` are the way there. `CooldownFlowTest` and `CompanionFlowTest` use `performScrollTo`, so they stay with the library's usual clock.

---

## 6. Phase 0 (do this first): a principal-engineer review of the existing system

Before writing Step 3, step back and review Sabr as a security- and reliability-critical system, not a feature list. Read the actual code. Report your findings to the owner (plain summary) and in `docs/REVIEW-0.1.3.md` (technical detail) **before** committing to Step 3's design. Don't let these instructions dictate implementation; challenge my assumptions and bring stronger verification where it truly pays off.

### Area 1: Red-team the existing code first
- **Parsers and the packet boundary** (`DnsMessageReader`, `DnsMessageWriter`, `UdpPacketCodec`, `DomainName`): attack them with adversarial wire input:
  - compression-pointer loops and pointers into the header
  - truncation at every byte offset
  - label lengths of 64 and above, or summing past 255
  - mixed-case (0x20) queries, trailing dots, empty labels, non-ASCII bytes passed through ISO-8859-1 into IDN
  - IPv6 extension headers, UDP length vs IP length mismatches

  Decide where **property-based testing, differential testing** (for example against a reference DNS parser) or **fuzzing** (Jazzer runs on the JVM) would find whole classes of bugs that example tests can't.
- **Cryptographic state and anti-tamper** (`SignedStateCodec`, `KeystoreStateSigner`, `ProtectionStateMachine`, `data_extraction_rules.xml`): look at
  - canonicalisation and delimiters
  - domain separation (the HMAC key has one purpose; is the format version bound into the MAC?)
  - **rollback/replay** of an older, validly signed "off" state
  - the async write window (in-memory state updates before disk)
  - backup/restore and device-to-device transfer
  - Keystore key loss (data clearing, OS update, secure-lock changes) and what "Missing vs Tampered" then does to the UI and the service
- **The hold-until-loaded path** (`SabrVpnService.ensureTunnel`, `DnsTunnel.readPacket`):
  - `filterReady` is a coroutine on the worker scope. Every packet launches a coroutine that waits on it. There is **no bound on held queries**.
  - `AppContainer.filterRules` is a `lazy` value, so **an `Unavailable` result is cached for the life of the process**. A transient I/O failure becomes permanent fail-closed until the process dies, and "Restart protection" won't fix it.
  - Trace stalls, cancellation (service destroyed while loading) and exceptions. Prove there is no deadlock, no silent drop forever, and no fail-open path.

### Area 2: Model state and failure invariants explicitly
Build a **state × event × fault matrix**:
- **States:** Missing / Tampered / Valid × on / off × pending countdown × hardened
- **Events:** user, receiver, service, tile, re-arm, Always-on start
- **Faults:**
  - process death mid-operation, including between the in-memory update and the disk write
  - `pm clear`, backup/restore, Keystore loss, OS update
  - reboot mid-countdown
  - concurrent UI, service and receiver events
  - Always-on revoked or disconnected in Settings
  - consent revoked, profile deleted

Map each cell to invariants S1–P1 and mark it **proven** (cite the test) or **assumed**. For the assumed cells, decide where exhaustive state-machine testing pays off: model-based tests over `ProtectionStateMachine` plus `ProtectionRepository`, or deterministic simulation of service and receiver interleavings.

### Area 3: Data and DNS rigour for blocklists and allowlists

**Verified finding: the adult list contains public suffixes.** These entries make Sabr block every site under them, because it matches subdomains:
- `co.cz` (every `.co.cz` site)
- `tochigi.jp` (a Japanese prefecture's namespace, including government sites)
- `in.net`, `eu.cc`, `sa.com`, `mex.com`, `dynu.net`, `cpanel.site`

`sex.hu`, `sex.pl`, `szex.hu`, `pussycat.jp` and `cutegirl.jp` are also public suffixes, though adult-named.

Twelve public-suffix entries are in the bypass list too: tunnel and proxy namespaces such as the `ngrok.*` family, `localto.net` and `tunnelmole.net`. Blocking those is probably intended, but decide explicitly.

**Fix in the compiler:** check every entry against the Public Suffix List (pinned by commit and hash). Refuse, or require an explicit curated decision for, any entry that is a public suffix.

**Verified finding: hash collisions are deterministic.** A legitimate domain whose hash collides with a blocked one is blocked for *every* user, forever. The expected number is small (about 0.5 across 10 million popular domains with roughly 3 suffix probes each), but it is not zero. Test the *compiled GCS* against a large top-sites corpus in CI, not just the raw lists, and route hits to review or an allowlist.

**Design the semantics for a two-tier allowlist** (a curated tier checked before the blocklist, plus a user tier gated by the countdown):
- CNAME chains: Sabr blocks an allowed name whose CNAME hits the blocklist. Separate CNAME cloaking from legitimate shared CDNs.
- Apex vs subdomain vs public-suffix boundaries, IDN normalisation.
- Multi-tenant hosts (`blogspot.com`, `github.io`, `tumblr.com`, `wordpress.com`) and dual-purpose platforms.
- The threat model that separates a usability exception from a bypass hole.

My recommendation: exact-host user entries, adult category only, never the bypass list or SafeSearch hosts, capped in number, and stored inside the signed settings.

**Evaluate the lists empirically:**
- Compare the Block List Project list (953k, lightly curated, Unlicense/MIT) against HaGeZi NSFW (about 100k, GPL-3.0) and OISD NSFW. The owner's reviewer says OISD is GPL-3.0; I couldn't confirm a license in the session that built Sabr. **Read every LICENSE file yourself** before shipping anything.
- Use stratified samples: essential services (banks, government, health), non-English and regional sites (Arabic, Urdu, Indonesian, Turkish, Bengali), CDNs, Islamic and educational resources, and known traps (medical, LGBT health, art, breastfeeding, sex education). Weigh the *harm* of false positives against recall; domain count alone means nothing.
- Keep a "must never block" list in the repo and **fail CI** when any entry in it is blocked.

**Privacy check:** no allowlist UI, diagnostic or test may record what a user tried to visit. The user types an exception; Sabr never shows a list of "recently blocked" sites.

### Area 4: Replace guesses with measurement
- The on-device lookup measurement varied from 73 to 202 µs per query in the CI debug build, and was attributed to runner noise *without proof*. Separate:
  - algorithmic cost (decodes per lookup; the IDN fast path)
  - allocation and GC churn (`DomainName.parse`, `selfAndParents` substrings, `ByteArray` copies in `UdpPacketCodec`)
  - contention (`synchronized` writes, `BlockCounter`)
  - cold-start I/O (first-touch page faults on the memory-mapped 3.4 MB file)
- Use **JMH** for `core`, **androidx.benchmark** (microbenchmark) on device, and **Perfetto** traces for startup and the tunnel.
- **Release build verification:**
  - Run a black-box smoke suite against the *signed, minified* APK users install (a `com.android.test` module with UI Automator, plus `adb`/`dumpsys` probes).
  - Inspect R8's `mapping.txt` and `usage.txt` to see what was kept and removed.
  - Measure startup (Macrobenchmark), memory and battery (Battery Historian or batterystats over a long run with steady DNS load).
  - Keep test-only distortion to a minimum: production code must not grow test hooks; put fault-injection receivers in `src/debug` only.

### Area 5: Stress-test the test suite itself
- Ask: *what subtle, realistic bug could I inject right now that would leave everything green?* Examples to try:
  - off-by-one in Rice decoding at block boundaries
  - a CNAME check that only inspects the first record
  - a countdown that trusts a mismatched boot count of −1
  - SafeSearch not applied to `HTTPS` records
  - an upstream whose responses have a mismatched ID being accepted
- Run **mutation testing** (PIT works on Kotlin bytecode) over `core` and fix the surviving mutants that matter.
- Add **deterministic fault injection** (a debug-only receiver that kills the tunnel or the upstream) and more **negative controls** like the lockdown proof.
- Consider a **wire-level DNS conformance check** against RFC 1035, 2308, 6891 and 8484-adjacent behaviours.
- **Supply chain:**
  - Gradle dependency verification (`verification-metadata.xml`) and a pinned `distributionSha256Sum` in `gradle-wrapper.properties`.
  - Pin GitHub Actions by commit SHA.
  - **Prove** bit-for-bit reproducibility by building twice in clean environments and comparing with `diffoscope`; don't assume sorted inputs are enough. This is a prerequisite for F-Droid and for public trust.
- Already known: `DomainName.isSameOrSubdomainOf` is used only by tests. That's dead code; remove it.

### Area 6: Surface the unasked questions
Answer honestly:
- Which design assumption are you most comfortable with but haven't stress-tested?
- If 10,000 users installed Sabr tomorrow across Samsung, Xiaomi, Pixel and older Android versions, which failure would wake you first?
- Where would an advanced technique raise Sabr's ceiling, and where would it just be clever over-engineering?

My own candidates, to confirm or refute:
- Android 15 **Private Space**, Samsung **Secure Folder** and **Dual Messenger**, work profiles and secondary users all run **outside** Sabr's VPN. That may be the biggest real-world bypass today.
- OEM killers on Xiaomi (HyperOS) and Oppo/Vivo stopping the service without Always-on.
- A legitimate site false-positive with no remedy, driving uninstalls.
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, the `specialUse` foreground service and Device Owner features causing Play rejection.

**Deliverable for Phase 0:** findings, the gaps that surprised you most, and a revised Step 3 strategy. Then wait for the owner's go-ahead.

---

## 7. Roadmap after Phase 0 (agreed with the owner's reviewer; revise if Phase 0 says so)

**Step 3: trust**
- Public-suffix guard, curated allowlist, countdown-gated user allowlist
- "Must never block" CI check and collision check against the compiled GCS
- Black-box smoke tests of the release build
- Fault injection (debug-only)
- `pm clear`, backup/restore and Keystore-loss tests
- On-device benchmarks (replace the noisy 250 µs assertion with a real benchmark)
- Remove dead code

**Step 4: hardened mode made safe**
- Mark it Experimental until CI provisions a Device Owner on a fresh emulator and proves enforce and release
- ADB blocking as a separate opt-in
- No lockdown
- A crash-loop emergency exit: after 3 launch crashes in a row, a minimal plain-Views recovery Activity in a **separate process (`android:process=":recovery"`)** that skips `AppContainer`, Compose and the blocklist. It still requires the full countdown before releasing anything.
- Apply restrictions only after about 10 minutes of healthy running

**Step 5: remaining DNS edge cases and distribution**
- Cap EDNS0 UDP size at 1,232 and add minimal TCP/53 (Sabr's own address, one exchange per connection)
- Measure real captive-portal and NAT64 behaviour
- Distribution:
  - GitHub + Obtainium now
  - start **Google Play closed testing early** (new personal accounts need at least 12 testers for 14 days); use a `play` flavor without `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and with a justified or removed Device Owner
  - **F-Droid** after an offline build (vendored pinned lists) and proven reproducibility. F-Droid signs with its own key, so users can't switch between GitHub and F-Droid builds unless reproducible builds carry the developer's signature.
- **iOS:** pause feature work. Add `PrivacyInfo.xcprivacy` now (UserDefaults reason), request the Family Controls distribution entitlement early, and keep parity honest with shared JSON test vectors for the countdown and policy maths.

**Later (v2 research):** a full local tunnel (a proven userspace stack such as the Go tun2socks used by Intra and Outline, never home-made). It makes lockdown usable and blocks bare IPs and QUIC, at a real cost in battery, size and breakage. Measure before deciding.

---

## 8. Product vision: use everything the phone allows

Make Sabr excellent for Muslims and welcoming to everyone. Use every capability Android and iOS legitimately offer; where a direct route is blocked, look for an honest alternative. **Check each idea against Play/App Store policy and invariants S1–P1 before building it**, and prefer the GitHub/F-Droid flavor for anything policy-sensitive.

**Faith and wellbeing**
- **Choice of reflection content at onboarding:** Islamic (current: Qur'an with Pickthall's translation, dhikr) or faith-neutral (breathing, urge-surfing, motivational text). Muslims get depth; others are welcomed, not converted.
- **Languages:** Arabic, Urdu, Indonesian, Malay, Turkish, Bengali, French and Persian, with full RTL. Qur'an translations must be public domain or properly licensed per language; verify each license and never type verses from memory.
- **Recovery without shame:** a gentle flow after a slip (tawbah reminders, Allah's mercy, starting again), a private on-device journal, encrypted with a Keystore key, never synced.
- **Optional gentle reminders** at user-chosen times, and a stricter "night window" schedule. A schedule may only *strengthen* protection.

**Accountability without servers**
- **Ally lock:** at setup, Sabr shows a one-time unlock code for a trusted person to keep. Ending the countdown early needs that code; otherwise the full countdown applies. Store only an HMAC of the code, never the code itself.
- **Optional "tell my ally" message:** when protection is weakened, Sabr prepares an SMS or email through a share intent, and **the user** presses send. No `SEND_SMS` permission, no server.

**Stronger protection using platform features**
- **Chrome managed configuration in hardened mode** (Device Owner `setApplicationRestrictions` for `com.android.chrome`): force SafeSearch and YouTube Restricted Mode, turn off Incognito, turn off Chrome's own DNS-over-HTTPS, and set a URL blocklist. This is real, documented enterprise policy and very strong. Investigate the equivalents for Samsung Internet, Edge and Firefox.
- **Hardened restrictions to add:** `DISALLOW_ADD_PRIVATE_PROFILE` (Android 15) and a review of Secure Folder and Dual Messenger. Close the profile bypasses where Android allows it, and explain them honestly where it doesn't.
- **An optional Accessibility-based layer** (GitHub/F-Droid first): it can read the URL bar and search text in browsers that bypass DNS (in-app browsers, Tor Browser) and show the calm screen. Play's policy for non-accessibility uses of Accessibility is strict, so research it before shipping there.
- **`UsageStatsManager`** (user-granted) to notice bypass apps being opened, and respond with the calm screen, not punishment.
- **On-device image classification** (for example a small TFLite NSFW model) is a research item only. Weigh battery, privacy, accuracy and the MediaProjection prompts before committing.

**Feeling like part of the phone**
- A home-screen widget (Glance) showing the streak and a one-tap "I'm struggling" button
- A Wear OS tile
- App shortcuts and the Quick Settings tile (already done)
- Predictive back
- Material You (already done)

**iPhone (when resumed)**
- DeviceActivity monitor, ShieldConfiguration and ShieldAction extensions
- Screen Time scheduling
- A local DNS filter through a Network Extension, if Apple's entitlements allow
- A widget
- The same countdown and reflection content, sharing tested maths with Android

---

## 9. How to report and release

- Keep `docs/PROGRESS.md` current after every milestone: what changed, what is proven (with run links), what is assumed, what to watch.
- For the owner: short, plain, warm messages. Lead with what it means for him and his users, then a link.
- For the reviewer: numbered sections, exact files, honest gaps.
- A release needs: all CI jobs green on the exact commit, the APK signed with the owner's key, published through `release-assets`, the download re-verified by SHA-256, and release notes in plain language that claim only what was proven.

Bismillah. Build it carefully: people will rely on it in their weakest moments.
