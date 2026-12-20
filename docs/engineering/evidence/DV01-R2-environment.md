# DV-01-R2 Linux Environment Qualification Evidence

**Date:** 2026-12-20
**Host:** Ubuntu 24.04.5 LTS on WSL2 (Linux 6.18.58.1-microsoft-standard-WSL2, x86_64)
**Repository:** `/home/ketan/src/drishti-vnc` (`main`, HEAD `896c6f2`)

## 1. Host and Toolchain Matrix

| Item | Observed Value | Status |
|---|---|---|
| Kernel | `Linux 6.18.58.1-microsoft-standard-WSL2 x86_64` | PASS |
| Distribution | Ubuntu 24.04.5 LTS | PASS |
| CPU | 6 logical cores (`nproc`) | PASS |
| Memory | 7.8 GiB RAM, swap present (`free -h`) | PASS |
| Disk | Workspace filesystem has ample free space (`df -h .`) | PASS |
| Java | OpenJDK 17.0.21.1 (`java -version`, `javac 17.0.21.1`) | PASS |
| `JAVA_HOME` | `/usr/lib/jvm/java-17-openjdk-amd64` | PASS |
| `ANDROID_HOME` | `/home/ketan/Android/Sdk` | PASS |
| `ANDROID_SDK_ROOT` | unset (optional; `ANDROID_HOME` is set) | PASS |
| Gradle | 9.6.0 via `gradle/wrapper/gradle-wrapper.properties` | PASS |
| System CMake | 3.28.3 | PASS |
| System Ninja | 1.11.1 | PASS |
| GNU Make | 4.3 | PASS |
| GCC/G++ | 13.3.0 (Ubuntu 13.3.0-6ubuntu2~24.04.2) | PASS |
| Perl | 5.38.2 | PASS |
| NASM | 2.16.01 | PASS |
| Autoconf / Automake / libtoolize | 2.71 / 1.16.5 / 2.4.7 | PASS |
| pkg-config | 1.8.1 | PASS |
| Python | 3.12.3 | PASS |
| Git | 2.43.0 | PASS |
| `wslpath` | `/usr/bin/wslpath` | PASS |
| `adb` | `/home/ketan/Android/Sdk/platform-tools/adb` | PASS |
| `sdkmanager` | `/home/ketan/Android/Sdk/cmdline-tools/latest/bin/sdkmanager` | PASS |

## 2. Android SDK Inventory

| Component | Value |
|---|---|
| Command-line tools | `cmdline-tools;12.0` (`Pkg.Revision=12.0`, symlinked as `latest`) |
| Platform | `platforms/android-37.1` with `android.jar` |
| Build tools | `build-tools/36.0.0` (`source.properties` valid) |
| NDK | `ndk/29.0.14206865` (`Pkg.Revision = 29.0.14206865`, `source.properties` valid) |
| NDK toolchain | `toolchains/llvm/prebuilt/linux-x86_64` (Linux-native) |
| NDK CMake toolchain | `build/cmake/android.toolchain.cmake` present |
| Android CMake | `cmake/3.22.1` (`cmake version 3.22.1-g37088a8`, bundled `ninja 1.10.2`) |

## 3. Preflight and Gradle Wrapper

```text
$ bash scripts/android-preflight.sh
(no output)
exit 0

$ bash gradlew --version --no-daemon --console=plain
Gradle 9.6.0
exit 0
```

## 4. SDK XML Version Warning

`sdkmanager` and the preflight report the SDK manager's XML version warning
(cmdline-tools 12.0 reads SDK repository XML `version=4`). This is informational:
`sdkmanager --list_installed` succeeds, and `scripts/android-preflight.sh` exits 0
with all required packages present. It is **not** a build blocker and no component
was upgraded to silence it.

## 5. Windows Interoperability Check

The WSL `PATH` still contains Windows mount entries (`/mnt/c/...`), but every
resolved tool (`java`, `cmake`, `ninja`, `make`, `perl`, `nasm`, `adb`,
`sdkmanager`, NDK `clang`) is a Linux-native binary under `/usr`, `/home/ketan`,
or `/home/ketan/Android/Sdk`. Native superbuild invocations prepend the NDK
LLVM `linux-x86_64/bin` directory, and the build log shows `cc1`/`clang` from
that stash. No Windows executable was used.

## 6. Device Availability

```text
$ adb version
Android Debug Bridge version 1.0.41

$ adb devices -l
List of devices attached
(empty)
```

No authorized Android device or emulator is attached. Instrumentation is
BLOCKED and recorded in `DV01-R2-build-results.md`.
