# DV-05 CP-7 Implementation Report

Date: 2026-12-21 · Baseline HEAD: `14ab32ac4ff26554c871dd10112582f49bd40c02`
Scope: DV-RISK-005, DV-RISK-006, DV-RISK-017 per `prompts/DV05_IMPLEMENTATION_PROMPT.md`.

## Framebuffer limits (DV-RISK-005)

- Added `vnc-core/.../FramebufferLimits.kt` (policy + checked arithmetic + rect validation).
- Added `native/src/vnc_limits.h` (identical constants) and `native/src/vnc_framebuffer.{h,c}`
  (`dvnc_framebuffer_check`, `dvnc_framebuffer_alloc_with`, `dvnc_rect_in_bounds`,
  `dvnc_rect_offset`). Wired `vnc_framebuffer.c` into `native/CMakeLists.txt` and the
  `verify-host.sh` native host test step.
- `VncErrorKind` ordinals and public session/JNI contracts are unchanged; rejected resizes
  report `VncErrorKind.PROTOCOL` with an explicit reason.

## Native allocation (Task C)

- `cb_malloc_framebuffer` validates dimensions/format before allocating and uses
  `dvnc_framebuffer_alloc_with`. The old buffer is freed only after the replacement
  allocation succeeds. Failures report an error event and return `FALSE` so LibVNCClient
  terminates the connection cleanly; the old buffer remains valid for cleanup.
- `notify_rect` drops rectangles outside the framebuffer bounds.
- JNI `renderRect` validates rectangle bounds with `dvnc_rect_offset`, verifies Bitmap
  dimensions equal the native framebuffer generation, checks `info.stride >= width * 4`
  and checks destination offsets against Bitmap storage before locking pixels.

## Bitmap allocation and terminal failure (Task D/E)

- Added `FramebufferController<T>` (generic, JVM-testable) owning dimensions, generation,
  terminal failure and the frame reference under `frameLock`.
- `VncSession` injects a `frameAllocator` seam (default `Bitmap.createBitmap`). Allocation
  runs outside `frameLock`; `OutOfMemoryError` and runtime allocation failures are caught
  only around the allocation boundary. On failure the session is terminal: an error event
  is reported, no new frame is published, no further frame updates are copied, and the
  previous Bitmap is recycled on close. Rejected rectangles are dropped before locking.
- `onDesktopResized` uses the policy/controller; successful resize swaps and recycles the
  old Bitmap under `frameLock`, resets pending dirty/progress state and increments generation.
- Thumbnail scaling remains under `frameLock`; PNG compression runs outside it.

## Teardown ordering and off-main persistence (Task G/H)

- `SessionArchiver.archive` now runs: capture scaled thumbnail preview (off Main, live
  frame) -> `closeSession()` (native join/socket close) -> `closeTunnel()` (finally,
  best effort) -> encode thumbnail PNG from the preview -> `recordUsage()` (best effort,
  only after native close). Concurrency is bounded by a 4-permit semaphore.
- Final review correction: PNG compression previously ran before `closeSession()` and
  could delay shutdown. `VncSession.prepareThumbnailEncoder` now snapshots the small
  preview while live and returns a deferred encoder invoked after socket and tunnel
  closure; `captureThumbnailPreview`/`encodeThumbnailPng` are the split primitives.
- `SessionViewModel.releaseSession` clears `activeSession` under a new `releaseLock` before
  scheduling archival, cancels jobs/prompts, resets clipboard and detaches the tunnel. This
  makes duplicate/concurrent disconnects and destruction idempotent and prevents new jobs.

## Tests added

- vnc-core JVM: `FramebufferLimitsTest` (17), `FramebufferControllerTest` (12),
  `VncSessionFramebufferTest` (4) — 33 new tests (67 -> 98, includes overlap with existing suite).
- session JVM: `SessionArchiverTest` expanded (10 tests total in file, 3 new CP-7
  scenarios plus 2 deferred-encoding tests added in final review);
  `SessionOrchestrationTest` +5 teardown tests and a race fix awaiting `startCount == 1`
  in `cp6S17` (138 -> 148). Final totals: 298/298 (vnc-core 98, session 148, data 22, app 30).
- Repeated focused concurrency verification: 10 sequential `--rerun-tasks` runs, 163
  tests each, 0 failures/errors/timeouts (see `evidence/DV05-CP7-jvm-tests.md`).
- Native C: `native/tests/vnc_framebuffer_tests.c` (8 test functions) in addition to the
  existing 8-test `vnc_unit_tests` binary.

## Not changed

No database schema, dependency versions, credential policy, UI layout, or CP-8 work.
