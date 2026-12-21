# DV-06 CP-8 — Exit Review

Date: 2026-12-21 · Branch: `main` · Baseline HEAD: `a034cdf5d2fca9f6fa32c8739344b57a2ed87db3`

## Decision

**HOST QUALIFIED — ACCEPTED WITH CONDITIONS (DEVICE ACCEPTANCE PENDING).**

All CP-8 host requirements are implemented and verified; no Android device was
attached, so hardware keyboard/mouse and immersive behaviour on a physical
target remain a condition (DV-RISK-018 stays open for device verification).

## Evidence

| Gate | Result |
|---|---|
| `git diff --check` | clean |
| `bash scripts/verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | 321/321 (vnc-core 98, session 148, data 22, app 53) |
| New CP-8 JVM tests | 23/23 (`HardwareInputTest`), including the final-review hover fix `cp8M11` |
| Native C tests | `vnc_unit_tests` PASS, `vnc_framebuffer_tests` PASS (16 total) |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,721,974 bytes, SHA-256 `ffe374cd92a42d419fe7e22a0138fe16c3b21992e26ee0b864cacfae09b6c768`, signed |
| Instrumentation APK | 1,437,944 bytes, SHA-256 `c75de57121df4e809aff324466f9078f9df3c1196e9a1189e7afa355e8652145`, signed |
| 16 KB ELF alignment | OK |
| Instrumented tests | Compiled; 7 `InputInstrumentedTest` cases pending device |

## Requirements check

- Hardware keyboard: key codes, meta-state modifiers, repeat, key-up and no-op
  without session — implemented and JVM-tested.
- External mouse hover, wheel, right/middle buttons — implemented and JVM-tested.
- Immersive mode toggle restores system bars and preserves FLAG_SECURE —
  implemented; instrumented test compiled.
- Existing touch mapping, security/privacy, framebuffer limits, teardown order,
  deferred thumbnails, off-main persistence and public API preserved.

## Open items

1. Execute `InputInstrumentedTest` and manual scenarios D1–D11 on a device in DV-10
   (see `device-qualification/`). DV-RISK-018 remains host-mitigated only.
2. Final review correction (2026-12-21): `ACTION_HOVER_MOVE` now derives relative
   deltas via `HoverDeltaTracker` (AXIS_RELATIVE_X/Y when provided, otherwise
   consecutive absolute positions anchored on hover-enter/reset) instead of
   treating absolute `AXIS_X/Y` as movement. Device re-confirmation is DV-10 D4.
3. Local commit of CP-8 changes after the final `verify-host.sh --fresh` pass.
