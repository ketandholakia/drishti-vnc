# DV-05 CP-7 — Performance Evidence

Date: 2026-12-21 · Host evidence only; no device or emulator attached.

No Android performance measurements are claimed. The following host results describe
the final tree (`bash scripts/verify-host.sh --fresh`, exit 0):

| Measurement | Result |
|---|---|
| Fresh JVM suite | 298 tests, 0 failures, 0 errors, 0 skipped (vnc-core 98, session 148, data 22, app 30) |
| Native C suites | `vnc_unit_tests` 8/8 PASS; `vnc_framebuffer_tests` 8/8 PASS |
| Repeated focused concurrency runs | 10 sequential runs, 163 tests each, 0 failures/errors/timeouts — see `DV05-CP7-jvm-tests.md` |
| Host microbenchmarks | None; ordering concurrency tests use deterministic barriers/ordering assertions, not sleeps |

## Ordering evidence added in final review

`SessionArchiverTest.cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure`
asserts the observed order: capture preview -> close session/socket -> close tunnel ->
encode PNG -> record usage. `cp7T09_deferredEncodingFailureAfterCloseStillRecordsNull`
asserts an encoder failure after closure still records `null` and does not skip closure.

## Pending device measurements (not fabricated)

First-frame latency, sustained FPS, `frameLock` wait time, resize allocation pause,
disconnect latency, slow-SQLite teardown timing, memory peaks at 1280x720, 1920x1080,
2560x1440 and 3840x2160, frequent dirty rectangles, repeated resizing and active
pan/zoom remain pending on a device/emulator. The repeatable scenarios and tooling are
defined in `DV05_CP7_PERFORMANCE_REPORT.md` and `DV05_CP7_DEVICE_ACCEPTANCE.md`.
