# DV-01-R2 Lint Results

**Date:** 2026-12-20
**Command:**
```bash
scripts/run-gradle.sh --no-daemon --max-workers=2 --console=plain \
  :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug
```
**Exit code:** 0 (BUILD SUCCESSFUL)
**Reports:** `<module>/build/reports/lint-results-debug.xml` and `.html`

## 1. Totals per Module

| Module | Errors | Warnings | Hints | Lint task |
|---|---:|---:|---:|---|
| `app` | 0 | 8 | 2 | `:app:lintDebug` |
| `session` | 0 | 1 | 0 | `:session:lintDebug` |
| `vnc-core` | 0 | 0 | 0 | `:vnc-core:lintDebug` |
| `data` | 0 | 0 | 0 | `:data:lintDebug` |
| **Total** | **0** | **9** | **2** | — |

## 2. Findings (all warnings/hints, none blocking)

| Module | Severity | Issue | Location | Message |
|---|---|---|---|---|
| app | Warning | `InlinedApi` | `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt:432` | `ACCESS_LOCAL_NETWORK` requires API 37 (min is 26); guarded at runtime by the API 37+ check |
| app | Warning | `AndroidGradlePluginVersion` | `gradle/wrapper/gradle-wrapper.properties:3` | Newer Gradle 9.9.4 available |
| app | Warning | `AndroidGradlePluginVersion` | `gradle/libs.versions.toml:5` | Newer AGP 9.5.3 available (application) |
| app | Warning | `AndroidGradlePluginVersion` | `gradle/libs.versions.toml:5` | Newer AGP 9.5.3 available (library) |
| app | Warning | `GradleDependency` | `gradle/libs.versions.toml:7` | `core-ktx` 1.20.0 available |
| app | Warning | `GradleDependency` | `gradle/libs.versions.toml:9` | `activity-compose` 1.13.1 available |
| app | Warning | `NewerVersionAvailable` | `gradle/libs.versions.toml:22` | `slf4j-api` 2.0.20 available |
| app | Warning | `MissingApplicationIcon` | `app/src/main/AndroidManifest.xml:10` | No `android:icon` set |
| app | Hint | `AutoboxingStateCreation` | `app/src/main/java/com/vittix/drishtivnc/MainActivity.kt:41` | Use `mutableLongStateOf` |
| app | Hint | `AutoboxingStateCreation` | `app/src/main/java/com/vittix/drishtivnc/MainActivity.kt:42` | Use `mutableLongStateOf` |
| session | Warning | `EmptySuperCall` | `session/src/main/java/com/vittix/drishtivnc/session/SessionViewModel.kt:906` | `super.onCleared()` is empty |

None of these are suppressed, downgraded or fixed in DV-01-R2; they pre-date this checkpoint and are left for the phases that own them.

## 3. Lint Failure Propagation

Built-in lint keeps its default `abortOnError = true` (no `lint { abortOnError = false }` in any module build file). Verified on an isolated temporary copy of the tracked tree (`git archive HEAD | tar -x` into `/tmp`): the line `window.isNavigationBarContrastEnforced = false` (API 29, unguarded) was inserted into `MainActivity.kt` in the copy only, and `:app:lintDebug` was run there:

```text
MainActivity.kt:29: Error: Call requires API level 29 (current min is 26):
  android.view.Window#setNavigationBarContrastEnforced [NewApi]
BUILD FAILED in 1m 30s
```

The task exited non-zero (1) and aborted the build. The copy and its log were deleted afterwards; the repository working tree was not touched.

## 4. CI Workflow Consistency (`.github/workflows/native.yml`)

Compared against the local procedure used here:

| Aspect | Workflow | Local run | Match |
|---|---|---|---|
| JDK | `actions/setup-java` Temurin 17 | OpenJDK 17.0.21.1 | Yes |
| Host | `ubuntu-24.04` | Ubuntu 24.04.5 LTS on WSL2 | Yes |
| Native tools | `ninja-build nasm binutils unzip` | Ninja 1.11.1, NASM 2.16.01, binutils, unzip present | Yes |
| SDK components | `ndk;29.0.14206865 cmake;3.22.1 platforms;android-37.1 build-tools;36.0.0` | Same versions installed | Yes |
| Preflight | `bash scripts/android-preflight.sh` before Gradle jobs | Exit 0 | Yes |
| Gradle entry | `bash scripts/run-gradle.sh --no-daemon …` | Same script | Yes |
| JVM tests | four `:testDebugUnitTest` tasks | Same four tasks | Yes |
| Lint | `:app:lintDebug` (lint job) | Ran `:app:lintDebug` plus library modules | Yes (superset locally) |
| APK build | `:app:assembleDebug :app:assembleDebugAndroidTest` | `:app:assembleDebug` run locally; `assembleDebugAndroidTest` not run in R2 | Partial |
| 16 KB / ABI check | `scripts/check-16kb.sh`, per-ABI `libvncclient.so` check | Same script and ABI checks on `app-debug.apk` | Yes |
| Actions pinning | All `uses:` pinned to 40-hex commit SHAs | Verified by inspection | Yes |

No workflow change was required in DV-01-R2.
