# DV-00 build verification results

Status vocabulary used in DV-00:

- **PASS** — command completed and met its success criterion.
- **FAIL** — command completed and reported a real defect or failing check.
- **BLOCKED** — command could not run to completion because the environment lacks a prerequisite (not a product failure).

## Summary

| Check | Command (abridged) | Result | Blocking cause |
|---|---|---|---|
| Git baseline | `git -c safe.directory=D:/github/drishti-vnc status --short` | PASS (clean) | — |
| Gradle wrapper bootstrap | `java -cp gradle/wrapper/gradle-wrapper.jar ... GradleWrapperMain --version` | PASS (Gradle 9.6.0) | — |
| Gradle project configuration | `... :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest` | **BLOCKED** | Missing `platforms;android-37.1`; NDK 29.0.14206865 missing |
| Gradle configure-on-demand (session) | `... :session:testDebugUnitTest --configure-on-demand` | **BLOCKED** | `Failed to find Platform SDK with path: platforms;android-37.1` |
| Gradle configure-on-demand (app) | `... :app:testDebugUnitTest --configure-on-demand` | **BLOCKED** | Same platform error |
| `:app:assembleDebug` | not executed | **BLOCKED** (by configuration) | Same prerequisites; would also need NDK/CMake for `:native` |
| `:app:lintDebug` | not executed | **BLOCKED** (by configuration) | Same prerequisites; lint is also not wired into CI |
| Native CMake superbuild | `scripts/build-native.sh` | **BLOCKED** | WSL2 not installed; host is Windows; OpenSSL CMake hard-stops |
| Emulator / instrumented tests | `scripts/run-emulator-tests.sh` | **NOT RUN / BLOCKED** | No emulator run attempted here; requires Linux KVM runner per README |
| Project-owned unit tests | see `test-results.md` | **BLOCKED** | Configuration failure above |

No build or test in this audit produced a FAIL. That means **verification is incomplete, not green**.

## 1. Git baseline (PASS)

```
D:/github/drishti-vnc
main
3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2 2026-12-16 07:20:22 +0530 fix: process death, rotation and lifecycle edge cases
(no output from status --short -> clean working tree)
origin  https://github.com/ketandholakia/drishti-vnc.git (fetch)
origin  https://github.com/ketandholakia/drishti-vnc.git (push)
```

## 2. Gradle wrapper bootstrap (PASS)

`bash ./gradlew --version` rejected the Android Studio JBR path in this POSIX shell:

```
ERROR: JAVA_HOME is set to an invalid directory: C:/Program Files/Android/Android Studio/jbr
Please set the JAVA_HOME variable in your environment to match the location of your Java installation.
```

Running the wrapper main class directly bypassed the shell-script executable check:

```
"C:/Program Files/Android/Android Studio/jbr/bin/java.exe" -Dorg.gradle.appname=gradlew \
  -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain --version
```

with `GRADLE_USER_HOME` pointed at a session temp directory (the default `C:\Users\ketan\.gradle` is not writable from the sandbox):

```
Welcome to Gradle 9.6.0!
```

Without the temp `GRADLE_USER_HOME` the wrapper failed at `Could not create parent directory for lock file` under `C:\Users\ketan\.gradle\wrapper\dists\...`.

## 3. Unit test task set — all modules (BLOCKED)

Command (abridged):

```
java ... GradleWrapperMain :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
  :data:testDebugUnitTest :app:testDebugUnitTest --console=plain
```

Observed output (filtered to relevant lines):

```
Exception in thread "main" java.lang.RuntimeException ... (before GRADLE_USER_HOME fix)
IOException: https://dl.google.com/android/repository/addons_list-7.xml
Unable to initialize metrics, ensure C:\Users\ketan\.android is writable ... Access is denied
Warning: Failed to download any source lists!
```

The SDK auto-download path cannot reach `dl.google.com`, so AGP cannot install the missing platform/NDK by itself. The configuration step aborts before any task executes.

## 4. `:session:testDebugUnitTest --configure-on-demand` (BLOCKED)

```
Configuration on demand is an incubating feature.
IOException: https://dl.google.com/android/repository/addons_list-7.xml
Failed to find Platform SDK with path: platforms;android-37.1
```

## 5. `:app:testDebugUnitTest --configure-on-demand` (BLOCKED)

Exact output of the key lines:

```
Failed to download any source lists!
FAILURE: Build failed with an exception.
* What went wrong:
Could not determine the dependencies of task ':app:testDebugUnitTest'.
> Failed to find Platform SDK with path: platforms;android-37.1
> Run with --stacktrace option to get the stack trace.
> Run with --info or --debug option to get more log output.
> Run with --scan to get full insights from a Build Scan (powered by Develocity).
> Get more help at https://help.gradle.org.
```

## 6. Checks deliberately not executed

| Check | Why |
|---|---|
| `./gradlew assembleDebug` / `assembleRelease` | Gradle configuration is blocked; `:native` additionally needs NDK 29.0.14206865 + CMake 3.22.1 + Unix host. Not executed separately because it fails at the same configuration step. |
| `./gradlew lintDebug` | Same. Also no `lint` step exists in `.github/workflows/native.yml`. |
| `scripts/build-native.sh` / `scripts/smoke-test.sh` | Require Linux/macOS/WSL2 (OpenSSL CMake fatal error on Windows) and toolchain packages (`tigervnc-standalone-server`, `x11vnc`, etc.). |
| `scripts/run-emulator-tests.sh` | Requires an Android emulator (Linux KVM per README) and a built APK. |
| `scripts/check-16kb.sh` | Needs an assembled APK/native libraries to inspect. |

## 7. What would unblock verification

On a Linux host (or WSL2) with Android SDK `platforms;android-37.1`, `ndk;29.0.14206865`, `cmake;3.22.1`, JDK 17:

```bash
./gradlew :app:assembleDebug :app:assembleRelease \
          :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
          :data:testDebugUnitTest :app:testDebugUnitTest \
          :app:lintDebug
bash scripts/check-16kb.sh
```

The GitHub Actions `native` workflow already runs this class of check on `ubuntu-24.04`; this audit did not have access to a runner.
