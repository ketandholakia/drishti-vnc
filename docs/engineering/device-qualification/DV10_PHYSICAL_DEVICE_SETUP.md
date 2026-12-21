# DV-10 — Physical Device Setup

Physical hardware is required for items an emulator cannot prove:
external mouse and physical keyboard, immersive-mode transitions with real
system bars, real touchpad gestures, and FLAG_SECURE recents behaviour.

## 1. Requirements

- Android phone, API 26+ (minSdk of the app), ABI matching the built APK.
- USB cable; or wireless debugging on a trusted LAN (explicit authorisation).
- Synthetic test credentials only; never use personal VNC/SSH accounts.
- The app package `com.vittix.drishtivnc` must not already hold data the
  user needs unless `--allow-replace` is explicitly given.

## 2. Attaching the device

```bash
adb devices -l
# expected: <serial>   device product:... model:...
```

- `unauthorized` → accept the RSA prompt on the phone.
- `offline` → replug cable or `adb kill-server && adb start-server`.
- Multiple devices → pass `--serial <serial>`; the runner refuses to guess.
- Physical targets with an existing install refuse to proceed without
  `--allow-replace`. The runner uses `adb install -r` only; it never runs
  `adb uninstall` or `pm clear`.

## 3. Preflight

```bash
bash scripts/verify-device.sh --preflight --serial <serial>
```

Preflight is non-mutating: it reports model, API level, ABI, page size,
memory, display, APK presence/identity (`aapt2 dump badging`), and installed
package state.

## 4. Build and install

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
bash scripts/verify-device.sh --input --serial <serial>          # new CP-8 suites
bash scripts/verify-device.sh --security --database --serial <serial>
```

## 5. Device settings for input tests

- Developer options → **USB debugging ON**; keep stay-awake on for long runs.
- Connect a USB or Bluetooth mouse and/or keyboard for the Input group and
  the manual checklist (`DV10_MANUAL_TEST_CHECKLIST.md` §Input).
- Disable battery optimisation for the app during long performance runs.
- Screen rotation unlocked for rotation items.

## 6. Test servers

Network-dependent classes need VNC/SSH test servers reachable from the phone.
For a USB-attached phone, either:
- run the servers on the host and connect via `adb reverse tcp:5971 tcp:5971`
  (and equivalent for SSH ports) so the device reaches `127.0.0.1:5971`; or
- run them on the Windows host and pass its LAN IP with `--vnc-host`.
Details and ports: `DV10_SERVER_TEST_MATRIX.md`.

## 7. Safety

- Never install on a personal device without approval.
- Do not access real credentials or personal clipboard contents; the
  clipboard tests set a synthetic marker string.
- Disconnect wireless debugging when finished.
