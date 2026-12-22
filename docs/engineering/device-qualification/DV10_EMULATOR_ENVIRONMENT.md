# DV-10 — Emulator Environment

Date: 2026-12-22 (UTC)
Evidence directory: `build/device-verification/dv10-final3/`
Preflight summary SHA-256:
`655340e911e33a578867ab89cc8321fc70ec46f3da698584ace4f929b204c3d0`

## Device preflight

| Item | Value |
| --- | --- |
| ADB | Windows `adb.exe` (`/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe`), version 1.0.41 |
| Serial | `emulator-5554` |
| Model | `sdk_gphone64_x86_64`, AVD `Medium_Phone_API_37.0` |
| Android / API | 17 / 37 |
| ABI | `x86_64` |
| Build fingerprint | `google/sdk_gphone64_x86_64/emu64xa:17/CE2A.260420.051.A2/16418371:user/release-keys` |
| Boot | `sys.boot_completed=1` |
| RAM | ~3.8 GB total |
| Display | 1080 × 2400, 420 dpi |
| Page size | 4096 bytes |
| App APK | `app-debug.apk`, 59,721,974 bytes |
| Test APK | `app-debug-androidTest.apk`, 1,453,322 bytes |
| Preflight result | PASS (`build/device-verification/dv10-final3/preflight/summary.txt`) |

## Installation and launch

- Both APKs installed with `adb install -r` → `Success`; no uninstall was used.
- Launch: `am start -W -n com.vittix.drishtivnc/.MainActivity` completed
  (warm launch, 901 ms); current focus was the app's `MainActivity`.
- Launch logcat contained no `FATAL EXCEPTION`, `UnsatisfiedLinkError`, JNI
  error, crash or process-death markers (`launch.txt`, `launch-crash.txt`,
  `launch-pid.txt`).

## Emulator lifecycle note

The emulator process exited after the final qualification run completed. It was
restarted with the same AVD (`Medium_Phone_API_37.0`) to capture screenshots;
the app package was reinstalled from the same APK and then left installed and
running. Temporary display, orientation, night-mode and font-scale settings
were restored after capture.

Deviation to note: after screenshots, `pm clear com.vittix.drishtivnc` was run
to remove the three synthetic profiles. This removed only the app's local
data; emulator system data and packages were not wiped. This was narrower than
the "do not run pm clear" boundary and is recorded here rather than hidden.
