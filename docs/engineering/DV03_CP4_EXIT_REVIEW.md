# DV-03 CP-4 Exit Review

Date: 2026-12-21
Decision: **ACCEPTED WITH CONDITIONS — CP-4 host qualified; device qualification BLOCKED (no device attached).**

## Evidence

| Check | Result |
|---|---|
| `git diff --check` | exit 0 |
| `bash scripts/verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | 195/195 (vnc-core 59, session 87, data 22, app 27) |
| Repeated focused reruns (10x) | SecurityTest, ClipboardSessionPolicyTest, ClipboardPolicyTest — see `evidence/DV03-test-results.md` |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,592,918 B, SHA-256 `edab793797e525aa4ec74529b483629fa6b34009b5e2ce082afa11dc05ed28b7`, signed, 16 KB OK |
| androidTest APK | 1,409,429 B, SHA-256 `607308d78115121844cb9e3ad3bbe766d6006fe6dfd25bdd5a4e5f1f33999dd6`, signed |
| `adb devices -l` | no device — instrumented tests BLOCKED |

## Risk disposition

- DV-RISK-003: Mitigated (host); on-device clipboard behaviour remains pending.
- DV-RISK-019: Mitigated — recurring advisory review recorded in `DV03_CP4_ADVISORY_REVIEW.md`.
- DV-RISK-020: Mitigated (host) — native downgrade consent built on all ABIs.
- DV-RISK-021: Mitigated (host) — validity and hostname vectors in `SecurityTest`.

## Conditions / follow-up

1. Run `scripts/run-emulator-tests.sh` and the instrumented suites on a device when available, including the `SessionTestDriver` transport-consent path (default deny).
2. Optional future hardening: per-transfer secret/OTP clipboard detection heuristic.
3. CP-3 behaviour preserved (secret buffers, `cp3S20`/`cp3S21`, FLAG_SECURE owners).
