# DV-01-R2 Environment Report

**Date:** 2026-12-20
**Scope:** Linux/WSL2 host qualification for DV-01-R2.
**Detailed evidence:** `evidence/DV01-R2-environment.md`

## 1. Summary

| Area | Result |
|---|---|
| Host | Ubuntu 24.04.5 LTS on WSL2, x86_64, 6 cores, 7.8 GiB RAM |
| JDK | OpenJDK 17.0.21.1 (`JAVA_HOME` set) |
| Android SDK | `ANDROID_HOME=/home/ketan/Android/Sdk`; `cmdline-tools;12.0`, `platforms;android-37.1`, `build-tools;36.0.0` |
| NDK | `29.0.14206865`, Linux LLVM toolchain |
| CMake / Ninja | SDK CMake 3.22.1 / system Ninja 1.11.1 (system CMake 3.28.3 also present) |
| Host compilers/tools | GCC 13.3.0, Make 4.3, Perl 5.38.2, NASM 2.16.01, autoconf/automake/libtool, pkg-config, Python 3.12.3 |
| Preflight | `bash scripts/android-preflight.sh` → exit 0 |
| Wrapper | `./gradlew --version` → Gradle 9.6.0 |
| Linux-native binaries | All resolved tools are Linux binaries; no Windows executable is invoked |
| Device | None attached (`adb devices -l` empty) |

## 2. Limitations

- `sdkmanager` emits an informational XML-version warning for cmdline-tools 12.0; it does not block builds and no component was upgraded to silence it.
- No emulator or physical device is attached, so instrumented and on-device checks remain **BLOCKED**.
- The Windows path to the APK is reachable through `wslpath` (`\\wsl.localhost\DevWSL\...`); build outputs were produced entirely in WSL2.

## 3. Compatibility Note

Plain Windows cannot build the native superbuild (OpenSSL `Configure` requires a Unix shell). Linux, macOS or WSL2 with the SDK/NDK versions listed above is required and is what `scripts/android-preflight.sh` and the CI workflow assume.
