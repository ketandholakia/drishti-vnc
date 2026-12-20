# DV-00 Build Verification (Task C)

Raw log: `evidence/build-results.md`; full command list: `evidence/verification-commands.md`.

## 1. Verdict

| Check | Result |
|---|---|
| Git baseline | **PASS** (clean tree at `3b35f952`) |
| Gradle wrapper bootstrap (Gradle 9.6.0) | **PASS** (tool only) |
| Gradle project configuration | **BLOCKED** |
| `:app:assembleDebug` / `:app:assembleRelease` | **BLOCKED** (not executed; config fails first) |
| JVM unit tests (all modules) | **BLOCKED** |
| Android Lint | **BLOCKED** (and not wired into CI) |
| Native CMake superbuild | **BLOCKED** (WSL2 not installed; Windows host) |
| Host smoke test | **NOT RUN** (needs Linux packages) |
| Instrumented / emulator tests | **NOT RUN** (needs Linux KVM emulator + built APK) |

**A blocked build is not a failed test.** No FAIL result was produced because no task executed; the project's build state is therefore **unknown**, not green.

## 2. Pipeline facts established before execution

- Modules: `:app`, `:session`, `:vnc-core`, `:native`, `:data` (`settings.gradle.kts`).
- AGP `9.4.1`, Kotlin Compose plugin `2.5.0`, KSP `2.3.16`, Gradle `9.6.0` (wrapper SHA-256 pinned).
- JDK 17 target; `compileSdk = 37` with `compileSdkMinor = 1` → platform `android-37.1`; `minSdk = 26`; `targetSdk = 37`.
- `:native` declares `ndkVersion = "29.0.14206865"`, CMake `3.22.1`, and its `CMakeLists.txt` hard-stops on non-Unix hosts (`native/CMakeLists.txt:13`).
- `:app` depends on all four other modules (`app/build.gradle.kts:62-65`), so any `:app` task requires `:native` configuration.
- CI (`.github/workflows/native.yml`) provisions NDK/CMake/SDK platform explicitly in an "Install NDK, CMake and SDK platform" step, then runs JVM unit tests, builds debug + androidTest APKs for three ABIs, checks 16 KB page alignment and ABI packaging, and runs a two-entry emulator matrix.

## 3. What was attempted and observed

1. `bash ./gradlew --version` with `JAVA_HOME` = Android Studio JBR failed in the wrapper shell script (`ERROR: JAVA_HOME is set to an invalid directory`). Running the wrapper main class directly with the same JBR worked and printed `Welcome to Gradle 9.6.0!`.
2. The default `GRADLE_USER_HOME` (`C:\Users\ketan\.gradle`) is not writable from the audit sandbox (`Could not create parent directory for lock file`); a session temp directory was used.
3. `:vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest` → configuration aborted; AGP's SDK manager could not fetch `https://dl.google.com/android/repository/addons_list-*.xml` (`IOException`) and cannot auto-install missing SDK pieces.
4. `:session:testDebugUnitTest --configure-on-demand` → `Failed to find Platform SDK with path: platforms;android-37.1`.
5. `:app:testDebugUnitTest --configure-on-demand` → same message (verbatim output in `evidence/build-results.md`).

Missing prerequisites on this host: `platforms;android-37.1`, `ndk;29.0.14206865`, `cmake;3.22.1`, WSL2/Linux, reachable `dl.google.com`, Python 3, emulator/KVM.

## 4. Dependency resolution and caching

- **Not reached**: configuration fails before dependency resolution, so no Gradle dependency graph or download result exists for this tree in DV-00.
- Declared dependencies are statically pinned via `gradle/libs.versions.toml` and `native/versions.cmake` (SHA-256); Gradle dependency verification metadata is absent (`DV-RISK-010`).
- CI uses a Gradle cache step (`.github/workflows/native.yml` "Gradle cache").

## 5. What a real verification run must cover (recorded for the next checkpoint)

```bash
# On Linux/WSL2 with JDK 17 and Android SDK packages installed
./gradlew :app:assembleDebug :app:assembleRelease \
          :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
          :data:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug
bash scripts/check-16kb.sh
```

Expected artefacts: JUnit XML for 75 JVM tests, debug/release APKs, lint report, 16 KB page-alignment script output. Then run the CI `host-smoke` and `emulator` jobs (or `scripts/run-emulator-tests.sh` on a KVM host) for the 16 instrumented tests.

## 6. Classification

- **Verified:** repository state; build configuration contents; wrapper bootstrap.
- **Blocked:** every compile/test/lint/package check — see table above.
- **Not applicable:** release signing verification (no signing config exists).
