# DV-00 Environment Report (Task B)

Full raw evidence: `evidence/environment.md`.

## 1. What the project needs (extracted from build files)

| Tool / SDK | Version | Source |
|---|---|---|
| JDK | 17 (`JavaVersion.VERSION_17`, `JvmTarget.JVM_17`; CI Temurin 17) | `app/build.gradle.kts:33-39,55-58`; `.github/workflows/native.yml:13-16` |
| Gradle | 9.6.0, SHA-256 pinned | `gradle/wrapper/gradle-wrapper.properties:3-4` |
| AGP | 9.4.1 | `gradle/libs.versions.toml:4` |
| Kotlin Compose plugin | 2.5.0 | `gradle/libs.versions.toml` |
| KSP | 2.3.16 | `gradle/libs.versions.toml` |
| Android platform | compileSdk 37 + `compileSdkMinor = 1` → `platforms;android-37.1`; targetSdk 37; minSdk 26 | `app/build.gradle.kts:10-15` (same in every library module) |
| NDK | 29.0.14206865 | `native/build.gradle.kts:9` |
| CMake | 3.22.1 | `native/build.gradle.kts` externalNativeBuild block |
| Native host OS | Linux, macOS or WSL2 (OpenSSL aborts otherwise) | `native/CMakeLists.txt:13` |
| Native build utilities | `patch`, CMake, Ninja/Make, per-platform toolchain | `native/cmake/apply_patches.cmake:2`; CI "Install native build tools" step |
| Emulator / CI host | ubuntu-24.04, KVM; API 26 and API 37 16 KB matrix | `.github/workflows/native.yml` (emulator job) |
| Python 3 | `scripts/perf-summary.py` only | `scripts/perf-summary.py` |

## 2. What this host provides

| Item | State |
|---|---|
| OS | Windows 10.0.26200.6584 (x64), 12 CPUs, 16 GB RAM |
| JDK on `PATH` | None. Android Studio JBR **OpenJDK 25.0.4.1** found at `C:/Program Files/Android/Android Studio/jbr` and used explicitly. |
| Android SDK | `C:/Users/ketan/AppData/Local/Android/Sdk`: `platforms/android-37.0`, `build-tools/36.0.0`, `platform-tools`, `emulator`, `sources`, `system-images`, `licenses` |
| Missing SDK bits | `platforms/android-37.1`, `ndk/` (any NDK), `cmake/`, `cmdline-tools/` |
| WSL2 | Not installed |
| CMake / Ninja / adb / Python 3 on `PATH` | Not found |
| Gradle cache | `C:\Users\ketan\.gradle` not writable from the sandbox; Gradle 9.6.0 was downloaded into a session temp `GRADLE_USER_HOME` |
| Network | `services.gradle.org` reachable; `dl.google.com` SDK repository XML fetches fail with `IOException` |

## 3. Environment compatibility matrix

| Requirement | Needed by | Host state | Compatible |
|---|---|---|---|
| Windows x64 | dev host | Yes | Yes |
| JDK 17+ | Gradle/AGP | JBR 25.0.4.1 only, not on PATH | Partial (works for wrapper; CI uses 17) |
| Gradle 9.6.0 | wrapper | Downloaded to temp home, `Welcome to Gradle 9.6.0!` | Yes |
| `platforms;android-37.1` | all modules | Only `android-37.0` | **No** |
| NDK 29.0.14206865 | `:native` | Absent | **No** |
| CMake 3.22.1 | `:native` | Absent | **No** |
| Linux/macOS/WSL2 | native OpenSSL build | WSL2 absent, Windows host | **No** |
| `dl.google.com` reachability | AGP auto-install of missing SDK pieces | `IOException` | **No** |
| Emulator/KVM | instrumented tests | Not attempted; Windows host | **No / not verified** |
| Python 3 | `scripts/perf-summary.py` | Absent | **No** |

## 4. Consequences

- The Gradle configuration phase fails before any task executes, so **no build, unit test, lint or instrumentation result** can be produced on this host.
- Even with `dl.google.com` reachable, the SDK manager could not write the missing platform/NDK into the SDK directory from this sandbox, and the native superbuild would still require WSL2/Linux.
- The recommended verification environment is the project's own CI definition: **ubuntu-24.04** with JDK 17, Android SDK platform 37.1, NDK 29.0.14206865, CMake 3.22.1 (or a WSL2 Ubuntu matching it).

See `DV00_BUILD_VERIFICATION.md` for the command log and `evidence/build-results.md` for verbatim output.
