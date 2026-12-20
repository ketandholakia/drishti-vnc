# DV-02 CP-2 — Lint Results

Command: `bash scripts/run-gradle.sh --no-daemon :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug` (part of the combined Gradle invocation), exit 0.

| Module | Errors | Warnings | Hints | Total issues |
|---|---|---|---|---|
| app | 0 | 8 | 2 | 10 |
| vnc-core | 0 | 0 | 0 | 0 |
| data | 0 | 0 | 0 | 0 |
| session | 0 | 1 | 0 | 1 |
| **Total** | **0** | **9** | **2** | **11** |

Comparison with DV-01-R2 baseline (0 errors, 9 warnings, 2 hints): unchanged totals; 0 errors required by the DV-02 prompt — met.

No new lint error was introduced by the CP-2 changes. Reports: `app/build/reports/lint-results-debug.xml` etc.
