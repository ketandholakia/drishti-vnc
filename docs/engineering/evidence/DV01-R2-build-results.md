# DV-01-R2 Build, Test and Verification Results

**Date:** 2026-12-20
**Host:** Ubuntu 24.04.5 LTS on WSL2 (Linux 6.18.58.1-microsoft-standard-WSL2, x86_64), JDK 17.0.21.1
**Repository:** `/home/ketan/src/drishti-vnc` (`main`, base commit `896c6f2`; DV-01-R2 changes uncommitted in the working tree)
**Overall outcome:** Linux/WSL2 native build, JVM tests, lint and APK assembly **PASS**. On-device/instrumented execution **BLOCKED** (no device attached).

## 1. Command Results

| # | Task | Command | Exit | Outcome |
|---:|---|---|---:|---|
| 1 | Repository state | `git rev-parse --show-toplevel`, `git status --short`, `git log --oneline -1` | 0 | Clean baseline at `896c6f2` before edits; branch `main` |
| 2 | Environment preflight | `bash scripts/android-preflight.sh` | 0 | PASS (no output) |
| 3 | Toolchain | `java -version`, `cmake --version`, `ninja --version`, `gcc --version`, `adb version`, `adb devices -l` | 0 | PASS; no device attached |
| 4 | Baseline JVM suite | `scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest` | 0 | 101/101 passed before DV-01-R2 edits |
| 5 | Native superbuild (all ABIs) | `CMAKE_BUILD_PARALLEL_LEVEL=2 bash scripts/build-native.sh` | 0 | PASS for `arm64-v8a`, `armeabi-v7a`, `x86_64` — see `DV01-R2-native-build.md` |
| 6 | Debug APK assembly | `scripts/run-gradle.sh --no-daemon :app:assembleDebug` | 0 | PASS; `app/build/outputs/apk/debug/app-debug.apk` |
| 7 | Full JVM suite after edits | `scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest` | 0 | 107/107 passed (see `DV01-R2-test-results.md`) |
| 8 | Focused repeat run | 20 × `:vnc-core:testDebugUnitTest --tests SessionEventsTest --tests SessionContractsTest --rerun` | 0 | 20/20 runs passed (see `DV01-R2-test-results.md`) |
| 9 | Android lint | `scripts/run-gradle.sh --no-daemon :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug` | 0 | PASS; 0 errors, 11 warnings/hints (see `DV01-R2-lint-results.md`) |
| 10 | APK verification | `aapt dump badging`, `aapt dump permissions`, `unzip -l`, `apksigner verify`, `scripts/check-16kb.sh` | 0 | PASS (see `DV01-R2-apk-verification.md`) |
| 11 | Instrumented tests | `adb devices -l` | 0 | **BLOCKED** — no authorized device or emulator |
| 12 | Host smoke | `scripts/smoke-test.sh` | — | NOT RUN (not part of DV-01-R2 acceptance; covered by CI `host-smoke`) |

## 2. Per-Module JVM Test Totals (post-edit, from JUnit XML)

| Module | Tests | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|---:|
| `vnc-core` | 52 | 52 | 0 | 0 | 0 |
| `session` | 21 | 21 | 0 | 0 | 0 |
| `data` | 19 | 19 | 0 | 0 | 0 |
| `app` | 15 | 15 | 0 | 0 | 0 |
| **Total** | **107** | **107** | **0** | **0** | **0** |

## 3. Blocked and Not-Run Items

- **Instrumented/emulator tests:** BLOCKED — `adb devices -l` lists no devices. Not counted as passes.
- **On-device manual smoke:** BLOCKED — checklist provided in `../DV01_R2_EXIT_REVIEW.md`.
- **CI workflow execution on GitHub Actions:** NOT RUN locally (no push authorised from this checkpoint); workflow structure compared against the local procedure in `DV01-R2-lint-results.md`.
