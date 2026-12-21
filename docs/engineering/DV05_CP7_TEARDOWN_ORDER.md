# DV-05 CP-7 Session Teardown Order (DV-RISK-006)

## Ownership table

| Resource | Owner | Creation | Release |
|---|---|---|---|
| Native framebuffer (`s->framebuffer`) | `dvnc_session` (native session thread / cleanup) | `cb_malloc_framebuffer` after policy validation | `session_thread` cleanup before thread exit; old buffer freed only after replacement alloc succeeds |
| Native `rfbClient` | `session_thread` | `vnc_session_thread` | `rfbClientCleanup` in thread cleanup; `client->frameBuffer` detached first |
| Native thread / socket | `dvnc_session` | `NativeVnc.start` | `NativeVnc.disconnect` joins the thread, which closes the socket |
| Android Bitmap | `FramebufferController<Bitmap>` inside `VncSession` | `frameAllocator` via `onDesktopResized` | Old Bitmap recycled on successful swap; last Bitmap recycled in `releaseFrameBuffer` after `close()` joined the native thread |
| Published dirty rect / first-frame flags | `VncSession` under `frameLock` | `onFramebufferUpdated` | Cleared on resize and in `releaseFrameBuffer` |
| SSH tunnel | `SessionViewModel.activeTunnel` | `connect` | `SessionArchiver` after session close |
| Thumbnail preview Bitmap | `VncSession.prepareThumbnailEncoder` caller (archiver closure) | Scaled snapshot off Main while frame is live | Encoded and recycled after socket/tunnel close; dropped on failure |
| Thumbnail PNG | `SessionArchiver` local variable | PNG encoding after native close | Best-effort persistence after native close; dropped on failure |
| Profile usage row | `ProfileRepository` | `SessionArchiver.recordUsage` | Only after native shutdown completed |

## Approved order

```
releaseSession(session):
  synchronized(releaseLock):
    if session !== activeSession: return        # duplicate/stale release is a no-op
    activeSession = null                        # stop input; stale callbacks ignored
    cancel connect/event jobs, release prompts/broker, clipboard reset
    detach tunnel
  archiver.archive (off Main, bounded permits):
    1. capture scaled thumbnail preview (live Bitmap valid; failure -> null)
    2. closeSession() = VncSession.close()      # signals native, joins thread, socket closed, Bitmap released
    3. closeTunnel()                            # best effort, in finally
    4. encode thumbnail PNG (decompress-free, small scaled preview; failure -> null)
    5. recordUsage(profile, thumbnail)          # best effort, only after native close
```

## Invariants and evidence

| Invariant | Implementation | Test |
|---|---|---|
| Stop input and ignore stale callbacks | `activeSession` cleared first under `releaseLock` | `cp6S18`, `cp7T15` |
| Release prompts/broker | `passwordBroker.cancel`, `promptCoordinator.cancelActive`, `_prompt = null` | existing prompt tests |
| Native close completes before persistence | `SessionArchiver.archive` executes `closeSession` before `recordUsage` | `cp6S12`, `cp7T08`/`cp7T10` |
| Thumbnail capture off Main, before socket close | `prepareThumbnailEncoder` snapshots the scaled preview inside the IO-scoped archiver before `closeSession` | `cp6S12`, `cp7T11` |
| Slow thumbnail encoding cannot delay shutdown | PNG compression runs from the deferred encoder after `closeSession` and `closeTunnel` | `cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure`, `cp7T09_deferredEncodingFailureAfterCloseStillRecordsNull` |
| Persistence off Main | `CoroutineScope(SupervisorJob() + Dispatchers.IO)` | `cp6S12`, `cp7T10` |
| Failed thumbnail/DB never blocks closure | try/catch around capture and usage; `finally` around tunnel close | `cp7T11`, `cp7T12`, `cp6S14` |
| Duplicate disconnects close once | `activeSession === session` guard under `releaseLock`; `VncSession.close` CAS | `cp7T02`, `cp7T16`, `cp6S19` |
| ViewModel destruction does not abandon work | `onCleared` calls `releaseSession` which schedules archiver on IO | `cp7T14` |
| No unbounded queue | `SessionArchiver` semaphore (4 concurrent teardown jobs) | code review |

## Before / after

### Before

```mermaid
sequenceDiagram
    participant Main
    participant VM as SessionViewModel
    participant Native as Native thread/socket
    participant DB as Room/Thumbnail
    Main->>VM: disconnect()
    VM->>VM: makeThumbnailPng() on Main
    VM->>DB: recordUsage (launched IO)
    VM->>Native: close() (deferred behind DB/thumbnail)
    Native-->>VM: joined
```

### After

```mermaid
sequenceDiagram
    participant Main
    participant VM as SessionViewModel
    participant IO as SessionArchiver (IO)
    participant Native as Native thread/socket
    participant DB as Room/Thumbnail
    Main->>VM: disconnect()
    VM->>VM: clear activeSession, cancel prompts under releaseLock
    VM->>IO: archive()
    IO->>IO: snapshot scaled thumbnail preview (live Bitmap)
    IO->>Native: close() -> join thread, socket closed, Bitmap released
    IO->>IO: close tunnel
    IO->>IO: encode thumbnail PNG from preview
    IO->>DB: recordUsage + save thumbnail
```

## Remaining limitations

- Instrumented teardown timing on a physical device/emulator (disconnect latency, socket
  closure latency, slow persistence ordering under real SQLite) is pending.
- Thumbnail preview scaling (`Bitmap.createScaledBitmap`, bounded to 160x100) still occurs
  before socket close because the frame is recycled on close; PNG compression and all
  persistence run after shutdown.
