# DV-00 Exit Review

Audit of Drishti VNC at HEAD `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2`, branch `main`. Date: 2026-12-20.

## A. What was completed

- Repository baseline: git state, modules, source inventory, LOC, third-party boundaries, existing docs/CI/release workflows (`DV00_REPOSITORY_BASELINE.md`).
- Environment report and compatibility matrix (`DV00_ENVIRONMENT_REPORT.md`, `evidence/environment.md`).
- Build verification attempts with verbatim key output and blocker classification (`DV00_BUILD_VERIFICATION.md`, `evidence/build-results.md`).
- Full static review of architecture, session reliability, native/JNI, security, performance, input, UI/UX, features, server compatibility, test coverage (`DV00_*.md`).
- Central risk register with 25 risks (`DV00_RISK_REGISTER.md`, `inventory/risks.csv`).
- Refactoring plan and dependency-aware roadmap (`DV00_REFACTORING_PLAN.md`, `DV00_DEVELOPMENT_ROADMAP.md`).
- Inventories (`inventory/*.csv`), evidence files (`evidence/*.md`), DV-01 implementation prompt.
- No production source, build file, test or CI file was changed.

## B. What was verified

- Git baseline clean at `3b35f952`; no submodules; origin remote present; five Gradle modules; file/LOC counts.
- Gradle 9.6.0 wrapper bootstrap works with the Android Studio JBR and a temp `GRADLE_USER_HOME`.
- All static findings with exact file/line references (channel DROP_OLDEST, rememberSaveable secrets, small touch targets, missing FLAG_SECURE, clipboard auto-push, unbounded framebuffer, main-thread thumbnail, error-ordinal duplication, broker stale answer race, etc.).
- Static hygiene sweep: 0 TODO/FIXME, 0 GlobalScope, 0 printStackTrace, 67 hard-coded `Text(` literals, 40 `rememberSaveable` sites, no `FLAG_SECURE`, no mouse/keyboard handlers, no signing config, `isMinifyEnabled = false`.
- Test inventory: 75 JVM + 16 instrumented `@Test` cases in 19 files + 1 host C smoke program.
- Dependency pinning: Gradle catalog exact versions; native tarballs version + SHA-256 + 6 patches; wrapper SHA-256.

## C. Partially verified

- Session lifecycle scenarios and state transitions — reasoned from `SessionViewModel`/`SessionStateMachine`, not executed.
- Certificate trust decision table — reasoned from `Security.kt` plus 5 existing (unrun) unit tests.
- Certificate trust test coverage (DV-RISK-011, 021) — tests exist but were not run.

## D. Unverified

- Any runtime behaviour: rendering, gestures, IME, clipboard, TLS/TOFU prompts, SSH tunnel, biometric unlock, Keystore encryption, permission flow, process-death reconnect.
- Performance, memory, battery and frame timings (no measurements).
- Accessibility: contrast, TalkBack output, font scaling, landscape/tablet/foldable rendering.
- CI status: whether the workflow is green on GitHub for this commit.
- Dependency resolution success for this tree.

## E. Blocked

- Gradle configuration: missing `platforms;android-37.1`, NDK `29.0.14206865`, CMake `3.22.1`; `dl.google.com` unreachable.
- All build tasks (`assembleDebug/Release`), JVM unit tests (75), Android Lint.
- Native CMake superbuild and host smoke test (WSL2 not installed; Windows host; Linux-only packages).
- Instrumented tests (16 cases) and perf scripts (no emulator/Python here).

Recorded reason for every blocker: `evidence/build-results.md`, `evidence/verification-commands.md`.

## F. Key findings

1. **P1 DV-RISK-001** — terminal events can be evicted from the `DROP_OLDEST` event channel (`VncSession.kt:105-108`).
2. **P1 DV-RISK-002** — prompt secrets are stored in `rememberSaveable` (`SessionScreen.kt:879,926`).
3. **P1 DV-RISK-009** — toolbar/extra-key targets ~24–30 dp, 11 sp, no roles; 67 hard-coded strings.
4. **P1 DV-RISK-024** — verification blocked on this host; baseline is static-only.
5. **P2 DV-RISK-025** — stale prompt answer after timeout can be consumed by the next request (`PasswordBroker`/`PromptBroker`).
6. **P2 DV-RISK-003/004** — clipboard auto-push and no `FLAG_SECURE`.
7. **P2 DV-RISK-005** — unbounded server framebuffer size; Bitmap failure doesn't close session.
8. **P2 DV-RISK-006/017** — main-thread bookkeeping/thumbnail; lock held across native copy; socket close deferred behind persistence.
9. **P2 DV-RISK-007/008** — `SessionViewModel` god class; duplicated error ordinals.
10. **P2 DV-RISK-010/012/013/014/015/020** — CI lacks lint/SHA pinning; README stale; no release pipeline; implicit build prerequisites; no reconnect/history; Prefer policy silently falls back to plain.

## G. Architecture assessment

Coherent, acyclic five-module layout with pure JVM-testable logic, single-owner framebuffer, explicit native memory ownership, attempt identity and layered security. Main debt: `SessionViewModel` hub (976 lines), shared event channel, untested orchestration boundary. **Rating: good foundations, needs targeted refactoring.**

## H. Security assessment

Strong foundations: Tink AES-256-GCM + Keystore, Room secret refs, backup disabled, single exported component, certificate pinning with change detection, TOFU SSH host keys, no secret logging found. Gaps: saveable prompt secrets (P1), no `FLAG_SECURE`, clipboard auto-push, silent plain fallback, unbounded framebuffer. **Rating: promising, not yet releasable without DV-01–DV-03 (event reliability, prompt safety, privacy hardening).**

## I. Performance assessment

Design is sound for mobile VNC: hardware canvas, GPU Matrix scaling, no CPU pixel rescale, single dirty-rect copy, conflated invalidation. Risks: main-thread event handling, lock-held copy, unbounded memory from server sizes, no brightness/quality adaptation. **No measurements exist in DV-00; unmeasured.**

## J. Test / quality assessment

91 test cases + host smoke exist with good coverage of pure logic, but zero JVM tests for the 976-line orchestration hub and zero executed tests in DV-00. No lint/static analysis in CI, actions pinned by tag. **Rating: moderate inventory, verification blocked.**

## K. Production readiness assessment

**Not production-ready.** Blocking: (1) no verified build/test run for this commit (DV-RISK-024); (2) P1 product risks open (001, 002, 009); (3) no release pipeline or CHANGELOG (013); (4) privacy hardening outstanding (003, 004, 020). No P0 defect was confirmed by static analysis.

## L. Documentation created

`docs/engineering/` — `README.md`, 18 `DV00_*.md` reports, 6 CSV inventories, 5 evidence files, `prompts/DV01_IMPLEMENTATION_PROMPT.md` (31 files).

## M. Outstanding blockers

1. Verification environment (SDK 37.1, NDK 29.0.14206865, CMake 3.22.1, Linux/WSL2 or CI runner).
2. Emulator/device run for 16 instrumented tests and perf scenarios.
3. Release signing/CI secrets (for DV-11 / CP-15 only).
4. Test fixtures available only on Linux (TigerVNC, x11vnc, sshd, Xvfb) for smoke/instrumented runs.

## N. Manual actions required

- Run the verification command set on a provisioned host or let GitHub Actions run and attach results (DV-RISK-024).
- When running the emulator job, exercise TalkBack, 200 % font scale, and recents/screenshot behaviour to settle UI items.
- Decide product policy for clipboard sync (DV-RISK-003) and plain-VNC fallback confirmation (DV-RISK-020).
- Provide release signing secrets when DV-11 (CP-15) starts.
- Approve DV-01 scope in `prompts/DV01_IMPLEMENTATION_PROMPT.md`.

## O. Recommended next checkpoint

**DV-01 — Event delivery and JNI contract hardening**: CP-0 (provisioned verification run, lint/static analysis in CI, build preflight, README fix) followed by CP-1 (non-dropping terminal event path, error-kind contract and JNI callback check). The remaining P1 items move to their roadmap phases: DV-RISK-002 in DV-03, DV-RISK-009 in DV-07. Full prompt: `prompts/DV01_IMPLEMENTATION_PROMPT.md`.
