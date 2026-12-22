# DV-07 CP-9 — Host Verification Evidence

Date: 2026-12-22 · Branch: `main` · Baseline HEAD: `c838885e4dd472de4fac97d6fe0e81ff0d734c2f`

Command: `bash scripts/verify-host.sh --fresh`

| Gate | Result |
|---|---|
| Exit code | 0 |
| Verdict | `VERIFY-HOST: PASS` |
| vnc-core | 98 tests, 0 failures |
| session | 148 tests, 0 failures |
| data | 22 tests, 0 failures |
| app | 74 tests, 0 failures (53 existing + 9 `SessionColorsTest` + 12 `SessionUiContractTest`) |
| TOTAL | 342 tests, 0 failures, 0 errors, 0 skipped |
| Native C | `vnc_unit_tests` and `vnc_framebuffer_tests` PASS (16 tests) |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,721,974 bytes, SHA-256 `12e4e55c1ca0d2b857d779b0f85771015dd33b9157caf708e077577756b3b213`, signature verified |
| Instrumentation APK | 1,442,958 bytes, SHA-256 `4d0d8464a82610a71920879375e6a2876c410b243e050154c08cdc044c5e4e88`, signature verified, 4 new instrumentation tests compiled |
| 16 KB ELF alignment | OK |

Notes:
- First fresh run failed lint with 3 `LocalContextGetResourceValueCall` errors in `SessionScreen.kt`; fixed by resolving clipboard strings with `stringResource`, then reran fresh (the run above).
- No Android device/emulator attached (`adb` not present); device acceptance remains pending (DV-10).
- Raw log: `DV07-CP9-verify-host.log`.
