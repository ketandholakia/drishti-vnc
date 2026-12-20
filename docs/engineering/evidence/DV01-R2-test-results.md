# DV-01-R2 JVM Test Results

**Date:** 2026-12-20
**Runner:** Gradle 9.6.0 via `scripts/run-gradle.sh --no-daemon`

## 1. Full Suite (post-edit)

**Command:**
```bash
scripts/run-gradle.sh --no-daemon --max-workers=2 --console=plain \
  :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
  :data:testDebugUnitTest :app:testDebugUnitTest
```
**Exit code:** 0 — BUILD SUCCESSFUL

Totals computed from JUnit XML (`<module>/build/test-results/testDebugUnitTest/TEST-*.xml`):

| Module | Tests | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `vnc-core` | 52 | 52 | 0 | 0 | 0 |
| `session` | 21 | 21 | 0 | 0 | 0 |
| `data` | 19 | 19 | 0 | 0 | 0 |
| `app` | 15 | 15 | 0 | 0 | 0 |
| **Total** | **107** | **107** | **0** | **0** | **0** |

Per-class breakdown for `vnc-core`:

| Test class | Tests | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|
| `FrameProgressTest` | 9 | 0 | 0 | 0 |
| `KeySymsTest` | 6 | 0 | 0 | 0 |
| `SecurityTest` | 5 | 0 | 0 | 0 |
| `SessionContractsTest` | 6 | 0 | 0 | 0 |
| `SessionEventsTest` | 26 | 0 | 0 | 0 |

Baseline before DV-01-R2 edits: 101/101 (vnc-core 46, session 21, data 19, app 15). The six added tests are in `SessionEventsTest`.

## 2. Repeated Focused Tests (20×)

**Command per iteration:**
```bash
scripts/run-gradle.sh --no-daemon --max-workers=2 --console=plain \
  :vnc-core:testDebugUnitTest \
  --tests 'com.vittix.drishtivnc.core.SessionEventsTest' \
  --tests 'com.vittix.drishtivnc.core.SessionContractsTest' --rerun
```
Each iteration executed 32 tests (26 + 6), verified by the XML reports after the final run.

| Run | Result | Duration |
|---:|---|---:|
| 1 | PASS | 12s |
| 2 | PASS | 13s |
| 3 | PASS | 14s |
| 4 | PASS | 15s |
| 5 | PASS | 13s |
| 6 | PASS | 14s |
| 7 | PASS | 14s |
| 8 | PASS | 13s |
| 9 | PASS | 14s |
| 10 | PASS | 13s |
| 11 | PASS | 11s |
| 12 | PASS | 11s |
| 13 | PASS | 14s |
| 14 | PASS | 12s |
| 15 | PASS | 10s |
| 16 | PASS | 13s |
| 17 | PASS | 11s |
| 18 | PASS | 11s |
| 19 | PASS | 12s |
| 20 | PASS | 12s |

**Summary:** 20/20 iterations passed; 0 failures. 32 tests × 20 = 640 focused test executions, 0 failures.

## 3. Interpretation

All regression tests are deterministic Gradle JVM tests; no scratch tests, manual stubs or instrumented tests are counted.
