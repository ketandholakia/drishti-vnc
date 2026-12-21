# DV-10 — Consolidated Device Acceptance Matrix

Every device-dependent requirement accumulated from DV-01 through DV-06 CP-8,
mapped to its automated test, manual procedure, or coverage gap. Status is
**NOT RUN** for all automated items and **PENDING** for all manual items
until executed on an authorised target. Machine-readable version:
`DV10_ACCEPTANCE_INVENTORY.json`.

Legend: A = existing instrumentation test; M = manual checklist item
(`DV10_MANUAL_TEST_CHECKLIST.md`); G = identified coverage gap (manual or
new test needed); run-group = `scripts/verify-device.sh` group.

## Application startup

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| APP-01 | Debug + instrumentation APK install; package identities match | `verify-device.sh` install + aapt2 check | all | NOT RUN |
| APP-02 | Application launches to profile list without crash | `ConnectionFlowUiTest.addProfileConnectTypeKeysAndDisconnect`; M1 | smoke | NOT RUN |
| APP-03 | Profile creation via UI | `ConnectionFlowUiTest`; M2 | smoke | NOT RUN |
| APP-04 | Profile editing and validation | M3 | manual | PENDING |
| APP-05 | Profile persistence across restart | M4 | manual | PENDING |
| APP-06 | Activity recreation (rotation/config change) keeps state | M5 | manual | PENDING |
| APP-07 | Process recreation (kill + relaunch) keeps profiles | M6 | manual | PENDING |

## Database

| ID | Requirement | Evidence | Group | Status |
|---|---|---|---|---|
| DB-01 | Fresh Room database creation on first launch | `RoomMigrationInstrumentedTest.cp6r1S08_productionDefaultNameIsUnchanged`; M7 | database | NOT RUN |
| DB-02 | v1 → v3 migration opens and matches exported schema | `DrishtiDatabaseMigrationTest.cp6S01_migrate1to3MatchesExportedSchema`, `RoomMigrationInstrumentedTest.cp6r1S09` | database | NOT RUN |
| DB-03 | v2 → v3 migration preserves secrets, pins, nullable fields | `RoomMigrationInstrumentedTest.cp6r1S10` | database | NOT RUN |
| DB-04 | v1 → v2 default preservation | `DrishtiDatabaseMigrationTest.cp6S02` | database | NOT RUN |
| DB-05 | v2 → v3 clipboard flag mapping | `DrishtiDatabaseMigrationTest.cp6S03` | database | NOT RUN |
| DB-06 | DAO reads/writes on device | Covered indirectly by APP-02..05; explicit DAO instrumentation | G (M4) | PENDING |
| DB-07 | Existing profile preservation across migration | `cp6r1S09`, `cp6S02`; M8 | database | NOT RUN |
| DB-08 | Secret reference preservation across migration | `cp6r1S10`; M8 | database | NOT RUN |

## Authentication

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| AUTH-01 | Password authentication success | `ConnectionFlowUiTest`; M9 | smoke | NOT RUN |
| AUTH-02 | Authentication cancellation returns to list cleanly | `ConnectionFlowUiTest`; M10 | smoke | NOT RUN |
| AUTH-03 | Prompt timeout zeroes secret and rejects late answer | JVM `PromptCoordinatorTest` (host); device prompt UI M11 | G/M11 | PENDING |
| AUTH-04 | Stale prompt rejection | JVM `PromptIdentityTest`/`PromptBrokerTest`; M11 | G/M11 | PENDING |
| AUTH-05 | SSH passphrase attempts (wrong then correct) | `SshTunnelInstrumentedTest` (3 tests); M12 | security | NOT RUN |
| AUTH-06 | Credential persistence across reconnect | `VncSessionInstrumentedTest.twentyReconnects...`; M13 | session | NOT RUN |
| AUTH-07 | Reconnection after auth failure | M13 | manual | PENDING |

## Security and privacy

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| SEC-01 | Sensitive dialog protection (prompt screen FLAG_SECURE) | `ScreenPrivacyInstrumentedTest` (6 tests) | security | NOT RUN |
| SEC-02 | FLAG_SECURE blocks screenshots/recents | `ScreenPrivacyInstrumentedTest`; M14 | security | NOT RUN |
| SEC-03 | Recents preview protected | `ScreenPrivacyInstrumentedTest`; M14 | security | NOT RUN |
| SEC-04 | Certificate first-use, reject, changed fingerprint | `SecurityInstrumentedTest`; M15 | security | NOT RUN |
| SEC-05 | Plain fallback consent dialog (PREFER/ALLOW/ENCRYPTED_ONLY) | `SecurityInstrumentedTest` transport consent cases; M16 | security | NOT RUN |
| SEC-06 | Clipboard consent modes (4 per-profile modes) | `ClipboardIncomingInstrumentedTest`, `ClipboardOutgoingInstrumentedTest`; M17 | security | NOT RUN |
| SEC-07 | Clipboard cross-session isolation | M17 | manual | PENDING |
| SEC-08 | Password never appears in logcat | `SecretLeakInstrumentedTest.passwordNeverAppearsInLogcatDuringConnect` | security | NOT RUN |
| SEC-09 | Local network permission denial path (API 37+) | `LocalNetworkPermissionUiTest.denyingLocalNetworkPermissionShowsErrorAndOpenSettingsButton` | smoke | NOT RUN |

## Rendering

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| REN-01 | First frame renders within timeout | `VncSessionInstrumentedTest.connectReceivesFirstFrameClicksAndDisconnects` | session | NOT RUN |
| REN-02 | Desktop resize handled without crash | `VncSessionInstrumentedTest`; M18 | session | NOT RUN |
| REN-03 | Portrait/landscape rotation re-renders | M18 | manual | PENDING |
| REN-04 | Pan and zoom transform | `GestureInstrumentedTest.pinchTwoFingerDragAndDoubleTapDriveMatrixAndServerEvents`; M19 | rendering | NOT RUN |
| REN-05 | Dirty rectangle updates | `VncSessionInstrumentedTest`; perf counters | session | NOT RUN |
| REN-06 | Framebuffer allocation failure terminates session safely | JVM `Framebuffer*` tests (host); device fault injection G | G/M20 | PENDING |
| REN-07 | Supported 4K framebuffer (≤3840×2160) | M21 against 4K server (only 1920×1080 fixture exists) | G/M21 | PENDING |
| REN-08 | Oversized framebuffer rejected (limit 4096 / 8,294,400 px) | `Session` JVM tests (host); device M21 | G/M21 | PENDING |
| REN-09 | Heavy rendering during disconnect | `PerfInstrumentedTest` + M22 (busy 1920×1080 fixture :5974) | performance | NOT RUN |

## Input

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| INP-01 | Direct touch moves remote pointer/clicks | `GestureInstrumentedTest`; M23 | rendering | NOT RUN |
| INP-02 | Touchpad mode single click | `GestureInstrumentedTest`; M23 | rendering | NOT RUN |
| INP-03 | Double click | `GestureInstrumentedTest`; M23 | rendering | NOT RUN |
| INP-04 | Long press (right click or selection, per policy) | `GestureInstrumentedTest`; M24 | rendering | NOT RUN |
| INP-05 | Drag | `GestureInstrumentedTest`; M25 | rendering | NOT RUN |
| INP-06 | External mouse move, hover, left/right/middle click | `InputInstrumentedTest` cp8I01..I07; M26 | input | NOT RUN |
| INP-07 | Vertical wheel (positive → RFB 4, negative → 5) | JVM `HardwareInputTest`; M27 | input | NOT RUN |
| INP-08 | Horizontal wheel (positive → RFB 7, negative → 6) | JVM `HardwareInputTest`; M27 | input | NOT RUN |
| INP-09 | Physical keyboard key press/release | `InputInstrumentedTest`; M28 | input | NOT RUN |
| INP-10 | Modifier combinations (Ctrl/Alt/Shift/Meta, simultaneous) | JVM `HardwareInputTest`; `InputInstrumentedTest`; M28 | input | NOT RUN |
| INP-11 | Focus-loss cleanup releases held keys/buttons | JVM `HardwareInputTest`; `InputInstrumentedTest`; M29 | input | NOT RUN |
| INP-12 | Fullscreen / immersive mode toggle and restore | `ImmersiveModeController` (JVM-untested, view-level); manual M30 | G/M30 | PENDING |
| INP-13 | Android system keys (Back/Home/Recents) not swallowed | M28 | manual | PENDING |
| INP-14 | Software keyboard coexistence | M31 | manual | PENDING |

## Lifecycle

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| LIF-01 | Background → foreground pauses/resumes cleanly | M32 | manual | PENDING |
| LIF-02 | Network interruption surfaces error and recovers | M33 | manual | PENDING |
| LIF-03 | Rapid connect → cancel leaks nothing | JVM `SessionViewModel` tests (host); `VncSessionInstrumentedTest`; M34 | session | NOT RUN |
| LIF-04 | Repeated disconnect idempotent | `VncSessionInstrumentedTest.twentyReconnectsDoNotLeakThreadsOrNativeMemory` | session | NOT RUN |
| LIF-05 | Session replacement (open B while A active) | JVM host tests; M35 | G/M35 | PENDING |
| LIF-06 | Native shutdown releases resources | `VncSessionInstrumentedTest` (threads/memory check) | session | NOT RUN |
| LIF-07 | Thumbnail archival after disconnect | JVM `cp7T09` (host); device M36 | G/M36 | PENDING |
| LIF-08 | Application termination mid-session | M37 | manual | PENDING |

## Performance

| ID | Requirement | Evidence | Group / step | Status |
|---|---|---|---|---|
| PERF-01 | Connection latency | `PerfInstrumentedTest` + `scripts/perf-summary.py`; M38 | performance | NOT RUN |
| PERF-02 | First-frame time | `PerfInstrumentedTest` (Tight/ZRLE on :5974) | performance | NOT RUN |
| PERF-03 | Rendering frame rate | `PerfInstrumentedTest` + `perf-summary.py` | performance | NOT RUN |
| PERF-04 | Frame processing duration | `PerfInstrumentedTest` + `perf-summary.py` | performance | NOT RUN |
| PERF-05 | CPU consumption | Manual sampling (`top`/`dumpsys cpuinfo`) M39 | manual | PENDING |
| PERF-06 | Memory consumption | `VncSessionInstrumentedTest` memory assertion; M40 | session | NOT RUN |
| PERF-07 | Disconnect latency | `PerfInstrumentedTest` | performance | NOT RUN |
| PERF-08 | Long-running stability (≥30 min) | M41 | manual | PENDING |

Thresholds and procedure: `DV10_PERFORMANCE_PROCEDURE.md`.

## Coverage gaps carried forward

| Gap | Why | Closure |
|---|---|---|
| G-REN-06 allocation failure on device | needs fault injection seam | manual trigger / host tests stand as evidence until device procedure proven |
| G-REN-07/08 4K acceptance | only 1024×768 and 1920×1080 fixtures | add 4K test server or use existing remote 4K server with authorisation |
| G-INP-12 immersive mode device behaviour | `ImmersiveModeController` wraps Window APIs, untested off-device | M30 device walkthrough |
| G-LIF-05 session replacement UI | JVM orchestration only | M35 |
| G-LIF-07 thumbnail archival | deferred encoding JVM-tested | M36 |
