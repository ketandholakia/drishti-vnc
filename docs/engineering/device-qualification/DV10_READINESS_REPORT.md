# DV-10 — Device Qualification Readiness Report

Status: **PREPARATION COMPLETE — DEVICE EXECUTION BLOCKED**
(no Android device or emulator attached to the build host; `adb devices -l` empty).

This report consolidates the device-dependent work accumulated across
DV-01 through DV-06 CP-8 into one qualification programme. It does not
re-run or replace the per-checkpoint records; it indexes them.

## 1. Purpose

DV-01..DV-06 produced host-qualified code with 321 JVM tests, 16 native C
tests, clean lint and signed aligned APKs, but no Android runtime evidence.
DV-10 is the single device acceptance gate before UI modernization (CP-9/CP-10)
and release readiness. It covers:

- runtime correctness of startup, database, authentication, security/privacy,
  rendering, input, lifecycle and performance requirements;
- device-bound evidence for open risk **DV-RISK-018** (input gaps) and
  **DV-RISK-004** (screen privacy), **DV-RISK-009** (UI accessibility),
  **DV-RISK-013** (performance, remains open until measured);
- a repeatable, non-destructive runner (`scripts/verify-device.sh`).

## 2. What exists today

| Asset | State | Location |
|---|---|---|
| Instrumentation suites | 14 classes, compiled in `app-debug-androidTest.apk`, never executed | `app/src/androidTest/java/com/vittix/drishtivnc/` |
| Emulator CI runner | Full pass list for GitHub-hosted emulator (API 37/16 KB page emulator) | `scripts/run-emulator-tests.sh`, `.github/workflows/` |
| Host-side fixtures | VNC servers (`start-vnc-servers.sh`), SSH servers (`start-ssh-servers.sh`), perf summary (`perf-summary.py`) | `scripts/` |
| Unified device runner | New in DV-10 prep; preflight and missing-device paths validated | `scripts/verify-device.sh` |
| Acceptance inventory | Machine-readable requirement → test/manual mapping | `DV10_ACCEPTANCE_INVENTORY.json` |
| Per-checkpoint pending lists | Still authoritative for their scope | `DV03_CP3_DEVICE_ACCEPTANCE.md`, `DV03_CP4_EXIT_REVIEW.md`, `DV04_CP5_EXIT_REVIEW.md`, `DV04_CP6_EXIT_REVIEW.md`, `DV05_CP7_DEVICE_ACCEPTANCE.md`, `DV06_CP8_DEVICE_ACCEPTANCE.md` |

## 3. What was validated in this preparation run

- `bash -n scripts/verify-device.sh` — syntax OK.
- `adb version` — Android Debug Bridge 1.0.41 (37.0.3), platform-tools present.
- `adb devices -l` — no devices attached; daemon started on demand.
- `command -v emulator` — not found; no emulator system image under
  `~/Android/Sdk`.
- `scripts/verify-device.sh --preflight` — reported BLOCKED (exit 2) with
  actionable hint; no device state touched.
- `scripts/verify-device.sh --serial none --security` — rejected missing serial,
  BLOCKED (exit 2).

Nothing was installed, uninstalled, cleared, started on a device, or exposed
over the network. No runtime result is claimed.

## 4. Open device requirements (summary)

Every item in `DV10_ACCEPTANCE_MATRIX.md` whose automated evidence is an
instrumentation class is **NOT RUN** until executed on an authorised target.
Manual items in `DV10_MANUAL_TEST_CHECKLIST.md` are **PENDING**. Risk register
statuses stay host-mitigated; DV-RISK-018 must not move to closed without the
device evidence named in `DV10_EXIT_CRITERIA.md`.

## 5. Recommended path

1. Follow `DV10_EMULATOR_SETUP.md` (Windows Android Studio emulator or
   Linux AVD) or `DV10_PHYSICAL_DEVICE_SETUP.md` (USB or wireless debugging).
2. Verify reachability: `adb devices -l`, then
   `bash scripts/verify-device.sh --preflight`.
3. Start disposable test servers (`DV10_SERVER_TEST_MATRIX.md`).
4. Run `bash scripts/verify-device.sh --all --serial <serial>` with server
   coordinates, then the manual checklist.
5. Record evidence with `DV10_EVIDENCE_TEMPLATE.md` and sign off against
   `DV10_EXIT_CRITERIA.md`.
