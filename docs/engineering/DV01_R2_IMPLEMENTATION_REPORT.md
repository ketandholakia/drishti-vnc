# DV-01-R2 Implementation Report

**Date:** 2026-12-20
**Base:** `main` at `896c6f2` (DV-01 CP-0/CP-1 + R1)
**Working tree:** uncommitted DV-01-R2 changes (this checkpoint does not commit or push)

## 1. Changes Made in DV-01-R2

| File | Change | Reason |
|---|---|---|
| `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt` | `SessionEvents` error retention: keep the first 15 errors (`MAX_QUEUED_ERRORS - 1`) and always keep the most recent error in slot 16, replacing the previous last error in place | Close the gap found in F2: 16 earlier recoverable diagnostics could evict a later terminal error (`AUTH_FAILED`/`TLS_FAILED`/`PROTOCOL`) before it reached `SessionStateMachine.fail` |
| `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionEventsTest.kt` | 6 new deterministic regression tests: `hundredThousandResizeEventsStayBounded`, `errorSaturationPreservesRootCauseAndLatestError`, `errorsSaturatedThenDisconnectedPreservesTerminalOrder`, `duplicateErrorCallbacksStayBounded`, `resizeReplacementKeepsPostResizeFrameDeliverable`, `producerDoesNotBlockWhenCollectorIsCancelled`; `slowCollectorNeverCausesUnboundedQueueGrowth` now asserts first and latest error | Pin the retention and ordering contract |
| `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt` | Locate the repository root by walking up from the test working directory instead of assuming a fixed path | Make contract verification succeed from any Gradle working directory |
| `native/CMakeLists.txt` | `ExternalProject_Add` for OpenSSL and libvncserver uses `BUILD_JOBS` from `CMAKE_BUILD_PARALLEL_LEVEL` instead of hard-coded `NPROC=6` | Bound parallelism for the 6-core/8 GB host and honour the documented build variable |
| `docs/engineering/DV01_R2_EVENT_REVIEW.md` | Event-delivery review with the F1–F4 analysis and 23-event bound | Required review deliverable |
| `docs/engineering/evidence/DV01-R2-environment.md` | Linux/WSL2 environment qualification evidence | Required evidence |
| `docs/engineering/evidence/DV01-R2-native-build.md` | Native superbuild evidence (all three ABIs) | Required evidence |
| `docs/engineering/evidence/DV01-R2-build-results.md` | Build/test/lint/APK results summary | Required evidence |
| `docs/engineering/evidence/DV01-R2-test-results.md` | Per-module XML totals and 20× focused repeat results | Required evidence |
| `docs/engineering/evidence/DV01-R2-lint-results.md` | Lint totals, findings, failure-propagation check, CI consistency | Required evidence |
| `docs/engineering/evidence/DV01-R2-apk-verification.md` | APK metadata, libs, alignment, signature, SHA-256 | Required evidence |
| `docs/engineering/DV01_R2_ENVIRONMENT_REPORT.md` | Environment report | Required deliverable |
| `docs/engineering/DV01_R2_BUILD_QUALIFICATION.md` | Build qualification report | Required deliverable |
| `docs/engineering/DV01_R2_IMPLEMENTATION_REPORT.md` | This report | Required deliverable |
| `docs/engineering/DV01_R2_EXIT_REVIEW.md` | Checkpoint decision and manual smoke checklist | Required deliverable |
| `docs/engineering/DV00_RISK_REGISTER.md`, `docs/engineering/inventory/risks.csv` | Status/evidence updates for the seven tracked risks | Required register update |
| `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` | DV-01 completion evidence; DV-02 scope and status | Required roadmap update |
| `docs/engineering/README.md` | Document map entries and verification commands for DV-01-R2 | Keep entry points accurate (root `README.md` was already updated in CP-0 and was not changed in R2) |
| `docs/engineering/prompts/DV02_IMPLEMENTATION_PROMPT.md` | New self-contained DV-02 prompt | Required next prompt |

No production API, JNI signature, dependency, permission or manifest change was made in DV-01-R2.

## 2. SessionEvents Contract (F1–F4)

- **Bounded:** worst-case pending events = 1 Connected + 1 Disconnected + 1 SecurityChanged + 1 ServerCutText + 1 DesktopResized + 2 FramebufferUpdated + 16 Error = **23**. No unbounded growth was observed in tests (50,000 frames, 100,000 frames, 100,000 resizes).
- **Terminal-safe:** terminal events never share a dropping path with frame updates; error slot 16 always holds the newest error while slots 1–15 keep the root cause first.
- **Ordered:** `Connected` precedes updates; `SecurityChanged` is delivered through bursts; resize replacement still delivers a post-resize frame; `Disconnected` stays after queued errors.
- **Concurrent:** producers never block; consumer cancellation leaves a consistent queue; no lost wakeups.

Full analysis and test-to-requirement mapping: `DV01_R2_EVENT_REVIEW.md`.

## 3. JNI / Error-Kind Contract

`SessionContractsTest` (6 tests, all passing) verifies `VncErrorKind` ordinals/names against the C `error_kind` mapping, native callback descriptor wiring, and the bounded contract between `vnc_jni.c` and Kotlin. These tests run as part of the normal Gradle `:vnc-core:testDebugUnitTest` task; no scratch tests or Android stubs are counted.

## 4. Scope Boundaries

- No commits, pushes, branch changes, resets, cleans or destructive checkouts were performed.
- No unrelated feature work was started.
- No instrumented or emulator test was run (no device attached).
