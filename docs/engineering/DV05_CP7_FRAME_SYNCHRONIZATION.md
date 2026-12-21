# DV-05 CP-7 Frame Synchronization (DV-RISK-017)

## Chosen approach: narrow the existing lock scope (Option A)

`frameLock` still protects the published Bitmap reference and the pixels inside it:
`drawFrame` (UI), `onFramebufferUpdated` (native thread copy + `prepareToDraw`), resize
swap/recycle, thumbnail scaling and `releaseFrameBuffer`. Option B (immutable publication
metadata) and Option C (double buffering) were not chosen because the simple correctly
scoped lock already removes the heavy work from the critical section and double buffering
would add up to 31.65 MiB (see `DV05_CP7_MEMORY_BUDGET.md`).

## Changes from CP-6

| Operation | Before | After |
|---|---|---|
| Resize allocation | `Bitmap.createBitmap` held `frameLock` | Allocation runs outside `frameLock` via `FramebufferController.resize`; only publish/recycle hold the lock |
| Dirty-rect copy | `frameLock` held across native copy | Unchanged: copy must stay atomic with the Bitmap pixels and `drawFrame` |
| Thumbnail | `createScaledBitmap` under `frameLock`, PNG compression outside | `createScaledBitmap` under `frameLock`, PNG compression outside; now runs off Main in `SessionArchiver` before socket close |
| Cleanup | Persistence (DB + thumbnail) ran before native close on Main | Thumbnail capture off Main, then native close joins the thread (socket closed), then tunnel close, then persistence |

## Lock ownership

- `FramebufferController` state transitions use the same `frameLock` object as `VncSession`.
- `drawFrame` returns `false` when no frame is published; callers never see a partially
  initialized frame because publication happens only after allocation succeeds.
- Terminal allocation failure stops `onFramebufferUpdated` before it takes the lock, so the
  native producer cannot copy into invalid storage.
- Native copy/thumbnail scaling/close never run while holding a database or file operation,
  and persistence never holds `frameLock`.
- Frame event coalescing (`pendingDirty` union, `FrameProgress`) is unchanged.

## Measured limits

Host-side microbenchmark numbers are not Android rendering measurements. The per-frame
cost remains one native rectangle copy under `frameLock` plus one `Canvas.drawBitmap`.
Instrumented measurements for 1280x720, 1920x1080, 2560x1440, 3840x2160, small rects,
full-frame updates, resizing, pan/zoom, disconnect under load and slow persistence are
prepared in `PerfInstrumentedTest` / `SessionTeardown` tests and remain pending device
execution.
