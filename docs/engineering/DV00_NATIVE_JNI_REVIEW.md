# DV-00 Native / JNI Review (Task F)

Files under review: `native/src/vnc_jni.c` (1,089 lines), `native/CMakeLists.txt`, `native/versions.cmake`, `native/cmake/apply_patches.cmake`, `native/patches/libvncserver/*`, `native/smoke/vnc_smoke.c`; Kotlin side `NativeVnc.java`, `NativeCallbacks.java`, `VncSession.kt`, `VncLibrary.kt`.
All findings VERIFIED (static) at `3b35f952`; nothing was compiled or run (WSL2 not installed, no NDK).

## 1. Native build system

- CMake superbuild builds OpenSSL `3.5.5`, libjpeg-turbo `3.1.3` and LibVNCServer `0.9.15` (+dfsg) as static libraries and links them with `vnc_jni.c` into `libvncclient.so` (`System.loadLibrary("vncclient")` from Kotlin).
- All third-party inputs are pinned with version + SHA-256 in `native/versions.cmake`; "a hash mismatch stops the build".
- Six patches are applied in order via `native/cmake/apply_patches.cmake` (`patch -p1 --forward --batch`), listed in `native/patches/libvncserver/series`:
  `0001_CVE-2026-32853`, `0002_CVE-2026-32854`, `1001_CMake-4` (CMake 4 compatibility), `CVE-2026-44988`, `CVE-2026-50538`, `2001_client_certificate_and_security_preference` (client-certificate + security-preference support required by VeNCrypt X509 flows).
- `CMakeLists.txt:13` aborts with `FATAL_ERROR "OpenSSL needs a Unix-like host. Build on Linux, macOS or WSL2."`; unsupported ABIs hit `FATAL_ERROR "Unsupported ABI"`.
- zlib comes from the NDK (not pinned in repo).
- NDK `29.0.14206865`, CMake `3.22.1` declared in `native/build.gradle.kts`.
- Host smoke program `native/smoke/vnc_smoke.c` (76 lines) links the same C code path against throwaway servers; run by `scripts/smoke-test.sh` / CI `host-smoke`. Not executed in DV-00.

## 2. Session/threading model

- One `dvnc_session` == one `rfbClient` == one `pthread`. `dvnc_session` embeds `rfbClient client` (or points to it) and is identified from callbacks via `session_of(client)`.
- `atomic_int stop` plus mutex-protected command queue; pointer motion is coalesced, button/key events are queued FIFO; `cut_text` clipboard outgoing is stored under `queue_lock` with `clipboard_pending`.
- The thread attaches to the JVM once, caches `JNIEnv` and the `JavaVM*`, and calls `AttachCurrentThread`/detach on exit (detach path guarded).
- Native entry points (`NativeVnc`): `create`, `start`, `sendPointer`, `sendKey`, `sendCutText`, `disconnect`, `renderRect`, `buildInfo`.

## 3. Framebuffer memory and pixel copy

- Custom `MallocFrameBuffer` allocates `width × height × 4` with overflow checks; manual `free` on every exit path in the thread function; header comment documents that `rfbInitClient()` frees the client on failure and that `client->frameBuffer` must be freed once.
- Pixel format is fixed: `client->format.bigEndian = FALSE`, bytes R,G,B,X (little-endian ARGB on Android `ARGB_8888` bitmap, wire order as configured in `vnc_jni.c:741-743`).
- `NativeVnc.renderRect(handle, bitmap, x, y, w, h)` locks the Android `Bitmap` pixels, copies the dirty rectangle with row stride handling, unlocks; on JNI exception it describes/clears and releases references.
- Allocation failure path: `malloc` failure recorded and surfaced as error rather than abort; Kotlin `VncSession` catches `Throwable` around Bitmap allocation and reports `VncErrorKind.UNKNOWN`.
- Desktop size is chosen by the server (resize callback → reallocate). There is **no upper bound** on dimensions/total bytes (`DV-RISK-005`).

## 4. JNI callback mapping

Kotlin `NativeCallbacks` (interface) declares callbacks invoked on the native thread, documented as "must return quickly; the native framebuffer is only valid while the callback is running". `find_methods` (`vnc_jni.c:847-872`) caches `jmethodID`s for and fails closed if any is missing:

| Callback | JNI signature | Meaning |
|---|---|---|
| `onConnected` | `()V` | RFB handshake complete |
| `onFramebufferUpdated` | `(IIII)V` | One decoded rectangle (x, y, w, h); native framebuffer valid only during this call |
| `onFrameFinished` | `()V` | One server FramebufferUpdate fully decoded |
| `onDesktopResized` | `(II)V` | New desktop width/height |
| `onError` | `(ILjava/lang/String;)V` | `kind` = `VncErrorKind` ordinal, message text |
| `onDisconnected` | `()V` | Session ended |
| `onPasswordRequested` | `()Ljava/lang/String;` | Blocks the native thread for the credential (PasswordBroker, 120 s) |
| `onCertificateRequested` | `([B[[B)Z` | Leaf DER + chain DER; blocks while `CertificateTrust` decides; `true` = accept |
| `onSecurityChanged` | `(IZ)V` | `VncSecurityState` ordinal + ARD flag (Apple security type 30) |
| `onCursorShape` | `(IIII[I)V` | Cursor hotspot, size, ARGB pixels |
| `onServerCutText` | `([B)V` | Server→client clipboard bytes (Latin-1) |

Every JNI call checks `ExceptionCheck`, describes and clears exceptions, and deletes local refs; `find_methods` returns 0 on any failure and the session errors out.
- `cb_cut_text` copies server clip text bytes and emits `onServerCutText`.
- Pointer/key/cut-text commands are queued under `queue_lock` and pumped on the native thread so input is sent promptly without concurrent writes to `rfbClient`.
- `onPasswordRequested` bridges to Kotlin's provider which blocks on `PasswordBroker`, 120 s timeout; `onCertificateRequested` bridges to `VerifyServerCertificate` → `CertificateTrust` (Kotlin); rejected verification fails the handshake with the rejection message.
- `NativeVnc.create(callbacks, host, port, jpegQuality, compressLevel, encodings, securityPolicy, username)` — `encodings` is LibVNCClient's space-separated preference list, `securityPolicy` is `SecurityPolicy.nativeValue` (0 allow, 1 prefer, 2 encrypted only), `username` serves ARD/Plain credentials (`NativeVnc.java:19-32`).

## 5. Error handling and identifiers

- C defines (`vnc_jni.c:48-55`): `DVNC_ERR_*` codes with comment "Must match com.vittix.drishtivnc.core.VncErrorKind."
- Kotlin `VncErrorKind` enum (`VncSession.kt:39-59`) relies on **ordinal** equality. Adding/reordering on one side silently misclassifies errors → **DV-RISK-008** (CONFIRMED).
- `remember_error` + log callback capture OpenSSL/libVNC error text into a 512-byte sanitised buffer (control characters stripped); error text is classified into auth/TLS/refused/unreachable/SSH/unknown kinds by keyword heuristics.
- Native thread start failure, session allocation failure, missing `vm`/`env`, and JNI exceptions are handled without crashing (error callback or logged).

## 6. Native allocation failure handling

| Failure | Handling |
|---|---|
| `malloc` for session / queue / clipboard | error recorded, session not started, Kotlin sees `VncErrorKind.UNKNOWN` |
| `pthread_create` failure | `LOGE("could not create the VNC thread: ...")` and start returns failure → Kotlin reports "Could not start the native VNC thread" (`VncSession.kt:183` area) |
| Framebuffer allocation (native) | error propagated; Kotlin closes with message |
| Bitmap allocation (Kotlin) | `catch (t: Throwable)` → `reportError("Could not allocate a WxH framebuffer: ...")` — does **not** close the native session; native thread keeps running until the user leaves (partial-state risk, folded into DV-RISK-005) |
| JNI exception in `renderRect` / callbacks | `ExceptionDescribe` + `ExceptionClear`; no pending-exception leak |

## 7. Lifecycle / use-after-free analysis

- `VncSession.close()` sets `closed`, swaps handle to 0, calls `NativeVnc.disconnect(handle)` which signals `stop` and joins the pthread **before** `release` frees the `dvnc_session`. Callbacks stop before the JNI object is released. (Verified by reading `close()` and the `nativeDisconnect`/`release` contract.)
- Callbacks use `session_of(client)` only while the thread is alive; handle is not used after join.
- `renderRect` is invoked from the native thread holding `frameLock` on the Kotlin side, so the Bitmap cannot be recycled concurrently.
- Prompt answers after native timeout are handled by broker design (see DV-RISK-025 in session review).

## 8. Protocol/encoding support delivered by LibVNCServer 0.9.15

- Security: None (1), VNC Authentication/DES (2), VeNCrypt (X509None, X509Vnc, plus patch-enabled client-certificate/security-preference flows), ARD/Apple security type 30 (flagged in `onSecurityChanged(state, ard)`; username passed to `create`), Plain-style username/password for ARD. TightVNC-type-16 is not supported by LibVNCClient (README limitation). UltraVNC MS Logon II is not supported.
- Encodings: LibVNCClient 0.9.15 set — Raw, CopyRect, RRE, Hextile, CoRRE, TRLE/ZRLE, Tight (JPEG quality configurable 0–9, zlib compress level 0–9), cursor/desktop pseudo-encodings (RichCursor, XCursor, ExtendedDesktopSize, DesktopSize). Encoding preference string is `VncConfig.DEFAULT_ENCODINGS` (see `vnc-core/.../VncSession.kt`), not runtime-tested in DV-00.
- Session/client error kind depends on the patched classifier; unsupported security types surface as auth/handshake failure.

## 9. Findings (native/JNI)

| ID | Severity | Finding | Evidence |
|---|---|---|---|
| DV-RISK-008 | P2 | Error ordinals duplicated Kotlin ↔ C | `vnc_jni.c:48-55`, `VncSession.kt:39-59` |
| DV-RISK-005 | P2 | Unbounded server desktop size → native + Bitmap memory risk; Bitmap failure does not close session | resize path in `vnc_jni.c`; `VncSession.kt:300-330` |
| DV-RISK-019 | P3 | Third-party CVE tracking process absent despite 5 CVE patches already carried | `native/versions.cmake`, `native/patches/libvncserver/series` |
| — | P3 | `vnc_jni.c` is 1,089 lines mixing callbacks, queue, error classification, cert bridge and JNI entry points | `native/src/vnc_jni.c` |
| — | P3 | zlib is NDK-provided and not pinned in `versions.cmake` | `native/CMakeLists.txt`, `versions.cmake` |

**Positive controls confirmed:** hash-pinned third-party tarballs, explicit free/cleanup paths, join-before-free ordering, `ExceptionCheck` after JNI calls, non-blocking `trySend` from native callbacks, no raw pixel arrays over JNI.

## 10. Verification status

Static only — **BLOCKED** for compile/smoke (`WSL2 not installed`, no NDK/CMake). No native test or sanitizer run exists in DV-00.
