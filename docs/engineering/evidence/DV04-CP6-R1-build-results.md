# DV-04 CP-6-R1 — Build Results

Date: 2026-12-21 · `bash scripts/verify-host.sh --fresh`, exit 0.

- Preflight: pass.
- JVM suites: 257/257 (vnc-core 67, session 138, data 22, app 30).
- Debug APK and androidTest APK assembled and signed (`VERIFY-HOST: PASS`).
- `bash -n scripts/verify-host.sh`: syntax OK.
- Gradle build: `BUILD SUCCESSFUL` (178 actionable tasks for JVM tests, 150 for APK assembly).
