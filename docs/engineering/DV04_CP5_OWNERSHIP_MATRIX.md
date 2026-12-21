# DV-04 CP-5 — Ownership Matrix

Date: 2026-12-21 · Baseline `7a383e4` → CP-5 working tree

## Runtime owners (before = after)

CP-5 added only stateless pure functions, so every runtime resource keeps
its existing single owner.

| Resource / state | Owner | Type | Lifetime | CP-5 change |
|---|---|---|---|---|
| `state` (`SessionState`) | `SessionStateMachine` (owned by `SessionViewModel`) | `StateFlow` | ViewModel | none |
| `activeSession` | `SessionViewModel._activeSession` | `StateFlow` | ViewModel | none |
| `invalidation`, `profile`, `connectionLost`, `closedInBackground`, `status`, `securityState`, `ardSession`, `passwordPromptId`, `secretNotice` | `SessionViewModel` | `StateFlow` | ViewModel | none |
| `pendingPrompt` / `prompt` | `PromptCoordinator` → `SessionViewModel._prompt` | `StateFlow` | Coordinator / ViewModel | none |
| `clipboardEvents` | `SessionViewModel._clipboardEvents` | `SharedFlow(replay=1)` | ViewModel, reset per connection | none |
| `clipboardMode` | `SessionViewModel` + `ClipboardSessionPolicy` | `StateFlow` | ViewModel | none |
| Connection attempt ID | `SessionViewModel.attempt` (`AtomicLong`) | counter | ViewModel | none |
| Connect job | `SessionViewModel.connectJob` | `Job` | attempt | none |
| Session/event jobs | `SessionViewModel.jobs` | `List<Job>` | active session | none |
| Background grace job | `SessionViewModel.backgroundJob` | `Job` | background state | none |
| Cleanup scope | `SessionViewModel.cleanupScope` (`SupervisorJob + IO`) | `CoroutineScope` | ViewModel, cancelled in `onCleared` | none |
| Native session | `VncSession` via `activeSession` | native handle | session lifetime | none |
| SSH tunnel | `SessionViewModel.activeTunnel` guarded by `tunnelLock` | `SshTunnel?` | attempt/session | none |
| Password request | `PasswordBroker` (`passwordBroker`) | broker | attempt, nulled on disconnect | none |
| SSH/password prompt answers | `PromptCoordinator` | pending prompt state | as before | none |
| Prompt secret input | Compose `remember(promptId)` (non-saveable) in `SessionScreen` | CharArray/state | prompt scope | none |
| `FLAG_SECURE` | `SecureFlagOwners` via `ScreenPrivacy`/`SecureScreen` | window flag | composable scope | none |
| Error hint policy | `ConnectionErrorEnricher` (pure) | stateless | call | new |
| Endpoint validation | `ConnectionValidation` (pure) | stateless | call | new |
| Transport consent decision | `TransportConsentPolicy` (pure) | stateless | call | new |
| Certificate rejection policy | `CertificateDecisionPolicy` (pure) | stateless | call | new |
| Error titles / clipboard notice | `SessionPresentation` (pure) | stateless | call | new |

## Concurrency invariants (verified unchanged)

1. Single owner for each live session resource — `SessionViewModel` via
   `activeSession`/`jobs`/`activeTunnel`.
2. Stale attempts cannot mutate replacement sessions — attempt ID checks in
   event/connect handlers (unchanged; existing characterization tests).
3. Cancellation releases pending waiters — `PromptCoordinator` unchanged.
4. Repeated cleanup safe — idempotent disconnect/cleanup path unchanged.
5. Stale callback cannot disconnect newer session — attempt-ID guarded.
6. Stale response cannot answer newer prompt — `PromptId` identity checks.
7. Native callbacks do not block on UI consumption — `StateFlow`/`SharedFlow`
   emission unchanged.
8. No new unbounded queues — none introduced.
9. No new background coroutine accumulation — none introduced.
10. No Activity/Window references in helpers — helpers are pure and
    Android-free (session module helpers) or map plain enums (app helper).
11. No resource released while in use — ownership unchanged.
12. `onCleared` cleanup — unchanged and still covered by existing tests.

## Dependency direction

`SessionViewModel` / `SessionScreen` → helpers → `vnc-core` model types.
No reverse edges, no cycles, no new module boundaries.
