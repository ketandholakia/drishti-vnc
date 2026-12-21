# DV-04 CP-6 — Build and APK Verification

Date: 2026-12-21 · `bash scripts/verify-host.sh`, exit 0.

| Artifact | Size (bytes) | SHA-256 | Signature | 16 KB align |
|---|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 59,716,782 | `3dd45295bb29a36a890d24aef546acd5bc60d2b3565da7213605ae73c3c8accb` | verified | OK |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,349,980 | `6c0ac0912211f6c6d55339ac9b98f11bd0c76e7e68e39f24dc4b8a23ed579db6` | verified | — |

Android lint: 0 errors, 9 warnings, 2 hints (unchanged from CP-5).
