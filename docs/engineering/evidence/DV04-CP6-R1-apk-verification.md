# DV-04 CP-6-R1 — Build and APK Verification

Date: 2026-12-21 · `bash scripts/verify-host.sh --fresh`, exit 0.

| Artifact | Size (bytes) | SHA-256 | Signature | 16 KB align |
|---|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 59,716,782 | `7c48e29461ef66586ed1fca86a1a54ada2fdaf7b47ebafa0afc12fe1fee11025` | verified | OK |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,361,321 | `16ac59e72c1a4c7489e3eb86b830191e22729ba11956279208d970f4f91a4a35` | verified | — |

Android lint: 0 errors, 9 warnings, 2 hints (unchanged from CP-6).
