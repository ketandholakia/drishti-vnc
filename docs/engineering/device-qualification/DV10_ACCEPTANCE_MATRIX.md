# DV-10 — Consolidated Device Acceptance Matrix

Every device-dependent requirement accumulated from DV-01 through DV-06 CP-8,
mapped to its automated test, manual procedure, or coverage gap.

Status legend (assigned strictly from recorded evidence):

| Status | Meaning |
|---|---|
| PASS | Verified on the build host by an executed check |
| EMULATOR PASS | Executed and passed on `emulator-5554` (Windows AVD, API 37) |
| EMULATOR PARTIAL | The cited test passed on the emulator but covers only part of the requirement |
| EMULATOR MEASURED | Value recorded on the emulator; no threshold exists to judge it against |
| BLOCKED | Automated test exists but its prerequisite (live VNC/SSH server, credentials, instrumentation arguments) is unavailable; not executed |
| MANUAL PENDING | Requires a human procedure; not yet executed |
| PHYSICAL DEVICE PENDING | Requires hardware the emulator cannot stand in for |

Machine-readable version: `DV10_ACCEPTANCE_INVENTORY.json`.
Emulator evidence: `build/device-verification/dv10-final3/`
(8 self-contained classes, 33 tests, 33 passed, 0 failed — see
`DV10_INSTRUMENTATION_RESULTS.md`).

Legend: A = existing instrumentation test; M = manual checklist item
(`DV10_MANUAL_TEST_CHECKLIST.md`); G = identified coverage gap (manual or
new test needed); run-group = `scripts/verify-device.sh` group.

## Application startup

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| APP-01 | Debug + instrumentation APK install; package identities match | `qualify-emulator.sh` install + preflight aapt2 identity | all | EMULATOR PASS (2026-12-22) |
| APP-02 | Application launches to profile list without crash | Clean `am start -W` launch, no fatal logcat markers; dashboard render tests | smoke | EMULATOR PASS (launch 2026-12-22; `ConnectionFlowUiTest` 2026-12-24); M1 PHYSICAL DEVICE PENDING |
| APP-03 | Profile creation via UI | `ConnectionFlowUiTest`; M2 | smoke | EMULATOR PASS (2026-12-24); M2 MANUAL PENDING |
| APP-04 | Profile editing and validation | M3 | manual | MANUAL PENDING |
| APP-05 | Profile persistence across restart | M4 | manual | MANUAL PENDING |
| APP-06 | Activity recreation (rotation/config change) keeps state | M5 | manual | MANUAL PENDING |
| APP-07 | Process recreation (kill + relaunch) keeps profiles | M6 | manual | MANUAL PENDING |

## Database

| ID | Requirement | Evidence | Group | Status |
|---|---|---|---|---|
| DB-01 | Fresh Room database creation on first launch | `RoomMigrationInstrumentedTest.cp6r1S08_productionDefaultNameIsUnchanged`; M7 | database | EMULATOR PASS (2026-12-22) |
| DB-02 | v1 → v3 migration opens and matches exported schema | `DrishtiDatabaseMigrationTest.cp6S01_migrate1to3MatchesExportedSchema`, `RoomMigrationInstrumentedTest.cp6r1S09` | database | EMULATOR PASS (2026-12-22) |
| DB-03 | v2 → v3 migration preserves secrets, pins, nullable fields | `RoomMigrationInstrumentedTest.cp6r1S10` | database | EMULATOR PASS (2026-12-22) |
| DB-04 | v1 → v2 default preservation | `DrishtiDatabaseMigrationTest.cp6S02` | database | EMULATOR PASS (2026-12-22) |
| DB-05 | v2 → v3 clipboard flag mapping | `DrishtiDatabaseMigrationTest.cp6S03` | database | EMULATOR PASS (2026-12-22) |
| DB-06 | DAO reads/writes on device | Covered indirectly by APP-02..05; explicit DAO instrumentation | G (M4) | MANUAL PENDING |
| DB-07 | Existing profile preservation across migration | `cp6r1S09`, `cp6S02`; M8 | database | EMULATOR PASS (2026-12-22) |
| DB-08 | Secret reference preservation across migration | `cp6r1S10`; M8 | database | EMULATOR PASS (2026-12-22) |

## Authentication

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| AUTH-01 | Password authentication success | `ConnectionFlowUiTest`; M9 | smoke | EMULATOR PASS (2026-12-24); M9 MANUAL PENDING |
| AUTH-02 | Authentication cancellation returns to list cleanly | `ConnectionFlowUiTest`; M10 | smoke | MANUAL PENDING (M10); the cited test does not cancel authentication |
| AUTH-03 | Prompt timeout zeroes secret and rejects late answer | JVM `PromptCoordinatorTest` (host PASS); device prompt UI M11 | G/M11 | MANUAL PENDING |
| AUTH-04 | Stale prompt rejection | JVM `PromptIdentityTest`/`PromptBrokerTest` (host PASS); M11 | G/M11 | MANUAL PENDING |
| AUTH-05 | SSH passphrase attempts (wrong then correct) | `SshTunnelInstrumentedTest` (3 tests); M12 | security | EMULATOR PARTIAL (2026-12-24: correct passphrase and wrong password covered; wrong passphrase not covered); M12 MANUAL PENDING |
| AUTH-06 | Credential persistence across reconnect | `VncSessionInstrumentedTest.twentyReconnects...`; M13 | session | EMULATOR PARTIAL (2026-12-24: SSH credentials saved to encrypted storage by `SshTunnelInstrumentedTest`; the reconnect test supplies its own password); M13 MANUAL PENDING |
| AUTH-07 | Reconnection after auth failure | M13 | manual | MANUAL PENDING |

## Security and privacy

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| SEC-01 | Sensitive dialog protection (prompt screen FLAG_SECURE) | `ScreenPrivacyInstrumentedTest` (6 tests) | security | EMULATOR PASS (2026-12-22) |
| SEC-02 | FLAG_SECURE blocks screenshots/recents | `ScreenPrivacyInstrumentedTest` (window flag verified); M14 | security | EMULATOR PASS (2026-12-22, automated); M14 PHYSICAL DEVICE PENDING |
| SEC-03 | Recents preview protected | `ScreenPrivacyInstrumentedTest`; M14 | security | EMULATOR PASS (2026-12-22, automated); M14 PHYSICAL DEVICE PENDING |
| SEC-04 | Certificate first-use, reject, changed fingerprint | `SecurityInstrumentedTest`; M15 | security | EMULATOR PASS (2026-12-24); M15 MANUAL PENDING |
| SEC-05 | Plain fallback consent dialog (PREFER/ALLOW/ENCRYPTED_ONLY) | `SecurityInstrumentedTest` transport consent cases; M16 | security | EMULATOR PARTIAL (2026-12-24: encrypted-only rejection and accepted consent covered; denial not covered); M16 MANUAL PENDING |
| SEC-06 | Clipboard consent modes (4 per-profile modes) | `ClipboardIncomingInstrumentedTest`, `ClipboardOutgoingInstrumentedTest`; M17 | security | EMULATOR PARTIAL (2026-12-24: enabled mode covered both ways; other modes not covered); M17 MANUAL PENDING |
| SEC-07 | Clipboard cross-session isolation | M17 | manual | MANUAL PENDING |
| SEC-08 | Password never appears in logcat | `SecretLeakInstrumentedTest.passwordNeverAppearsInLogcatDuringConnect` | security | EMULATOR PASS (2026-12-24) |
| SEC-09 | Local network permission denial path (API 37+) | `LocalNetworkPermissionUiTest.denyingLocalNetworkPermissionShowsErrorAndOpenSettingsButton` | smoke | EMULATOR PASS (2026-12-22) |

## Rendering

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| REN-01 | First frame renders within timeout | `VncSessionInstrumentedTest.connectReceivesFirstFrameClicksAndDisconnects` | session | EMULATOR PASS (2026-12-24) |
| REN-02 | Desktop resize handled without crash | `VncSessionInstrumentedTest`; M18 | session | EMULATOR PARTIAL (2026-12-24: initial size event only; no mid-session resize); M18 MANUAL PENDING |
| REN-03 | Portrait/landscape rotation re-renders | M18 | manual | MANUAL PENDING |
| REN-04 | Pan and zoom transform | `GestureInstrumentedTest.pinchTwoFingerDragAndDoubleTapDriveMatrixAndServerEvents` (pinch, pan, double-tap, server pointer events) | rendering | EMULATOR PASS (2026-12-22); M19 PHYSICAL DEVICE PENDING |
| REN-05 | Dirty rectangle updates | `VncSessionInstrumentedTest`; perf counters | session | EMULATOR PASS (2026-12-24) |
| REN-06 | Framebuffer allocation failure terminates session safely | JVM `Framebuffer*` tests (host PASS); device fault injection G | G/M20 | MANUAL PENDING |
| REN-07 | Supported 4K framebuffer (≤3840×2160) | M21 against 4K server (only 1920×1080 fixture exists) | G/M21 | MANUAL PENDING |
| REN-08 | Oversized framebuffer rejected (limit 4096 / 8,294,400 px) | `Session` JVM tests (host PASS); device M21 | G/M21 | MANUAL PENDING |
| REN-09 | Heavy rendering during disconnect | `PerfInstrumentedTest` + M22 (busy 1920×1080 fixture :5974) | performance | EMULATOR PARTIAL (2026-12-24: heavy rendering covered; no timing of disconnect under load); M22 MANUAL PENDING |

## Input

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| INP-01 | Direct touch moves remote pointer/clicks | M23 (single-finger direct-touch path not covered by the gesture test) | rendering | MANUAL PENDING |
| INP-02 | Touchpad mode single click | `GestureInstrumentedTest` (first tap sends exactly one BUTTON1 press+release) | rendering | EMULATOR PASS (2026-12-22); M23 PHYSICAL DEVICE PENDING |
| INP-03 | Double click | `GestureInstrumentedTest` (double tap toggles zoom instead of a second click) | rendering | EMULATOR PASS (2026-12-22); M23 PHYSICAL DEVICE PENDING |
| INP-04 | Long press (right click or selection, per policy) | M24 | rendering | MANUAL PENDING |
| INP-05 | Drag | M25 | rendering | MANUAL PENDING |
| INP-06 | External mouse move, hover, left/right/middle click | `InputInstrumentedTest` cp8I01..I07 (button/wheel dispatch to sink, mapper constants) | input | EMULATOR PASS (2026-12-22, automated); M26 PHYSICAL DEVICE PENDING |
| INP-07 | Vertical wheel (positive → RFB 4, negative → 5) | JVM `HardwareInputTest` (host PASS); `GestureInstrumentedTest` two-finger drag sends BUTTON4; M27 | input | EMULATOR PASS (BUTTON4 direction, 2026-12-22); host JVM PASS; M27 PHYSICAL DEVICE PENDING |
| INP-08 | Horizontal wheel (positive → RFB 7, negative → 6) | JVM `HardwareInputTest` (host PASS); `GestureInstrumentedTest` horizontal drag sends BUTTON6; M27 | input | EMULATOR PASS (BUTTON6 direction, 2026-12-22); host JVM PASS; M27 PHYSICAL DEVICE PENDING |
| INP-09 | Physical keyboard key press/release | `InputInstrumentedTest` cp8I03 (synthetic KeyEvents with meta-state); M28 | input | EMULATOR PASS (2026-12-22, synthetic events); M28 PHYSICAL DEVICE PENDING |
| INP-10 | Modifier combinations (Ctrl/Alt/Shift/Meta, simultaneous) | JVM `HardwareInputTest` (host PASS); `InputInstrumentedTest` (Shift meta-state); M28 | input | EMULATOR PASS (Shift, 2026-12-22); host JVM PASS; M28 PHYSICAL DEVICE PENDING |
| INP-11 | Focus-loss cleanup releases held keys/buttons | JVM `HardwareInputTest` (host PASS); M29 | input | MANUAL PENDING |
| INP-12 | Fullscreen / immersive mode toggle and restore | `InputInstrumentedTest` cp8I06/cp8I07 (system bars hide/restore, FLAG_SECURE ownership intact); manual M30 | G/M30 | EMULATOR PASS (2026-12-22, automated); M30 PHYSICAL DEVICE PENDING |
| INP-13 | Android system keys (Back/Home/Recents) not swallowed | M28 | manual | MANUAL PENDING |
| INP-14 | Software keyboard coexistence | M31 | manual | MANUAL PENDING |

---
## Lifecycle

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| LIF-01 | Background → foreground pauses/resumes cleanly | M32 | manual | MANUAL PENDING |
| LIF-02 | Network interruption surfaces error and recovers | M33 | manual | MANUAL PENDING |
| LIF-03 | Rapid connect → cancel leaks nothing | JVM `SessionViewModel` tests (host PASS); `VncSessionInstrumentedTest`; M34 | session | EMULATOR PARTIAL (2026-12-24: 20 rapid reconnects without leaks; cancel while connecting not covered); M34 MANUAL PENDING |
| LIF-04 | Repeated disconnect idempotent | `VncSessionInstrumentedTest.twentyReconnectsDoNotLeakThreadsOrNativeMemory` | session | EMULATOR PASS (2026-12-24) |
| LIF-05 | Session replacement (open B while A active) | JVM host tests (PASS); M35 | G/M35 | MANUAL PENDING |
| LIF-06 | Native shutdown releases resources | `VncSessionInstrumentedTest` (threads/memory check) | session | EMULATOR PASS (2026-12-24) |
| LIF-07 | Thumbnail archival after disconnect | JVM `cp7T09` (host PASS); device M36 | G/M36 | MANUAL PENDING |
| LIF-08 | Application termination mid-session | M37 | manual | MANUAL PENDING |

## Performance

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| PERF-01 | Connection latency | `PerfInstrumentedTest` + `scripts/perf-summary.py`; M38 | performance | MANUAL PENDING (M38); not measured by `PerfInstrumentedTest` |
| PERF-02 | First-frame time | `PerfInstrumentedTest` (Tight/ZRLE on :5974) | performance | MANUAL PENDING; not measured by `PerfInstrumentedTest` |
| PERF-03 | Rendering frame rate | `PerfInstrumentedTest` + `perf-summary.py` | performance | EMULATOR MEASURED (2026-12-24): Tight 7.70 fps, ZRLE 1.90 fps; no threshold defined; PHYSICAL DEVICE PENDING |
| PERF-04 | Frame processing duration | `PerfInstrumentedTest` + `perf-summary.py` | performance | EMULATOR MEASURED (2026-12-24): Tight median 36.6 / p95 89.7 ms, ZRLE 35.1 / 94.1 ms; no threshold defined; PHYSICAL DEVICE PENDING |
| PERF-05 | CPU consumption | Manual sampling (`top`/`dumpsys cpuinfo`) M39 | manual | MANUAL PENDING |
| PERF-06 | Memory consumption | `VncSessionInstrumentedTest` memory assertion; M40 | session | EMULATOR PARTIAL (2026-12-24: native memory growth assertion passed); M40 MANUAL PENDING |
| PERF-07 | Disconnect latency | `PerfInstrumentedTest` | performance | MANUAL PENDING (M42); not measured by `PerfInstrumentedTest` |
| PERF-08 | Long-running stability (≥30 min) | M41 | manual | MANUAL PENDING |

Thresholds and procedure: `DV10_PERFORMANCE_PROCEDURE.md`.

## External VNC/SSH qualification status (DV-10-E2)

Date: 2026-12-24 (UTC). **QUALIFIED on `emulator-5554`: 8 classes, 14/14 tests
passed, 0 skipped, 13/13 host checks passed**, in one operator run.
Evidence: `build/device-verification/dv10-external-20261224T022703Z/`; record:
`DV10_E2_EXIT_REVIEW.md` section 13 (first pass: section 12).

This is emulator evidence. Manual M1-M42 and physical-device items stay open.
Rows marked PARTIAL or MANUAL PENDING above cite a passing test that does not
cover the whole requirement.

## Coverage gaps carried forward

| Gap | Why | Closure |
|---|---|---|
| G-REN-06 allocation failure on device | needs fault injection seam | manual trigger / host tests stand as evidence until device procedure proven |
| G-REN-07/08 4K acceptance | only 1024×768 and 1920×1080 fixtures | add 4K test server or use existing remote 4K server with authorisation |
| G-INP-12 immersive mode manual walkthrough | automated emulator coverage exists (cp8I06/cp8I07) | M30 device walkthrough |
| G-LIF-05 session replacement UI | JVM orchestration only | M35 |
| G-LIF-07 thumbnail archival | deferred encoding JVM-tested | M36 |
