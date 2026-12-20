# DV-00 Repository Baseline (Task A)

Verified on 2026-12-20 with command-scoped `git -c safe.directory=D:/github/drishti-vnc ...` (no global git config was changed).

## 1. Git state

| Item | Value |
|---|---|
| Repository root | `D:/github/drishti-vnc` |
| Current branch | `main` |
| HEAD commit | `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2` — `2026-12-16 07:20:22 +0530` — `fix: process death, rotation and lifecycle edge cases` |
| Working tree status | Clean (`git status --short` produced no output) |
| Uncommitted changes | None |
| Git submodules | None (no `.gitmodules`, `git submodule status` empty) |
| Remotes | `origin` → `https://github.com/ketandholakia/drishti-vnc.git` (fetch/push) |
| Tags | None listed (`git tag` empty) |
| Other branches | None listed (`git branch -a` shows only `main`) |
| Recent history (top entries) | `e063711 ci: run None-auth, permission-denied, gesture and Tight/ZRLE perf passes`; `3b35f952 fix: process death, rotation and lifecycle edge cases` |

The DV-00 outputs live under `docs/engineering/` (untracked additions after this audit).

## 2. Module structure

`settings.gradle.kts` includes exactly five modules — no additional modules exist:

```kotlin
include(":app")
include(":session")
include(":vnc-core")
include(":native")
include(":data")
```

Dependency direction (from the `dependencies {}` blocks):

```
app ──► session ──► vnc-core, data
  ├────► vnc-core
  ├────► data
  └────► native        (no Gradle module depends on :native except :app)
```

| Module | Type | Purpose | Public interfaces | LOC (main / test) |
|---|---|---|---|---|
| `app` | Android application | Compose UI, rendering view, input, navigation | `MainActivity`, `SessionScreen`, `ProfileEditorScreen`, `ConnectionListScreen`, `AboutScreen`, `RemoteSurfaceView`, `TouchpadController`, `DrishtiTheme` | 2,971 / 2,367 |
| `session` | Android library (pure Kotlin) | Lifecycle orchestration, state machine, prompt brokers, SSH tunnel | `SessionViewModel`, `SessionStateMachine`, `SessionState`, `SessionPrompt`, `PasswordBroker`, `PromptBroker`, `SshTunnel`, `SshTunnelManager` | 1,531 / 222 |
| `data` | Android library | Room profiles, encrypted secrets, thumbnails | `ConnectionProfile`, `QualityPreset`, `SshAuthMode`, `ProfileRepository`, `SecretsRepository`, `TinkSecretCipher`, `PreferencesSecretStore`, `FileThumbnailStore`, `DrishtiDatabase` | 533 / 354 |
| `vnc-core` | Android library + JNI | RFB session wrapper, callback marshalling, certificate trust, keysyms | `VncSession`, `NativeVnc`, `NativeCallbacks`, `SecurityPolicy`, `VncSecurityState`, `CertificateTrust`, `KeySyms`, `FrameProgress`, `VncLibrary`, `VncErrorKind` | 914 / 259 |
| `native` | Android library (CMake/NDK) | OpenSSL + libjpeg-turbo + LibVNCClient superbuild and JNI bridge | JNI functions backing `NativeVnc`; `libvncclient.so` | 1,089 C + 76 C smoke / 0 Gradle tests |

Detailed inventory: `inventory/modules.csv`.

## 3. First-party source inventory

First-party Kotlin/Java/C totals at HEAD:

| Bucket | Lines |
|---|---|
| Main Kotlin/Java (`app` 2,971 + `session` 1,531 + `data` 533 + `vnc-core` 914) | 5,949 |
| Native production C (`native/src/vnc_jni.c`) | 1,089 |
| Native smoke C (`native/smoke/vnc_smoke.c`) | 76 |
| Test Kotlin (`app` 2,367 + `session` 222 + `data` 354 + `vnc-core` 259) | 3,202 |
| Build/helper scripts + CMake + patched upstream diff lines | ~867 + 596 (patches) |

Largest first-party files:

| Lines | File |
|---:|---|
| 1,089 | `native/src/vnc_jni.c` |
| 1,072 | `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt` |
| 976 | `session/src/main/java/com/vittix/drishtivnc/session/SessionViewModel.kt` |
| 580 | `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt` |
| 450 | `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt` |
| 393 | `app/src/main/java/com/vittix/drishtivnc/input/TouchpadController.kt` |
| 357 | `session/src/main/java/com/vittix/drishtivnc/session/SshTunnel.kt` |
| 233 | `vnc-core/src/main/java/com/vittix/drishtivnc/core/Security.kt` |
| 225 | `app/src/main/java/com/vittix/drishtivnc/ui/ConnectionListScreen.kt` |
| 107 | `app/src/main/java/com/vittix/drishtivnc/ui/AboutScreen.kt` |

Counts are from `wc -l` per file during the audit.

## 4. Third-party source boundaries

- **Gradle dependencies** are declared only in `gradle/libs.versions.toml` + module `build.gradle.kts`; repositories are restricted to `google()` and `mavenCentral()` with `FAIL_ON_PROJECT_REPOS` (`settings.gradle.kts:10-14`). No dynamic versions or version ranges.
- **Native third-party inputs** are pinned by version and SHA-256 in `native/versions.cmake`:
  - OpenSSL `3.5.5`
  - libjpeg-turbo `3.1.3`
  - libvncserver `0.9.15` (+dfsg tarball) with six patches in `native/patches/libvncserver/series`:
    `0001_CVE-2026-32853.patch`, `0002_CVE-2026-32854.patch`, `1001_CMake-4.patch`, `CVE-2026-44988.patch`, `CVE-2026-50538.patch`, `2001_client_certificate_and_security_preference.patch`
  - zlib is supplied by the NDK (not pinned in repo).
- **Vendored source:** none checked into the repository; superbuild fetches tarballs at build time (`native/CMakeLists.txt` comment: "A hash mismatch stops the build").

## 5. Existing documentation

- `README.md` (≈525 lines) — the only project documentation: build/test/CI explanations, module table, supported features, testing, known limitations, architecture notes.
- `LICENSE` (GPLv3).
- No `docs/` directory before DV-00, no `CHANGELOG.md`, no `CONTRIBUTING.md`, no ADRs, no API docs.

**Documentation consistency:** `README.md:5-7` states "**Status:** phase 2 (MVP, unencrypted plain VNC with None and VNC password …" while the code already implements VeNCrypt TLS + certificate TOFU/pinning (`vnc-core/.../Security.kt`), SSH tunnelling (`session/.../SshTunnel.kt`), Tink-encrypted secrets (`data/.../Secrets.kt`), and biometric gating. The status paragraph is stale (`DV-RISK-012`).

## 6. Existing CI/CD workflows

Single workflow: `.github/workflows/native.yml` (`on: [push, pull_request, workflow_dispatch]`, `permissions: contents: read`).

| Job | Runner | What it does (per workflow file) |
|---|---|---|
| `android` | `ubuntu-24.04`, timeout 150 min | Checkout, Temurin JDK 17, install native build tools, install NDK/CMake/SDK platform, Gradle cache, **JVM unit tests**, build debug APK + instrumented-test APK (three ABIs), 16 KB page-alignment check, verify every ABI is packaged, upload `apk` artifact |
| `host-smoke` | Linux | CMake host build + `vnc_smoke` against throwaway servers |
| `emulator` | Linux, KVM | Matrix `api26`, `api37-16k`; starts TigerVNC/x11vnc and OpenSSH test servers, builds APKs, runs instrumented tests (UI, session, TLS, SSH, clipboard, gestures, permission, perf), verifies typed keys reached TigerVNC, uploads `emulator-<name>-failure` diagnostics on failure |

- **No** `lint` / `detekt` / `ktlint` step.
- **No** release workflow, signing, store upload, or version tagging.
- Actions are referenced by version tags (`actions/checkout@v7.0.1`, `actions/setup-java@v6.3.0`, `reactivecircus/android-emulator-runner@v2.38.0`), not commit SHAs (`DV-RISK-010`).
- The workflow contains hard-coded throwaway test credentials/passwords for local fixture servers; these are test-only fixtures, not production secrets (no secrets printed in DV-00).

## 7. Existing release workflows

None. `app/build.gradle.kts` defines `versionCode`/`versionName` in `defaultConfig` and a `release` build type with `isMinifyEnabled = false` and no `signingConfig` (`app/build.gradle.kts:23-30`). No `CHANGELOG.md`, no tags, no store metadata. Tracked as `DV-RISK-013`.

## 8. Repository-baseline conclusions

1. Repository state is known and clean at `3b35f952`; no hidden submodules or extra modules.
2. Third-party boundaries are clear: Gradle catalog + version-cmake with hash pinning; no vendored code.
3. The only documentation is a README whose status block contradicts shipped features.
4. CI exists for build/tests but has no lint/static-analysis step and no release path.
