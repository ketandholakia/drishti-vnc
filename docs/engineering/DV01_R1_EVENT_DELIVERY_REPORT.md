# DV-01-R1 Event Delivery Report

**Scope:** `NativeCallbacks` → `VncSession` → `SessionEvents` → `Flow` → `SessionViewModel` → `SessionStateMachine` → UI state.
**Note:** JVM tests verify notification delivery, ordering, coalescing, bounds, and shutdown invariants only — they do not prove actual Android `Bitmap` rendering.

## 1. End-to-End Event Path

1. **Native thread (`native/src/vnc_jni.c`)**: invokes `NativeCallbacks` on the single `dvnc-rfb` pthread. Callbacks cannot suspend.
2. **`VncSession.kt`**:
   - `onConnected()` → `channel.offer(VncEvent.Connected)`
   - `onDesktopResized(w, h)` → swaps `bitmap` under `frameLock`, resets `pendingDirty`, `progress`, `_firstFrameReady`, then `channel.offer(VncEvent.DesktopResized(w, h))`
   - `onFramebufferUpdated(x, y, w, h)` → copies dirty rect in C via `NativeVnc.renderRect` under `frameLock`, unions into `pendingDirty`, updates `_firstFrameReady`
   - `onFrameFinished()` → pops `pendingDirty` under `frameLock`, calls `channel.offer(VncEvent.FramebufferUpdated(dirty, now))`
   - `onSecurityChanged(state, ard)` → `channel.offer(VncEvent.SecurityChanged(...))`
   - `onServerCutText(data)` → `channel.offer(VncEvent.ServerCutText(ClipboardText.fromLatin1(data)))`
   - `onCursorShape(...)` → writes directly to `_cursor: MutableStateFlow<RemoteCursor?>` (bypasses `SessionEvents`; inherently latest-value conflated, max 1 pending)
   - `onError(...)` / `reportError(...)` → sets `_firstFrameReady = false`, `channel.offer(VncEvent.Error(...))`
   - `onDisconnected()` → sets `_firstFrameReady = false`, guarded by `disconnectedSent.compareAndSet(false, true)`, calls `channel.offer(VncEvent.Disconnected)`
3. **`SessionEvents` (`VncSession.kt:450-564`)**: single-lock bounded mailbox with a `Channel<Unit>(capacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)` wakeup signal.
4. **`SessionViewModel.kt:528-530, 627-687`**: collects `session.events` on `viewModelScope` and checks `if (session !== _activeSession.value) return` so stale sessions cannot mutate replacement session state.
5. **`SessionStateMachine.kt`**: compare-and-set transitions; once `fail()` or `disconnected()` moves state to `Closed`, subsequent `fail()`/`disconnected()` calls are no-ops.
6. **`RemoteSurfaceView.kt:117-125, 235`**: draws the **entire** `Bitmap` on each invalidation (`s.drawFrame(canvas, matrix, paint)`).

## 2. Findings on Prior DV-01 Implementation

Prior code used `Channel<VncEvent>(Channel.UNLIMITED)` + `AtomicBoolean framePending` cleared in `receiveAsFlow().map { ... }`.

| Issue | Severity | Finding | Remediation |
|---|---|---|---|
| Unbounded non-frame queue | Medium | `Channel.UNLIMITED` had no cap on `ServerCutText` (up to `MAX_CUT_TEXT` = 1 MiB each in `vnc_jni.c:68`), `DesktopResized`, or repeated `Error` events if the consumer stalled or was absent. | Replaced with bounded single-lock `ArrayDeque` coalescing replaceable events and capping queued errors at 16. |
| Separate `framePending` and `trySend` | Low–Medium | `framePending.compareAndSet(false, true)` and `queue.trySend(event)` were not atomic, and the `ChannelResult` was discarded; a concurrent close could leave `framePending = true`. | Moved `framePending`, queue mutation, and `wake.trySend(Unit)` inside `synchronized(lock)`. |
| Resize during pending frame | Low | A queued pre-resize `FramebufferUpdated` prevented the first post-resize frame notification from queueing. | `DesktopResized` clears `framePending`; replacing an already-pending `DesktopResized` removes obsolete queued resize/frame entries. |

## 3. Remediated Memory Bounds (Worst-Case Pending Queue)

| Event category | Max pending in `SessionEvents` | Policy | Rationale |
|---|---:|---|---|
| `Connected` | 1 | Deduplicate while queued | Emitted once per native session (`vnc_jni.c:798`). |
| `SecurityChanged` | 1 | Latest wins while queued | Emitted once per native session (`vnc_jni.c:797`); UI displays latest state. |
| `ServerCutText` | 1 (≤ 1 MiB) | Latest wins while queued | Overwrites Android clipboard; prevents unbounded 1 MiB string accumulation. |
| `DesktopResized` | 1 | Latest wins while queued; drops obsolete queued resize/frame entries when replaced | Only latest bitmap size is live. |
| `FramebufferUpdated` | 2 (1 pre-resize + 1 post-resize; 1 otherwise) | First-pending kept per resize epoch | Preserves earliest undrawn `receivedNanos` for accurate latency measurement; `Bitmap` already holds subsequent pixels when redrawn. |
| `Error` | 16 (`MAX_QUEUED_ERRORS`) | First 16 retained; excess dropped | Preserves root-cause error for `SessionStateMachine.fail()` while bounding flood memory. |
| `Disconnected` | 1 | Always admitted while open; deduplicated while queued | Terminal event; never blocked by error cap or evicted by frame bursts. |
| `RemoteCursor` (outside `SessionEvents`) | 1 | `MutableStateFlow` latest-value | Never enters `SessionEvents`. |

**Grand total maximum pending in `SessionEvents`:** **23 events** (strictly O(1) bounded regardless of stall duration or burst size).

## 4. Concurrency, Ordering, and Lifecycle Invariants

- **Non-blocking native thread:** `offer()` acquires an uncontended-fast local monitor, performs O(1) checks (or scans ≤ 23 items on replace), and invokes `Channel(1, DROP_OLDEST).trySend(Unit)` which never blocks.
- **No lost wakeups:** `poll()`, `isClosed()`, `isEmpty()`, `offer()`, `close()`, and `wake.trySend(Unit)` / `wake.close()` serialize on `lock`. If `close()` races after an `offer()`, `signal.isClosed && isEmpty()` is `false`, so the collector drains all remaining queued events before exiting.
- **No stuck `framePending` on cancellation:** `poll()` clears `framePending` inside `lock` *before* emitting downstream. While the consumer processes frame 1 (slow or cancelled), `framePending` is `false` whenever no unread frame remains in `queue`.
- **Final frame notification visibility:** A frame arriving after `poll()` pops frame 1 sees `framePending == false`, queues as frame 2, and is emitted next. A frame arriving before `poll()` pops frame 1 has already copied its pixels into `Bitmap`, which frame 1's redraw paints.
- **Dirty-rect / timestamp tradeoff:** Coalescing drops redundant `FramebufferUpdated` notifications rather than mutating the queued `Rect` (calling `Rect.union` would depend on mutable Android `Rect` state and break pure JVM stubs). This matches `RemoteSurfaceView.drawFrame`, which draws the full `Bitmap`, and preserves the oldest undrawn frame's `receivedNanos` for latency tracking.
- **Session isolation & shutdown:** Each `VncSession` owns its own `SessionEvents` instance. `SessionViewModel.handleEvent` discards events where `session !== _activeSession.value`. `close()` is idempotent, drains already-buffered events, and rejects subsequent `offer()` calls.

## 5. Verification

Verified via `SessionEventsTest` (20 tests, `DV01-E01`–`E24`) and `SessionContractsTest.frameBurstsCannotEvictControls`, repeated 20× consecutively (`passed_runs=20 failed_runs=0`, `elapsed_ms=7298`) using standalone `kotlinc` + JBR 25. Note: `DV01-E21` (cursor) is architectural via `_cursor: MutableStateFlow`, not routed through `SessionEvents`; actual Android `Bitmap` rendering and Gradle execution remain unverified (`DV-RISK-024`).
