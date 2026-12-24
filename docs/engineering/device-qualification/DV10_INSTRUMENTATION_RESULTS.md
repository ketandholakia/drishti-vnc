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

## External-server classes (DV-10-E2, 2026-12-24)

Not part of the 2026-12-22 run above. Executed in one operator run with
`bash scripts/live-external-qualification.sh`: 14 passed, 0 failed, 0 skipped,
13/13 host checks passed. Evidence:
`build/device-verification/dv10-external-20261224T003655Z/`.

| Class | Tests | Passed |
| --- | --- | --- |
| `ClipboardIncomingInstrumentedTest` | 1 | 1 |
| `ClipboardOutgoingInstrumentedTest` | 1 | 1 |
| `ConnectionFlowUiTest` | 1 | 1 |
| `PerfInstrumentedTest` | 2 | 2 |
| `SecretLeakInstrumentedTest` | 1 | 1 |
| `SecurityInstrumentedTest` | 3 | 3 |
| `SshTunnelInstrumentedTest` | 3 | 3 |
| `VncSessionInstrumentedTest` | 2 | 2 |

Earlier unsuccessful attempts and the fixes they led to are in
`DV10_E2_EXIT_REVIEW.md` sections 9-11.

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
