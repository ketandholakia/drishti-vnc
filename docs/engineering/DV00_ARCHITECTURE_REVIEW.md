# DV-00 Architecture Review (Task D)

All findings are VERIFIED (static) at `3b35f952` unless stated.

## 1. Module graph and dependency direction

```mermaid
flowchart TD
    app["app — Compose UI, RemoteSurfaceView, TouchpadController"]
    session["session — SessionViewModel, state machine, brokers, SSH"]
    vnc_core["vnc-core — VncSession, JNI declarations, Security, KeySyms"]
    data["data — Room profiles, Tink secrets, thumbnails"]
    native["native — CMake/NDK LibVNCClient (libvncclient.so)"]
    app --> session
    app --> vnc_core
    app --> native
    session --> vnc_core
    session --> data
    data --> vnc_core
``` 

- Dependency direction is acyclic: `app → session → {vnc-core, data}`, `data → vnc-core`, `app → native`.
- `session` does **not** depend on `native` directly; `app` declares `implementation(project(":native"))` so the `.so` is packaged (`app/build.gradle.kts:64`).
- Pure logic modules (`SessionStateMachine`, brokers, `TouchpadController`, `KeySyms`, `FrameProgress`, trust decision helpers) contain no Android imports where possible, enabling JVM tests.

## 2. Module responsibilities

### `app` (8 Kotlin files, 2,971 lines main)
- `MainActivity` (92) — edge-to-edge activity, Compose root, three-screen navigation state (`ConnectionList → Session`, `ProfileEditor`, `About`), history of activity state via `rememberSaveable`.
- `ui/SessionScreen.kt` (1,072) — live session UI: state rendering, error/connecting sheets, toolbar, extra-keys row, IME text field, prompt dialogs (password/secret), clipboard integration, local-network permission flow, biometric prompt.
- `ui/RemoteSurfaceView.kt` (~430) — `SurfaceView` + hardware `Canvas`, `Matrix` GPU transform, fit/zoom/pan, remote cursor overlay, pointer drawing, perf logging (`DrishtiPerf`).
- `ui/ProfileEditorScreen.kt` (580) — full connection profile form incl. security policy, SSH fields, key import, certificate fingerprint reset semantics.
- `ui/ConnectionListScreen.kt` (225) — search, recent list, thumbnails, edit/delete.
- `ui/AboutScreen.kt` (107), `ui/DrishtiTheme.kt`, `input/TouchpadController.kt` (393).

### `session` (7 Kotlin files, 1,531 lines)
- `SessionViewModel.kt` (976) — owns connection attempt identity (`attempt` AtomicLong), launches coroutines on `Dispatchers.IO` for connect/SSH, runs the state machine, consumes `VncSession.events`, drives prompts/brokers, certificate verification, clipboard events, invalidations, background grace period (30 s), thumbnail persistence on release.
- `SessionStateMachine.kt` (67) — CAS transitions `Closed ⇄ Connecting → Authenticating → Running → Closed`.
- `PasswordBroker` (50), `PromptBroker` (42) — CountDownLatch bridges from native/IO threads to the UI, 120 s timeout.
- `SshTunnel.kt` (357) — sshj-based tunnel, host-key TOFU verifier, password/key auth, local loopback `ServerSocket` forwarder, error classification.

### `data` (6 Kotlin files, 533 lines)
- `ConnectionProfile.kt` (89) — Room entity + `QualityPreset`, `SshAuthMode`, `SecurityPolicy` field, secret refs (`vncPasswordRef`, `sshPasswordRef`, `sshKeyRef`, `sshKeyPassphraseRef`).
- `DrishtiDatabase.kt` (52) — Room v2, `MIGRATION_1_2`, singleton `repository(context, secrets)`.
- `ProfileRepository.kt` — CRUD, validation, search/recent queries, thumbnails, secret ref cleanup.
- `Secrets.kt` — `SecretsRepository`, `TinkSecretCipher` (AES-256-GCM, Android Keystore master key), `PreferencesSecretStore` (encrypted DataStore), `SecretCipherException`.
- `ThumbnailStore.kt` — `FileThumbnailStore`.
- `ProfileStore.kt` — DAO.

### `vnc-core` (7 Kotlin/Java files, 914 lines)
- `VncSession.kt` (450) — starts native thread, exposes `Flow<VncEvent>` via `Channel`, owns framebuffer `Bitmap` + lock, copies dirty rects via `NativeVnc.renderRect`, makes thumbnails, closes cleanly.
- `NativeVnc.java`, `NativeCallbacks.java` — JNI surface (package-private).
- `Security.kt` (233) — `SecurityPolicy`, `VncSecurityState`, `ServerCertificate`, `CertificateTrust` (system trust + SHA-256 pin + TOFU decision).
- `KeySyms.kt`, `FrameProgress.kt`, `VncLibrary.kt`.

### `native` (1,089 lines C + 76 smoke)
- `vnc_jni.c` — `dvnc_session` per connection, one pthread, LibVNC callbacks → JNI callbacks, command queue (pointer/key/cut-text), framebuffer reallocation, cert verification bridge, error classification.
- `CMakeLists.txt` + `cmake/apply_patches.cmake` + `versions.cmake` — static OpenSSL/libjpeg-turbo/LibVNCServer linked into `libvncclient.so`.

## 3. Data flow

```mermaid
flowchart TD
    server["RFB server"] -- "TCP" --> libvnc["LibVNCClient (native thread, vnc_jni.c)"]
    libvnc -- "callbacks: onConnect, onDirtyRects, onResize, onCursor, onCutText, onPassword, onCertificate, onError" --> jni["JNI (DetachCurrentThread-safe: cached JNIEnv on native thread)"]
    jni --> cb["VncSession.NativeCallbacks"]
    cb -- "trySend" --> ch["Channel of VncEvent (64, DROP_OLDEST)"]
    cb -- "NativeVnc.renderRect into locked Bitmap" --> fb["framebuffer Bitmap (locked)"]
    ch --> vm["SessionViewModel.handleEvent (Main)"]
    vm --> sm["SessionStateMachine / StateFlow"]
    sm --> state["SessionState (Compose)"]
    sm --> inv["FrameInvalidation"]
    sm --> clip["clipboardEvents"]
    state --> ui["SessionScreen UI"]
    inv --> view["RemoteSurfaceView (invalidate, drawFrame with Matrix transform, Surface)"]
``` 

- Pixel data never crosses JNI as arrays: C writes each dirty rect directly into the locked `Bitmap` pixels (`NativeVnc.renderRect`).
- Input flows the other way: `RemoteSurfaceView`/`TouchpadController` → `SessionViewModel.sendPointer/sendKey/...` → `VncSession` → `NativeVnc` → queued commands pumped on the native thread.

## 4. Session configuration

`VncConfig` (host, port, passwordProvider, jpegQuality, compressLevel, securityPolicy, certificateVerifier) is passed into `VncSession`. Quality presets map `FAST=3/1`, `BALANCED=6/5`, `BEST=9/9` (JPEG quality / zlib level) — `data/ConnectionProfile.kt:17-19`.

## 5. Persistence model

- Room v2 stores profiles and **references** to encrypted secrets only (e.g., `vncPasswordRef`); values live in Tink-encrypted DataStore entries (`Secrets.kt`).
- `allowBackup="false"` and explicit backup/data-extraction rules exclude secret storage and databases from backup/transfer (`app/src/main/AndroidManifest.xml:11`, `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml`).
- Thumbnails are stored as files via `FileThumbnailStore`, cleaned on profile delete.
- Room schema export is disabled (`exportSchema = false`), so migrations have no generated schema to diff against (`DV-RISK-023`).

## 6. Architectural strengths

1. **Clear separation** of pure, JVM-testable logic from Android/native code.
2. **Explicit memory ownership** in C (`dvnc_session`, manual free paths, documented `rfbInitClient` behaviour in `vnc_jni.c` header comment).
3. **Single-owner framebuffer**: one `Bitmap` guarded by `frameLock`, no pixel arrays across JNI.
4. **Attempt identity** (`attempt: AtomicLong`) prevents stale connect jobs from publishing state.
5. **Security is layered**: encrypted secrets at rest, SSH tunnel option, TLS + certificate pinning, no secret logging in main source.

## 7. Architectural concerns

| Concern | Evidence | Risk |
|---|---|---|
| `SessionViewModel` is a 976-line hub mixing connect flow, SSH retry loop, certificate/prompt orchestration, clipboard, lifecycle and persistence | `session/.../SessionViewModel.kt` | DV-RISK-007 |
| `VncSession` event channel conflates terminal events with high-rate frame notifications and may drop the former | `VncSession.kt:105-108` | DV-RISK-001 |
| Error-kind ordinals are hand-mirrored between Kotlin and C ("must stay in sync") | `VncSession.kt:39-59`; `vnc_jni.c:48-55` | DV-RISK-008 |
| Framebuffer size is dictated by the server with no upper bound | `VncSession.kt` resize handler; `vnc_jni.c` | DV-RISK-005 |
| `session` holds `SshTunnel` + `SshTunnelManager` + error classes in one file (357 lines) and connects to native-side prompt blocking in subtle ways | `SshTunnel.kt`, `SessionViewModel.kt:270-290` | DV-RISK-022 |
| `SessionViewModel` has no JVM tests; orchestration regressions are only caught by instrumented tests | `session/src/test` | DV-RISK-011 |
| `data` depends on `vnc-core` for enums (`SecurityPolicy`, `SshAuthMode`) — acceptable but couples persistence to core | `data/.../ConnectionProfile.kt:5` | note |

## 8. Verdict

Architecture is coherent and layered for a 7k-line app. The main structural debt is the orchestration hub (`SessionViewModel`), the shared event channel, and the untested ViewModel/native orchestration boundary.
