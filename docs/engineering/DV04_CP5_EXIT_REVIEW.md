# DV-04 CP-5 Exit Review

Date: 2026-12-21
Decision: **DV-04 CP-5 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**

## Evidence

| Check | Result |
|---|---|
| HEAD / branch | `7a383e46e6fa63cebb7db7cc82964df0c2310959` on `main`, unchanged |
| `git diff --check` | exit 0 |
| `bash scripts/verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | 224/224 (vnc-core 59, session 113, data 22, app 30) |
| Baseline JVM tests | 195/195 preserved, none removed/weakened |
| Repeated concurrency-sensitive runs | 10/10 exit 0 |
| Android lint | 0 errors, 9 warnings, 2 hints (unchanged) |
| Debug APK | 49,101,253 B, signed, 16 KB aligned (clean build) |
| Instrumentation APK | 1,343,031 B, signed, 16 KB aligned, complete |
| `adb devices -l` | no devices — instrumented execution pending |

Evidence files: `evidence/DV04-CP5-build-results.md`,
`evidence/DV04-CP5-test-results.md`, `evidence/DV04-CP5-lint-results.md`,
`evidence/DV04-CP5-apk-verification.md`.

## Scope delivered

- Pure helpers extracted: `ConnectionErrorEnricher`, `ConnectionValidation`,
  `TransportConsentPolicy`, `CertificateDecisionPolicy`,
  `SessionPresentation` (`SessionViewModel` 1185→1120 LOC,
  `SessionScreen` 1241→1220 LOC).
- 29 new JVM tests covering every extracted helper.
- APK size increase CP-3 → CP-4 attributed: +51,794 B real content, 10.46 MB
  stale ZIP padding; clean build restores ~49.1 MB.
- Documentation: baseline review, APK analysis, architecture before/after
  (Mermaid), ownership matrix, test matrix, implementation report; risk
  register, `risks.csv`, roadmap and docs index updated.

## Behavior preservation

Public API of `SessionViewModel` and UI output of `SessionScreen` are
unchanged. Security behavior untouched: prompt identity/timeouts, SSH
3-attempt cap, `takePasswordBuffer` and `cp3S20`/`cp3S21`, credential
encryption, saved-state exclusions, `FLAG_SECURE`, transport consent,
certificate identity/trust, SSH host-key trust, clipboard consent and
session isolation. Existing tests all still pass.

## Unrelated finding

The CP-4 debug APK contained ~10.46 MB of stale ZIP alignment padding from
incremental repackaging — a build-artifact issue, not a source defect. No
production behavior was changed to address it; a clean assemble removes it.
Recommendation: clean `app/build` before producing distributable APKs.

## Risk status changes

- DV-RISK-007 (SessionViewModel god class): Open → **Open (partially
  mitigated, CP-5)**; collaborator split remains CP-6.
- DV-RISK-011 (no session orchestration JVM tests): **Partially Mitigated,
  advanced (CP-5)** — 224/224 host JVM tests including 29 new pure-helper
  tests; direct `SessionViewModel` orchestration tests and device execution
  remain open.

## Pending device checks (no device attached)

1. Run `scripts/run-emulator-tests.sh` (instrumented suites).
2. Connect with unencrypted fallback: confirm consent dialog appears for
   PREFER_ENCRYPTED, is skipped over SSH tunnel / ALLOW_UNENCRYPTED, is
   blocked for ENCRYPTED_ONLY; cancel → `TRANSPORT_CONSENT_DENIED`.
3. Certificate prompt: inspect message/title; reject unchanged and changed
   certificates and confirm error kind/message matches
   `CertificateDecisionPolicy` expectations.
4. Clipboard: toggle each of the four per-profile modes, background/foreground
   pause notice text, and cross-session isolation.
5. Error titles: verify on-screen titles match `sessionErrorTitle` for each
   displayed error kind.
6. Confirm `FLAG_SECURE` still blocks screenshots/recents.

## Deferred

- CP-6: `SessionViewModel` collaborator split, `vnc_jni.c` split, Room
  schema export and migration test, remaining DV-04 maintainability work.
- No git commit or push performed (not authorized for this task).

## Recommended commit message

`refactor(session,ui): extract testable pure policy and presentation helpers (DV-04 CP-5)`
