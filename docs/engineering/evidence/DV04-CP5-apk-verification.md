# DV-04 CP-5 — APK Verification

Assembled by `bash scripts/verify-host.sh --fresh` (exit 0) after
`./gradlew :app:clean`.

## Debug APK (CP-5, clean build)

- Path: `app/build/outputs/apk/debug/app-debug.apk`
- Size: **49,101,253 bytes**
- SHA-256: `ba6e643bf064d8a1fc4ea6fd11988991e7979649b34e10d95aa56aaeca88385d`
- Signature: verified (apksigner)
- 16 KB ELF alignment: OK

## Instrumentation APK (CP-5)

- Path: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`
- Size: 1,343,031 bytes
- SHA-256: `a91c91909ae6b87116f13afe86e3634a4eac0d5958a3c50fa176df148b950b80`
- Signature: verified (apksigner)
- Complete instrumentation APK compiled (all androidTest suites).

## Size comparison

| Artefact | CP-3 rebuild (`6e5b455`) | CP-4 (`7a383e4`) | CP-5 (clean) |
|---|---:|---:|---:|
| Debug APK | 49,073,085 B | 59,592,918 B | 49,101,253 B |
| androidTest APK | n/a | 1,409,429 B | 1,343,031 B |

CP-5 debug APK vs CP-3 rebuilt: **+28,168 bytes** — the legitimate CP-4
content growth (+51,794 B) partly offset by tiny CP-5 code changes and
build-packaging variance. CP-4's 10.46 MB ZIP padding is gone after a clean
assemble, confirming the attribution in `DV04_CP5_APK_SIZE_ANALYSIS.md`.

## Device discovery

`adb devices -l` → `List of devices attached` (no devices attached, exit 0).
Instrumented execution remains **BLOCKED / pending a device**.
