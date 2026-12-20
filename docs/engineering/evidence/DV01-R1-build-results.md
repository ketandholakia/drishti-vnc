# DV-01-R1 Build & Verification Results

**Date:** 2026-12-20
**HEAD:** `c479caa` (plus uncommitted DV-01 / DV-01-R1 changes)

## 1. Command Summary

| Check | Command | Exit code | Passed | Failed | Skipped | Status |
|---|---|---:|---:|---:|---:|---|
| Environment preflight (unset env) | `bash scripts/android-preflight.sh` | 1 | — | — | — | PASS (fails cleanly as expected) |
| Environment preflight (SDK path) | `ANDROID_HOME=... bash scripts/android-preflight.sh` | 1 | — | — | — | PASS (reports incomplete NDK + missing packages) |
| Preflight shell syntax | `bash -n scripts/android-preflight.sh` | 0 | — | — | — | PASS |
| Preflight line endings | byte check (`CR=0 LF=49`) | 0 | — | — | — | PASS |
| Git whitespace check | `git diff --check` | 0 | — | — | — | PASS |
| CI YAML parse | `snakeyaml-engine-kmp-jvm-3.0.1` on `.github/workflows/native.yml` | 0 | 4 jobs | 0 | — | PASS |
| Action SHA verification | `git ls-remote` on 5 upstream repos | 0 | 5 | 0 | — | PASS |
| Gradle configuration | `gradlew.bat tasks --offline --no-daemon --console=plain` | 1 | 0 | 0 | — | **BLOCKED** |
| `:vnc-core:testDebugUnitTest` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| `:session:testDebugUnitTest` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| `:data:testDebugUnitTest` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| `:app:testDebugUnitTest` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| `:app:lintDebug` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| Native dependency build / JNI | *(Windows host; no WSL2/NDK/CMake)* | — | — | — | — | **BLOCKED** |
| `:app:assembleDebug` | *(Gradle blocked)* | — | — | — | — | **BLOCKED** |
| Instrumented tests | *(No emulator / Linux servers)* | — | — | — | — | **BLOCKED** |
| Standalone `vnc-core` JVM suite | `javac` + `kotlinc` + `DirectRunner` (supplemental) | 0 | 46 | 0 | 0 | PASS (supplemental) |
| 20× stress repeat (`SessionContractsTest` + `SessionEventsTest`) | `DirectRunner` × 20 (supplemental) | 0 | 20 runs (520 tests) | 0 | 0 | PASS (supplemental) |

## 2. Verbatim Preflight Output

```text
Incomplete Android SDK installations detected:
  - ndk;29.0.14206865 (ndk/29.0.14206865 is missing source.properties)
Remove the partial directory before reinstalling.
Missing Android SDK packages (cmdline-tools;latest is also missing). Install cmdline-tools;latest or use Android Studio SDK Manager, then run:
  "C:\Users\ketan\AppData\Local\Android\Sdk/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.1" "ndk;29.0.14206865" "cmake;3.22.1"
```

## 3. Verbatim Gradle Output

```text
FAILURE: Build failed with an exception.
* What went wrong:
A problem occurred configuring project ':native'.
> [CXX1101] NDK at C:\Users\ketan\AppData\Local\Android\Sdk\ndk\29.0.14206865 did not have a source.properties file
BUILD FAILED in 9s
```

## 4. CI Action SHA Verification (`git ls-remote`)

| Action | Tag | Pinned SHA | Upstream Match |
|---|---|---|---|
| `actions/checkout` | `v7.0.1` | `3d3c42e5aac5ba805825da76410c181273ba90b1` | EXACT |
| `actions/setup-java` | `v6.3.0` | `d1374f8ac74474200d16ef8ecee22c7ae7a51880` | EXACT |
| `actions/cache` | `v6.1.0` | `55cc8345863c7cc4c66a329aec7e433d2d1c52a9` | EXACT |
| `actions/upload-artifact` | `v7.0.2` | `cf430e030ddbb5b0abf93d22962f4752f3646cd9` | EXACT |
| `reactivecircus/android-emulator-runner` | `v2.38.0` | `a421e43855164a8197daf9d8d40fe71c6996bb0d` | EXACT (peeled from tag `c9c93e6ba9c4194322e114c40970d5983d9a07cc`) |

YAML parse result: `YAML PARSE OK jobs=[lint, android, host-smoke, emulator]` (`lint: 8 steps`, `android: 12 steps`, `host-smoke: 4 steps`, `emulator: 16 steps`).
**Note:** GitHub Actions execution itself has **not** run for these uncommitted edits.
