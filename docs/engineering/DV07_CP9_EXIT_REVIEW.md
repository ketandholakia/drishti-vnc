# DV-07 CP-9 — Exit Review

Date: 2026-12-22 · Branch: `main` · Baseline HEAD: `c838885e4dd472de4fac97d6fe0e81ff0d734c2f`

## Decision

**HOST QUALIFIED — ACCEPTED WITH CONDITIONS (DEVICE ACCEPTANCE PENDING).**

All CP-9 host requirements are implemented and verified; no Android device was
attached, so TalkBack, font-scale and instrumented Compose semantics remain a
condition (DV-RISK-009 stays partially mitigated until DV-10).

## Evidence

| Gate | Result |
|---|---|
| `git diff --check` | clean |
| `bash scripts/verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | 342/342 (vnc-core 98, session 148, data 22, app 74) |
| New CP-9 JVM tests | 21/21 (`SessionColorsTest` 9, `SessionUiContractTest` 12) |
| Native C tests | `vnc_unit_tests` PASS, `vnc_framebuffer_tests` PASS (16 total) |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,721,974 bytes, SHA-256 `12e4e55c1ca0d2b857d779b0f85771015dd33b9157caf708e077577756b3b213`, signed |
| Instrumentation APK | 1,442,958 bytes, SHA-256 `4d0d8464a82610a71920879375e6a2876c410b243e050154c08cdc044c5e4e88`, signed |
| 16 KB ELF alignment | OK |
| Instrumented tests | Compiled; 4 `SessionAccessibilityInstrumentedTest` cases pending device |

## Requirements check

- Shared ≥ 48 dp control with `Role.Button` and `contentDescription` — implemented
  in `SessionControl.kt`, routed through toolbar/extra keys/sticky modifiers, JVM
  contract tested and instrumented test compiled.
- 11 sp labels raised — `DrishtiTypography` all styles ≥ 12 sp, asserted.
- Session strings extracted with positional args — asserted by source scan and
  resource-existence check.
- Error live region — `LiveRegionMode.Assertive` on the session error banner.
- Theme tokens ≥ 4.5:1 — 32 token pairs across light/dark asserted in
  `SessionColorsTest` (lowest text pair 4.58:1; focus indicator ≥ 3:1).
- Existing behavior and tests preserved — 321 prior JVM tests unchanged and green.

## Open items

1. Run `SessionAccessibilityInstrumentedTest` and manual TalkBack/font-scale/
   landscape checks during DV-10.
2. CP-10 (decomposition, adaptive layouts) remains planned.
