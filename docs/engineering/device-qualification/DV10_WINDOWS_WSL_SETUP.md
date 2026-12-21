# DV-10 — Windows 11 Host + Ubuntu WSL2 Setup

Operational guide for running DV-10 device acceptance from the existing
WSL2 development environment (~8 GiB memory) on a Windows 11 host.

## 1. Supported workflows

| Mode | Device runs on | Tooling | Recommended for |
|---|---|---|---|
| A. Windows emulator + WSL-built APKs | Windows Android Studio AVD | Windows `adb` (or WSL adb over TCP) | Full automated + manual suite |
| B. Physical phone on Windows | Phone | Windows `adb` + shared filesystem | Hardware keyboard/mouse, FLAG_SECURE |
| C. Physical phone for WSL adb | Phone | WSL `adb` via USB/IP or TCP | Linux-side script runs |
| D. Wireless debugging | Phone | `adb pair` / `adb connect` | Physical device without cable |
| E. Linux-native emulator | WSL/Linux | `emulator` binary if installed | Not available today |

Mode A or E are safest for destructive-looking tests because emulators are
disposable; physical devices in Mode B/C are gated behind `--allow-replace`
because `scripts/verify-device.sh` never clears app data or uninstalls.

## 2. Build artefacts (WSL)

```bash
cd ~/src/drishti-vnc
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
ls -l app/build/outputs/apk/debug/app-debug.apk \
      app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
```

Artefacts are visible from Windows at `\\wsl$\Ubuntu\home\<user>\src\drishti-vnc\app\build\outputs\apk\...`.

## 3. Mode A — Windows Android Studio emulator

1. On Windows, create an AVD: **Device Manager → Create Device**, pick a
   Pixel profile, system image **API 34+ (prefer API 37 with 16 KB page
   size)**, RAM ≤ 2 GiB (WSL2 already reserves ~8 GiB of host memory).
2. Start the AVD. In Windows PowerShell: `adb devices -l` should list
   `emulator-5554  device`.
3. From WSL, either:
   - use Windows adb: `/mnt/c/Users/<user>/AppData/Local/Android/Sdk/platform-tools/adb.exe devices -l`
     (works for file paths but line-ending/quoting quirks apply), or
   - connect WSL adb over TCP (explicitly authorised only):
     ```bash
     # Windows PowerShell (once): forward the emulator console/adb port
     # Better: run tests from Windows git-bash or expose via WSL host IP
     ```
     Simplest reliable route: run the runner from WSL against a physical
     device, or use `ADB=/mnt/c/.../adb.exe bash scripts/verify-device.sh`.
     Do **not** bind adb to `0.0.0.0` or expose TCP debug ports beyond
     localhost/VPN.
4. Run:
   ```bash
   ADB=/mnt/c/Users/<user>/AppData/Local/Android/Sdk/platform-tools/adb.exe \
     bash scripts/verify-device.sh --preflight
   ```

## 4. Mode B/C — Physical phone

1. Phone: **Settings → About phone → tap Build number 7×**, then
   **Developer options → USB debugging ON**. Keep **Verify apps over USB** as
   preferred.
2. Connect USB. On the phone accept the RSA prompt for this computer.
3. Windows: `adb devices -l` → `device`. WSL sees the device only when USB
   passthrough (e.g. `usbipd attach --wsl --busid <id>`) is available or
   Windows adb is forwarded via a localhost-only port. Use Mode B with
   `ADB=.../adb.exe` unless USB/IP is already configured.
4. If the app is already installed with personal data, the runner refuses
   without `--allow-replace`; confirm the target is a test device first.
   `--allow-replace` still uses `adb install -r` and **never** clears data.

## 5. Mode D — Wireless debugging (explicit authorisation only)

1. Phone and PC on the same trusted LAN; Developer options →
   **Wireless debugging** → **Pair device with pairing code**.
2. `adb pair <phone-ip>:<pair-port>` then `adb connect <phone-ip>:<debug-port>`.
3. Restrict to the home/trusted network; do not change firewall rules;
   disconnect when finished (`adb disconnect`).

## 6. Memory and concurrency

- WSL2 ~8 GiB total: cap the AVD at 2 GiB RAM, 2 cores; close Gradle
  daemons (`./gradlew --stop`) before starting it.
- Never run Gradle builds concurrently with `scripts/verify-host.sh --fresh`
  (exclusive `build/verify-host.lock`).
- Keep `CMAKE_BUILD_PARALLEL_LEVEL=2` for host builds.

## 7. Security boundaries

- Do not expose ADB over untrusted networks; do not edit global firewall
  rules.
- Do not install system packages automatically.
- Test credentials are disposable values exported in the shell only and
  passed as instrumentation arguments; never commit or log them.
