# DV-04 CP-5 — Implementation Report

Date: 2026-12-21 · Baseline: `7a383e46e6fa63cebb7db7cc82964df0c2310959`
Decision: **DV-04 CP-5 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**

## 1. Scope implemented

Repository-defined CP-5 (`DV04_IMPLEMENTATION_PROMPT.md`,
`DV00_DEVELOPMENT_ROADMAP.md`): **pure helper extraction from
`SessionViewModel` and `SessionScreen` into testable units, preserving
observable behaviour, with JVM tests for every extracted helper**
(DV-RISK-007, DV-RISK-011). CP-6 (collaborator split, `vnc_jni.c` split,
Room schema export) was not started.

## 2. Production changes

New pure helpers (all internal, no interfaces, no DI, Android-free except
the app-module enum mapping):

| File | Content |
|---|---|
| `session/.../ConnectionErrorEnricher.kt` | `enrichConnectionError(kind, raw, policy)` — verbatim `SessionViewModel.enrichError` |
| `session/.../ConnectionValidation.kt` | `INVALID_ENDPOINT_MESSAGE`, `isValidEndpoint(host, port)` |
| `session/.../TransportConsentPolicy.kt` | `TransportConsentDecision`, `transportConsentDecision(tunnelActive, policy)` |
| `session/.../CertificateDecisionPolicy.kt` | `invalidCertificateMessage`, `changedCertificateMessage`, `untrustedCertificateRejection` (deduplicates 3 rejection branches) |
| `app/.../ui/SessionPresentation.kt` | `sessionErrorTitle(kind)`, `clipboardUploadBlockedMessage(enabled)` |

Call-site edits:
- `SessionViewModel.kt`: endpoint validation (profile + legacy connect),
  transport-consent decision, certificate rejection/messages, error
  enrichment call. Private `enrichError` and `changedCertificateMessage`
  removed. Public API unchanged.
- `SessionScreen.kt`: error title call and clipboard blocked notice call.
  Private `errorTitle` removed. UI text byte-identical.
- `scripts/verify-host.sh`: expected test counts updated
  `session 87→113`, `app 27→30`.

Unchanged: all security policies, prompt identities/timeouts, SSH attempt
cap, secret-buffer ownership (`takePasswordBuffer`, `cp3S20`/`cp3S21`),
credential encryption, `FLAG_SECURE`, transport consent requirement,
certificate verification, clipboard consent/isolation, database schema,
dependencies, native code.

## 3. Tests added (29)

- `ConnectionErrorEnricherTest` — 10
- `ConnectionValidationTest` — 5
- `TransportConsentPolicyTest` — 5
- `CertificateDecisionPolicyTest` — 6
- `SessionPresentationTest` — 3

No existing test was edited, removed, skipped or weakened.

## 4. APK size investigation

See `DV04_CP5_APK_SIZE_ANALYSIS.md`. The CP-4 APK increase (~10.3 MB) was
10.46 MB of stale ZIP alignment padding from incremental native
repackaging, not content growth (+51,794 B real). A clean CP-5 assemble
yields 49,101,253 B debug APK.

## 5. Verification summary

| Check | Result |
|---|---|
| `git diff --check` | exit 0 |
| `bash scripts/verify-host.sh --fresh` (clean app outputs) | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | **224/224** (vnc-core 59, session 113, data 22, app 30), 0 failures/errors/skipped |
| Repeated focused concurrency/security runs | 10/10 exit 0 |
| Android lint | 0 errors, 9 warnings, 2 hints (unchanged) |
| Debug APK | 49,101,253 B, signed, 16 KB aligned |
| Instrumentation APK | 1,343,031 B, signed, 16 KB aligned, complete |
| `adb devices -l` | no device attached — instrumented execution pending |

## 6. Deferred / open

- Device/instrumented qualification: BLOCKED (no device attached); run
  `scripts/run-emulator-tests.sh` and manual checks in
  `DV04_CP5_EXIT_REVIEW.md` when a device is available.
- CP-6: `SessionViewModel` collaborator split, `vnc_jni.c` split, Room schema
  export + migration test.
- No git commit created (commits not authorized for this task).
