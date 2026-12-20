# DV-01-R2 Session Event Delivery Review

**Scope:** `VncSession.kt` (`SessionEvents`), `SessionViewModel` consumption,
`SessionStateMachine`, `NativeCallbacks`/`vnc_jni.c` producers.
**Source inspected:** `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt:468-590`.
**Verdict:** Contract satisfied after one targeted correction to error retention.

## 1. Implementation Summary

`SessionEvents` is an internal, synchronized `ArrayDeque<VncEvent>` holder with a
single-capacity wakeup `Channel`:

- `offer()` is non-blocking and called from the native callback thread; it only
  takes `lock`, mutates the queue and calls `wake.trySend(Unit)`.
- `events` is a cold `Flow` that polls under `lock`, emits outside the lock, and
  parks on `wake.receiveCatching()` only when the queue is empty.
- Coalescing rules:
  - `FramebufferUpdated`: at most one pending frame at a time, except one frame
    may sit on each side of a pending `DesktopResized` (max 2 frames).
  - `DesktopResized`: latest wins; a newer resize removes queued resizes and
    queued frames and clears `framePending`.
  - `ServerCutText`: latest wins.
  - `SecurityChanged`: latest wins.
  - `Connected` / `Disconnected`: at most one each.
  - `Error`: bounded to `MAX_QUEUED_ERRORS = 16`.

## 2. F1 — Queue Boundedness

Maximum pending events:

| Class | Max queued |
|---|---|
| `Connected` | 1 |
| `Disconnected` | 1 |
| `SecurityChanged` | 1 |
| `ServerCutText` | 1 |
| `DesktopResized` | 1 |
| `FramebufferUpdated` (one each side of a resize) | 2 |
| `Error` | 16 |
| **Total** | **23** |

The 23 bound is proven by inspection and by tests:
`slowCollectorNeverCausesUnboundedQueueGrowth` (slow collector, 50,000 frames,
100 resizes, 100 clipboards, 100 errors, security, connected, disconnected —
queue never exceeds 23), `hundredThousandConsecutiveFramesCoalesceToOne`
(100,000 frames, pending count 1), and `hundredThousandResizeEventsStayBounded`
(100,000 resizes, pending count 1). Consumer cancellation leaves a consistent
queue (`collectorCancellationLeavesQueueStateConsistent`) and producers never
block (`producerDoesNotBlockWhenCollectorIsCancelled`).

## 3. F2 — Error Retention (Correction Applied)

**Finding:** The R1 implementation retained the first 16 errors and dropped
every error after that. `VncErrorKind` does not distinguish fatal from
recoverable failures: `UNKNOWN` is used both by native fatal failures and by
Kotlin recoverable diagnostics (`"Framebuffer copy failed: …"`,
`"Could not allocate … framebuffer"` in `VncSession.reportError`). If 16
recoverable diagnostics were queued while no collector was draining (for example
a burst of framebuffer-copy failures), a later terminal error (e.g.
`AUTH_FAILED`/`TLS_FAILED`/`PROTOCOL`) was dropped. On resume the consumer would
see only diagnostics, and the terminal failure would never reach
`SessionStateMachine.fail`.

We did not invent severity semantics. Instead the retention policy was changed:

- The first `MAX_QUEUED_ERRORS - 1` (15) errors are retained in arrival order so
  the root-cause error still reaches `SessionStateMachine.fail` first.
- The 16th slot always holds the most recent error: once saturated, a new error
  replaces the last queued error in place (`queue[indexOfLast { it is Error }]`),
  preserving its relative position before any later `Disconnected`.

This keeps the bound at 16, keeps ordering, and preserves terminal failure
information after early diagnostics.

Deterministic tests added (`SessionEventsTest`):

- `errorSaturationPreservesRootCauseAndLatestError` — 20 errors: first is
  `err-0`, 16th slot is `err-19`, total 16.
- `errorsSaturatedThenDisconnectedPreservesTerminalOrder` — 32 errors then
  `Disconnected`: 16 errors (first `e-0`, last `e-31`) followed by disconnect.
- `duplicateErrorCallbacksStayBounded` — 100 identical errors stay bounded at 16.
- `slowCollectorNeverCausesUnboundedQueueGrowth` — asserts first `err-0` and
  last `err-99`.

## 4. F3 — Ordering and Concurrency

Verified and covered by tests:

| Requirement | Evidence |
|---|---|
| Connected precedes updates | `connectedFollowedByFrameBurstPreservesConnectedFirst` |
| Security changes observable | `frameBurstFollowedBySecurityChangedDeliversSecurityChanged` |
| Resize replacement ordering | `resizeDuringFrameBurstKeepsPostResizeFrameAndBoundsRepeatedResizes`, `resizeReplacementKeepsPostResizeFrameDeliverable` |
| Post-resize frame not suppressed; frame state not stuck | `resizeReplacementKeepsPostResizeFrameDeliverable` (pending count 3, `isFramePending` true then false after drain) |
| No lost wakeups | `frameArrivingDuringConsumptionTriggersFollowUpNotification`, `frameBurstFollowedByErrorDeliversError` |
| Close drains for active collector | `closeWithPendingEventsDrainsBufferedEvents` |
| Offers after close rejected | `offerAfterCloseReturnsFalseAndDoesNotMutateState` |
| Repeated close safe | `repeatedCloseIsIdempotent` |
| Cancellation does not deadlock producers | `producerDoesNotBlockWhenCollectorIsCancelled`, `collectorCancellationLeavesQueueStateConsistent` |
| Native callback threads never wait on consumers | `offer()` has no suspension points; only `synchronized` around O(n) deque operations |

Concurrent producer test (`concurrentProducersAndCloseMaintainInvariants`) uses
real threads and a `CountDownLatch` rather than sleeps.

Remaining property: the flow is cold; it is designed for a single collector per
session, matching `SessionViewModel` which launches one collection job per
active session and cancels it in `releaseSession`.

## 5. F4 — Repeat Verification

See `evidence/DV01-R2-test-results.md` for the 20× targeted rerun results
(`--rerun-tasks`, real JUnit executions, not UP-TO-DATE).
