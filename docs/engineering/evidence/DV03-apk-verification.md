# DV-03 CP-3 — APK Verification

Assembled by `bash scripts/verify-host.sh --fresh` (exit 0).

## Debug APK

- Path: `app/build/outputs/apk/debug/app-debug.apk`
- Size: 49,262,178 bytes
- SHA-256: `5cf36089750377bd7135535f2f170b8d78bc28d742bc9bdba1ad74e3f45a07ec`
- Signature: verified (apksigner)
- 16 KB ELF alignment: OK

## Instrumentation APK

- Path: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`
- Size: 1,409,223 bytes
- SHA-256: `39d77c0e400cb241a3667b141938626b41dfc18b68f47fde8e258d5f04158b82`
- Signature: verified (apksigner)
- Contains compiled `ScreenPrivacyInstrumentedTest` (6 cases)

## Device discovery

`adb devices -l` → `List of devices attached` (no devices). On-device
execution remains pending.
