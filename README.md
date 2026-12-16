# Drishti VNC

A VNC client for Android (Kotlin, Jetpack Compose, LibVNCClient). Licence: GPLv3.

**Status:** phase 2. The Gradle project, JNI wrapper, session ViewModel, test
screen, About screen and tests are written. The `native` workflow is green on
GitHub Actions (run 49816934661, commit `7d14a0b`):

- `android`: installs NDK 29.0.14206865, CMake 3.22.1,
  `platforms;android-37.1` and build-tools 36.0.0, runs the JVM unit tests,
  builds the debug APK and the instrumented-test APK for all three ABIs,
  passes `scripts/check-16kb.sh` on every `.so` in the APK, and checks that
  `lib/{arm64-v8a,armeabi-v7a,x86_64}/libvncclient.so` are all packaged.
  The same build was also reproduced locally in WSL2.
- `host-smoke`: builds the Linux host binary against OpenSSL 3.5.5 and
  libjpeg-turbo 3.1.3 and passes the 20-cycle connect/click/disconnect test
  against TigerVNC and x11vnc.

The instrumented test still needs a device or emulator with a real VNC server;
nothing has been exercised on an Android device yet.

## Modules

| Module | Contents |
|---|---|
| `vnc-core` | Java JNI declarations, Kotlin `VncSession`/`VncEvent`, dirty-rect tracking |
| `native` | CMake superbuild (OpenSSL, libjpeg-turbo, LibVNCClient) and `vnc_jni.c` |
| `session` | Pure `SessionStateMachine` and the Android `SessionViewModel` |
| `data` | `SettingsStore` (host/port) |
| `app` | Compose test screen, `SurfaceView` renderer, About screen |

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

JVM unit tests (state machine and first-frame area accounting):

    ./gradlew :vnc-core:testDebugUnitTest :session:testDebugUnitTest

Linux host test, 20 connect/click/disconnect cycles against TigerVNC and
x11vnc (needs the packages listed in the workflow):

    cmake -S native -B build/host -G Ninja && cmake --build build/host
    scripts/smoke-test.sh build/host/vnc_smoke

Instrumented test (connect, first frame, left click, disconnect, then 20
reconnects checking for leftover native threads and native-heap growth). It is
skipped unless a server is supplied through instrumentation arguments:

    adb shell am instrument -w \
      -e vncHost 10.0.2.2 -e vncPort 5900 -e vncPassword secret \
      com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner

`10.0.2.2` is the host loopback from the Android emulator.

16 KB page alignment of the packaged libraries:

    bash scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk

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
