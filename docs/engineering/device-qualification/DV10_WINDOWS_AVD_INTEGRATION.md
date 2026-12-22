# DV-10 — Windows AVD Integration

Date: 2026-12-22 (UTC)
Host: WSL2 Linux x64, repository `/home/ketan/src/drishti-vnc`
Target: Windows Android emulator AVD `Medium_Phone_API_37.0`, serial `emulator-5554`

## Selection and path handling

- `scripts/lib/adb.sh` resolves the ADB executable from `ADB_BIN`, then `ADB`,
  then `adb` on `PATH` (Linux ADB remains the default).
- Windows ADB is detected by `.exe` or `/mnt/<drive>/` path and invoked as-is.
- Local APK paths are converted with `wslpath -w` before `adb install`; paths
  that are already Windows paths pass through unchanged. Paths with spaces are
  quoted throughout.
- Every device command uses an explicit `-s <serial>`; no command relies on a
  single-device default.
- Text output from shell commands is stripped of CR (`tr -d '\r'`) and the
  command's real exit status is preserved with `rc` capture, never `$(...)` in
  a pipeline.
- `drishti_adb_screenshot` writes PNG bytes via `exec-out screencap -p` with no
  text conversion, checks the PNG magic, and returns non-zero when ADB fails.

## Project-local support added

- `scripts/lib/adb.sh` — shared executable selection, Windows path conversion,
  explicit serial, CR stripping, binary-safe screenshot helper.
- `scripts/qualify-emulator.sh` — one-command preflight, build/install, launch,
  sanitised launch logcat, self-contained instrumentation run, structured
  results (`results.tsv`, `summary.json`, `qualify.log`).
- `scripts/qualify-instrumentation.py` — per-test status, duration, failure
  stack, process exit code, crash/incomplete detection; revokes and restores
  `ACCESS_LOCAL_NETWORK` around `LocalNetworkPermissionUiTest`, clearing
  `user-set`/`user-fixed` flags so the system dialog is always shown.
- `scripts/verify-device.sh` — uses the same ADB helper for preflight checks.

No shell aliases, firewall changes or network exposure of ADB were used.

## Reusable qualification command (WSL2)

```bash
ADB_BIN="/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe" \
ANDROID_SERIAL="emulator-5554" \
bash scripts/qualify-emulator.sh --out "build/device-verification/dv10-$(date -u +%Y%m%dT%H%M%SZ)"
```

Add `--skip-build` to reuse existing APKs, `--preflight-only` to check the
device, or `--classes A,B` to run selected classes.

## Result

Preflight, install, launch and the 33 self-contained instrumentation tests ran
through Windows ADB from WSL2; `qualify-emulator: PASS`.
