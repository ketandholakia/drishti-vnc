# DV-00 Maintainability and Refactoring Plan (Task N)

No refactoring was performed in DV-00 (`docs/` only). This plan is dependency-ordered and behaviour-preserving; each step should land with the existing tests (and new tests for the extracted behaviour) green.

## 1. Large-file review

| File | Lines | Responsibilities | Coupling / risk | Testability |
|---|---:|---|---|---|
| `session/.../SessionViewModel.kt` | 976 | connect flow, attempt id, SSH tunnel + passphrase loop, cert prompts, password broker, event handling, clipboard, invalidations, background grace, thumbnail/persistence, facade state | High: Android `ViewModel`, `viewModelScope`, `Dispatchers.IO` hard-wired; holds many private coroutines/jobs | Low — no unit tests; would need Robolectric or injected dispatchers/coroutine scope |
| `app/.../ui/SessionScreen.kt` | 1,072 | whole session UI: states, toolbar, extra keys, IME, prompts/dialogs, clipboard, permission, biometric | High: 67 hard-coded strings, huge composable file, many `rememberSaveable` states | Compose UI tests exist (1 flow test) |
| `native/src/vnc_jni.c` | 1,089 | callbacks, error classifier, command queue, framebuffer allocation, cert bridge, JNI entry points | High C coupling; mythread/JNIEnv; no C unit tests | Host smoke only |
| `vnc-core/.../VncSession.kt` | 450 | native handle lifecycle, event channel, Bitmap ownership/lock, rect copy, thumbnail | Medium: mixes event transport policy with framebuffer ownership | Instrumented only |
| `session/.../SshTunnel.kt` | 357 | request/manager/tunnel, host-key verifier, auth, forwarder, error mapping | Medium: multiple top-level classes in one file | Only instrumented; verifier could be pure-JVM |
| `app/.../ui/ProfileEditorScreen.kt` | 580 | full form + secret persistence + key import | Medium: big composable, partial persistence before failure (SSH key save order) | No direct tests |
| `app/.../ui/RemoteSurfaceView.kt` | ~430 | surface lifecycle, matrix transforms, gestures, cursor, perf log | Low-medium | 1 instrumented gesture test |

## 2. Staged refactoring plan

### R1 — Safety refactors in `VncSession` (low risk, high value)

1. Split event transport: non-dropping/terminal path (`Error`, `Disconnected`, `SecurityChanged`, prompts) vs conflated frame path (`FramebufferUpdated`). Closes **DV-RISK-001** and makes the contract testable with a pure Kotlin test around the channel type.
2. Add a desktop-size guard (configurable `maxPixels`/`maxBytes`) before `Bitmap.createBitmap`; close the session on allocation failure. Closes **DV-RISK-005**.
3. Move `makeThumbnailPng` scaling/compression into a suspending helper callable from `Dispatchers.Default` (the function itself stays pure).

**Acceptance:** existing `VncSessionInstrumentedTest` passes; new unit test proves terminal events are never dropped under >64 frame events; no public API change to `VncSession.events`.

### R2 — Extract pure helpers from `SessionViewModel`

Extract, in this order, each with a small interface + JVM tests:

1. `AttemptTracker` — attempt id + "is current" checks (test: cancellation/supersede races).
2. `PromptAnswerStore` — wrap `PasswordBroker`/`PromptBroker` and fix the stale-answer-after-timeout race (**DV-RISK-025**); pure JVM test with fake clock/latch.
3. `SshConnectPolicy` — pure classification of SSH errors + passphrase retry counter (cap attempts, **DV-RISK-022**); unit test with fake `SshTunnelManager`.
4. `CertificateTrustCoordinator` — evaluate → prompt → store pin; unit test decision table including `Changed`/`FirstUse`.

**Acceptance:** `SessionViewModel` public surface unchanged; new pure tests run on JVM; state machine tests still pass.

### R3 — Split `SessionViewModel` along responsibilities

Target collaborators (kept in `session` module, injected via constructor with defaults):

- `ConnectionRunner` (connect → SSH → `VncSession` creation)
- `SessionEventHandler` (event → state machine / invalidation / clipboard / errors)
- `PromptCoordinator` (password / certificate / SSH secret prompts)
- `ClipboardBridge` (server → phone, phone → server)
- `LifecycleGuard` (background grace job)
- `SessionArchiver` (thumbnail + `recordUsage` + close ordering: close socket first, persist on `Dispatchers.IO`, **DV-RISK-006/017**)

`SessionViewModel` becomes a thin facade exposing the same `StateFlow`s and methods used by `SessionScreen`.

**Acceptance:** no changes needed in `SessionScreen` call sites; new JVM tests for `SessionEventHandler` and `SessionArchiver` (fake session); instrumented session tests pass.

### R4 — Split `SessionScreen` composables

Extract composables (and move strings to `res/values/strings.xml` as part of **DV-RISK-009**):

- `ConnectionStatusOverlay` (connecting/authenticating/closed/error/permission denied)
- `SessionToolbar` (with 48 dp targets + semantics)
- `ExtraKeysRow`
- `ImeBar`
- `PromptDialogs` (password/secret/certificate) — switch secrets to `remember` (**DV-RISK-002**)
- `ClipboardBridgeEffect` — make sync explicit per transfer (**DV-RISK-003**)

**Acceptance:** `ConnectionFlowUiTest` passes; new Compose tests for toolbar semantics (contentDescription/role/min size) and prompt state clearing.

### R5 — C/JNI hardening (`vnc_jni.c`)

1. Split into `vnc_session.c/h` (lifecycle + framebuffer), `vnc_callbacks.c` (LibVNC → JNI), `vnc_commands.c` (queue), `vnc_errors.c` (classifier), `vnc_jni.c` (entry points). Keep all `static` symbols internal.
2. Generate `VncErrorKind` ordinals from a single source (e.g., an X-macro header parsed by a tiny Gradle/manual step, or explicit `int` constants mirrored in a JVM test asserting every value). Closes **DV-RISK-008**.
3. Add host-compilable C tests for the classifier/queue (run in `host-smoke` job).

**Acceptance:** `vnc_smoke` + instrumented session tests pass; new unit test pins Kotlin ↔ C error values.

### R6 — Data/hygiene

- Enable Room `exportSchema = true` and add a `MigrationTestHelper` test for 1→2 (**DV-RISK-023**).
- `ProfileEditorScreen`: persist SSH key secret before saving profile fields (transactional order) and clear pending key text after save.

## 3. Sequencing and dependencies

```
R1 (VncSession) ──► R2 (pure helpers) ──► R3 (ViewModel split) ──► R4 (SessionScreen)
                                                       │
R5 (C split)  ◄── independent (can run in parallel with R1–R4)
R6 (data)     ◄── independent
```

- R1 must precede R3 because `SessionEventHandler` depends on the new event contract.
- R2 should precede R3 to keep the split mechanical.
- R5 is independent and can be done by a different workstream; no shared files with R1–R4/R6.
- Keep each checkpoint small and run the 75 JVM unit tests + instrumented suite after each.

## 4. Risk of refactoring

| Refactor | Behaviour change risk | Mitigation |
|---|---|---|
| Channel split | Event ordering changes observable by `SessionScreen` | Keep `VncEvent` sealed interface; add tests for drop behaviour before/after |
| ViewModel split | Lifecycle/coroutine scope bugs | Keep `viewModelScope` in the ViewModel, pass scope into collaborators as `CoroutineScope`; instrumented lifecycle tests |
| C file split | Build/link errors only on Linux | Host smoke + CI android build; no behaviour change in moves |
| Room schema export | Build warning/migration tests | Add export + migration test in the same change |
