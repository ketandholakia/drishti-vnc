# DV-01 Final Reconciliation

**Date:** 2026-12-20
**Branch:** `main`
**Checkpoint under review:** `1a593e7f7f421ee9dd91717019bc4575263c54fe`
**Previous base:** `896c6f2` (DV-01 CP-0/CP-1 + R1)
**Outcome:** Reconciliation passed. No production or test source change was required; the committed checkpoint already contains the full DV-01 regression coverage.

## 1. Unfinished work and working-tree inspection

`git status --short` at the start of DV-01-R4 showed exactly two modified tracked files and no untracked files:

```
 M vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt
 M vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionEventsTest.kt
```

The reflog contained only the clone (from `896c6f2`) and the checkpoint commit `1a593e7`; no stash or additional branch existed. The "two unfinished tasks" reported by the previous run were the two items left in its task list: (a) re-run the final verification checks after the restored test files were noticed, and (b) resolve the resulting test-count discrepancy. No other work item was open.

### Provenance of the two modified files

The working-tree content of both files was **byte-identical to `896c6f2`**:

```
git diff --stat 896c6f2 -- <both test files>   # empty output
git diff --stat HEAD -- <both test files>      # 2 files changed, 133 deletions(-)
```

The uncommitted modifications were therefore a restoration of the pre-R2 (`896c6f2`) test files, not new user work. They were produced when the previous run restored the test files while investigating why the R3 run saw 101 tests. `1a593e7` was a normal commit on top of `896c6f2`; it contains the R2 test additions (+127 lines in `SessionEventsTest.kt`, +10/-1 lines in `SessionContractsTest.kt`). The stale diff was exported for the record before reconciliation.

Reconciliation action: `git checkout HEAD --` on the two files restored them to the checkpoint content. The working tree is now clean at `1a593e7`.

## 2. Six-test discrepancy — exact comparison

Both runs executed the same four modules with `:testDebugUnitTest`. The 107 vs 101 difference is entirely **6 missing tests in `vnc-core`** (52 → 46), caused by the uncommitted restoration of the two test files to their `896c6f2` content. Session (21), data (19) and app (15) were identical in both runs. Test discovery and Gradle variants were unchanged; the R2 count of 107 was accurate for the committed source.

| # | Requirement | Class | Test method (present in `1a593e7`, line) | Purpose | Pre-R2 (`896c6f2` / stale working tree) | Reason for disappearance |
|---|---|---|---|---|---|---|
| 1 | DV01-R2-E01 | `SessionEventsTest` | `hundredThousandResizeEventsStayBounded` (`:400`) | 100,000 coalesced `DesktopResized` events stay at 1 pending entry and leave no pending frame | Absent | Test file restored to `896c6f2` |
| 2 | DV01-R2-E02 | `SessionEventsTest` | `errorSaturationPreservesRootCauseAndLatestError` (`:412`) | 20 errors saturate at `MAX_QUEUED_ERRORS` (16), keeping root cause (`err-0`, `err-1`) and the latest error (`err-19`) | Absent | Test file restored to `896c6f2` |
| 3 | DV01-R2-E03 | `SessionEventsTest` | `errorsSaturatedThenDisconnectedPreservesTerminalOrder` (`:427`) | Saturating errors then `Disconnected` keeps `Disconnected` last and retains first/latest errors | Absent | Test file restored to `896c6f2` |
| 4 | DV01-R2-E04 | `SessionEventsTest` | `duplicateErrorCallbacksStayBounded` (`:442`) | Repeated identical error callbacks stay bounded at 16 | Absent | Test file restored to `896c6f2` |
| 5 | DV01-R2-E05 | `SessionEventsTest` | `resizeReplacementKeepsPostResizeFrameDeliverable` (`:456`) | Frame, resize, frame, resize, frame delivers `Connected`, latest resize, post-resize frame and clears frame-pending state | Absent | Test file restored to `896c6f2` |
| 6 | DV01-R2-E06 | `SessionEventsTest` | `producerDoesNotBlockWhenCollectorIsCancelled` (`:477`) | After the collector is cancelled, 100,000 producer offers plus terminal events complete without blocking | Absent | Test file restored to `896c6f2` |

In addition to the six tests, the same restoration reverted two supporting edits in `1a593e7`:

- `SessionContractsTest.nativeSource()`: `896c6f2` used `File("..", "native/src/vnc_jni.c")`; `1a593e7` walks up from the test working directory so contract tests resolve from any Gradle module/working directory. All 6 `SessionContractsTest` tests existed in both trees; only the helper changed.
- `SessionEventsTest.slowCollectorNeverCausesUnboundedQueueGrowth`: the stale copy kept a two-line error assertion and an outdated `maxExpected` sum; `1a593e7` asserts the first error is `err-0` and the latest error is `err-99` and documents the 23-event bound. This was an assertion **strengthening**, not a weakening, and it was lost in the working tree.

### Cause determination

| Candidate cause | Verdict |
|---|---|
| Temporary agent modifications | Yes — the previous run restored the pre-R2 copies while diagnosing R3 |
| Restored user changes | No — content was identical to committed `896c6f2`, with no user-specific edits |
| Missing committed tests | No — all six are committed in `1a593e7` |
| Different test discovery / Gradle variants | No — same tasks and modules |
| Incorrect historical reporting | No — R2 `107/107` matches the committed source; R3 `101/101` matches the stale working tree |
| Actual coverage regression in commit | No — the regression existed only in the uncommitted working tree and is now removed |

## 3. Independent verification of the committed checkpoint

A detached worktree was created outside the active tree:

```
git worktree add --detach /tmp/dv01-verify-1a593e7 1a593e7f7f421ee9dd91717019bc4575263c54fe
bash scripts/run-gradle.sh --no-daemon --max-workers=2 --console=plain --stacktrace \
  :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest \
  :app:testDebugUnitTest --rerun-tasks
```

`BUILD SUCCESSFUL`, exit code 0, 102 tasks executed (all `--rerun-tasks`, real Gradle XML reports):

| Module | Tests | Failures/Errors | Skipped |
|---|---|---|---|
| `vnc-core` | 52 | 0 | 0 |
| `session` | 21 | 0 | 0 |
| `data` | 19 | 0 | 0 |
| `app` | 15 | 0 | 0 |
| **Total** | **107** | **0** | **0** |

`vnc-core` XML classes: `FrameProgressTest` 9, `KeySymsTest` 6, `SecurityTest` 5, `SessionContractsTest` 6, `SessionEventsTest` 26. The active working tree (stale files) produced 101/101 (vnc-core 46), matching the R3 report. Historical DV-01-R2 evidence reported 107/107, matching `1a593e7`.

## 4. Required coverage confirmation (committed baseline)

- **Event delivery:** 26 `SessionEventsTest` tests, including bounded queues, frame coalescing, resize ordering, clipboard coalescing, terminal ordering, concurrent producers and close idempotency.
- **Error saturation:** `errorSaturationPreservesRootCauseAndLatestError`, `errorsSaturatedThenDisconnectedPreservesTerminalOrder`, `duplicateErrorCallbacksStayBounded`, and the strengthened `slowCollectorNeverCausesUnboundedQueueGrowth`.
- **Terminal event retention:** `frameBurstFollowedByErrorDeliversError`, `frameBurstFollowedByDisconnectedDeliversDisconnected`, `errorsSaturatedThenDisconnectedPreservesTerminalOrder`, `errorFollowedByDisconnectedPreservesOrder`.
- **Resize and frame ordering:** `resizeDuringFrameBurstKeepsPostResizeFrameAndBoundsRepeatedResizes`, `resizeReplacementKeepsPostResizeFrameDeliverable`, `hundredThousandResizeEventsStayBounded`.
- **JNI descriptor contracts / native error mapping:** `SessionContractsTest` (6 tests: error-kind ordinals, unknown fallback, security constants, JNI callback descriptors, JNI export parity) plus `NativeCallbacks`-based descriptor checks in `vnc-core`.
- **No assertion weakened:** the only changed existing assertion moves from first-error-only to first-and-latest (`err-0` and `err-99`).
- **APK artifacts:** both previously built artifacts remain present with unchanged hashes: `app-debug.apk` 49,050,317 bytes, SHA-256 `ac24939527e86d523b97477c1f30dcda192aa7d90caa2154a309a131f16f0507`; `app-debug-androidTest.apk` 1,336,947 bytes, SHA-256 `a5afd59ec6da92c400c39ecd5aabbc234b578a5e1e5968826a3d00241067a4a4`.

## 5. Exit gate

- Six-test discrepancy explained: yes (stale `896c6f2` restoration of two test files).
- Required coverage preserved: yes, committed `1a593e7`.
- Committed baseline independently verified: yes, 107/107 in an isolated worktree.
- Unresolved regression: none.
- Existing user changes: none existed; the two modified files were verified as committed `896c6f2` content before restoration.
- Device qualification: still pending; no Android device attached (`adb devices -l` showed none).

Stage B (DV-02 CP-2) entry conditions are satisfied. A local commit containing only this reconciliation document is created; no production or test code changed in Stage A.
