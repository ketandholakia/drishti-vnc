# DV-10 — Emulator Setup (Disposable Target)

Emulators are the approved disposable targets for destructive-looking test
paths (Room migrations against throwaway databases, repeated reconnect
cycles, clipboard tests). The app's own data on an emulator is never
personal.

## 1. Current host state

- `command -v emulator` → not found (this Linux/WSL environment).
- `~/Android/Sdk/emulator` → absent; `~/Android/Sdk` has `platform-tools` and
  `build-tools/{34.0.0,36.0.0}`.
- `adb devices -l` → empty.
- Therefore no emulator execution was possible in this preparation run.
- The repository CI (`.github/workflows/`) already runs
  `reactivecircus/android-emulator-runner` with `scripts/run-emulator-tests.sh`
  on a 16 KB-page API 37 emulator image; that is the reference image
  configuration.

## 2. Creating an emulator

Choose **one** of:

### Windows Android Studio (recommended for this host)
See `DV10_WINDOWS_WSL_SETUP.md` §3. Target image: API 34..37 with Google
APIs (x86_64 or arm64-v8a matching the host), 2 GiB RAM, 2 cores.

### Linux/WSL SDK command line (if an emulator package is later installed)
```bash
sdkmanager "platform-tools" "emulator" "system-images;android-34;google_apis;x86_64"
avdmanager create avd -n drishti_api34 -k "system-images;android-34;google_apis;x86_64" -d pixel_6
emulator -avd drishti_api34 -no-snapshot-save -memory 2048 -cores 2 &
adb wait-for-device
adb devices -l
```
On WSL2, hardware acceleration usually requires nested virtualisation
(WHPX/`nestedVirtualization`) or Windows-side WHPX; otherwise an AVD on
Windows is the practical route.

## 3. Emulator reachability to test servers

- Standard Android emulator reaches the host loopback at `10.0.2.2`
  (`scripts/run-emulator-tests.sh` uses `HOST=10.0.2.2`).
- For the Windows-emulator case, the servers must run on Windows or be
  reachable at the host address; run `scripts/start-vnc-servers.sh` /
  `scripts/start-ssh-servers.sh` where the emulator can reach them, or use a
  physical-device target for server-dependent groups. Record the chosen
  topology in the evidence file.

## 4. Running the qualification

```bash
# Emulator attached as emulator-5554 (single device needs no --serial)
bash scripts/verify-device.sh --preflight
VNC_HOST=10.0.2.2 VNC_PORT=5971 VNC_PASSWORD=<throwaway> \
  bash scripts/verify-device.sh --all
```

Expected per-group mapping is defined in `DV10_ACCEPTANCE_MATRIX.md`; the
runner writes `build/device-verification/<stamp>/summary.txt` and sanitised
logs.

## 5. Cleanup

- Emulators: `adb -s emulator-5554 emu kill` when finished (never kill a
  process you did not start).
- The runner never uninstalls or clears the app; remove the AVD yourself if
  desired.
