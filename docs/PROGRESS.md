# Progress log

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
