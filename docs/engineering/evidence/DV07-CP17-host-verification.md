# DV-07 CP-17 A/B — Host Verification Evidence

Date: 2026-12-22 · Branch: `main` · Baseline: `485d230` / `99f77f5`

Command: `bash scripts/verify-host.sh --fresh` (sequential, single run)

| Gate | Result |
|---|---|
| Verdict | `VERIFY-HOST: PASS`, exit 0 |
| vnc-core JVM | 98 tests, 0 failures |
| session JVM | 148 tests, 0 failures |
| data JVM | 22 tests, 0 failures |
| app JVM | 108 tests, 0 failures (was 87; +21 CP-17 tests) |
| Total JVM | 376 tests, 0 failures, 0 errors, 0 skipped |
| Native C | `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS` (16 tests) |
| Android lint | 0 errors, 9 warnings, 2 hints (unchanged from CP-10) |
| Debug APK | `app-debug.apk`, 59,721,974 bytes, signed, SHA-256 `43c2de704624be8bef3d0a6e1a0a35ec1ca65462689ce8aa43a9c1e6ff1797b8` |
| Instrumentation APK | `app-debug-androidTest.apk`, 1,463,879 bytes, signed, SHA-256 `515c5627ca146034b70648065d75c605d81aa649e74a1f5d5893deb96b6481e9` |
| 16 KB ELF alignment | OK |

Additional checks before the run: `git diff --check` exit 0; `bash -n
scripts/verify-host.sh` exit 0; `bash scripts/verify-device.sh --preflight`
exit 2 — BLOCKED, no usable authorised Android target.

Instrumentation suites (`ConnectionDashboardInstrumentedTest`, 8 tests) are
compiled into the instrumentation APK but not executed: no device attached.
