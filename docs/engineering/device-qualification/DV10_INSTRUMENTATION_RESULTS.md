# DV-10 — Instrumentation Results

Date: 2026-12-22 (UTC)
Run: `build/device-verification/dv10-final3/`
Summary SHA-256:
`964d74a3e1fb79507f082defdcc3d8fd6d248a6af84f6d7c5c7efe2943650716`
Result table SHA-256:
`cea847f3a7554ec2f92db532408aaa4fdba04cfe737cb149d940c5c0010f8f5e`

## Self-contained classes executed on emulator-5554

25 instrumentation test methods across 8 classes (plus 3 in
`DrishtiDatabaseMigrationTest`) = 33 tests; 33 passed, 0 failed, 0 skipped.

| Class | Tests | Passed | Failed | Duration (s) | Exit |
| --- | --- | --- | --- | --- | --- |
| `ConnectionDashboardInstrumentedTest` | 8 | 8 | 0 | 38.6 | 0 |
| `GestureInstrumentedTest` | 1 | 1 | 0 | 9.8 | 0 |
| `InputInstrumentedTest` | 7 | 7 | 0 | 20.1 | 0 |
| `LocalNetworkPermissionUiTest` | 1 | 1 | 0 | 7.5 | 0 |
| `ScreenPrivacyInstrumentedTest` | 6 | 6 | 0 | 24.2 | 0 |
| `SessionAccessibilityInstrumentedTest` | 4 | 4 | 0 | 14.6 | 0 |
| `DrishtiDatabaseMigrationTest` | 3 | 3 | 0 | 6.1 | 0 |
| `RoomMigrationInstrumentedTest` | 3 | 3 | 0 | 7.4 | 0 |
| **Total** | **33** | **33** | **0** | **128.7** | **0** |

Per-test method names, durations, statuses and stdout are in
`build/device-verification/dv10-final3/instrumentation/results.tsv`; raw runner
output is in `raw-*.txt`; totals are in `summary.json`.

Runner: `qualify-emulator: PASS (preflight, install, launch, self-contained tests)`.

## Classes not run in this qualification

These require a live external VNC/SSH server, special credentials, or
instrumentation arguments that are not available in the emulator environment.
They are reported separately and were not marked as passed.

| Class | Tests | Prerequisite | Status |
| --- | --- | --- | --- |
| `ClipboardIncomingInstrumentedTest` | 1 | TigerVNC on port 78 with `xclip` | BLOCKED — external VNC server |
| `ClipboardOutgoingInstrumentedTest` | 1 | TigerVNC server | BLOCKED — external VNC server |
| `ConnectionFlowUiTest` | 1 | `vncHost`/`vncPort` instrumentation arguments + VNC server | BLOCKED — external VNC server |
| `PerfInstrumentedTest` | 2 | TigerVNC session endpoint | BLOCKED — external VNC server |
| `SecretLeakInstrumentedTest` | 1 | Live VNC credentials/server | BLOCKED — external server + credentials |
| `SecurityInstrumentedTest` | 3 | TLS TigerVNC server and certificate fixtures | BLOCKED — external VNC server |
| `SshTunnelInstrumentedTest` | 3 | OpenSSH server on port 2222 | BLOCKED — external SSH server |
| `VncSessionInstrumentedTest` | 2 | `vncHost` instrumentation argument | BLOCKED — external VNC server |

## Coverage notes

- Profile repository and encrypted storage: covered by host JVM
  `ProfileRepositoryTest` and `SecretsRepositoryTest`; no Android
  instrumentation test exists — host qualified.
- Database migration v1/v2: covered on emulator by
  `DrishtiDatabaseMigrationTest` and `RoomMigrationInstrumentedTest` — emulator
  qualified.
- Screen privacy (`FLAG_SECURE`, recents) and hardware keyboard/mouse input:
  covered by `ScreenPrivacyInstrumentedTest`, `InputInstrumentedTest`,
  `SessionAccessibilityInstrumentedTest`, `ConnectionDashboardInstrumentedTest`
  — emulator qualified; physical-device hardware and manual accessibility review
  remain pending.
- Manual checklist M1–M41 and performance thresholds are still pending.
