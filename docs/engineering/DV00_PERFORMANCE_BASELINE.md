# DV-00 Performance Baseline (Task H)

**No runtime performance numbers were measured in DV-00** — build/emulator/perf runs were BLOCKED/NOT RUN. All numbers below are either code-derived facts or explicitly labelled **proposed** scenarios. README perf figures are software-GPU emulator baselines from earlier work and are **not** re-verified here.

## 1. Pixel path

```
Server RFB update
  └─ LibVNCClient (native thread) decodes into client->frameBuffer   [native heap, 4 B/px, RGBA/BGRA-X order]
        ├─ onFramebufferUpdated(x,y,w,h)  → VncSession holds frameLock
        │       └─ NativeVnc.renderRect(handle, bitmap, x,y,w,h)
        │              └─ C: AndroidBitmap_lockPixels → copy dirty rect row-by-row → unlock
        │       → invalidate union rect (FrameInvalidation)
        └─ onFrameFinished → FrameProgress accounting → firstFrameReady
  └─ RemoteSurfaceView (UI thread) drawFrame():
          lockCanvas(hardware canvas) → drawBitmap(bitmap, Matrix) → cursor overlay → unlockCanvasAndPost
          → SurfaceFlinger / GPU compositor → Display
```

| Property | Value | Evidence |
|---|---|---|
| Pixel format | `ARGB_8888` Bitmap; wire bytes R,G,B,X little-endian (`client->format.bigEndian = FALSE`) | `VncSession.kt` (Bitmap.Config.ARGB_8888), `vnc_jni.c:741-743` |
| Bytes per pixel | 4 | native `width × height × 4` |
| Number of full framebuffer copies per update | **1** (server wire decode → native framebuffer is LibVNC's; dirty rect copied once native → Bitmap). UI draws the Bitmap via GPU with a `Matrix` — **no CPU rescale** | `RemoteSurfaceView` class doc ("Matrix (the GPU scales; pixels are never rescaled on the CPU)"), `renderRect` |
| Bitmap allocation | One `Bitmap` per desktop size; re-created on `DesktopResized` (old recycled), created via `Bitmap.createBitmap(w,h,ARGB_8888)` under `frameLock` | `VncSession.kt` resize handler |
| Dirty rectangles | Each decoded rect copied immediately; invalidation reported as the **bounding box union** of rects received since last consume; large disjoint rects therefore invalidate a larger area but the actual GPU draw is a single full-bitmap `drawBitmap` clipped by the canvas | `SessionViewModel` `addInvalidation`, `FrameInvalidation` |
| Frame invalidation | `_invalidation: StateFlow<FrameInvalidation?>`; `RemoteSurfaceView` collects → `scheduleRender()`; after paint `consumeInvalidation(value)` with `compareAndSet` | `SessionViewModel.kt:58-59,829-831` |
| Frame coalescing | `VncEvent` channel capacity 64 with `DROP_OLDEST`; StateFlow conflates invalidations. Frame events are dropped harmlessly (Bitmap is the source of truth) — but terminal events share the channel (DV-RISK-001) | `VncSession.kt:105-108` |
| Locking | Native copy holds `frameLock`; `drawFrame` also synchronises on `frameLock` to draw + guard recycling | `VncSession.kt:342-360`; `RemoteSurfaceView.drawFrame` |
| Cursor | Server cursor shape ARGB pixels drawn as an overlay on the hardware canvas with Matrix-scaled destination | `RemoteSurfaceView` cursor draw (`canvas.drawBitmap(cursor.bitmap, ...)`) |

## 2. Frame pacing, quality and bandwidth controls

| Control | Status | Notes |
|---|---|---|
| JPEG quality (`jpegQuality` 0–9) | Implemented (preset) | FAST 3 / BALANCED 6 / BEST 9 (`data/ConnectionProfile.kt:17-19`) |
| zlib compress level (`compressLevel` 0–9) | Implemented (preset) | FAST 1 / BALANCED 5 / BEST 9 |
| Encoding preference | Implemented (fixed default) | `VncConfig.DEFAULT_ENCODINGS = "tight zrle hextile copyrect raw"` |
| Colour depth selection | Not exposed | LibVNC default 32-bit true colour; `client->format` fixed |
| Adaptive quality | Absent | Static preset per profile |
| Bandwidth monitoring | Absent | No byte counters |
| Frame-rate control | Absent | Server-driven; client coalesces invalidations only |
| Low-bandwidth mode | Partial equivalent | FAST preset |

## 3. Threading and main-thread work

| Work | Thread | Assessment |
|---|---|---|
| RFB decode + framebuffer copy | native pthread | Correct |
| `handleEvent` (each event) | `viewModelScope` → Main | Frame events and invalidation union run on Main; adds latency during heavy updates (DV-RISK-006) |
| `makeThumbnailPng` (scale + PNG encode) | caller thread of `releaseSession` (usually Main) | Blocking main at session close (DV-RISK-006) |
| `repository.recordUsage` (Room write) | coroutine inside `releaseSession` before close | Delays `session.close()`; socket stays open (DV-RISK-017) |
| SSH tunnel setup | IO dispatcher | Off main |
| Prompt waits | native / IO threads blocked on latch | Intended |
| Compose recomposition | Main | `SessionState` only changes on transitions |

## 4. Allocation, memory, battery and thermal (static)

- **Native heap:** framebuffer `w×h×4` (e.g., 1920×1080 ≈ 8.3 MB) + LibVNC decode buffers; freed on session close/resize.
- **Java heap / graphics:** one `ARGB_8888` Bitmap (same size) per session; thumbnails are small PNGs.
- **Allocation churn:** per-rect native copy is allocation-free on the JNI side; JNI `onCursorShape` allocates a new `int[]` + Bitmap only on cursor change; `ClipboardReceived` allocates a String per cut-text.
- **Battery/thermal:** no wake locks, no polling loops; the native loop blocks in `WaitForMessage`/poll (`vnc_jni.c`). Compression/decoding runs native. Not measured.
- **Startup:** Room + DataStore access is async in ViewModels; `VncLibrary.buildInfo()` is called lazily for About. Not measured.

## 5. Risks

| ID | Severity | Description |
|---|---|---|
| DV-RISK-006 | P2 | Session events + invalidation bookkeeping on Main; thumbnail PNG on main thread at release; close deferred behind Room write |
| DV-RISK-017 | P3 | `frameLock` held across native pixel copy blocks UI `drawFrame` for the duration of the copy |
| DV-RISK-005 | P2 | No upper bound on desktop size/total bytes → memory pressure/OOM |

## 6. Proposed qualification scenarios (NOT executed — proposed only)

These are proposed acceptance scenarios for the next checkpoint; do **not** treat them as completed results.

| # | Scenario | Device/profile | Metric to capture |
|---|---|---|---|
| P1 | Static Tight-encoded 1280×720 test pattern, 10 s | hardware-accelerated emulator / physical phone | frames drawn, frame time p50/p95, dropped frames (`DrishtiPerf`) |
| P2 | Same at 1920×1080 | same | memory (native + Java), jank |
| P3 | Rapid full-screen scrolling on server (high dirty-rect rate) | same | event-channel drops, invalidation coalescing, main-thread frame time |
| P4 | ZRLE vs Tight vs Raw comparison (quality presets) | same | bytes/s (if measurable), frame time |
| P5 | Desktop resize 800×600 → 1920×1080 mid-session | same | resize latency, memory spike, allocation failure handling |
| P6 | 60 s idle session | same | CPU/battery drain baseline, wakeups |
| P7 | Session disconnect with thumbnail save | same | main-thread block during `releaseSession` |
| P8 | Software-rendered emulator (for comparison with README baselines) | `-gpu swiftshader_indirect` | frame time p50/p95 |

Existing repo assets to reuse: `PerfInstrumentedTest` (`DrishtiPerf` tag, Tight/ZRLE), `scripts/perf-summary.py`, README perf section.

## 7. Verification status

- **Verified (static):** pixel path, formats, copy count, lock usage, threading assignments, presets, absence of adaptive controls.
- **Not verified:** every runtime number, memory figure, frame time, battery/thermal behaviour.
