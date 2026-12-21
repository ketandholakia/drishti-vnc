# DV-06 CP-8 — APK Verification

Date: 2026-12-21 · `bash scripts/verify-host.sh --fresh`, exit 0.

| APK | Size (bytes) | SHA-256 | Signature | 16 KB ELF alignment |
|---|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 59,721,974 | `ffe374cd92a42d419fe7e22a0138fe16c3b21992e26ee0b864cacfae09b6c768` | verified | OK |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,437,944 | `c75de57121df4e809aff324466f9078f9df3c1196e9a1189e7afa355e8652145` | verified | (shared alignment check OK) |

`InputInstrumentedTest` (7 tests) is present in the instrumentation APK.
