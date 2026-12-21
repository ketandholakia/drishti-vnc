# Drishti VNC

A VNC client for Android (Kotlin, Jetpack Compose, LibVNCClient). Licence: GPLv3.

**Status:** Development build. Supports plain VNC, VeNCrypt/TLS with
certificate trust on first use (TOFU), and SSH tunnels. Saved credentials
use Tink and Android Keystore with optional biometric access control.
Prefer encrypted can fall back to plain VNC. Anonymous TLS does not verify
server identity. Reconnect is manual and hardware qualification is pending.

Before running Gradle on Linux or WSL2 with JDK 17, set `ANDROID_HOME` and
run `bash scripts/android-preflight.sh` for missing SDK packages.
The native workflow includes a dedicated `:app:lintDebug` job and these checks:

- `android`: installs NDK 29.0.14206865, CMake 3.22.1,
  `platforms;android-37.1` and build-tools 36.0.0, runs the JVM unit tests for
  all modules (including the new gesture unit tests), builds the debug APK and
  the instrumented-test APK for all three ABIs, passes `scripts/check-16kb.sh`
  on every `.so` in the APK, and checks that
  `lib/{arm64-v8a,armeabi-v7a,x86_64}/libvncclient.so` are all packaged.
- `host-smoke`: builds the Linux host binary against OpenSSL 3.5.5 and
  libjpeg-turbo 3.1.3 and passes the 20-cycle connect/click/disconnect test
  against TigerVNC and x11vnc.
- `emulator` (matrix): KVM x86_64 emulators for API 26 (minSdk, 4 KB pages,
  cold boot) and API 37.0 on a 16 KB page-size system image (snapshot boot; the
  test step asserts `getconf PAGESIZE` is 16384). On both, `run-emulator-tests.sh`
  runs `ConnectionFlowUiTest` (Compose UI, manual Compose clock during the
  connecting sheet, scroll strip), `VncSessionInstrumentedTest` against
  TigerVNC VncAuth, x11vnc VncAuth and TigerVNC `SecurityTypes=None`,
  `GestureInstrumentedTest` (synthetic multi-touch through the real view plus
  an embedded None/Raw RFB server), `PerfInstrumentedTest` (Tight then ZRLE,
  30 s each) with a `DrishtiPerf` summary in the job log, and on API 37+ only
  `LocalNetworkPermissionUiTest` with the permission revoked via `pm revoke`
  and "Don't allow" pressed through UiAutomator. A follow-up step checks the
  TigerVNC `xev` log on the runner for keysyms a, b, c and 1. Failure
  diagnostics (logcat, crash log, tombstones, per-pass test reports, perf
  logcat) are uploaded as artifacts.

## Core features

- **Encodings:** `tight zrle hextile copyrect raw` in that order (Tight with
  JPEG). LibVNCClient appends the DesktopSize (`NewFBSize`) pseudo-encoding and
  LastRect. DesktopSize reallocates the native framebuffer and the ARGB Bitmap
  and tells the renderer to reset its geometry.
- **Renderer:** each dirty rectangle is copied in C straight into a mutable
  ARGB_8888 Bitmap with `AndroidBitmap_lockPixels` (no pixel array crosses
  JNI), then drawn on a `SurfaceView` with a hardware canvas and a `Matrix`;
  the GPU scales and pans (no CPU rescaling). Redraws happen only on a server
  update or when the view moves. Fit-to-screen by default, pinch zoom,
  double-tap toggles fit and 100%. At fit-to-screen a two-finger drag sends
  scroll-wheel notches
  (vertical wheel, or horizontal buttons 6/7 if the server accepts them); once
  zoomed in, a two-finger drag only pans the local view and sends no scroll.
  An explicit Scroll toggle in the toolbar reveals a scroll strip
  (up/down/left/right) that sends wheel notches even while zoomed in. Frames
  per second and update-to-screen latency are logged under the `DrishtiPerf`
  tag.
- **Input (touchpad mode):** one-finger drag moves the remote pointer relative
  to its current position; tap = left click; two-finger tap = right click; a
  pinch zooms; long press then drag = left button held; the remote pointer is
  drawn on top; double-tap toggles fit/100% and suppresses the second tap's
  click. Pointer motion coalesces, button changes are never dropped. Soft
  keyboard through a Compose text field; extra-keys row (Esc, Tab, sticky
  Ctrl/Alt/Super, arrows, Home, End, PgUp, PgDn, Del, F1-F12) and a
  Ctrl+Alt+Del button. Characters map to X11 keysyms (Latin-1 code points;
  `0x01000000 | codePoint` for other Unicode).
- **Screens:** connection list (Recent + Saved, search, add/edit/delete),
  profile editor (name, host, port 5900 default, optional username, quality
  preset), connecting sheet (animated indeterminate progress indicator,
  password prompt, clear error text for wrong password / connection refused /
  server not reachable / local network permission denied with an Open settings
  button), session screen with a two-row floating toolbar (Keys, Extra,
  Scroll, Zoom and Ctrl+Alt+Del, Disconnect), a collapsible scroll strip and a
  connection security indicator. The session screen stays on the old
  `ACCESS_LOCAL_NETWORK` flow on API 37+: rationale first, system request, and
  a graceful denied state. No test-only flags exist in production code; the
  connecting progress indicator is a real `LinearProgressIndicator` and tests
  drive Compose's clock by hand.
- **Encoding override:** `VncConfig.encodings` (default
  `DEFAULT_ENCODINGS = "tight zrle hextile copyrect raw"`) is passed through
  `SessionViewModel` and `NativeVnc` into the native wrapper, which sets it as
  `rfbClient.appData.encodingsString` (sent to the server in `SetEncodings`).
  The app always uses the default; the instrumentation
  tests use it to force a single encoding for the Tight/ZRLE baseline.
- **Quality presets:** Fast = Tight JPEG quality 3 / zlib level 1, Balanced =
  6 / 5, Best = 9 / 9 (LibVNCClient's 0-9 scales).
- **Storage:** Room database (`profiles`) with name, host, port, username,
  quality, `lastUsedAt` and a small PNG thumbnail of the last frame under
  `filesDir/thumbnails`. Profiles reference optionally saved encrypted credentials.
- **Lifecycle:** the session lives in `SessionViewModel` and survives rotation.
  Going to the background disconnects cleanly after a 30 s grace period and
  offers Reconnect on return; an unexpected error or connection loss also
  offers Retry/Reconnect (no automatic reconnect yet).

## Security and connectivity

- **Encryption (TLS/VeNCrypt)** via LibVNCClient 0.9.15/OpenSSL 3.5.5.
  Each profile chooses `Encrypted only`, `Prefer encrypted` (default) or
  `Allow unencrypted`. Prefer encrypted selects TLS/VeNCrypt whenever offered
  and falls back to plain VNC only when no encrypted type exists — and only after an
explicit pre-authentication confirmation (deny fails closed with
`TRANSPORT_CONSENT_DENIED`). `Encrypted only` never falls back; SSH-tunnelled
sessions are exempt. VeNCrypt
  X509 sub-types (X509Vnc/X509None/X509Plain) prefer certificate-verified TLS
  over anonymous TLS; TLSVnc/TLSNone/TLSPlain report `Encrypted, server not
  verified`; plain None/VncAuth/ARD report `Not encrypted`. The session screen
  shows the negotiated state from LibVNCClient, not a hard-coded notice.
- **Certificate trust:** a LibVNCClient patch adds a peer-certificate-chain
  callback (DER, leaf first) to OpenSSL's verification hook. Drishti parses
  the leaf and shows subject, issuer, validity and SHA-256 fingerprint before
  the first connection to a self-signed/untrusted server. Trusting it stores
  the fingerprint in Room for that profile; later connections with a matching
  fingerprint are accepted as pinned without prompting. A changed fingerprint
  blocks the connection with old/new fingerprints and only proceeds after an
  explicit "Trust new certificate" action. Certificate validity (`notBefore`/
  `notAfter`) is checked before any trust or pin decision, and the hostname is
  matched against SAN dNSName/iPAddress entries with RFC 6125/9525 rules
  (single left-most non-IDN wildcard only; CN fallback only when no SAN). Certificates signed by Android's
  system trust store with a matching hostname connect silently. Anonymous TLS
  is labelled `Encrypted, server not verified`; if the Keystore or secrets are
  unavailable the user is asked for the password again.
- **Apple ARD (security type 30):** implemented through LibVNCClient's
  `GetCredential` callback using the profile username and password; the UI
  notes that third-party VNC clients do not get encryption from ARD sign-in
  and suggests an SSH tunnel.
- **SSH tunnels in Kotlin (sshj 0.50.0, Apache 2.0):** no libssh2 in the
  native build. sshj authenticates by password or private key (OpenSSH
  Ed25519/ECDSA/RSA and passphrase, with BouncyCastle bcprov-jdk18on 1.87 for
  older Android APIs), opens a loopback-only local `ServerSocket` on a free
  port and forwards it to the VNC host/port as seen from the SSH server.
  LibVNCClient then connects to `127.0.0.1:<local port>`. Host keys are
  trusted on first use per profile (SHA-256 fingerprint stored in Room);
  a changed host key blocks the tunnel with old/new fingerprints. SSH auth
  failure, host-key change, refused forwarding and generic SSH connection
  errors have separate titles/messages from VNC errors. Private keys are
  imported through the system document picker and stored in encrypted
  secrets storage, never copied to a plain file.
- **Secrets:** saved VNC passwords, SSH passwords, SSH private keys and key
  passphrases live in Jetpack DataStore Preferences encrypted with Tink
  AES-256-GCM; the Tink keyset is wrapped by an Android Keystore master key.
  Room stores only deterministic secret references and never a secret value.
  Saving a VNC password is optional per profile (editor toggle and password
  prompt checkbox). Optional biometric/device-credential authentication
  (`androidx.biometric`) gates saved secrets. If the Keystore key is missing
  or reset, decryption returns an explicit "unavailable" result, the stale
  entry is dropped, and the user is asked for the password again instead of
  crashing. `dataExtractionRules`/`fullBackupContent` explicitly exclude the
  secrets DataStore and Tink keyset, in addition to `allowBackup="false"`.
  Secret values are never logged; an instrumented test clears logcat,
  connects, and greps the captured log for the throwaway password, and the
  emulator runner also greps logcat after connect passes.
- **Local cursor:** LibVNCClient is asked for RichCursor/XCursor/PointerPos
  and the cursor-shape callback copies ARGB pixels to a Bitmap. The
  `SurfaceView` draws the server cursor at the touchpad pointer hotspot so it
  moves immediately without a server round trip; if the server sends no
  shape, the previous ring overlay is used.
- **Clipboard:** basic Latin-1 RFB cut text. Server `ServerCutText` updates
  the Android clipboard; the phone sends clipboard text on foreground
  resume/first frame and via the toolbar "Send clipboard" button. Non-Latin-1
  characters are replaced with `?` rather than sending garbage. Clipboard
  sharing is a per-profile four-mode choice (off, phone → remote, remote →
  phone, both), off by default; the session shows a tap-to-stop badge, pauses
  in background, suppresses echo, and a legacy enabled profile maps to both
  directions. The app only reads the Android clipboard in foreground
  lifecycle handlers/toolbar actions.
- **Server hints:** rejected encrypted/unknown security types explain how to
  adjust RealVNC ("Prefer on", allow legacy VNC viewers), TightVNC security
  type 16 (unsupported by LibVNCClient; enable standard auth or use SSH), and
  TightVNC/macOS Screen Sharing without encryption (use SSH).

Known limits / choices: horizontal two-finger scroll (wheel buttons 6/7) is
only delivered if the server accepts those buttons; a double tap toggles
fit/100% and suppresses the second tap's click (the first click is still
sent); LibVNCClient 0.9.15 has no authentication handler for TightVNC
security type 16 (servers offering standard VncAuth/None/VeNCrypt still work);
SSH tunneling uses sshj + BouncyCastle on the JVM/Android side rather than
libssh2; certificate pinning is TOFU/manual per profile (system-CA-valid
certificates with matching hostnames connect silently); native read timeout is
30 s because LibVNCClient counts EAGAIN retries rather than wall time.

Performance baseline from `PerfInstrumentedTest` on run 49978047287 (TigerVNC
with `SecurityTypes=None`, 1920x1080 busy `feh` slideshow, Balanced preset,
30 s per encoding, `DrishtiPerf` update-to-screen from native frame callback to
after `unlockCanvasAndPost`; x86_64 KVM emulators with software GPU, so this is
a regression baseline and not proof of the 50 ms target on a real phone):

| Emulator | Encoding | Frames | fps | Median | p95 | Min | Max |
|---|---|---:|---:|---:|---:|---:|---:|
| API 26 (4 KB pages) | Tight | 1120 | 37.33 | 11.32 ms | 39.05 ms | 0.14 ms | 52.84 ms |
| API 26 (4 KB pages) | ZRLE | 153 | 5.10 | 2.07 ms | 2.80 ms | 1.77 ms | 4.74 ms |
| API 37 (16 KB pages) | Tight | 277 | 9.23 | 18.73 ms | 116.37 ms | 0.67 ms | 198.70 ms |
| API 37 (16 KB pages) | ZRLE | 87 | 2.90 | 2.04 ms | 3.50 ms | 0.60 ms | 5.48 ms |

Earlier local Raw-server measurement on an API 36 x86_64 emulator: a
1920x1080 update took 4.49 ms on average (1.47-5.88 ms over 14 steady frames,
first frame 120 ms including initial texture upload), limited by the Python
Raw server's ~0.5-2 fps. No real arm64 phone, Windows or macOS VNC server has
been exercised yet.

## Modules

| Module | Contents |
|---|---|
| `vnc-core` | Java JNI declarations, `VncSession`/`VncEvent`/`VncErrorKind`, keysym mapping, dirty-rect accounting |
| `native` | CMake superbuild (OpenSSL, libjpeg-turbo, LibVNCClient), `vnc_jni.c` (C framebuffer copy, error classification) |
| `session` | Pure `SessionStateMachine`, `PasswordBroker`, Android `SessionViewModel` |
| `data` | Room `DrishtiDatabase`, `ConnectionProfile`, `ProfileRepository`, `FileThumbnailStore` |
| `app` | Compose connection list, profile editor, session screen, hardware-canvas `RemoteSurfaceView`, touchpad/keyboard input, About screen |

## Build

Requirements: JDK 17, Android SDK platform `android-37.1`, build-tools 36.0.0,
NDK 29.0.14206865, CMake 3.22.1, ninja, perl, make, patch, nasm.

    export ANDROID_HOME=/path/to/sdk
    ./gradlew :app:assembleDebug
    ./gradlew :app:assembleDebugAndroidTest

The APK is `app/build/outputs/apk/debug/app-debug.apk` and contains
`lib/{arm64-v8a,armeabi-v7a,x86_64}/libvncclient.so`. The native superbuild builds
OpenSSL, libjpeg-turbo and LibVNCClient for each ABI, so a full build is slow.

### Native-only build (Linux, macOS or WSL2; not plain Windows)

    scripts/build-native.sh            # all three ABIs, then the 16 KB check
    ABIS=arm64-v8a scripts/build-native.sh

Output: `build/jniLibs/<abi>/libvncclient.so`. Plain Windows cannot build the
superbuild because OpenSSL's `Configure` needs a Unix shell; use WSL2 or the
GitHub Actions workflow instead.

## Tests

JVM unit tests (state machine, password broker, keysym mapping,
gesture-to-pointer logic, profile repository and first-frame area accounting):

    ./gradlew :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
      :data:testDebugUnitTest :app:testDebugUnitTest

Linux host test, 20 connect/click/disconnect cycles against TigerVNC and
x11vnc (needs the packages listed in the workflow):

    cmake -S native -B build/host -G Ninja && cmake --build build/host
    scripts/smoke-test.sh build/host/vnc_smoke

Instrumented tests (all under `app/src/androidTest`):

- `VncSessionInstrumentedTest` connects, waits for the first frame, left
  clicks, disconnects, then does 20 reconnects checking for leftover native
  threads and native-heap growth. Skipped unless `vncHost`/`vncPort` (and
  `vncPassword` for VncAuth) are supplied as instrumentation arguments; the
  password is never compiled into a test. It runs against TigerVNC with
  VncAuth, `x11vnc` with VncAuth, and TigerVNC with `SecurityTypes=None`.
- `ConnectionFlowUiTest` drives the Compose UI (add profile, connect, first
  frame, type keys through the IME field, extra-keys row, Scroll toggle and
  strip, disconnect). It uses `composeTestRule.mainClock.autoAdvance = false`
  and advances the clock by hand while the connecting sheet is showing
  (`SessionTestSupport.waitForTagWithManualClock`), so the indeterminate
  progress animation cannot keep the test from settling.
- `GestureInstrumentedTest` is self-contained: it embeds `RfbTestServer`, a
  minimal RFB 3.8 None-auth Raw-encoding server on `127.0.0.1` that records
  every pointer event. It dispatches synthetic multi-touch `MotionEvent`s to
  the real `RemoteSurfaceView` and asserts the view transform
  (`scale`/`offset`/`fitMode`/`canPan`, snapshotted from the `Matrix`) and the
  pointer/scroll/button events the server received: pinch zoom, two-finger
  drag at fit (wheel buttons, no pan), two-finger drag while zoomed (pan, no
  scroll), and double-tap toggle.
- `LocalNetworkPermissionUiTest` (API 37+ only) checks the denied
  `ACCESS_LOCAL_NETWORK` flow. It runs only when the permission is already
  revoked and `-e expectLocalNetworkDenied true` is passed; UiAutomator
  (`androidx.test.uiautomator`) finds and presses "Don't allow" in the system
  permission dialog, then the test asserts the denied text and the "Open
  settings" button are displayed. An app cannot revoke its own runtime
  permission without the process being killed, so the runner script does
  `adb shell pm revoke com.vittix.drishtivnc
  android.permission.ACCESS_LOCAL_NETWORK` before this pass.
- `PerfInstrumentedTest` is skipped unless `vncHost`/`vncPort` are supplied.
  With a 30 s window per encoding, it connects twice to the busy 1920x1080
  server using `SessionViewModel(encodings = "tight")` then
  `SessionViewModel(encodings = "zrle")` at the default Balanced preset,
  brackets the measurement with `PERF_START`/`PERF_END` markers under the
  `DrishtiPerf` tag, and fails if no frames rendered. `scripts/perf-summary.py`
  parses the captured logcat and prints, per encoding, frames, duration, fps,
  and the median/p95/min/max of `update_to_screen` latency (measured from the
  native frame callback to after `unlockCanvasAndPost`; zero-latency redraws
  are excluded from latency samples but counted as frames).
- `SecurityInstrumentedTest` runs against TigerVNC `X509Vnc` cert A and cert B
  and `TLSVnc` anonymous TLS: first-use certificate prompt details, fingerprint
  stored in Room, prompt-free reconnect using the stored fingerprint,
  `Encrypted and verified` vs `Encrypted, server not verified`, changed
  fingerprint block with old/new SHA-256, explicit trust-new updating the pin,
  and `Encrypted only` rejecting a plain server with the RealVNC/legacy hint.
- `SshTunnelInstrumentedTest` uses the runner's OpenSSH servers on 2222 (host
  key A) and 2223 (host key B) in front of localhost-only TigerVNC :71:
  password login + encrypted saved SSH password, Ed25519 key import from an
  encrypted OpenSSH file + saved passphrase, TOFU host key stored per profile,
  reconnects without SSH prompts, changed host key blocking the tunnel,
  distinct wrong-SSH-password and refused-forward errors, and a scan proving
  no plaintext private key was written under app files.
- `ClipboardIncomingInstrumentedTest` and
  `ClipboardOutgoingInstrumentedTest` run against TigerVNC :78 with `xclip` on
  the host: server `ServerCutText` reaches the Android clipboard and the
  toolbar "Send clipboard" button delivers phone Latin-1 text back to the
  TigerVNC clipboard (verified by the runner script).
- `SecretLeakInstrumentedTest` clears logcat, connects with the throwaway
  password and greps the captured logcat for that password; the runner also
  greps logcat after UI, TLS and SSH passes for the test passwords and key
  passphrase.
- `SessionTestDriver` is the shared direct-ViewModel prompt driver used by the
  security/SSH/secret tests (it answers certificate trust/reject, SSH
  password/passphrase and VNC authentication prompts).

Basic invocation (the filtered classes are passed as
`-Pandroid.testInstrumentationRunnerArguments.class=...` by the runner):

    adb shell am instrument -w \
      -e vncHost 10.0.2.2 -e vncPort 5900 -e vncPassword secret \
      com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner

`10.0.2.2` is the host loopback from the Android emulator.

16 KB page alignment of the packaged libraries:

    bash scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk

### Emulator CI job

`emulator` in `.github/workflows/native.yml` runs on `ubuntu-24.04` with KVM
enabled through the usual udev rule for `/dev/kvm`.

| Matrix entry | API level | System image | Emulator channel | AVD settings |
|---|---|---|---|---|
| `api26` | 26 (minSdk) | `system-images;android-26;google_apis;x86_64` | stable | default profile, 2 cores, cold boot (`-no-snapshot`) |
| `api37-16k` | `37.0` | `system-images;android-37.0;google_apis_ps16k;x86_64` | canary | `pixel_7_pro`, 4 GB RAM, 8 GB data partition, `-feature GLDirectMem,HasSharedSlotsHostMemoryAllocator`, snapshot boot |

- Why these images: API 26 is `minSdk` and its `google_apis` x86_64 image is
  the smallest 64-bit image at that level. API 37.0 matches the `targetSdk`
  major level; `google_apis_ps16k` is the only Google APIs variant published
  with 16 KB pages for API 37 (API 37 has no ATD image, and is published only
  as minor versions, hence the quoted `"37.0"`).
- The 16 KB AVD would not finish booting with the default (profile-less,
  ~1.5 GB) hardware; it boots with the settings above. The test step runs
  `adb shell getconf PAGESIZE` first and fails unless the guest reports 16384.
  The API 26 entry cold-boots because its quickboot snapshot once reported
  `boot_completed` before system services were ready, making the emulator
  action's first `input keyevent` exit 137 and leaving its Node process stuck
  on the emulator's open stdio. Both `android-emulator-runner` steps also have
  step timeouts, and each Gradle pass in `run-emulator-tests.sh` is bounded to
  420 s.
- Servers: `scripts/start-vnc-servers.sh` starts these loopback-only VNC
  servers, all on 1024x768 except the perf server, and reaches them from the
  emulator through `10.0.2.2`:
  - `:71`/5971 TigerVNC VncAuth (UI/session/key log; `xev -root` records
    keysyms a, b, c and 1 for the workflow check).
  - `:72`/5972 `x11vnc` on Xvfb VncAuth.
  - `:73`/5973 TigerVNC `SecurityTypes=None` (existing None-auth session pass).
  - `:74`/5974 TigerVNC `SecurityTypes=None` 1920x1080 busy six-image JPEG
    slideshow (`feh --fullscreen --slideshow-delay 0.1`) for perf.
  - `:75`/5975 TigerVNC `X509Vnc` with self-signed cert A + VncAuth.
  - `:76`/5976 TigerVNC `TLSVnc` (anonymous TLS) + VncAuth.
  - `:77`/5977 TigerVNC `X509Vnc` with self-signed cert B + VncAuth (changed
    fingerprint).
  - `:78`/5978 TigerVNC `SecurityTypes=None -SendCutText -AcceptCutText` for
    the `xclip` clipboard round trip.
  `scripts/start-ssh-servers.sh` adds two throwaway OpenSSH daemons on
  `:2222` (host key A) and `:2223` (host key B) with a password user
  (`dvncpw`) and an Ed25519 key user (`dvnckey`); it generates an encrypted
  Ed25519 client key with `SSH_KEY_PASSPHRASE`. The throwaway VNC/SSH
  passwords and key passphrase are job-level env variables (`VNC_PASSWORD`,
  `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE`), never source code. The script also
  fails if the perf slideshow process is not running and logs the `xwininfo`
  tree to `build/vnc-servers/perf-window.txt`.
- `scripts/run-emulator-tests.sh` runs `:app:connectedDebugAndroidTest` once
  per pass via `scripts/run-gradle.sh` (which retries transient Maven/Gradle
  429/network failures), passing `vncHost=10.0.2.2`, `vncPort` and
  `vncPassword` as `android.testInstrumentationRunnerArguments.*` Gradle
  properties (AGP passes them to the runner as `-e`). After each pass the
  script parses the JUnit XML and enforces the expected executed-test count and
  zero failures/errors:
  - `secret-logcat` (5971): `SecretLeakInstrumentedTest` clears logcat,
    connects and greps logcat for the password.
  - `tigervnc` (5971): `ConnectionFlowUiTest`; logcat is grepped for secrets.
  - `tigervnc-session` (5971): `VncSessionInstrumentedTest` against TigerVNC
    VncAuth.
  - `gestures` (5971; test uses its embedded server): `GestureInstrumentedTest`.
  - `x11vnc` (5972): `VncSessionInstrumentedTest`.
  - `tigervnc-none` (5973): `VncSessionInstrumentedTest` against None auth.
  - `tls-x509` (5975): `SecurityInstrumentedTest` with cert A (:75), `TLSVnc`
    (:76) and cert B (:77) for first-use trust, stored pin reconnect,
    changed-fingerprint block/trust-new, anonymous TLS state and encrypted-only
    rejection; logcat secret grep follows.
  - `clipboard-in` (5978): runner feeds `xclip` clipboard changes on `:78`
    while `ClipboardIncomingInstrumentedTest` waits for Android clipboard text.
  - `clipboard-out` (5978): `ClipboardOutgoingInstrumentedTest` sets the
    Android clipboard, uses "Send clipboard" and the ViewModel path; a host
    watcher polls `xclip -o` on `:78` while the viewer is connected and fails
    unless the phone token arrives.
  - `ssh-tunnel` (5971 + 2222/2223): `SshTunnelInstrumentedTest` covers
    password + saved SSH password, encrypted Ed25519 key + saved passphrase,
    TOFU host key, changed host key block, wrong SSH password and refused
    forward; logcat secret grep follows.
  - `permission-denied` (5971, API 37+ only): revoke
    `ACCESS_LOCAL_NETWORK` with `pm revoke`, then run
    `LocalNetworkPermissionUiTest` with `expectLocalNetworkDenied=true`.
  - `perf` (5974): clear logcat, run `PerfInstrumentedTest` (Tight then ZRLE,
    30 s each), capture `DrishtiPerf` logcat to
    `artifacts/perf-drishti-<sdk>.txt`, and run `scripts/perf-summary.py`,
    which prints the per-encoding summary into the job log and fails the pass
    if either encoding has no samples. These x86_64 software-GPU numbers are a
    regression baseline, not proof of the 50 ms target on a real phone.
  It stops the emulator itself at the end because the emulator's
  `crashpad_handler` can otherwise outlive the emulator and keep
  `android-emulator-runner` from finishing after the tests passed. The
  emulator job timeout is 150 minutes and the test step timeout is 60 minutes;
  each pass is bounded to 420 s.
- Caching: `actions/cache` (pinned to the full commit SHA of `v6.1.0` in
  `.github/workflows/native.yml`) keeps `~/.gradle/caches` and
  `~/.gradle/wrapper` keyed on the Gradle files in the `lint`, `android` and
  `emulator` jobs, and the AVD (`~/.android/avd/*`, `~/.android/adb*`) keyed on
  AVD name, API level and target. On a cache miss a first
  `android-emulator-runner` step boots the AVD once so its quickboot snapshot
  is saved. Animations are disabled on the test step
  (`disable-animations: true`).
- On failure the job uploads `emulator-<entry>-failure`: `artifacts/` (logcat,
  crash log, tombstones pulled from `/data/tombstones`, perf logcat, and the
  connected-test results/reports copied after each pass), the Gradle report
  paths, and `build/ssh-servers/*.log` / `build/vnc-servers/*.log`.

## Pinned versions

| Component | Version |
|---|---|
| LibVNCClient | 0.9.15 plus Ubuntu security/CMake patches and `2001_client_certificate_and_security_preference.patch` (`native/patches`) |
| OpenSSL | 3.5.5 |
| libjpeg-turbo | 3.1.3 |
| zlib | from the NDK |
| sshj / slf4j-api / asn-one | 0.50.0 / 2.0.17 / 0.8.0 |
| Bouncy Castle bcprov-jdk18on | 1.87 |
| Tink Android / DataStore Preferences / Biometric | 1.24.0 / 1.3.0 / 1.4.0 |
| Android Gradle plugin | 9.4.1 |
| Gradle | 9.6.0 |
| Kotlin / Compose compiler plugin | 2.5.0 |
| compileSdk / targetSdk / minSdk | 37.1 / 37 / 26 |
| SDK build-tools | 36.0.0 |
| NDK | 29.0.14206865 |
| CMake | 3.22.1 |
| Compose BOM | 2026.12.00 |
| AndroidX activity-compose | 1.13.0 |
| AndroidX lifecycle | 2.11.1 |
| AndroidX core-ktx | 1.19.1 |
| kotlinx-coroutines | 1.11.0 |
| JUnit | 4.13.2 |
| androidx.test ext-junit / runner / rules / espresso | 1.3.0 / 1.7.0 / 1.7.0 / 3.7.0 |
| androidx.test.uiautomator | 2.4.1 |
| Room / KSP | 2.8.5 / 2.3.16 |
| Compose UI test (ui-test-junit4 / ui-test-manifest) | from Compose BOM 2026.12.00 (Compose 1.13.1) |
| GitHub Actions: checkout / setup-java / upload-artifact / cache | SHA-pinned: v7.0.1 / v6.3.0 / v7.0.2 / v6.1.0 |
| reactivecircus/android-emulator-runner | SHA-pinned: v2.38.0 |
| Emulator package | latest on `stable` (37.3.10.0 for API 26) or `canary` (37.4.4 for API 37), not version-pinned |
| CI system images | `android-26;google_apis;x86_64`, `android-37.0;google_apis_ps16k;x86_64` |

The OpenSSL and libjpeg-turbo versions are the ones the 20-cycle
TigerVNC/x11vnc host test was last run with; they were not bumped for Android.
Hashes and URLs are in `native/versions.cmake`. The OpenSSL hash is from
`openssl-3.5.5.tar.gz.sha256` on openssl.org; the libjpeg-turbo hash is the
official 3.1.3 release tarball digest.

### Choices that are not covered by a test yet

- **AGP 9.4.1 + Kotlin 2.5.0 + Gradle 9.6.0.** AGP 9.4.1 is the newest stable
  AGP that Kotlin 2.5.0 documents as fully supported; AGP 9.5.x is newer but
  outside that range. AGP 9.4 requires Gradle 9.6.0 and JDK 17.
- **compileSdk 37.1 / targetSdk 37.** Compose 1.13.1 (BOM 2026.12.00)
  requires a compile SDK of at least 37.1, so the modules set
  `compileSdk = 37` and `compileSdkMinor = 1`, which selects the SDK package
  `platforms;android-37.1`. The workflow installs exactly that. `targetSdk`
  stays at the 37 major level.
- **Built-in Kotlin.** AGP 9 compiles Kotlin itself, so no
  `org.jetbrains.kotlin.android` plugin is applied. The Compose plugin at 2.5.0
  raises AGP's default KGP (2.2.10) to 2.5.0.
- **AndroidX versions** were checked to exist on Google Maven and are compiled
  and packaged by the green GitHub Actions `android` job (JDK 17, ubuntu-24.04)
  and by the WSL2 reproduction.
- **Tooling that had to be supplied for the local Linux check.** The WSL2
  check used Linux build-tools 36.0.0, the Linux NDK r29 archive, CMake 3.22.1
  and Ninja 1.13.2, plus the SDK-platform files installed by `sdkmanager`
  (`platforms;android-37.1`). The workflow installs the same NDK, CMake,
  platform and build-tools with `sdkmanager` and apt's `ninja-build` and
  `nasm`.
- The desktop resize event is emitted from the native `MallocFrameBuffer`
  override (LibVNCClient has no public resize callback), and
  `FramebufferUpdated` is coalesced to one event per server update message.
- **Android 17 local network permission.** Apps targeting SDK 37 are blocked
  from connecting to local-network addresses (including the emulator host at
  `10.0.2.2`) until `ACCESS_LOCAL_NETWORK` is granted. The manifest declares
  it, the test screen requests it before the first connection on API 37+, and
  the instrumented tests grant it with `GrantPermissionRule` on API 37+
  (except the permission-denied pass) because they drive `VncSession`/session
  screens directly. This was found by the API 37 emulator job: without the
  grant LibVNCClient logged `ConnectClientToTcpAddr6: connect` /
  `Unable to connect to VNC server`. Denial is tested by revoking the
  permission from the runner with `adb shell pm revoke` and pressing the
  system dialog's "Don't allow" through UiAutomator: a running app cannot
  revoke its own granted runtime permission without the system killing its
  process, so it cannot be done purely in-process.
- **Not covered yet:** the gesture test uses synthetic `MotionEvent` objects
  dispatched to the real view and an embedded Raw RFB server on loopback, not
  a physical touchscreen or a real server's scroll behavior; horizontal scroll
  is verified only as buttons 6/7 sent to that test server. The Tight/ZRLE
  timing runs on an x86_64 emulator with software GPU (SwiftShader), so it is
  a regression baseline, not a phone measurement of the 50 ms target. The
  perf server's slideshow is host-side X11; whether the server actually picks
  JPEG for a frame depends on LibVNCClient/TigerVNC heuristics. No real arm64
  phone and no Windows/macOS VNC server have been exercised.
- The workflow adds a dedicated `lint` job (`:app:lintDebug`), runs
  `scripts/android-preflight.sh` before Android Gradle jobs, and pins all
  GitHub Actions to full commit SHAs (workflow execution for these edits is
  not yet verified on GitHub Actions).

## Native design

- One `rfbClient` per `VncSession`, on one pthread created on first `start()`.
- Callbacks are marshalled into a Kotlin `Flow`: `Connected`,
  `FramebufferUpdated(dirty rect)`, `DesktopResized`, `Error`, `Disconnected`.
  `FramebufferUpdated` carries the bounding box of all rectangles decoded in one
  server update; pixel data is copied into the `Bitmap` before the event is sent.
- Pointer motion is coalesced to the newest position per button state and sent at
  most once per loop iteration (one server message/frame). Button-state changes
  are queued, so a tap that arrives as press+release within one iteration is
  still sent as two events on consecutive iterations. Key events go through a
  small queue. `SendPointerEvent`/`SendKeyEvent` are serialized by a mutex.
- The framebuffer is allocated by a custom `MallocFrameBuffer` and freed by the
  wrapper on every exit path, because `rfbClientCleanup()` does not free it and
  `rfbInitClient()` frees the client when it fails.
- The password is requested from Kotlin only when LibVNCClient asks for it and
  is not retained by the wrapper.
- `FrameProgress` counts the area of the rectangles actually received, so an
  update carrying only pseudo-encodings is not mistaken for the first frame.
