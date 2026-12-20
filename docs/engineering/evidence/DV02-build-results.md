# DV-02 CP-2 — Build Results

Host: developer Linux x64 (WSL2-equivalent), branch `main`, HEAD `f385def9431f9745dc6d2c798fbee66f184d004c` + uncommitted CP-2 working-tree changes (2026-12-20).

| Command | Exit | Outcome |
|---|---|---|
| `git rev-parse HEAD` | 0 | `f385def9431f9745dc6d2c798fbee66f184d004c` (`main`) |
| `git diff --check` | 0 | clean (no whitespace errors) |
| `bash scripts/android-preflight.sh` | 0 | toolchain preflight passed |
| `adb devices -l` | 0 | no device attached (on-device/CP-2 manual checks BLOCKED) |
| `bash scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest` | 0 | BUILD SUCCESSFUL; full JVM tests, lint and both APK assemblies |
| `bash scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk` | 0 | checked 11 file(s), all `OK 0x4000` |
| `apksigner verify` (debug and androidTest APK) | 0 | v2 verified, 1 signer, v1/v3/v3.1/v4 false |
| `zipalign -c -P 16 -v 4 app-debug.apk` | 0 | 16 KB page aligned |

## Baseline before edits

Working tree at HEAD `f385def` (no CP-2 changes): full JVM suite 107/107 (vnc-core 52, session 21, data 19, app 15).

## After edits

Full JVM suite 144/144 (vnc-core 52, session 58, data 19, app 15); 10/10 repeated focused `:session:testDebugUnitTest --rerun` runs exit 0 (58 tests per run, 580 executions).
