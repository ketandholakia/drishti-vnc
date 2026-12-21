# DV-05 CP-7 — JVM Test Results

Date: 2026-12-21 · Final tree, `bash scripts/verify-host.sh --fresh`, exit 0.

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 98 | 0 | 0 | 0 |
| session | 148 | 0 | 0 | 0 |
| data | 22 | 0 | 0 | 0 |
| app | 30 | 0 | 0 | 0 |
| **Total** | **298** | 0 | 0 | 0 |

Baseline before CP-7 was 257/257 (vnc-core 67, session 138, data 22, app 30).
CP-7 adds 41 JVM tests: 31 in vnc-core (framebuffer limits, controller, session
framebuffer/callback/parity) and 10 in session (orchestration teardown/ordering and
archiver tests), including the two deferred-encoding tests added in final review.

## Focused concurrency regression runs (10 sequential runs)

Command per iteration (each with `--rerun-tasks`, run sequentially, no overlapping
Gradle builds):

```
./gradlew :session:testDebugUnitTest :vnc-core:testDebugUnitTest \
  --tests 'com.vittix.drishtivnc.session.SessionOrchestrationTest' \
  --tests 'com.vittix.drishtivnc.session.SessionArchiverTest' \
  --tests 'com.vittix.drishtivnc.core.FramebufferControllerTest' \
  --tests 'com.vittix.drishtivnc.core.VncSessionFramebufferTest' \
  --rerun-tasks
```

| Run | Exit | Elapsed | Tests | Failures | Errors | Skipped | Timeouts |
|---|---|---|---|---|---|---|---|
| 1 | 0 | 15s | 163 | 0 | 0 | 0 | 0 |
| 2 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |
| 3 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |
| 4 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |
| 5 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |
| 6 | 0 | 6s | 163 | 0 | 0 | 0 | 0 |
| 7 | 0 | 6s | 163 | 0 | 0 | 0 | 0 |
| 8 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |
| 9 | 0 | 8s | 163 | 0 | 0 | 0 | 0 |
| 10 | 0 | 7s | 163 | 0 | 0 | 0 | 0 |

Per-class results on the final iteration (163 total, 0 failures/errors/skipped). Gradle's
`--tests` filter applies to the task it follows, so the `:session` task ran its full
suite (148 tests, including `SessionOrchestrationTest` 14 and `SessionArchiverTest` 10)
and the `:vnc-core` task ran the two filtered framebuffer classes (15 tests):

| Class | Module | Tests |
|---|---|---|
| Session module (all 15 classes, incl. `SessionOrchestrationTest` 14, `SessionArchiverTest` 10) | session | 148 |
| `FramebufferControllerTest` | vnc-core | 11 |
| `VncSessionFramebufferTest` | vnc-core | 4 |
| **Total executed per iteration** | | **163** |

## Test corrections made during final review

- Added `SessionArchiverTest.cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure`
  and `cp7T09_deferredEncodingFailureAfterCloseStillRecordsNull` (pin the teardown ordering fix).
- `SessionOrchestrationTest.cp6S17` waited for `activeSession` but immediately asserted
  `startCount == 1`; the first fresh rerun exposed this pre-existing race (1 failure,
  `startCount` 0). The test now awaits `startCount == 1` before asserting, matching the
  other orchestration tests; no production behaviour was changed for it.

Instrumented tests compiled into the androidTest APK were not executed — no Android
device is attached.
