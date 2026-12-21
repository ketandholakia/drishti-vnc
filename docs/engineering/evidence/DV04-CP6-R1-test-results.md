# DV-04 CP-6-R1 — Test Results

Date: 2026-12-21 · Final working tree, `bash scripts/verify-host.sh --fresh`, exit 0.

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 67 | 0 | 0 | 0 |
| session | 138 | 0 | 0 | 0 |
| data | 22 | 0 | 0 | 0 |
| app | 30 | 0 | 0 | 0 |
| **Total** | **257** | 0 | 0 | 0 |

New CP-6-R1 JVM tests:

| Test class | Module | Count | Result |
|---|---|---|---|
| `NativeSourceScannerTest` (`cp6r1S01`–`cp6r1S08`) | vnc-core | 8 | pass |
| `SessionOrchestrationTest` (`cp6S17`–`cp6S23`) | session | 9 | pass |

`SessionContractsTest` keeps all existing contract assertions and now scans
comment-stripped native sources (string/character literals and line
boundaries preserved, defines anchored to directive lines).

Instrumented tests compiled into the androidTest APK (not executed — no
device): `RoomMigrationInstrumentedTest` (3 new: disposable v1→v3 and v2→v3
Room-open migrations, production default name) and
`DrishtiDatabaseMigrationTest` (3, SQL-level).

Native C sources were not changed in CP-6-R1; the 8 host C unit tests from
CP-6 remain as recorded in `DV04-CP6-test-results.md`.
