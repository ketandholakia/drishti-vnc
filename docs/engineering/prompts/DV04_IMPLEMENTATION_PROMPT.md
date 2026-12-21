# DV-04 Implementation Prompt — Architecture and Maintainability Refactoring (CP-5, CP-6)

You are a senior Android/Kotlin, JNI and C engineer working on **Drishti VNC**.

## Baseline

- Branch `main`; DV-03 host qualified (CP-3 and CP-4): 195/195 JVM tests, lint 0 errors, both APKs verified, device qualification pending.
- Read `AGENTS.md`, `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md`, `DV00_RISK_REGISTER.md`, `inventory/risks.csv`.

## CP-5 — Pure helper extraction and JVM tests (DV-RISK-007, DV-RISK-011)

- Extract pure helpers from `SessionViewModel`/`SessionScreen` into testable units without changing behaviour, keeping all existing tests green.
- Add JVM tests for every extracted helper.
- Run `bash scripts/verify-host.sh --fresh` and record evidence.

## CP-6 — SessionViewModel split, C file split, Room schema export (DV-RISK-007, DV-RISK-023)

- Split `SessionViewModel` and `native/src/vnc_jni.c` along clear responsibilities; preserve all public contracts and error ordinals.
- Enable Room schema export and add a `MigrationTestHelper` test covering existing migrations.
- Update `scripts/verify-host.sh` expected test counts, docs, risk register and `inventory/risks.csv`.
- Device-dependent tests remain BLOCKED without an attached device; record a manual checklist.

## Guardrails

- Do not regress CP-3 secret-buffer tests (`cp3S20`/`cp3S21`) or CP-4 tests (`SecurityTest` cp4T01/02, `ClipboardSessionPolicyTest`, `ClipboardPolicyTest`).
- No new dependencies unless justified; report real command exit codes.
