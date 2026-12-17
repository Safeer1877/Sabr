# Phase 0 review of Sabr 0.1.3

Scope: the brief in `docs/HANDOFF.md` §6, applied to commit `049432d` (code identical to the released `eeaecb7`).
Everything marked **proven** cites a test or a measurement in this document; everything else is marked **assumed** or **open**.
Nothing here was run on a phone. Android code was read, not executed.

## 0. Summary

The core is in better shape than the brief feared. The DNS parser, the packet codec and the countdown held up under more than a million generated cases (about 500,000 adversarial inputs and 800,000 model-based steps) without a crash, a hang or a fail-open answer. The serious problems are at the edges, where an unusual but realistic fault turns into either a broken internet (L1) or a quiet weakening (S2), and the app does not tell the user (S3).

Ranked by what would hurt users first:

| # | Finding | Invariant | Status in this PR |
|---|---|---|---|
| F1 | A transient blocklist load failure is cached for the life of the process (`AppContainer.kt:54`), and "Restart protection" is a no-op while a session exists (`SabrVpnService.kt:131`). The phone has no working DNS until the process dies. | L1, S3 | Open, Step 3 |
| F2 | When the upstream resolver is slow or down, queries queue without limit behind 32 workers that each block up to 12 s (`UpstreamDnsResolver.kt:41-43`). When the network returns, the queue answers questions apps stopped asking minutes ago, so the internet stays "broken" long after the network is back. | L1 | Open, Step 3 |
| F3 | Keystore loss or an unreadable state file (`Tampered`) resets settings to `protectedDefaults` (`ProtectionRepository.kt:26`): the countdown drops to 7 minutes, social blocking and the family resolver turn off, the hardened flag is lost and the streak restarts every time the screen redraws. The UI says "full protection is on". | S2, H1, N1 | Open, Step 3 |
| F4 | The blocklist header was not covered by its checksum. A flipped bit in `domainCount` or `riceBits` loaded without error and made the list match nothing. | S1 | **Fixed** (format `SABRGCS2`) |
| F5 | The shipped lists block 13 public suffixes in the adult list and 13 in the bypass list, and the bypass list blocks `web.archive.org`, `login.tailscale.com` and `nordaccount.com`. | L1 | Measured here; compiler fix belongs to the public-suffix thread |
| F6 | Older, validly signed states can be replayed (no anti-rollback). Exploitable only with root, because backup and device transfer are excluded. | S2 | Accepted risk, documented |
| F7 | The existing suite let a "CNAME check reads only the first record" mutant survive. | Test quality | **Fixed** (differential property test) |

## 1. Area 1: red team

### 1.1 Parsers and the packet boundary

New tests (all seeded, deterministic, plain JUnit 4, no new dependencies):

| Test | What it attacks | Cases |
|---|---|---|
| `dns/DnsWireAdversarialTest` | truncation at every byte of queries and responses; label lengths 63 to 255; names of exactly 255 and 256 bytes; compression pointers into the header, self-loops and two-hop loops; 200,000 random mutations of queries and responses through every parser entry point | about 200,500 |
| `filter/DnsFilterPropertyTest` | (a) 50,000 queries that put arbitrary bytes in front of a blocked name: dots inside labels, 0x20 case, Latin-1, NUL, soft hyphen, `ß`, `/`, `@`, across A, AAAA, HTTPS, CNAME and ANY. Property: never forwarded, answered NXDOMAIN or dropped. (b) 50,000 mutated upstream responses checked against an independent strict reference parser. Property: whenever Sabr passes a response through unchanged, the reference parser sees no blocked alias in it. | 100,000 |
| `packet/UdpPacketAdversarialTest` | every truncation for IPv4 and IPv6; stale bytes after the packet in the read buffer; IPv4 options and IHL below 5; IPv6 hop-by-hop, routing, fragment and destination-options headers; UDP length longer than, shorter than and below the header; 200,000 random mutations with random read lengths | about 200,000 |

Results: no exception, hang or fail-open case. Specific conclusions:

- **The checked name is a superset of the resolved name.** Sabr never forwards a reconstructed name; it forwards the client's original bytes and decides on `labels.joinToString(".")`. Every label suffix of the wire name is therefore a dot suffix of the checked text, IDN mapping only removes or folds characters (over-blocking), and anything `DomainName.parse` rejects is blocked as `INVALID_NAME`. The property test confirms this for every byte value.
- **Pointer loops** are bounded by `MAX_POINTER_JUMPS` and the 255-byte name budget; loops and header pointers make `readAnswers` return `null`, which the responder turns into SERVFAIL, never a pass-through.
- **Questions are uncompressed only** and must be exactly one; opcode and QR are checked. Labels with the 0x40 and 0x80 extended types are rejected.
- **IPv6 extension headers and all fragments are dropped.** That is safe (nothing is forwarded) but any OS that sends DNS with a hop-by-hop header would get no answer. Not observed on Android; noted.
- **Residual, by design:** responses are matched by ID and QR only, not by question (`DnsMessageReader.isResponseTo`). Spoofing needs an off-path guess of a 16-bit ID and a random port on a connected, per-query socket, so I did not change it. Requests with ANY, MX or other types for a SafeSearch host are forwarded (`DnsQueryDecider.kt:41`); no browser uses them for navigation.

**Where heavier tools would pay off.** Seeded property tests found everything a fuzzer would be likely to find in parsers this small (about 330 lines). Jazzer would add coverage guidance but also a dependency and a CI job; I recommend it only if TCP/53 (Step 5) adds a stream parser. A differential check against a production parser (for example dnsjava in test scope) is cheap to add later and would catch semantic drift rather than crashes.

### 1.2 Signed state and anti-tamper

Read: `SignedStateCodec`, `KeystoreStateSigner`, `ProtectionRepository`, `SharedPreferencesStateStore`, `data_extraction_rules.xml`, the manifest.

- **Canonicalisation and delimiters: sound.** Fields are numbers and booleans joined by `|`, the MAC covers the exact decoded bytes, and the field count is fixed. The new `ProtectionModelTest` changes every character of 200 random stored states: each edit is rejected or decodes to the identical state.
- **Domain separation: sound.** The key alias has one purpose and the version string `sabr-state-1` is inside the MAC'd payload. A key from another installation is rejected (tested).
- **Rollback: not prevented (F6).** There is no counter or nonce, so an older valid blob (for example one with `isOn=false`) verifies forever. Writing it needs access to the app's private files. `allowBackup=false`, `fullBackupContent=false` and data-extraction rules that exclude every domain for both cloud backup and device transfer close the non-root routes, and Keystore keys are never backed up. With root the user can already stop the VPN, so I accept the risk. A real fix would need Keystore-bound monotonic state, which Android does not offer to normal apps.
- **Async write window: small, and errs toward the older state.** `persist` updates memory first, then commits on a single writer (`ProtectionRepository.kt:66-68`). Death in that window restores the previous state: a weakening that just completed is undone (safe), and a "turn on" that just happened is lost (S3 only, and the UI would show protection off after restart). A failed save is logged but the UI keeps showing the unsaved state until the process dies. Assumed, not tested.
- **Keystore loss (F3).** `existingKey()` returns null, `verify` fails, the state is `Tampered`, and `currentProtection()` returns `protectedDefaults(wallClock())`: on, but 7-minute countdown, no social blocking, no family resolver, hardened flag off, and a new `protectedSince` on every call. The next write signs with a new key, so this "heals" into the weaker settings. Consequences:
  - S2: a user who chose a 60-minute countdown can now turn off after 7. The brief's own S2 text says unverifiable settings must be treated as fully protected.
  - H1: the home screen says "Settings could not be verified, so full protection is on" (`strings.xml:41`), which is not true.
  - N1: if the device is Device Owner, the restrictions stay applied but `hardenedMode=false`, so the countdown path that calls `release()` is no longer reachable until the user turns hardened mode back on and then off again. Recoverable, but nobody would guess it.
  - How often this happens is **open**. Known triggers: clearing app storage (then it is `Missing`, and everything else is wiped too), and Keystore resets on some OEM firmware updates. Whether Settings > Security > "Clear credentials" deletes app-generated keys on current Android is something Step 3 must measure, not assume.

### 1.3 Hold-until-loaded

Traced `SabrVpnService.ensureTunnel` → `DnsTunnel.readPacket` → `DnsResponder`.

- **No fail-open path.** Until `filterReady` completes, the decider sees `FilterRules.Unavailable` and would block; in practice the held coroutines wait on `filterReady.join()` first (`DnsTunnel.kt:72-73`). After a failed load every query is `FILTER_UNAVAILABLE`. Exceptions inside a query coroutine are logged and the query gets no answer.
- **No deadlock.** Held queries suspend; they do not hold a thread. The loader runs on plain `Dispatchers.IO` (`SabrVpnService.kt:151`), outside the 32-wide limited pool, so it cannot be starved by held queries.
- **Unbounded held queries: real but minor while loading.** Each held coroutine keeps one datagram copy, and the load takes well under a second. The serious unbounded queue is F2, after loading.
- **Unavailable cached forever (F1): confirmed.** `FilterRulesLoader.load()` catches everything and returns `Unavailable`; `by lazy` stores it. A transient I/O failure while mapping the asset makes every lookup NXDOMAIN until the process dies. "Restart protection" calls `onStartCommand`, which returns early because a session exists. S1 holds; L1 and S3 do not.
- **A hung load is never reported.** `reportRunningWhenReady` waits on `filterReady` without a timeout, so the UI shows "not running" and offers a restart that does nothing.
- **Stale sessions.** `closeSession()` does not cancel the old session's held or in-flight coroutines (only `onDestroy` cancels `workers`). They finish against a closed descriptor, which is harmless if Android invalidates the `FileDescriptor` on close (assumed), but they share the 32 workers with the new session.
- **Service destroyed while loading:** `workers.cancel()` cancels held queries (clients time out), and the blocking load finishes in the background and fills the lazy value. Safe.

## 2. Area 2: state × event × fault matrix

States: Missing (M), Tampered (T), Valid on (On), Valid off (Off), each with or without a pending countdown (P) and the hardened flag (H). Proven means a test asserts it; the instrumented tests are in `app/src/androidTest`, the scripts in `scripts/`.

| State | Event / fault | Outcome | Invariants | Status |
|---|---|---|---|---|
| Any | Weakening request | Countdown at the current length, on a monotonic clock | S2 | **Proven**: `ProtectionModelTest` (2,000 random sequences × 200 steps against true time), `ProtectionStateMachineTest` |
| Any | Strengthening request | Applied instantly, pending cancelled | S2 | **Proven**: same |
| On+P | Confirm before the end | Rejected | S2 | **Proven**: `CooldownFlowTest.theChangeCannotBeConfirmedBeforeTheCountdownEnds` |
| On+P | Leave the screen | Countdown cancelled | S2 | **Proven**: `CooldownFlowTest.leavingTheScreenResetsTheCountdown` |
| On+P | Reboot mid-countdown | Pending discarded, stays on | S2 | **Proven** in core (`CooldownTest`, model test); on device **assumed** |
| On+P | Boot count unreadable (−1) | Still cannot finish early: `elapsedRealtime` restarts at 0, so completing needs the full duration within the new boot | S2 | **Proven**: `ProtectionModelTest` (unknown boot count) |
| On+P | Process death after start, before write | Pending lost or kept; either way protected | S2 | **Proven** in core (`a countdown survives process death through the signed store`); the write window itself **assumed** |
| On→Off | Process death between memory and disk | Restarts on | S2 | **Assumed** (reasoned from single-writer ordering) |
| Off→On | Process death between memory and disk | Restarts off although the user turned it on | S3 | **Assumed**; open |
| On | Save fails (disk full) | UI shows the unsaved state; reverts on restart | S3 | **Assumed**; open |
| T | Any | Defaults: 7 min, social off, family off, H off | S2, H1, N1 | **Assumed**, F3; Step 3 test with a debug-only Keystore delete |
| M | `pm clear` / Clear storage | All settings wiped; Always-on (if set) restarts protection with defaults | S2 vs N1 | **Assumed**. In normal mode this equals uninstall (allowed by N1). In hardened mode Android should refuse Clear storage for an active admin: **assumed**, must test |
| M | Backup/restore, device transfer | Nothing restored | S2 | **Assumed** from rules; Step 3 should run `bmgr` against them |
| Any | Keystore loss after an OS update | Becomes T | S2 | **Open** (F3) |
| On | Reboot | Protection resumes; no blocked name resolves in the window | S1 | **Proven**: `scripts/reboot-test.sh` |
| On | Always-on start (no UI) | Starts and filters | S1 | **Proven**: `scripts/always-on-test.sh` |
| On | Always-on with lockdown | DNS works, every connection refused | L1 | **Proven** (negative control): `always-on-test.sh` |
| On | Private DNS Strict | Nothing resolves; warning shown | L1, S3 | **Proven**: `scripts/private-dns-test.sh` |
| On | VPN disconnected in Settings (consent kept) | Re-armed after 1.5 s | S3 | **Assumed** (no test drives `onRevoke`) |
| On | Consent revoked (another VPN) | Notification "revoked", service stops | S3 | **Assumed** |
| On | Profile deleted / secondary user | Other profile runs outside the VPN | S1 | **Open**; see Area 6 |
| On | Blocklist corrupt or missing | Every lookup blocked | S1 | **Proven**: `FilterAssetsTest.corruptedBlocklistFailsClosed`, `missingBlocklistFailsClosed`, `GolombCodedSetPropertyTest` |
| On | Blocklist load fails once | Blocked until process death; restart does nothing | L1, S3 | **Open**, F1 |
| On | Upstream down for minutes | Unbounded backlog, stale answers after recovery | L1 | **Open**, F2 |
| On | Concurrent UI, tile and receiver events | Repository methods are `@Synchronized`; reads are lock-free snapshots | S2 | **Assumed**; candidate for deterministic interleaving tests |
| On+H | Countdown to off completes | `release()` relinquishes Device Owner | N1 | **Assumed**; no CI provisions a Device Owner |
| T+H | Any | Restrictions stay, release path hidden | N1 | **Assumed**, F3 |
| Any | Recovery-mode factory reset | Not blockable by `DISALLOW_FACTORY_RESET` | N1 | **Assumed** (platform behaviour) |

Where exhaustive testing pays off: the pure state machine is now covered by model-based tests. The remaining risk lives in `ProtectionRepository` (memory versus disk, Missing/Tampered handling) and the service lifecycle. Step 3 should move the repository's decisions (what `Tampered` means, what to persist) into `core` behind the existing `StateStore` and `StateSigner` interfaces, so the same model test can run with a fault-injecting store (fail, lose the last write, lose the key). The service interleavings (start, revoke, destroy, recovery) are better served by a small number of debug-only fault-injection scenarios on the emulator than by a simulator.

## 3. Area 3: data (measured; the compiler fix is in a separate thread)

I checked the **shipped** v0.1.3 assets (APK SHA-256 `43b73a80…93f1`, matching `SHA256SUMS`) against the Public Suffix List (10,602 rules, `main` on 17 Dec 2026) and the CrUX global top 1,000,000 origins (`zakird/crux-top-lists`, `current.csv.gz`), probing every host and all of its parents (8,486,795 probes):

- **Hash collisions: 0** on public suffixes and on the 1M origins, for all three sets. Every match was traced back to an entry in the pinned source files. Expected collisions at 2⁻²⁶ per probe were about 0.13 per set, so this is consistent with the theory, not proof that none exists.
- **Public suffixes blocked:** adult 13 (`co.cz`, `cpanel.site`, `cutegirl.jp`, `dynu.net`, `eu.cc`, `in.net`, `mex.com`, `pussycat.jp`, `sa.com`, `sex.hu`, `sex.pl`, `szex.hu`, `tochigi.jp`), bypass 13 (`eth.link`, `localto.net`, `localtonet.com`, `ngrok-free.app`, `ngrok-free.dev`, `ngrok.app`, `ngrok.dev`, `ngrok.io`, `ngrok.pizza`, `ngrok.pro`, `torproject.net`, `translate.goog`, `tunnelmole.net`). `translate.goog` is in the curated fixtures, so it is deliberate.
- **Top sites blocked:** adult 26,291 of 1M (238 in the top 1,000 bucket), bypass 652, social 58. In the bypass list's top 10,000 there are proxy sites as intended, plus three that need an explicit decision: `web.archive.org` (research and journalism), `login.tailscale.com` (work VPNs) and `nordaccount.com` (account management, not the VPN itself).
- **A TLD collision would block a whole country.** `GolombDomainMatcher` probes every parent, including the TLD. The PSL check in the compiler must therefore run against the **compiled** set, not only the raw entries, so a hash collision on `com` or `pk` fails the build.

Recommendations for the allowlist design, agreeing with the brief: exact-host user entries only, adult category only, never bypass or SafeSearch hosts, capped, stored inside the signed state and gated by the countdown. Two additions: (1) the curated allowlist should also be checked against the compiled set in CI, because an allowlisted host that collides with a blocked hash must still resolve; (2) CNAME targets of allowlisted names should still be checked against the bypass list, otherwise an allowlist entry becomes a tunnel.

## 4. Area 4: measurement

Not measured on a device in this phase. What I can say from the code:

- **Algorithmic cost dominates the JVM figure.** A lookup does one probe per label suffix (4 for `cdn1.images.example1.org`), each decoding on average half a 64-value block, and every value is read bit by bit (`RiceReader.readBit`, 26 remainder bits plus the unary part). That is roughly 4 × 32 × 28 ≈ 3,600 bit reads per lookup, with a `ByteBuffer.get` every 8 bits. 5.9 µs on a desktop JVM (`BlocklistPerformanceTest`, this session) is consistent with that.
- **The 73–202 µs on CI is from a debuggable build**, where ART restricts JIT optimisation. My hypothesis is that most of the 30× comes from that, not from runner noise or cold page faults. It is unproven; `androidx.benchmark` on a non-debuggable build will settle it.
- **Cheap wins if needed:** read the 26-bit remainder with one 64-bit word read; use blocks of 16 (index grows from 240 KB to about 960 KB); skip the TLD probe. None is worth doing before a real benchmark.
- **Disk churn:** `BlockCounter.onBlocked` commits SharedPreferences on every blocked query. Batch it (for example once per second); it is also a lock on the query path.

## 5. Area 5: does the test suite catch realistic bugs?

I injected the brief's example bugs by hand (PIT needs Maven Central from Gradle, which is a Step 3 CI job):

| Injected bug | Old suite (74 tests) | New suite (95 tests) |
|---|---|---|
| CNAME check reads only the first answer record | **survived** | killed by `DnsFilterPropertyTest` |
| Countdown length taken from the requested settings instead of the current ones | killed | killed (also by `ProtectionModelTest`) |
| Header field corruption (`domainCount`, `riceBits`) accepted | **survived** (and was the real code) | killed and fixed |
| Rice decoding off by one at block boundaries | killed only for 128 values | killed exactly for 300 random configurations by `GolombCodedSetPropertyTest` |
| Countdown trusting boot count −1 | n/a | shown harmless by `ProtectionModelTest` (see the matrix) |
| SafeSearch not applied to HTTPS records | killed (`DnsQueryDeciderTest`) | killed |
| Mismatched upstream ID accepted | killed (`DnsResponderTest`) | killed |

**Supply chain:**

- GitHub Actions were pinned by tag. This PR pins every action in `ci.yml` and `release.yml` by commit SHA, resolved with `git ls-remote` on 17 Dec 2026, with the tag in a comment.
- `gradle-wrapper.properties` has no `distributionSha256Sum` (the session could not reach `downloads.gradle.org` to read it) and there is no `gradle/verification-metadata.xml`. Both belong in Step 3.
- The CI workflow grants `contents: write` to every job, including the third-party emulator runner, because results are pushed to `ci/*` branches. Narrow it to the publish step's job, or move the push into a separate job that runs no third-party code.
- Reproducibility is unproven, as the brief says.

## 6. Area 6: the unasked questions

- **The assumption I'm most comfortable with but haven't stress-tested:** that Android delivers every DNS lookup of every app in the user's profile to Sabr. Chrome's built-in resolver, Android's own DoT and apps with their own DNS were covered, but per-app VPN exclusions set by other device-management tools and the "Private DNS: automatic" upgrade on networks whose DNS server supports DoT were not.
- **What would wake me first with 10,000 users:** F1 and F2. Both show up as "Sabr broke my internet" on flaky mobile networks, and the only fix a user knows is uninstalling. On Xiaomi and Oppo, the second most likely failure is the service being killed without Always-on; the app detects that only when it is opened.
- **Profiles: confirmed as the biggest real-world bypass.** A VPN applies to one user profile. Android 15 Private Space, work profiles, secondary users, Samsung Secure Folder and Dual Messenger (which is a separate profile) all run outside Sabr. Hardened mode blocks adding users and managed profiles but not `DISALLOW_ADD_PRIVATE_PROFILE` (API 35) or clone profiles. In normal mode Sabr cannot close this; it must say so in "Honest limits" (H1) and detect existing profiles where Android allows it.
- **Play policy:** `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, the `specialUse` foreground service and Device Owner all need a declaration or a `play` flavor without them, as the roadmap says.
- **Clever over-engineering to avoid:** fuzzing infrastructure beyond the property tests above, anti-rollback beyond what backups already block, and a home-made TCP stack.
- **Where an advanced technique raises the ceiling:** model-based testing of the repository with fault-injecting stores (cheap, high value), and a compiled-set check against PSL plus a never-block corpus in CI (cheap, catches whole-namespace outages).

## 7. Revised Step 3 strategy

Step 3 should be about liveness and honesty first, then the allowlist. In order:

1. **Self-healing filter load (F1).** Cache only `Ready`; on `Unavailable`, retry with backoff (for example 1, 2, 5, 10 s, then every minute) and let "Restart protection" force a reload and rebuild the session. Report a load that has not finished after 10 s as a visible problem. Test with a debug-only asset source that fails N times.
2. **Bounded, deadline-aware query path (F2).** Give each query a deadline of about 5 s from arrival; drop it unanswered if it is still queued at the deadline. Cap in-flight plus queued queries (for example 512, drop newest). Try upstream servers with shorter timeouts (2 s) and cancel the remaining attempts once one answers. Cancel the old session's queries in `closeSession()`. Unit-test the queue in `core` with a fake upstream.
3. **Honest tampered state (F3).** Decide with the owner what "fully protected" means; implemented in Step 3 as: on, 60-minute countdown, hardened flag kept true while the app is still Device Owner, and `protectedSince` frozen at first detection. Social blocking and the family resolver stay off, because they change what the user sees and which third party receives their lookups (P1), which only the user may choose. Fix the "full protection is on" text to match. Move this logic into `core` and extend `ProtectionModelTest` with a fault-injecting store and signer.
4. **Compiled-set checks in CI.** Fail the build when the compiled sets match any PSL suffix (including TLDs), any entry of a "must never block" list, or any curated-allowlist host. The public-suffix thread's compiler guard covers the raw entries; this covers collisions.
5. **Allowlist** as in §3, after 1 to 4.
6. **Device tests** for the open matrix cells: debug-only fault injection (kill tunnel, kill upstream, fail save, delete Keystore key), `pm clear`, `bmgr` backup and restore, and `onRevoke`.
7. **Release-build smoke test and benchmarks**: as in the brief, with `androidx.benchmark` replacing the 250 µs assertion.
8. **Supply chain**: wrapper checksum, dependency verification, narrower workflow permissions. Actions are already pinned here.

What I would drop from Step 3: nothing. What I would add: items 1 to 3, which the current roadmap does not have.

## 8. Changes in this PR

- `GolombFormat`, `GolombCodedSet`, `GolombCodedSetWriter`: the checksum now covers the header fields as well (format magic `SABRGCS2`). Assets are compiled at build time by the same code, so nothing else changes.
- Removed `DomainName.isSameOrSubdomainOf` (dead code) and its test.
- New tests: `GolombCodedSetPropertyTest`, `DnsWireAdversarialTest`, `DnsFilterPropertyTest`, `UdpPacketAdversarialTest`, `ProtectionModelTest`. `core` now has 95 tests, all passing locally.
- GitHub Actions pinned by commit SHA.

The scripts used for §3 were one-off and read only public data; they are not in the repository, because they download a 9 MB corpus.
