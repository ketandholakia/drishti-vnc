# DV-04 CP-5 — Build Results

Date: 2026-12-21 · Command: `bash scripts/verify-host.sh --fresh`

- App outputs were cleaned first (`./gradlew :app:clean`) so the APK is a
  clean package (see `DV04_CP5_APK_SIZE_ANALYSIS.md`).
- Environment: `CMAKE_BUILD_PARALLEL_LEVEL=2`, max Gradle workers 2, Linux
  x64, Android SDK at `/home/ketan/Android/Sdk`.

## Stages

| Stage | Result |
|---|---|
| `scripts/android-preflight.sh` | pass |
| JVM test suites (all 4 modules, `--rerun-tasks`) | 224/224 passed |
| Android lint | 0 errors, 9 warnings, 2 hints |
| `:app:assembleDebug` | pass |
| `:app:assembleDebugAndroidTest` | pass |
| APK verification (signature, 16 KB alignment) | pass |
| **Overall** | **`VERIFY-HOST: PASS`, exit 0** |

Final lines of the run:

```
vnc-core: tests=59 failures=0 errors=0 skipped=0
session: tests=113 failures=0 errors=0 skipped=0
data: tests=22 failures=0 errors=0 skipped=0
app: tests=30 failures=0 errors=0 skipped=0
TOTAL: tests=224 failures=0 errors=0 skipped=0
LINT: errors=0 warnings=9 hints=2
==> apk-verification
debug APK: app/build/outputs/apk/debug/app-debug.apk
  size=49101253 sha256=ba6e643bf064d8a1fc4ea6fd11988991e7979649b34e10d95aa56aaeca88385d
  signature: verified
androidTest APK: app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
  size=1343031 sha256=a91c91909ae6b87116f13afe86e3634a4eac0d5958a3c50fa176df148b950b80
  signature: verified
  16KB ELF alignment: OK
VERIFY-HOST: PASS
```

The clean instrumentation build emitted only the pre-existing
`createAndroidComposeRule` deprecation warnings in androidTest sources
(unchanged from baseline). No production compile warnings were added.
