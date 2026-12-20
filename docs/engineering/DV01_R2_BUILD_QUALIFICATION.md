# DV-01-R2 Build Qualification Report

**Date:** 2026-12-20
**Host:** Ubuntu 24.04.5 LTS on WSL2, x86_64, JDK 17.0.21.1, Android SDK `platforms;android-37.1`, `build-tools;36.0.0`, NDK `29.0.14206865`, CMake 3.22.1

## 1. Qualification Matrix

| Item | Method | Result | Evidence |
|---|---|---|---|
| Linux host toolchain | `scripts/android-preflight.sh`, tool lookup | **PASS** | `evidence/DV01-R2-environment.md` |
| Native superbuild (standalone) | `scripts/build-native.sh` for 3 ABIs | **PASS** | `evidence/DV01-R2-native-build.md` |
| Native JNI symbols and NEEDED libs | `readelf`/`nm` per ABI | **PASS** (8 `Java_com_vittix_*` + `JNI_OnLoad`; Android platform libs only) | `evidence/DV01-R2-native-build.md` |
| 16 KB page alignment (standalone `.so`) | `scripts/check-16kb.sh build/jniLibs` | **PASS** (3/3) | `evidence/DV01-R2-native-build.md` |
| Gradle debug APK | `:app:assembleDebug` | **PASS** | `evidence/DV01-R2-apk-verification.md` |
| APK native libs per configured ABI | `unzip -l` | **PASS** (`libvncclient.so` in arm64-v8a, armeabi-v7a, x86_64) | `evidence/DV01-R2-apk-verification.md` |
| APK 16 KB alignment | `scripts/check-16kb.sh app-debug.apk` | **PASS** (11/11 `.so`) | `evidence/DV01-R2-apk-verification.md` |
| APK signature | `apksigner verify` | **PASS** (debug certificate, v2 scheme) | `evidence/DV01-R2-apk-verification.md` |
| Full JVM regression | 4 module test tasks | **PASS** 107/107 | `evidence/DV01-R2-test-results.md` |
| Repeated focused tests | 20 × `:vnc-core:testDebugUnitTest --tests SessionEventsTest --tests SessionContractsTest --rerun` | **PASS** 20/20 runs | `evidence/DV01-R2-test-results.md` |
| Android lint | `:app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug` | **PASS** (0 errors; 9 warnings, 2 hints) | `evidence/DV01-R2-lint-results.md` |
| Lint failure propagation | Isolated temporary tree with injected lint error | **PASS** (build aborted, exit 1) | `evidence/DV01-R2-lint-results.md` |
| CI workflow consistency | Manual comparison with local procedure | **PASS** (one local gap: `assembleDebugAndroidTest` not run) | `evidence/DV01-R2-lint-results.md` |
| Instrumented tests | `adb devices -l` | **BLOCKED** (no device/emulator) | `evidence/DV01-R2-build-results.md` |
| On-device smoke | Manual | **BLOCKED** (no device) | `DV01_R2_EXIT_REVIEW.md` |

## 2. Configuration Review

| Component | Version / Source | Integrity |
|---|---|---|
| OpenSSL | 3.5.5 | Downloaded tarball SHA-256 checked by CMake (`versions.cmake`) |
| libjpeg-turbo | 3.1.3 | SHA-256 checked |
| LibVNCClient (libvncserver) | 0.9.15 Ubuntu `+dfsg` tarball | SHA-256 checked; patches `0001`, `0002` applied |
| zlib | NDK sysroot | Provided by NDK, no separate download |
| JNI wrapper | `native/src/vnc_jni.c` | Built into `libvncclient.so` per ABI |
| NDK | 29.0.14206865 | SDK package |
| AGP / Gradle | 9.4.1 / 9.6.0 | `libs.versions.toml`, wrapper |

No dependency was disabled, downgraded, replaced or fetched from a non-pinned source.

## 3. Qualification Decision

**QUALIFIED for Linux/WSL2 JVM, native, lint and debug APK builds.** On-device and instrumented verification remains **BLOCKED** solely because no Android device or emulator is attached; this is not a build defect.
