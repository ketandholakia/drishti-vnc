# DV-01-R1 Environment Discovery Evidence

**Date:** 2026-12-20
**Host:** Windows (PowerShell 5.1)
**No system-level SDK packages were installed, removed, or modified.**

## 1. Discovered Environment

| Item | Value / Status | Classification |
|---|---|---|
| `ANDROID_HOME` | unset | Missing env var |
| `ANDROID_SDK_ROOT` | unset | Missing env var |
| `JAVA_HOME` | unset | Missing env var |
| `local.properties` | absent | Missing file |
| Android Studio JBR | `C:\Program Files\Android\Android Studio\jbr` (`openjdk version "25.0.4.1"`) | Present (JDK 25, not JDK 17) |
| Other JDKs | None under `C:\Program Files\{Java,Eclipse Adoptium,Microsoft}` | Missing JDK 17 |
| SDK Directory | `C:\Users\ketan\AppData\Local\Android\Sdk` | Present |
| `platforms/` | `android-37.0` only (`Pkg.Revision=2`, `AndroidVersion.ApiLevel=37.0`) | Missing `platforms;android-37.1` |
| `build-tools/` | `36.0.0` (`source.properties` valid) | Present |
| `ndk/29.0.14206865/` | Contains ONLY `.installer\.installData` (172 bytes, `20-12-2026 09:55:58`); no `source.properties` | **Incomplete installation** (causes `[CXX1101]`) |
| `cmake/` | directory absent | Missing `cmake;3.22.1` (system winget CMake is `4.4.4.0`, unused by AGP) |
| `cmdline-tools/` | directory absent | Missing `cmdline-tools;latest` (no `sdkmanager.bat`) |
| `dl.google.com` | `HEAD https://dl.google.com/android/repository/repository2-3.xml` → **HTTP 200** | Reachable (changed from DV-00) |
| WSL2 | `wsl --status` → "The Windows Subsystem for Linux is not installed." | Missing (blocks OpenSSL/native superbuild per `native/CMakeLists.txt:12-14`) |
| Git Bash | `C:\Program Files\Git\bin\bash.exe` | Present (not on PowerShell PATH) |
| Native tools on PATH | `git` 2.56.1.2, `python` 3.13, `node` 26.15.1, `ninja`, `cmake` 4.4.4.0 | Missing `nasm`, `perl` |
| Disk space | `C:` 305.39 GB free / 160.36 GB used; `D:` 13.44 GB free / 84.21 GB used | Sufficient |
| Gradle wrapper cache | `%USERPROFILE%\.gradle\wrapper\dists\gradle-9.6.0-bin` | Present |

## 2. Package Identifier Verification (`repository2-3.xml`)

Live read-only check against `https://dl.google.com/android/repository/repository2-3.xml`:

| Package ID | Declared In | Present in Google repo |
|---|---|---|
| `platforms;android-37.1` | `compileSdk = 37`, `compileSdkMinor = 1` | **True** |
| `platforms;android-37.0` | Installed locally (insufficient for `compileSdkMinor = 1`) | **True** |
| `ndk;29.0.14206865` | `native/build.gradle.kts:9` | **True** |
| `cmake;3.22.1` | `native/build.gradle.kts:26` | **True** |
| `build-tools;36.0.0` | `native.yml` / AGP 9.4 | **True** |
| `cmdline-tools;latest` | SDK manager CLI | **True** |

## 3. Root Cause Summary

1. **`[CXX1101]`**: interrupted NDK install left `C:\Users\ketan\AppData\Local\Android\Sdk\ndk\29.0.14206865\.installer\.installData` without `source.properties`.
2. **Missing packages**: `platforms;android-37.1`, `cmake;3.22.1`, and `cmdline-tools;latest` are not installed.
3. **Host OS**: `native/CMakeLists.txt:12-14` explicitly requires Linux, macOS, or WSL2 (`CMAKE_HOST_WIN32` hits `FATAL_ERROR` because OpenSSL's `Configure` needs a Unix shell).
4. **JDK version**: only Android Studio JBR 25.0.4.1 is present; project targets JDK 17 (`compileOptions` / `jvmTarget = JVM_17`, CI uses Temurin 17).

## 4. Operator-Approved Remediation Commands (Not Executed)

On **Windows PowerShell** (to repair SDK only; note native OpenSSL superbuild still requires Linux/WSL2):

```powershell
# 1. Remove the incomplete NDK directory (requires operator approval)
Remove-Item -Recurse -Force "$env:LOCALAPPDATA\Android\Sdk\ndk\29.0.14206865"

# 2. Install cmdline-tools;latest (or install SDK Command-line Tools,
#    Android SDK Platform 37.1, NDK 29.0.14206865, and CMake 3.22.1 via
#    Android Studio -> Settings -> Languages & Frameworks -> Android SDK).
# 3. Once sdkmanager.bat is available:
$sdkmanager = "$env:LOCALAPPDATA\Android\Sdk\cmdline-tools\latest\bin\sdkmanager.bat"
& $sdkmanager "platforms;android-37.1" "ndk;29.0.14206865" "cmake;3.22.1" "build-tools;36.0.0"

# 4. For full native/APK verification, install WSL2 + Ubuntu (requires reboot):
# wsl --install -d Ubuntu-24.04
```

On **Linux or WSL2** (full verification including native superbuild):

```bash
export ANDROID_HOME=/path/to/sdk
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.1" "ndk;29.0.14206865" "cmake;3.22.1" "build-tools;36.0.0"
bash scripts/android-preflight.sh
chmod +x gradlew
./gradlew :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```
