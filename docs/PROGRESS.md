# Progress log

Updated as work happens, so anyone, including a later work session, can see exactly where things stand.

## Done
- Plan, threat model and decisions: docs/PLAN.md
- `core` module: DNS packet and message codec, Golomb-coded blocklist, SafeSearch, query decider (fail-closed), countdown on a monotonic clock, signed state, strengthen/weaken policy. 68 unit tests pass locally.
- Blocklist compiler with pinned, hash-verified sources. Compiled result: 962,705 adult domains in 3.4 MB, 15,253 bypass domains.
- Detekt (with ktlint rules) passes with zero issues on all modules.
- Android app: VPN service, packet loop, upstream forwarding, Quick Settings tile, boot and update restart, notification, health checks, phone-maker guidance, hardened mode, onboarding, home, countdown, calm and hardened screens.
- Instrumented tests: end-to-end filtering, bypass vectors, countdown flow, screenshots, reboot resume.
- GitHub Actions CI publishing logs, reports and screenshots to `ci/build` and `ci/emulator` branches.

## In progress
- First CI run on GitHub: compile, Android Lint and emulator tests.

## Next
- Signed v0.1.0 release
- iOS app (Screen Time APIs)
