# DV-05 Implementation Prompt — Rendering and Memory Optimization (CP-7)

You are a senior Android/Kotlin, JNI and C engineer working on **Drishti VNC**.

## Baseline

- Branch `main`; DV-04 host qualified (CP-5, CP-6 and CP-6-R1): 257/257 JVM tests (vnc-core 67, session 138, data 22, app 30), 8 host C unit tests, lint 0 errors / 9 warnings / 2 hints, debug and instrumentation APKs verified, device qualification pending.
- Read `AGENTS.md`, `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md`, `DV00_RISK_REGISTER.md`, `DV00_REFACTORING_PLAN.md`, `inventory/risks.csv`, `DV04_CP6_R1_EXIT_REVIEW.md`, `scripts/verify-host.sh`.

## CP-7 — Rendering and memory optimization (DV-RISK-005, DV-RISK-006, DV-RISK-017)

- **DV-RISK-005:** bound a server-advertised framebuffer size before allocating pixel buffers (reject or clamp oversized dimensions with a clear `VncErrorKind`); keep the resize path allocation-safe.
- **DV-RISK-006:** keep expensive work off the main thread — thumbnail PNG generation and per-frame event handling must not block the UI dispatcher during session release or high-rate framebuffer updates.
- **DV-RISK-017:** do not hold `frameLock` during the native pixel copy longer than required, and generate the release thumbnail before closing the socket (or drop generation safely when the session is already closed).
- Measure before/after with the existing perf tooling (`scripts/perf-summary.py`) and record real numbers, not estimates.
- Add JVM tests for every new pure helper/policy; keep existing tests green.

## Documentation and verification

- Update `scripts/verify-host.sh` expected JVM test counts when tests are added.
- Run `bash scripts/verify-host.sh --fresh` (only one run at a time; the lock in `verify-host.sh` fails fast with exit 75) and record evidence under `docs/engineering/evidence/DV05-CP7-*.md`, plus `docs/engineering/DV05_CP7_IMPLEMENTATION_REPORT.md` and `DV05_CP7_EXIT_REVIEW.md`.
- Update `DV00_RISK_REGISTER.md`, `inventory/risks.csv`, `DV00_DEVELOPMENT_ROADMAP.md` and `docs/engineering/README.md`.
- Device-dependent checks remain BLOCKED without an attached device; record a manual checklist instead of claiming them.

## Guardrails

- Do not regress CP-3 secret-buffer tests (`cp3S20`/`cp3S21`), CP-4 tests (`SecurityTest` cp4T01/02, `ClipboardSessionPolicyTest`, `ClipboardPolicyTest`), CP-5 pure-helper tests, CP-6 collaborator/native tests or CP-6-R1 tests (`NativeSourceScannerTest` cp6r1S01–S08, `RoomMigrationInstrumentedTest`, `SessionOrchestrationTest` cp6S17–cp6S23).
- Preserve `VncErrorKind` ordinals and all public session/JNI contracts.
- No new dependencies unless justified; report real command exit codes; commit only after fresh verification passes.
