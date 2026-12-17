# Drishti VNC

A VNC client for Android (Kotlin, Jetpack Compose, LibVNCClient). Licence: GPLv3.

**Status:** phase 2 (MVP, unencrypted plain VNC with None and VNC password
authentication). The `native` workflow runs on every push and pull request and
is green on GitHub Actions (run 49957047381, commit `d0eed3d`; all four jobs,
including both emulator matrix entries with the Compose UI test and the
TigerVNC key check):

- `android`: installs NDK 29.0.14206865, CMake 3.22.1,
  `platforms;android-37.1` and build-tools 36.0.0, runs the JVM unit tests for
  all modules, builds the debug APK and the instrumented-test APK for all three
  ABIs, passes `scripts/check-16kb.sh` on every `.so` in the APK, and checks
  that `lib/{arm64-v8a,armeabi-v7a,x86_64}/libvncclient.so` are all packaged.
- `host-smoke`: builds the Linux host binary against OpenSSL 3.5.5 and
  libjpeg-turbo 3.1.3 and passes the 20-cycle connect/click/disconnect test
  against TigerVNC and x11vnc.
- `emulator` (matrix): KVM x86_64 emulators for API 26 (minSdk, 4 KB pages,
  cold boot) and API 37.0 on a 16 KB page-size system image (snapshot boot; the
  test step asserts `getconf PAGESIZE` is 16384). On both, `run-emulator-tests.sh`
  runs `VncSessionInstrumentedTest` (connect/first frame/click/disconnect and
  20 reconnects without leftover `dvnc-rfb` threads or native-heap growth)
  against TigerVNC and x11vnc, plus `ConnectionFlowUiTest` (Compose UI: add a
  profile, connect to TigerVNC, wait for the first frame, type "abc1" through
  the IME field, open the extra-keys row, disconnect) on the TigerVNC pass; a
  follow-up step checks the TigerVNC `xev` log on the runner for keysyms a, b,
  c and 1. Failure diagnostics (logcat, crash log, tombstones, per-server test
  reports) are uploaded as artifacts.

## Phase 2 features

- **Encodings:** `tight zrle hextile copyrect raw` in that order (Tight with
  JPEG). LibVNCClient appends the DesktopSize (`NewFBSize`) pseudo-encoding and
  LastRect. DesktopSize reallocates the native framebuffer and the ARGB Bitmap
  and tells the renderer to reset its geometry.
- **Renderer:** each dirty rectangle is copied in C straight into a mutable
  ARGB_8888 Bitmap with `AndroidBitmap_lockPixels` (no pixel array crosses
  JNI), then drawn on a `SurfaceView` with a hardware canvas and a `Matrix`;
  the GPU scales and pans (no CPU rescaling). Redraws happen only on a server
  update or when the view moves. Fit-to-screen by default, pinch zoom,
  two-finger pan, double-tap toggles fit and 100%. Frames per second and
  update-to-screen latency are logged under the `DrishtiPerf` tag.
- **Input (touchpad mode):** one-finger drag moves the remote pointer relative
  to its current position; tap = left click; two-finger tap = right click;
  two-finger drag = scroll wheel; long press then drag = left button held; the
  remote pointer is drawn on top. Pointer motion coalesces, button changes are
  never dropped. Soft keyboard through a Compose text field; extra-keys row
  (Esc, Tab, sticky Ctrl/Alt/Super, arrows, Home, End, PgUp, PgDn, Del, F1-F12)
  and a Ctrl+Alt+Del button. Characters map to X11 keysyms (Latin-1 code
  points; `0x01000000 | codePoint` for other Unicode).
- **Screens:** connection list (Recent + Saved, search, add/edit/delete),
  profile editor (name, host, port 5900 default, optional username, quality
  preset), connecting sheet (progress, password prompt, clear error text for
  wrong password / connection refused / server not reachable / local network
  permission denied with an Open settings button), session screen with a
  floating toolbar (keys, extra keys, fit/100%, Ctrl+Alt+Del, disconnect) and
  a "Not encrypted" notice. The session screen stays on the old
  `ACCESS_LOCAL_NETWORK` flow on API 37+: rationale first, request, and a
  graceful denied state.
- **Quality presets:** Fast = Tight JPEG quality 3 / zlib level 1, Balanced =
  6 / 5, Best = 9 / 9 (LibVNCClient's 0-9 scales).
- **Storage:** Room database (`profiles`) with name, host, port, username,
  quality, `lastUsedAt` and a small PNG thumbnail of the last frame under
  `filesDir/thumbnails`. Passwords are never stored; the UI asks on each
  connect.
- **Lifecycle:** the session lives in `SessionViewModel` and survives rotation.
  Going to the background disconnects cleanly after a 30 s grace period and
  offers Reconnect on return; an unexpected error or connection loss also
  offers Retry/Reconnect (no automatic reconnect yet).

Known limits / choices: two-finger drag both pans the local view and sends
scroll-wheel notches (literal reading of the two requirements); a double tap
toggles fit/100% and suppresses the second tap's click (the first click is
still sent); `username` is stored but unused for None/VncAuth (reserved for
phase 3); no TLS/VeNCrypt encryption yet; native read timeout is 30 s because
LibVNCClient counts EAGAIN retries rather than wall time. Performance measured
on the local API 36 x86_64 emulator against a throwaway Raw RFB server (not
Tight/ZRLE, not a physical phone): a 1920x1080 update took 4.49 ms on average
(1.47-5.88 ms over 14 steady frames, first frame 120 ms including initial
texture upload) from `onFrameFinished` to after `unlockCanvasAndPost`; frame
rate was limited by the Python Raw server (~0.5-2 fps). A 320x240 update took
0.6-2.7 ms at ~15 fps. No real arm64 phone, Windows or macOS VNC server has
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

Instrumented test (connect, first frame, left click, disconnect, then 20
reconnects checking for leftover native threads and native-heap growth). It is
skipped unless a server is supplied through instrumentation arguments; the
password is always supplied as an argument, never compiled into the test:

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
- Servers: `scripts/start-vnc-servers.sh` starts TigerVNC (`:71`, port 5971,
  VncAuth) and `x11vnc` on Xvfb (`:72`, port 5972), both on `127.0.0.1`, with
  a 1024x768 generated photo set as the root background. The emulator reaches
  them through `10.0.2.2`. The throwaway password is the job-level
  `VNC_PASSWORD` (`drishti1`, same as the host smoke test).
- `scripts/run-emulator-tests.sh` runs `:app:connectedDebugAndroidTest` once
  per server, passing `vncHost=10.0.2.2`, `vncPort` and `vncPassword` as
  `android.testInstrumentationRunnerArguments.*` Gradle properties (AGP passes
  them to the runner as `-e`). The TigerVNC pass runs both
  `ConnectionFlowUiTest` and `VncSessionInstrumentedTest`; the x11vnc pass
  filters to `VncSessionInstrumentedTest`. It stops the emulator itself at the
  end because the emulator's `crashpad_handler` can otherwise outlive the
  emulator and keep `android-emulator-runner` from finishing after the tests
  passed. `scripts/start-vnc-servers.sh` also runs `xev -root -event keyboard`
  on `:71` so the workflow can check that the Compose UI test's typed keys
  (`a`, `b`, `c`, `1`) reached TigerVNC.
- Caching: `actions/cache@v6.1.0` keeps `~/.gradle/caches` and
  `~/.gradle/wrapper` keyed on the Gradle files, and the AVD
  (`~/.android/avd/*`, `~/.android/adb*`) keyed on AVD name, API level and
  target. On a cache miss a first `android-emulator-runner` step boots the AVD
  once so its quickboot snapshot is saved. Animations are disabled on the test
  step (`disable-animations: true`).
- On failure the job uploads `emulator-<entry>-failure`: `artifacts/` (logcat,
  crash log, tombstones pulled from `/data/tombstones`, and the connected-test
  results/reports copied after each server run) plus the Gradle report paths.

## Pinned versions

| Component | Version |
|---|---|
| LibVNCClient | 0.9.15 plus Ubuntu security and CMake 4 patches (`native/patches`) |
| OpenSSL | 3.5.5 |
| libjpeg-turbo | 3.1.3 |
| zlib | from the NDK |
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
| Room / KSP | 2.8.5 / 2.3.16 |
| Compose UI test (ui-test-junit4 / ui-test-manifest) | from Compose BOM 2026.12.00 (Compose 1.13.1) |
| GitHub Actions: checkout / setup-java / upload-artifact / cache | v7.0.1 / v6.3.0 / v7.0.2 / v6.1.0 |
| reactivecircus/android-emulator-runner | v2.38.0 |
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
  `VncSessionInstrumentedTest` grants it with `GrantPermissionRule` on API 37+
  because it drives `VncSession` without the UI. This was found by the API 37
  emulator job: without the grant LibVNCClient logged
  `ConnectClientToTcpAddr6: connect` / `Unable to connect to VNC server`.
- The existing `android` and `host-smoke` jobs are unchanged apart from the
  action version bumps (checkout v7.0.1, setup-java v6.3.0, upload-artifact
  v7.0.2).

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
