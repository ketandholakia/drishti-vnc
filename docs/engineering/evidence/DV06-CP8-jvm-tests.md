# DV-06 CP-8 — JVM Test Results

Date: 2026-12-21 · `bash scripts/verify-host.sh --fresh`, exit 0 (`VERIFY-HOST: PASS`).

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 98 | 0 | 0 | 0 |
| session | 148 | 0 | 0 | 0 |
| data | 22 | 0 | 0 | 0 |
| app | 53 | 0 | 0 | 0 |
| **Total** | **321** | **0** | **0** | **0** |

## New CP-8 JVM tests

`app/src/test/java/com/vittix/drishtivnc/input/HardwareInputTest.kt` — 23 tests:
`cp8K01`–`cp8K12` (hardware key mapping, meta-state modifiers, repeat, release,
no-session guard), `cp8M01`–`cp8M10` (button masks, wheel mapping, hover
scaling/clamping, unchanged-event suppression, fractional scrolling, reset)
and `cp8M11` (`HoverDeltaTracker` relative-axis / absolute-delta fallback added
in the final review).

## Focused repeated runs

`./gradlew :app:testDebugUnitTest --tests 'com.vittix.drishtivnc.input.HardwareInputTest' --rerun-tasks`
executed 5 times: 5/5 PASS (22 tests each, 0 failures).

## Unchanged suites

Existing tests were not edited or removed. `TouchpadControllerTest` (touch path)
remains green.
