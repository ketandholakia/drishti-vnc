# DV-04 CP-6 — Test Results

Date: 2026-12-21 · Final working tree, `bash scripts/verify-host.sh`, exit 0.

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 59 | 0 | 0 | 0 |
| session | 129 | 0 | 0 | 0 |
| data | 22 | 0 | 0 | 0 |
| app | 30 | 0 | 0 | 0 |
| **Total** | **240** | 0 | 0 | 0 |

New CP-6 session tests:

| Test class | Module | Count | Result |
|---|---|---|---|
| `ClipboardBridgeTest` | session | 5 | pass |
| `LifecycleGuardTest` | session | 6 | pass |
| `SessionArchiverTest` | session | 5 | pass |

Host C unit tests (`native/tests/vnc_unit_tests.c`, `-Wall -Wextra -Werror`):
8 cases, `vnc_unit_tests: PASS`.

Instrumented tests added (compiled into the androidTest APK; not executed —
no device): `DrishtiDatabaseMigrationTest` (3).
