# DV-03 CP-3 — Exit Review

Date: 2026-12-20 · Decision: **DV-03 CP-3 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**

## What was asked vs delivered

| CP-3 requirement | Status |
|---|---|
| DV-RISK-002 secret prompt state non-saveable, identity-keyed, cleared on submit/cancel/timeout/replacement/disposal | Done (host-verified) |
| DV-RISK-002 no stale submission affects another prompt | Done (`SecretHygieneTest` cp3S06–S12, S19) |
| DV-RISK-016 mutable buffers, redacted `toString`, ownership rules, rejection/exception cleanup, broker release on disconnect, 3-attempt policy preserved | Done (host-verified) |
| DV-RISK-004 FLAG_SECURE on session, prompts, dialogs, profile editor; ownership registry; no leaks; idempotent; UI-thread | Done (host-verified logic; device run pending) |
| DV-02 HTML hash overflow | Done (fixed layout + wrap, markup validated) |
| Regression tests, all suites, lint, APKs, docs, evidence | Done (host) |
| On-device: instrumentation run, recents/screenshot/rotation manual checks | **Pending** — no device attached |

## Verification evidence (this run)

- `bash scripts/verify-host.sh --fresh` exit 0 (`VERIFY-HOST: PASS`), real exit codes parsed.
- 180/180 JVM tests: vnc-core 57, session 77, data 19, app 27; 0 failures, 0 errors.
- Lint 0 errors (9 warnings, 2 hints — pre-existing set).
- Debug APK 49,262,178 B, SHA-256 `5cf36089750377bd7135535f2f170b8d78bc28d742bc9bdba1ad74e3f45a07ec`, v2 signature verified, 16 KB ELF alignment OK.
- AndroidTest APK 1,409,223 B, SHA-256 `39d77c0e400cb241a3667b141938626b41dfc18b68f47fde8e258d5f04158b82`, signature verified.
- Repeated concurrency-sensitive runs: 10/10 exit 0 (`SecretHygieneTest` + `SecureFlagOwnersTest`, `--rerun-tasks`).
- All 144 pre-existing JVM tests preserved and passing; 36 new JVM tests added.
- `adb devices -l` → empty list; `git diff --check` clean.

## Conditions

1. Run `:app:connectedDebugAndroidTest` on a device/emulator (includes the 6
   `ScreenPrivacyInstrumentedTest` cases) and complete the manual checks in
   `DV03_CP3_DEVICE_ACCEPTANCE.md`.
2. Record device evidence in that file before upgrading DV-RISK-002/004/016
   from *Mitigated (host qualified)* to *Closed*.

## Risks / notes

- Immutable JVM `String`s (Compose TextField internals, sshj arguments, native
  callback return, encrypted-store input) cannot be erased; only mutable
  buffers are zeroed. Documented in `DV03_CP3_SECRET_LIFETIME.md`.
- Compose `TextField` cannot hold a zeroable buffer; state is dropped at the
  earliest compose boundary instead.
- CP-4 remains unstarted.
