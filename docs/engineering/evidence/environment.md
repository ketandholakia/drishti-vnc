# DV-00 environment evidence

Audit date: 2026-12-20. Host: developer Windows workstation (the machine the audit ran on). All observations below are from commands executed during DV-00 unless marked otherwise.

## 1. Host facts

| Item | Observed value | Source |
|---|---|---|
| OS | Microsoft Windows 10.0.26200.6584 (x64) | `cmd //c ver`, `uname -a` |
| CPU / RAM | 12 CPUs, 16 GB RAM | session brief |
| Shell used by audit tools | POSIX sandbox shell (Git-Bash style) rooted at the repository | tool output |
| Repository root | `D:/github/drishti-vnc` | `pwd` |
| Git version | not captured (`git --version` was in trimmed output) | not verified |
| JDK on `PATH` | none (`java: not found`) | `java -version` |
| Android Studio JBR | OpenJDK 25.0.4.1 `C:/Program Files/Android/Android Studio/jbr` | direct `java.exe -version` |
| `ANDROID_HOME` SDK dir | `C:/Users/ketan/AppData/Local/Android/Sdk` (located by inspection; used explicitly in commands) | directory listing |
| Python on `PATH` | not available (`python3` is the Windows Store stub) | `python3 --version` |
| CMake / Ninja / adb on `PATH` | none found on `PATH` | `which` / `where` probes |
| WSL2 | **Not installed** — `wsl.exe -l -v` printed "The Windows Subsystem for Linux is not installed." | `wsl.exe` |
| Writable Gradle home | `C:\Users\ketan\.gradle` is not writable from the sandbox (`Could not create parent directory for lock file`); a session temp dir was used via `GRADLE_USER_HOME` | wrapper run |
| Network | `services.gradle.org` reachable (Gradle 9.6.0 downloaded); `dl.google.com` repository XML fetch failed with `IOException` | Gradle output |

## 2. Installed Android SDK components (found)

```
C:/Users/ketan/AppData/Local/Android/Sdk
  build-tools/36.0.0
  emulator
  licenses
  platform-tools
  platforms/android-37.0
  sources
  system-images
```

Not present:

```
ndk/            -> No such file or directory
cmake/          -> No such file or directory
cmdline-tools/  -> No such file or directory
platforms/android-37.1 -> absent (only android-37.0)
```

## 3. Project requirements extracted from the build files

| Component | Required | Evidence |
|---|---|---|
| Gradle | 9.6.0 (SHA-256 `bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01`) | `gradle/wrapper/gradle-wrapper.properties:3-4` |
| Android Gradle Plugin | 9.4.1 | `gradle/libs.versions.toml:4` |
| Kotlin / Compose plugin | 2.5.0 | `gradle/libs.versions.toml` (comment + plugin alias) |
| KSP | 2.3.16 | `gradle/libs.versions.toml` |
| JDK | 17 (compileOptions/jvmTarget `VERSION_17` / `JVM_17`; CI uses Temurin 17) | `app/build.gradle.kts:33-39,55-58`; `.github/workflows/native.yml:13-16` |
| compileSdk / targetSdk | 37 with `compileSdkMinor = 1` → platform `android-37.1`; minSdk 26 | `app/build.gradle.kts:10-15` |
| Build tools | not pinned explicitly (AGP default; host has 36.0.0) | `app/build.gradle.kts` |
| NDK | 29.0.14206865 | `native/build.gradle.kts:9` |
| CMake | 3.22.1 | `native/build.gradle.kts` (`externalNativeBuild.cmake.version`) |
| Native host | Unix-like (Linux, macOS or WSL2): OpenSSL build aborts on Windows | `native/CMakeLists.txt:13` |
| Emulator / CI | ubuntu-24.04, API 26 and API 37 (16 KB page-size) matrix, KVM; 6 GB per job in brief | `.github/workflows/native.yml` |

## 4. Environment compatibility matrix

| Requirement | Needed by | Host state | Compatible? | Notes |
|---|---|---|---|---|
| Windows 10/11 x64 | dev host | 10.0.26200.6584 x64 | Yes | — |
| JDK 17+ | Gradle 9.6, AGP 9.4.1 | No JDK on `PATH`; Android Studio JBR 25.0.4.1 present | Partial | JBR 25 was used explicitly; CI uses 17 |
| Gradle 9.6.0 | wrapper | Downloaded to temp `GRADLE_USER_HOME` | Yes (tool only) | Default `~/.gradle` not writable in sandbox |
| Android platform `android-37.1` | all modules | Only `android-37.0` installed | **No** | `Failed to find Platform SDK with path: platforms;android-37.1` |
| Android build-tools | AGP | 36.0.0 installed | Likely | AGP default version not inspected |
| NDK 29.0.14206865 | `:native` | Not installed | **No** | No `ndk/` directory |
| CMake 3.22.1 | `:native` | Not installed | **No** | No `cmake/` directory |
| Linux/macOS/WSL2 for OpenSSL | `:native` CMake | WSL2 not installed | **No** | Native superbuild cannot run on Windows |
| `dl.google.com` SDK downloads | AGP auto-install | `IOException` (blocked) | **No** | Even auto-provisioning cannot complete here |
| Emulator + KVM (instrumented tests) | `androidTest` | Windows host, no verified emulator/AVD, sandbox limits | **No / Not attempted** | Instrumented tests not run |
| Python 3 | `scripts/perf-summary.py` | Not on `PATH` | **No** | Script not run |
| Git with `safe.directory` exception | baseline commands | `git -c safe.directory=D:/github/drishti-vnc ...` worked | Yes | Ownership guard worked around per command only |

## 5. What this means

- **Toolchain bootstrap succeeded**: Gradle 9.6.0 wrapper ran with the Android Studio JBR.
- **Project configuration is BLOCKED**, not failed: the Android SDK is missing platform 37.1, NDK 29.0.14206865 and CMake 3.22.1, and the SDK manager cannot reach `dl.google.com` to fetch them.
- **Native build is impossible on this host as configured**: OpenSSL requires a Unix-like host and WSL2 is not installed.
- No build tooling, SDK component, WSL distro or package was installed during DV-00 (explicitly out of scope).
