# DV-00 Session Reliability Review (Task E)

Source of truth: `session/.../SessionViewModel.kt`, `SessionStateMachine.kt`, `PasswordBroker.kt`, `PromptBroker.kt`, `SshTunnel.kt`, `vnc-core/.../VncSession.kt`, `native/src/vnc_jni.c`.
All findings are VERIFIED (static) unless marked. No runtime scenario was executed (see `DV00_BUILD_VERIFICATION.md`).

## 1. Connection scenarios

| Scenario | Expected behaviour | Observed handling in code | Status | Risk |
|---|---|---|---|---|
| Initial connection | `Closed → Connecting → Authenticating → Running` | `connect(profile)` increments `attempt`, cancels prior job, resets state, launches `runConnect` on IO, then `startVncSessionFor` | Implemented | — |
| Valid input / invalid input | Port 1..65535 and host non-blank | `profile.validated()` equivalent; `machine.invalidInput(message)` when Closed | Implemented | — |
| Successful auth (None / VncAuth / VeNCrypt) | Enter Running on first complete frame | `onFirstFrameReady` → `machine.firstFrame()`; `FrameProgress` waits until the desktop has been delivered | Implemented | — |
| Wrong VNC password | `Closed(AUTH_FAILED)` + hint; saved VNC password removed | `VncEvent.Error(AUTH_FAILED)` → `machine.fail`, deletes `vncPasswordRef` if saved | Implemented | — |
| Password prompt timeout | Session aborts | `PasswordBroker.request()` waits 120 s then returns null; native fails auth | Implemented | DV-RISK-025 (stale late answer) |
| Authentication cancellation (user cancels prompt) | Session closes without error | `cancelSession` → `broker.cancel()`, `machine.disconnected()` | Implemented | — |
| Connection refused | `Closed` with "connection refused" style message | Error classification in `vnc_jni.c` (connect probe / last_error) → `VncErrorKind.CONNECTION_REFUSED` | Implemented | — |
| DNS failure | Unreachable error kind | `getaddrinfo` failure → `DVNC_ERR_UNREACHABLE` (`vnc_jni.c:282-284`) | Implemented | — |
| Timeout | Connect timeout error | `client->connectTimeout = CONNECT_TIMEOUT_S` (`vnc_jni.c:743`) | Implemented | — |
| Server not VNC | Handshake/timeout error, not "wrong password" | Classifier distinguishes password/phrase failures from others (`vnc_jni.c` error classification) | Implemented | — |
| TLS / certificate first use | Prompt with SHA-256 fingerprint; reject path → `CERTIFICATE_REJECTED` | `CertificateTrust.evaluate` → `FirstUse` → `SessionPrompt.Certificate` → `PromptBroker` (SSH/native thread blocks ≤120 s) | Implemented | DV-RISK-002 (prompt state), DV-RISK-021 |
| Certificate changed (pinned mismatch) | Reject with changed message; no toast-only failure | `CERTIFICATE_CHANGED` → prompt to accept new? Code builds rejection with old/new fingerprints unless user accepts (`SessionViewModel.kt:575-600`) | Implemented | — |
| Certificate rejected | `Closed(CERTIFICATE_REJECTED)` | native callback returns FALSE to LibVNC and uses the rejection message | Implemented | — |
| SSH auth: wrong password | Distinct `SSH_AUTH_FAILED` title/message | `SshTunnel.kt:154-157` maps `UserAuthException` | Implemented | — |
| SSH key passphrase wrong | Re-prompt | `while (true)` loop in `openSshTunnel` on `SshKeyLockedException` (`SessionViewModel.kt:270-290`) | Implemented, unbounded | DV-RISK-022 |
| SSH host-key mismatch | `SSH_HOST_KEY_CHANGED`, refuse to connect | `SshTunnel.kt:131-142` verifier throws specific `SshTunnelException` | Implemented | — |
| SSH forwarding refused | Distinct error | `OpenFailException` → `SSH_FORWARD_REFUSED` (`SshTunnel.kt:141-147`) | Implemented | — |
| Desktop resize | New framebuffer + Bitmap | `onDesktopResized` → native reallocates, Kotlin creates new `Bitmap`, resets `FrameProgress` | Implemented, no size cap | DV-RISK-005 |
| Disconnect by user (Back / toolbar) | Close session, persist thumbnail, tunnel closed | `disconnect()` → `machine.disconnected()` → `releaseSession(session)` | Implemented | DV-RISK-006, DV-RISK-017 |
| Server closing connection | `Closed()` without error, connectionLost flag | `VncEvent.Disconnected` → `machine.disconnected()`, `_connectionLost = true` unless expected/background | Implemented | — |
| Network loss mid-session | Native error callback → `Closed` with message | `onError` path; no automatic reconnect | Implemented (no retry) | DV-RISK-015 |
| App backgrounded < 30 s | Session survives | grace job waits `GRACE_PERIOD_MS` (30 s); resumed cancels job | Implemented | — |
| App backgrounded > 30 s | Session closed as "disconnected while in background" | `onAppBackgrounded` → `machine.disconnected()`, `releaseSession` | Implemented | DV-RISK-015 |
| Rotation | Session continues, UI state preserved | ViewModel survives config change; password prompt field survives too (undesired) | Implemented | DV-RISK-002 |
| Process death | Return to session screen reconnects by profile id | `screen` is `rememberSaveable`; fresh ViewModel is `Closed`, `LaunchedEffect(profile.id)` calls `connect` (commit `3b35f952`) | Implemented (static) | — |
| App killed | Nothing persisted mid-session except last thumbnail | cleanup coroutines are process-local | Implemented | — |
| Duplicate `connect` calls | Second ignored while not Closed | `SessionStateMachine.connect()` CAS from Closed only | Implemented | — |
| Rapid retry after error | New attempt supersedes old | `attempt.incrementAndGet()`, `connectJob?.cancel()`, identity checks | Implemented | — |

## 2. State transition table (`SessionStateMachine`)

States: `Closed(error?, errorKind?)`, `Connecting`, `Authenticating`, `Running`.

| From | Event / call | Guard | To | Notes |
|---|---|---|---|---|
| Closed | `connect()` | current is Closed (CAS loop) | Connecting | Any prior error cleared |
| Closed | `invalidInput(msg)` | direct set | Closed(msg) | Only meaningful before connect |
| Connecting | `authenticationRequired()` | current is Connecting | Authenticating | Called from native password/credential callback |
| Connecting | `firstFrame()` | Connecting or Authenticating | Running | — |
| Authenticating | `firstFrame()` | Connecting or Authenticating | Running | None-auth servers can go straight to Running |
| Connecting / Authenticating / Running | `fail(msg, kind)` | not Closed | Closed(msg, kind) | First failure wins |
| Connecting / Authenticating / Running | `disconnected()` | not Closed | Closed() | No error text |
| Closed | `fail` / `disconnected` / `authenticationRequired` / `firstFrame` | — | no-op | Terminal state is sticky |
| Running | `connect()` | not Closed | no-op | Must disconnect first |

Out-of-order native callbacks (e.g., `firstFrame` before `authenticationRequired`, or `authenticationRequired` after `Running`) are ignored by the guards — duplicate/late callbacks do not corrupt state.

## 3. Events and callbacks

`VncEvent` variants: `Connected`, `FramebufferUpdated(rect)`, `DesktopResized(width,height)`, `CursorUpdated`, `ClipboardReceived(text)`, `SecurityChanged(state)`, `Error(kind, message)`, `Disconnected` plus authentication/certificate prompt callbacks.

- **Event transport:** `Channel<VncEvent>(capacity = 64, onBufferOverflow = DROP_OLDEST)` (`VncSession.kt:105-108`). Terminal events (`Error`, `Disconnected`, `SecurityChanged`) share this channel with `FramebufferUpdated`. Under a burst of >64 frame notifications before the collector drains, a terminal event can be evicted → **DV-RISK-001** (CONFIRMED by code; likelihood Low because collector runs on Main and framing is typically slower than production, but a remote-only full-screen update stream can produce many events).
- **Collector identity:** the event collector is cancelled when the session is released; `handleEvent` checks that the emitting `VncSession` is still the active one, preventing stale-session events from mutating state.
- **Thread hygiene:** callbacks originate on the native LibVNCClient thread; they are marshalled through thread-local/attached `JNIEnv` and `trySend` only (non-blocking).
- **Prompt path:** password/certificate/SSH-secret prompts block the calling native or IO thread on a `CountDownLatch` (120 s). The UI answers via `submitPassword` / `trust/rejectCertificate` / `supplySecret`.
- **Late answers:** if a prompt times out and the user answers afterwards, `PasswordBroker.supply` / `PromptBroker.supply` still stores the value (`AtomicReference`) after the waiter has gone; the **next** request consumes it immediately (`PasswordBroker.kt:17-25,39-43`; `PromptBroker.kt:15-21,33-36`) → **DV-RISK-025** (CONFIRMED by code; Low likelihood, Medium impact — a stale certificate "accept"/password could be applied to a subsequent prompt).
- **Duplicate callbacks:** guarded by CAS in `SessionStateMachine`; duplicate `FramebufferUpdated` only union invalidation.
- **Stale session callbacks:** blocked by active-session check and collector cancellation.

## 4. Attempt identity and cancellation

- `attempt: AtomicLong` — every `connect` increments it. `runConnect` checks `attempt.get() == id` before mutating state; failures of superseded attempts are swallowed (`if (id == attempt.get()) ...`).
- Cancellation propagates: `connectJob.cancel()` cancels SSH setup and KTX suspend calls; `finally` blocks close partial SSH tunnels forwarders.
- Background grace job is a separate `viewModelScope` job cancelled on `ON_RESUME`.

## 5. Timeout handling

| Timeout | Value | Where |
|---|---|---|
| TCP connect | `CONNECT_TIMEOUT_S` in `vnc_jni.c` | native |
| Password prompt | 120 s | `PasswordBroker` |
| Generic prompt (cert/SSH secret/unlock) | 120 s | `PromptBroker` |
| Background grace | 30 s (inferred constant name `GRACE_PERIOD_MS` in `SessionViewModel.kt:974`) | ViewModel |

## 6. Cleanup idempotency

- `VncSession.close()` is `AtomicBoolean`-guarded, sets handle to 0, disconnects native thread (join), releases Bitmap; safe to call twice.
- `SessionViewModel.releaseSession` cancels jobs, clears active session, and launches `cleanupScope` work: thumbnail save, Room `recordUsage`, `session.close()`, tunnel close.
- `PasswordBroker.cancel()` / `PromptBroker.cancel()` wake blocked threads so native teardown does not hang for 120 s.
- **Ordering weakness:** thumbnail PNG + `recordUsage` run **before** `session.close()`, so the socket and native thread stay alive until persistence completes; `makeThumbnailPng()` and the synchronous calls happen on the caller's thread (usually Main) (`SessionViewModel.kt:909-942`) → DV-RISK-006, DV-RISK-017.

## 7. Recommendations (priority order)

1. **DV-RISK-001** — separate terminal events from frame notifications (e.g., `SharedFlow(extraBufferCapacity)` for frames + `Channel(UNLIMITED)`/`StateFlow` for terminal state, or `Channel` without drop for non-frame events).
2. **DV-RISK-025** — clear `pending`/`value` on timeout and ignore `supply` when no waiter is registered; or tag answers with a request id.
3. **DV-RISK-002** — stop persisting prompt secrets in saved state.
4. Add JVM (Robolectric or pure) tests for `SessionViewModel` attempt identity, cancellation, prompt timeout and cleanup ordering (`DV-RISK-011`).
5. **DV-RISK-022** — cap SSH passphrase attempts.
6. **DV-RISK-015** — add user-triggered retry/auto-reconnect with backoff.

## 8. Verification class

All scenario outcomes above are **static analysis** of code paths. None was executed in DV-00 (**BLOCKED** for runtime verification). The 15 state-machine unit tests and 4+2 broker tests exist but were not run (`evidence/test-results.md`).
