# DV-05 CP-7 Exit Review

Date: 2026-12-21 · Decision: **DV-05 CP-7 HOST ACCEPTED — DEVICE AND PERFORMANCE PENDING**

## Summary

| Check | Result |
|---|---|
| Host JVM tests (fresh) | 298/298 (vnc-core 98, session 148, data 22, app 30) |
| Native C tests | `vnc_unit_tests`: 8/8; `vnc_framebuffer_tests`: 8/8 |
| Repeated concurrency runs | 10/10 sequential runs, 163 tests each, 0 failures — `evidence/DV05-CP7-jvm-tests.md` |
| Android lint | 0 errors, 9 warnings, 2 hints — `evidence/DV05-CP7-lint-results.md` |
| Debug APK | 59,721,974 bytes, sha256 `77d47bca4a2599f224a58d9c606f1eb9b0382d220c7d60542b04c1aef05d073d` — `evidence/DV05-CP7-apk-verification.md` |
| Instrumentation APK | 1,433,822 bytes, sha256 `acc47651970d6dbaa6c4735c759cf2c0c0873c0d9be34457bf5416c7bcb20ed8` — `evidence/DV05-CP7-apk-verification.md` |
| `verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` — `evidence/DV05-CP7-build-results.md` |
| Device acceptance | Pending (no target attached) |
| Performance measurements | Pending device (host budgets documented) |

## Final review correction

Thumbnail PNG encoding moved after `closeSession()`/`closeTunnel()` via
`VncSession.prepareThumbnailEncoder` and `SessionArchiver`'s deferred encode path, so slow
encoding cannot delay socket shutdown. Two regression tests pin the order; the
pre-existing `cp6S17` race in `SessionOrchestrationTest` was stabilized. Fresh
verification was rerun after these changes: 298/298 JVM tests, lint unchanged, both APKs
verified and ZIP/ELF aligned.

## Risk status

- **DV-RISK-005:** Mitigated — limits enforced/parity-tested in Kotlin and C, checked
  allocation preserves old buffer on failure, allocation failure terminates session;
  device resize/OOM verification pending.
- **DV-RISK-006:** Mitigated — thumbnail capture/encoding and persistence moved off Main;
  native close precedes PNG encoding and persistence; duplicate teardown guarded;
  device timing pending.
- **DV-RISK-017:** Partially mitigated — resize allocation moved outside `frameLock`,
  dirty-rect copy stays atomic, thumbnail captured before close off Main; device
  lock-contention measurement pending.

## Open items

1. Device/emulator execution of instrumentation suites (CP-7 acceptance list).
2. Device performance measurements (median/p95/p99) per `DV05_CP7_PERFORMANCE_REPORT.md`.
3. Local CP-7 commit is created for this checkpoint (not pushed).
