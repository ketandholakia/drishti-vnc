# DV-03 CP-3 — Build Results

Environment: Ubuntu WSL2, JDK 17, Android SDK platforms;android-37.1, build-tools 36.0.0, NDK 29.0.14206865. `CMAKE_BUILD_PARALLEL_LEVEL=2`, max 2 Gradle workers.

| Command | Exit | Key output |
|---|---|---|
| `bash scripts/run-gradle.sh :session:compileDebugKotlin :vnc-core:compileDebugKotlin :app:compileDebugKotlin --max-workers=2` | 0 | `BUILD SUCCESSFUL` |
| `bash scripts/run-gradle.sh :app:assembleDebugAndroidTest --max-workers=2` | 0 | `BUILD SUCCESSFUL` (new `ScreenPrivacyInstrumentedTest` compiled) |
| `bash scripts/verify-host.sh --fresh` | 0 | `VERIFY-HOST: PASS` |

Final full verification (fresh): preflight exit 0, all four JVM suites executed, lint executed, debug and androidTest APKs assembled.

Build-failure fixes during implementation:
- `SshSecretInput` secondary-constructor delegation cycle → primary constructor takes `CharArray`, String constructor delegates once.
- `SessionPrompt.Certificate` field order restored to `(certificate, changed, oldFingerprint)`.
- `SecureFlagPolicy` constant in Compose 1.13.1 is `SecureOn` (verified by `javap` on cached `ui-android-1.13.1`).
