# Sabr — Engineering Plan

Sabr is an opt-in, offline, open-source filter for explicit content. It is built for people who want help staying steadfast. The user chooses to turn it on. Turning it off is always possible, but never instant.

This document explains every major decision, the alternatives that were rejected, and why. It is written so that anyone can audit the reasoning, and so the work can continue without asking for anything.

---

## 1. Platforms and order of work

| Platform | Mechanism | Status target for v0.1 |
|---|---|---|
| Android 8.0+ | Local `VpnService` DNS filter + Device Owner hardened mode | Full app, signed APK, CI-tested on an emulator |
| iOS 16+ | Screen Time APIs (`FamilyControls` individual authorization + `ManagedSettings` web content filter + app-removal lock) | Full SwiftUI app that compiles in CI; signing needs the owner's Apple Developer account |
| Desktop | Not in v0.1 | Recommended next step |

**Why Android first:** Android lets an ordinary app filter every app's DNS through a local VPN without root. It is also where most of the Muslim ummah's phones are. iOS gives less control, but Apple's own Screen Time adult-content filter is strong and is the only App Store–safe way to cover Safari and in-app web views.

---

## 2. Android architecture

### 2.1 Modules

```
core/                 Pure Kotlin/JVM. No Android imports. All security logic lives here.
blocklist-compiler/   JVM tool run by Gradle at build time. Turns pinned source lists into compact binary sets.
app/                  Android app: VpnService, UI, tile, receivers, Device Owner.
```

**Why a pure `core` module:** the parts that decide whether something is blocked (DNS parsing, matching, SafeSearch, the countdown, the signed state) are the parts that must be proven. Keeping them free of Android makes them fast to test on any JVM, easy to audit and impossible to accidentally couple to UI code. *Alternative rejected:* one Android module with Robolectric tests. That is slower, needs Android stubs, and mixes trust-critical code with UI.

### 2.2 Stack

- Kotlin 2.1, Jetpack Compose (Material 3 underneath a custom glass design system in `ui/design/`: a monochrome studio look (graphite spotlight by default, a white studio option) with machined controls, frosted glass, layered shadows, grain and camera-style focus blur, a Sabr-teal LED for "on" and amber only for warnings, a hold-to-turn-off protection switch, and a glowing touch ripple, and the bundled Manrope typeface, SIL OFL 1.1, see `docs/FONT-LICENSE-Manrope.txt`), single activity, unidirectional data flow (`StateFlow` → UI, events → controller), coroutines.
- **Dependency injection: manual constructor injection through one `AppContainer`.** *Alternative rejected:* Hilt/Dagger. Hilt adds annotation processing, generated code and about 1 MB of dependencies for a graph of roughly a dozen objects. Manual DI is still real DI (every class receives its collaborators through its constructor and is testable with fakes), keeps the APK small and keeps the build simple and reproducible.
- **No navigation library.** There are a handful of screens; a sealed `Screen` state in the view model is clearer and smaller.
- **No network libraries at all.** The app has no OkHttp, Retrofit, Firebase, analytics or crash reporting. Privacy is verifiable: the only sockets the app opens are the DNS forwarding sockets in `UpstreamDnsResolver`.
- `minSdk 26` (Android 8.0). Justification: Android 8 introduced the background-execution limits and notification channels that a reliable always-running filter must be designed around, and devices below it are under 3% of active Android phones. Always-on VPN with lockdown exists from Android 7, but Android 8 removes a whole class of legacy code paths. Features that need newer APIs (Always-on detection API 29, user-control-disabled packages API 30) degrade gracefully.
- `targetSdk`/`compileSdk 36`.

### 2.3 How filtering works

```
 every app ──DNS──▶ 10.111.222.1 (fake resolver, routed into the tun interface)
                         │
                    SabrVpnService reads the UDP packet
                         │
              DnsQueryDecider (core) decides:
     ┌───────────┬──────────────┬───────────────┬──────────────┐
   Block       Rewrite        Empty          Forward       Fail closed
 (NXDOMAIN)  (SafeSearch IP)  (HTTPS/SVCB    (protected      (SERVFAIL / block
                               records for    socket to       everything if the
                               enforced       upstream)       blocklist is broken)
                               hosts)
```

- Only the fake resolver address (and a set of known public DNS/DoH/DoT resolver addresses, see §3) is routed into the tunnel. All other traffic goes straight to the network, untouched. This is the proven design of DNS66 and personalDNSfilter.
- *Alternative rejected:* a full tunnel that routes every packet through a userspace TCP/IP stack (NetGuard, tun2socks). It could block hard-coded IPs, but it costs far more battery, adds latency to every connection and is a much larger attack surface. For a filter people must leave on 24/7 on low-end phones, a DNS-only tunnel is the right trade. Its limits are documented honestly in the bypass table.
- Upstream resolver: by default, the DNS servers of the phone's real (non-VPN) network, so queries go where they would go without Sabr. An optional **second shield** forwards instead to a family-safe resolver (Cloudflare for Families 1.1.1.3), which catches new adult domains that no list contains yet. Turning the second shield off counts as weakening, so it requires the countdown.
- Sockets to the upstream are `protect()`ed so they never loop back into the tunnel.

### 2.4 Blocklists

| List | Size | License | Used |
|---|---|---|---|
| HaGeZi NSFW | ~100k | GPL-3.0 | ✅ adult |
| Block List Project — porn | ~953k | Unlicense / MIT | ✅ adult |
| HaGeZi DoH/VPN/TOR/Proxy bypass | ~15k | GPL-3.0 | ✅ bypass |
| Sabr curated (proxies, caches, canaries, social) | small | GPL-3.0 (this repo) | ✅ |
| OISD NSFW | large | No explicit open-source license found | ❌ excluded |
| StevenBlack porn extension | ~77k | MIT wrapper, but several upstream sources have no clear license | ❌ excluded |

Sources are pinned to exact commits and SHA-256 hashes in `blocklists/sources.properties`. The build downloads them once, verifies the hash and compiles them. Anyone can rebuild the same APK and check exactly what is blocked.

**Data structure: Golomb-coded set (GCS), memory-mapped.** About 960k domains are hashed (FNV-1a + MurmurHash3 finaliser) into the range `n·2^26`, sorted, and the gaps are Rice-coded in blocks of 64 with a small index. This takes about 27.5 bits per domain, roughly 3.3 MB for the whole adult list. The file is stored uncompressed in the APK and memory-mapped directly from it, so the Java heap cost is close to zero, even on a 1 GB phone. A lookup is one binary search over the index plus at most 63 Rice decodes, a few microseconds. The false-positive rate is 1 in 67 million lookups.

Alternatives rejected:
- `HashSet<String>`: 60–100 MB of heap for a million domains. That alone would get the service killed on low-end phones.
- Sorted `long[]` of 64-bit hashes: simple, but 7.7 MB.
- Bloom filter: about the same size for this false-positive rate, but cannot be compacted further and is harder to audit.
- Trie / DAWG: excellent for shared prefixes, but domains share suffixes, not prefixes, and the structure is larger and more complex to map.

Subdomain matching: a query for `a.b.example.com` checks `a.b.example.com`, `b.example.com`, `example.com` and `com`. Names are normalised first: lower-case, trailing dot removed, Unicode converted to punycode (`IDN.toASCII`), and invalid names are blocked rather than forwarded.

### 2.5 SafeSearch

Answered at the DNS layer, never forwarded:
- Google (all ~190 country domains) → `forcesafesearch.google.com`
- YouTube (`www`, `m`, `youtubei.googleapis.com`, `youtube.googleapis.com`, `youtube-nocookie`) → `restrict.youtube.com` (Strict)
- Bing → `strict.bing.com`
- DuckDuckGo → `safe.duckduckgo.com`
- Yandex → `familysearch.yandex.ru`

The decider resolves the safe target through the upstream and answers the *original* name with the safe addresses. `HTTPS`/`SVCB` records for these hosts get an empty answer, because those records can carry IP hints that would skip the rewrite.

### 2.6 Fail-closed rules

1. Blocklist missing, corrupt or failing its checksum → every query is blocked, and the app shows "Protection error".
2. Upstream unreachable → `SERVFAIL`, never a fallback to an unfiltered path.
3. Stored state missing, unreadable or with an invalid signature → treated as **protected**.
4. The tunnel dies → Sabr rebuilds it with backoff (0.1.1), and Always-on VPN makes Android restart Sabr if the process dies. **Correction (0.1.2):** an earlier version of this plan recommended "Block connections without VPN" (lockdown) as a fail-closed layer. That was wrong for a DNS-only VPN: lockdown blocks all traffic that is not routed into the tunnel, and Sabr only routes DNS, so lockdown blocks every website. This caused a real outage on a Galaxy S23 Ultra. Sabr now recommends Always-on only, warns when lockdown is on, and CI proves both behaviours (`scripts/always-on-test.sh`). The cost: if Sabr's process dies, the phone is briefly unfiltered rather than offline, until Always-on restarts it. Only a full local tunnel (planned research for v2) could make lockdown work.

### 2.7 Consent, the countdown and the internal key

- Onboarding explains plainly what Sabr does, what it cannot do and how to leave, and asks for explicit consent before anything is switched on.
- **Asymmetric friction:** anything that makes protection *stronger* (turning it on, adding a category, enabling the second shield, lengthening the countdown, hardened mode) is instant. Anything that makes it *weaker* goes through the countdown.
- Countdown: at least 7 minutes (user can choose 7, 15, 30 or 60; lowering it also needs the countdown). It uses `SystemClock.elapsedRealtime()` (monotonic, not affected by changing the date or time) and stores `(start, bootCount)`. A reboot or leaving the screen resets it. The screen stays on while it runs. If the process is killed while the screen is still in front, the persisted start time lets it resume. During the wait, the user sees a Qur'anic verse with its meaning, a dhikr counter and their streak.
- **The prompt asked for a random password the user never sees. Implemented as something strictly stronger:** a 256-bit HMAC key generated *inside the Android Keystore*. It cannot be read, even by Sabr itself. Every saved protection state is signed with it. Editing the settings file, restoring an old backup or clearing data cannot produce a valid "off" state; anything that does not verify is treated as protected. Backups are disabled entirely (`allowBackup=false`, empty data-extraction rules).
- The honest exit: the user can always finish the countdown, and can always uninstall in normal mode. In hardened mode, removing it also goes through the countdown. Even then, a recovery-mode factory reset is never blocked by software, so no one can ever be truly trapped.

### 2.8 Hardened mode (Device Owner)

Provisioned by the user with one ADB command (`adb shell dpm set-device-owner app.sabr/.hardened.SabrDeviceAdminReceiver`). Android requires no accounts to be on the phone at that moment; the in-app guide explains this step by step. When active, Sabr:
- blocks its own uninstall (`setUninstallBlocked`)
- stops users force-stopping it or clearing its data (`setUserControlDisabledPackages`, Android 11+)
- turns on Always-on VPN itself (`setAlwaysOnVpnPackage`, lockdown off; see the correction in §2.6)
- adds user restrictions: no factory reset from Settings, no safe boot, no extra users, no work profile, no VPN configuration changes, no Private DNS changes, no ADB debugging
- suspends known bypass apps that are installed (Tor Browser, Orbot, browsers with built-in VPNs)

Leaving hardened mode goes through the countdown, then Sabr clears every restriction and drops Device Owner itself.

### 2.9 Staying alive (reliability)

- `START_STICKY` foreground VPN service with a low-importance, silent notification.
- `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED` receivers restart protection after reboot and app updates.
- In-app health checks detect, and link directly to the fix for:
  - Always-on VPN is on, and "Block connections without VPN" is **off** (read inside the service via `isAlwaysOn()` / `isLockdownEnabled()`, API 29+; unknown and not shown on Android 8–9)
  - battery-optimisation exemption (`isIgnoringBatteryOptimizations`)
  - notification permission
  - Private DNS set to a specific provider
  - HTTP proxy configured
  - bypass apps installed
- Maker-specific guidance (Xiaomi autostart, Samsung "never sleeping apps", Oppo/Realme/Vivo background, Huawei app launch), opened through known settings screens with safe fallbacks.

### 2.10 "Feels like part of the phone"

- Sabr's own glass theme in light and dark (chosen in the app, or following the phone), Manrope, edge-to-edge, animated screen transitions, predictive back. Motion respects Android's "remove animations" setting.
- Settings-style layout: one status header, grouped list rows, standard switches.
- A Quick Settings tile ("Focus") next to Wi-Fi and Bluetooth.
- Discreet notification: "Focus is on · Day 12".
- No splash screen, ads, sign-in or tracking. A release APK of about 5 MB, most of it the blocklist.

---

## 3. Threat model: every way around it

| # | Vector | Handling | Status |
|---|---|---|---|
| 1 | Another VPN app | Always-on VPN makes Android refuse other VPNs; DNS of VPN-service domains blocked; hardened mode adds `DISALLOW_CONFIG_VPN` | Blocked with Always-on (guided + detected) |
| 2 | Private DNS / DoT | DoT provider hostnames blocked (strict mode then cannot resolve → no DNS → fail closed); known resolver IPs routed into the tunnel and dropped; strict mode detected and flagged; hardened adds `DISALLOW_CONFIG_PRIVATE_DNS` | Blocked / detected |
| 3 | DoH in browsers | DoH hostnames blocked (HaGeZi bypass list); Firefox canary `use-application-dns.net` answered NXDOMAIN; IPs of major DoH resolvers routed into the tunnel and dropped; Chrome never auto-upgrades because Sabr's resolver is a private address | Blocked for known providers; mitigated for unknown ones |
| 4 | Tor / Orbot | Orbot-as-VPN refused by Always-on; Tor project and bridge domains blocked; Tor Browser detected, and suspended in hardened mode | Mitigated; blocked in hardened mode |
| 5 | Browsers with built-in VPN (Opera, Aloha) | Their VPN endpoints' domains are in the bypass list; detected; suspended in hardened mode | Mitigated; blocked in hardened mode |
| 6 | Proxy settings | The VPN network becomes the default and carries no proxy; Wi-Fi proxy detected and flagged; public proxy domains blocked | Mitigated |
| 7 | Hard-coded IPs | Cannot be seen by a DNS filter. HTTPS by bare IP mostly fails certificate checks. | Not blockable without a full tunnel (documented) |
| 8 | IPv6 | Filtering is by name, so AAAA queries are filtered the same as A queries; resolver IPv6 addresses are also routed into the tunnel | Blocked |
| 9 | Google Translate / cache / archive proxies | `translate.goog`, `webcache.googleusercontent.com`, archive.today family and `web.archive.org` blocked | Blocked |
| 10 | Image search | SafeSearch enforced for Google, Bing, DuckDuckGo, Yandex | Blocked for those engines; others mitigated by lists |
| 11 | Social apps (Reddit, X, Telegram, Tumblr) | Optional "Stricter" categories block them entirely. DNS cannot filter inside an allowed app. | Optional block; otherwise documented |
| 12 | Force-stop | Always-on restarts Sabr; hardened mode prevents force-stop. Until the restart, the phone is unfiltered | Mitigated; blocked in hardened mode |
| 13 | Clear data | Keystore key and state wiped → treated as protected when the service restarts; hardened mode prevents clearing data | Mitigated; blocked in hardened mode |
| 14 | Safe mode | Third-party apps don't run in safe mode; hardened mode adds `DISALLOW_SAFE_BOOT` | Blocked in hardened mode only |
| 15 | Airplane-mode toggling | The tunnel is independent of the network; the upstream follows the new network | Blocked |
| 16 | Changing date/time | Countdown uses the monotonic clock | Blocked |
| 17 | ADB | Hardened mode sets `DISALLOW_DEBUGGING_FEATURES`; in normal mode, ADB is a developer tool requiring USB access | Blocked in hardened mode |
| 18 | Uninstall | Always allowed in normal mode (honest exit); blocked in hardened mode until the countdown is finished | By design |
| 19 | Factory reset | Blocked from Settings in hardened mode; recovery-mode reset can never be blocked by an app | Mitigated by design |
| 20 | Second user | VPN is per user; hardened mode adds `DISALLOW_ADD_USER` | Blocked in hardened mode only |
| 21 | Work profile | Hardened mode adds `DISALLOW_ADD_MANAGED_PROFILE` | Blocked in hardened mode only |
| 22 | Explicit pictures inside apps | Guard's picture check covers what the model finds, see IMAGE-SHIELD.md | Mitigated if the user turns it on |
| 23 | Reels, Shorts and similar | Guard leaves the short-video screen by rules in `assets/guard`; an app update can break a rule | Mitigated if the user turns it on |
| 24 | A blocked page through an unknown resolver or proxy | Guard compares the browser's address bar with the blocklist | Mitigated for the browsers it knows |
| 25 | Turning Guard off in Android's accessibility settings | Android always allows it; detected and shown on the home screen | Detected only |
| 26 | Weakening Sabr in a weak moment | Countdown; with a trusted person's code set, 24 hours without the code | Blocked until the wait ends |

---

## 4. Ideas beyond the brief (built)

1. **Asymmetric friction** (§2.7): strengthening is instant, weakening waits.
2. **Keystore-signed state** instead of a stored password (§2.7).
3. **Second shield**: an optional family-safe upstream resolver.
4. **"I'm struggling" button**: opens the calm screen (verse, dhikr counter, streak) without starting any deactivation. Often that is all someone needs.
5. **Health dashboard**: every layer's real state is detected and shown, not assumed.
6. **Bypass-app detection** via a declared `<queries>` list (no broad package visibility needed), with suspension in hardened mode.
7. **Reproducible, auditable blocklists** pinned by commit and hash.
8. **Local-only counter** of blocked lookups today (a number only; never which domains).
9. **Prayer first**: prayer times, qibla and reminders offline, and apps that rest until the user has prayed. Sabr takes the user at their word.
10. **Return, not shame**: after a slip, a short path back (repentance, a trigger, one next step). The journal is encrypted, and one tap erases it.
11. **Someone you trust**: a friend holds a code. Nothing is sent to them, and a 24-hour wait keeps the user from ever being locked in.

---

## 5. Tests and what "done" means

- `core` unit tests (JUnit 4): domain normalisation (case, trailing dot, punycode, invalid input), subdomain matching, GCS encode/decode round trip and false-positive rate, IPv4/IPv6 + UDP parsing and checksums, DNS query parsing, NXDOMAIN/SERVFAIL/empty/rewrite responses, SafeSearch mapping, the decider (including fail-closed), the countdown (clock going backwards, reboot, leaving the screen, process death), signed state (tampering, missing key), asymmetric policy.
- Performance tests: lookup latency over 1M lookups on the real compiled list, and heap use.
- Instrumented tests on an API 34 emulator in CI: the VPN starts; blocked domains fail and allowed ones resolve; DoH hostnames and resolver IPs are blocked; SafeSearch rewrites; the countdown resets when the screen is left; fail-closed with a corrupt blocklist; screenshots of key screens.
- A CI shell test: reboot the emulator and assert protection comes back.
- Static checks: detekt (with ktlint formatting rules, zero issues allowed) and Android Lint (warnings as errors).
- **Done** = all of the above green in GitHub Actions on `main`, and a signed `v0.1.0` APK attached to a GitHub Release.

**Honest constraint:** the workspace this was written in cannot download the Android SDK, so Android code is compiled and tested on GitHub's servers. `core` is compiled and tested locally first.

---

## 6. Deviations from the original prompt, and why

| Prompt said | Done instead | Why |
|---|---|---|
| No README or docs in the repo | README, this plan and a progress log are in the repo | The project owner asked for the plan to be public. For an open-source privacy tool, a README is how people verify its promises. |
| Plan only in working notes | Plan published here | Same reason. |
| Random password the user never sees | Non-exportable Keystore HMAC key signing all state | Same goal, stronger: a password stored on disk can be read with root; a Keystore key cannot. |
| Hilt-style DI implied | Manual constructor injection | Smaller, simpler, equally testable (§2.2). |
| "Run every test locally before pushing" | `core` tests locally; Android tests in CI | The Android SDK is not reachable from this workspace. |
| ktlint and detekt | detekt with its bundled ktlint formatting rule set | One tool, one config, same rules. |
| Android only | Android + iOS | The project owner asked for all devices. |
| Lint with no exceptions | Four lint checks off: `GradleDependency`, `NewerVersionAvailable`, `AndroidGradlePluginVersion`, `OldTargetApi` (they depend on the date and network, so builds would not be reproducible), plus `BatteryLife` | A filter that must run all day legitimately asks to be exempt from battery optimisation, which is what `BatteryLife` warns about. |
