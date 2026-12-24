# DV-00 Development Roadmap (Task P)

Dependency-aware roadmap from the DV-00 baseline. Phases use the brief's preliminary list **DV-00 … DV-11**; every phase carries the 17 required fields and is broken into globally numbered, independently verifiable checkpoints (`CP-0 … CP-17`). Each checkpoint mixes at most one theme. Risk IDs refer to `DV00_RISK_REGISTER.md` / `inventory/risks.csv`. Effort figures are engineering estimates.

**Sequencing adjustment:** verification unblock and repository hygiene (CP-0) belong to no product phase but gate every test in every phase, so they are the first checkpoint of DV-01. Security (DV-03) is completed before refactoring (DV-04) so the P1 secrecy fixes are not entangled with structural moves; rendering (DV-05) follows DV-04 because teardown order lives in the extracted `SessionArchiver`; hardware qualification (DV-10) follows all feature phases. All other phases keep the brief's order.

## Phase overview

| Phase | Title | Checkpoints | Risks | Depends on | Status |
|---|---|---|---|---|---|
| DV-00 | Engineering baseline and audit | — | — | — | Complete (static) |
| DV-01 | Event delivery and JNI contract hardening | CP-0, CP-1 | DV-RISK-001, DV-RISK-008, DV-RISK-010, DV-RISK-011, DV-RISK-012, DV-RISK-014, DV-RISK-024 | DV-00 | Conditionally accepted — host qualified by DV-01-R3 (2026-12-20): 107/107 JVM tests freshly rerun, native 3-ABI build, lint 0 errors, debug APK verified (unchanged SHA-256), instrumentation APK compiled; on-device/instrumented tests BLOCKED (no device); DV-RISK-010/011/014 remain partially mitigated |
| DV-02 | Session lifecycle and resource management | CP-2 | DV-RISK-022, DV-RISK-025 | DV-01 | CP-2 host qualified (2026-12-20): 144/144 JVM tests, 10/10 repeated focused runs, lint 0 errors, debug and instrumentation APKs verified; DV-RISK-022/025 closed; on-device checks BLOCKED (no device); local checkpoint committed after final host verification (see DV02_FINAL_VERIFICATION.md) |
| DV-03 | Defensive security and credential management | CP-3, CP-4 | DV-RISK-002, DV-RISK-003, DV-RISK-004, DV-RISK-016, DV-RISK-019, DV-RISK-020, DV-RISK-021 | DV-02 | CP-3 host qualified (2026-12-20): 180/180 JVM tests (36 new), 10/10 repeated concurrency runs, lint 0 errors, debug and instrumentation APKs verified; DV-RISK-002/004/016 mitigated, on-device checks BLOCKED (no device); CP-4 host qualified (2026-12-21): 195/195 JVM tests (13 new), 10/10 repeated focused runs, lint 0 errors, debug/instrumentation APKs verified, native consent patch builds on 3 ABIs; DV-RISK-003/019/020/021 mitigated, on-device checks BLOCKED (no device) |
| DV-04 | Architecture and maintainability refactoring | CP-5, CP-6 | DV-RISK-007, DV-RISK-011, DV-RISK-023 | DV-01, DV-02, DV-03 | CP-5 host qualified (2026-12-21): 224/224 JVM tests (29 new pure-helper tests), 10/10 repeated focused runs, lint 0 errors, clean debug APK 49,101,253 B and instrumentation APK verified; on-device checks BLOCKED (no device); DV-RISK-007/011 partially mitigated (CP-5); CP-6 host qualified (2026-12-21): 240/240 JVM tests (+16 collaborator tests), 8 host C unit tests, lint 0 errors, debug/instrumentation APKs verified, Room schema v3 exported with 3 instrumented migration tests compiled; on-device checks BLOCKED (no device); DV-RISK-007 and DV-RISK-023 mitigated (host); CP-6-R1 host qualified (2026-12-21): 257/257 JVM tests (8 scanner fixtures, 9 SessionViewModel orchestration tests), comment-aware JNI contract scanner, real Room-open migration instrumented tests compiled, verify-host.sh lock; on-device checks BLOCKED (no device); DV-RISK-011 mitigated on host |
| DV-05 | Rendering and memory optimization | CP-7 | DV-RISK-005, DV-RISK-006, DV-RISK-017 | DV-01, DV-04 | CP-7 host accepted (2026-12-21): 298/298 JVM tests, 10/10 focused concurrency reruns (163 tests each), 8/8 native C unit tests + 8/8 framebuffer C tests, lint 0 errors, both APKs verified and aligned; shared Kotlin/C framebuffer limits with parity test, checked allocation, off-main teardown ordering with deferred thumbnail encoding after socket closure; DV-RISK-005 mitigated (host), DV-RISK-006 mitigated (host), DV-RISK-017 partially mitigated; device acceptance and performance measurements pending (no device) |
| DV-06 | Touch, mouse and keyboard improvements | CP-8 | DV-RISK-018 | DV-05 | CP-8 host qualified (2026-12-21): hardware key/mouse mapping helpers (`HardwareKeyInput.kt`, `ExternalMouseInput.kt`), `RemoteSurfaceView` key/generic-motion/mouse routing, `ImmersiveModeController` with toolbar toggle, 22 new JVM tests, `InputInstrumentedTest` compiled; DV-RISK-018 mitigated on host; device/hardware acceptance pending (no device) |
| DV-07 | Material 3 UI/UX modernization | CP-9, CP-10, CP-17 | DV-RISK-009 | DV-03, DV-04, DV-06 | CP-9 host qualified (2026-12-22): 342/342 JVM tests, lint 0 errors; CP-10 host qualified (2026-12-22): 355/355 JVM tests, lint 0/9/2, V2.1-R2 browser validation 225/225; CP-17 A/B host qualified (376/376 JVM, device pending); CP-17C profile editor host and emulator qualified (2026-12-23, FINAL-R1): 400/400 JVM (app 132, +15 CP-17C), 16 native, lint 0/9/2, APKs signed and 16 KB aligned; final emulator instrumentation 49/49; LocalNetwork permission stability 5/5 after dialog-tap synchronization fix (original 4/5 failure retained separately); see `DV07_CP17_C_IMPLEMENTATION_REPORT.md` and `DV07_CP17_C_EXIT_REVIEW.md`; CP-17 A–I complete and accepted by the operator (2026-12-24), TalkBack and real tablet accepted untested, see `DV07_CP17_DEVICE_ACCEPTANCE.md` |
| DV-08 | VNC protocol and server compatibility | CP-11 | — (verifies DV00_SERVER_COMPATIBILITY gaps) | DV-01, DV-03 | Planned |
| DV-09 | Advanced connection and remote desktop features | CP-12, CP-13 | DV-RISK-015 | DV-03, DV-04, DV-05 | Planned |
| DV-10 | Physical hardware and endurance qualification | CP-14 | — (validates DV-RISK-006, DV-RISK-009, DV-RISK-017, DV-RISK-018) | DV-06, DV-07, DV-08, DV-09 | Emulator qualified (2026-12-22): 33/33 self-contained instrumentation tests on `emulator-5554` (Windows AVD, API 37) via Windows ADB integration; 376/376 JVM + 16 native host verification PASS; 16 KB aligned. External-server tests 14/14 on the emulator (last 2026-12-24); physical-device and manual M1–M41 items pending (see `device-qualification/DV10_EXIT_REVIEW.md`) |
| DV-11 | Release engineering and distribution | CP-15, CP-16 | DV-RISK-013 | DV-01, DV-10 | Planned |

## Checkpoint index

| Checkpoint | Phase | Theme | Risks | Verification |
|---|---|---|---|---|
| CP-0 | DV-01 | Verification unblock and repository hygiene | DV-RISK-024, DV-RISK-014, DV-RISK-010, DV-RISK-012, DV-RISK-011 | Recorded green build/test/lint run; preflight check; CI lint job; README matches code |
| CP-1 | DV-01 | Non-dropping terminal events and error-kind contract | DV-RISK-001, DV-RISK-008 | Event-burst unit test; error-ordinal contract test |
| CP-2 | DV-02 | Prompt answer identity and bounded SSH passphrase retries | DV-RISK-025, DV-RISK-022 | Broker stale-answer tests; SSH retry-cap test |
| CP-3 | DV-03 | Prompt secret handling and screen privacy | DV-RISK-002, DV-RISK-004, DV-RISK-016 | Host qualified 2026-12-20: 180/180 JVM tests (`SecretHygieneTest`, `PasswordProviderHygieneTest`, `SecureFlagOwnersTest`, `SessionPromptStateContractTest`); device checks pending |
| CP-4 | DV-03 | Downgrade policy, trust vectors, clipboard consent, advisories | DV-RISK-003, DV-RISK-020, DV-RISK-021, DV-RISK-019 | Host qualified 2026-12-21: 195/195 JVM tests (`SecurityTest` cp4T01/02, `ClipboardSessionPolicyTest` x8, `ClipboardPolicyTest` x3), downgrade confirmation (patch 2002), 10/10 reruns; device checks pending |
| CP-5 | DV-04 | Pure helper extraction and JVM tests | DV-RISK-007, DV-RISK-011 | Host qualified 2026-12-21: `ConnectionErrorEnricher`, `ConnectionValidation`, `TransportConsentPolicy`, `CertificateDecisionPolicy`, `SessionPresentation` extracted with 29 JVM tests; suite 224/224 green; device checks pending |
| CP-6 | DV-04 | SessionViewModel split, C file split, Room schema export | DV-RISK-007, DV-RISK-023 | Existing tests green; MigrationTestHelper test |
| CP-7 | DV-05 | Framebuffer bounds, teardown order, off-main persistence | DV-RISK-005, DV-RISK-006, DV-RISK-017 | Host accepted 2026-12-21: 298/298 JVM tests, 10/10 focused concurrency runs, 16/16 native C tests, lint 0 errors, both APKs verified; `FramebufferLimits`, `FramebufferController`, checked native allocation, `SessionArchiver` close-before-persist, deferred thumbnail encode; device/perf run pending |
| CP-8 | DV-06 | Hardware keyboard, mouse wheel/hover/middle click, immersive mode | DV-RISK-018 | Host qualified 2026-12-21: 22 new JVM tests (`HardwareInputTest`), `InputInstrumentedTest` compiled, full host verification PASS; hardware/device check pending in DV-10 |
| CP-9 | DV-07 | Accessible session controls and string resources | DV-RISK-009 | Compose semantics tests (role, description, ≥48 dp) |
| CP-10 | DV-07 | SessionScreen decomposition and adaptive layouts | DV-RISK-009 | Host qualified (2026-12-22): 355/355 JVM tests (app 87, +13 CP-10), lint 0/9/2, APKs signed and 16 KB aligned; V2.1-R2 design baseline browser-validated 225/225 (`docs/design/dv07-cp10/`); device acceptance pending |
| CP-11 | DV-08 | Real-server compatibility matrix execution | — | Per-server CI job; inventory rows become VERIFIED |
| CP-12 | DV-09 | Bounded auto-reconnect, manual retry, connection history | DV-RISK-015 | Backoff/history unit tests; reconnect instrumented test |
| CP-13 | DV-09 | Profile import/export and adaptive quality controls | — | Export excludes secrets; adaptive controls gated and measured |
| CP-14 | DV-10 | Physical device, accessibility and endurance qualification | — | Device-matrix report; 30-minute soak; 16 KB check. Emulator stage complete 2026-12-22 (self-contained suite 33/33, 16 KB aligned); physical device, external-server and 30-minute soak stages pending |
| CP-15 | DV-11 | Release pipeline, signing and versioning | DV-RISK-013 | Signed artefact from CI; CHANGELOG and tag policy |
| CP-16 | DV-11 | Release hardening and distribution readiness | DV-RISK-013 | Minified release verified; 16 KB alignment; release checklist |
| CP-17 | DV-07 | Android adoption of V2.1-R2 design (subphases A–I; `prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md`) | DV-RISK-009 | Subphases A (design system) and B (connection dashboard) host qualified (2026-12-22): 376/376 JVM tests (app 108, +21 CP-17), lint 0/9/2, APKs signed and 16 KB aligned; 8 Compose instrumentation tests compiled, not executed; CP-17C profile editor modernization implemented (six V2.1 section cards, sticky actions, inline errors, adaptive Host/Port row, `ProfileEditorPresentation`/`ProfileEditorSections`, 15 JVM tests and 9 emulator instrumentation tests passing); CP-17C emulator qualification (2026-12-23, FINAL-R1): 49/49 final full suite, LocalNetwork 5/5 after deterministic dialog-tap fix, app JVM 132, host verification PASS; subphases D–I complete (2026-12-24): 427/427 JVM tests, lint 0/9/3, 70 emulator tests, external live run 14/14; accepted by the operator with TalkBack, reduced motion, real tablet, real split screen and list thumbnails untested, see `DV07_CP17_DEVICE_ACCEPTANCE.md` |

## Dependency graph

```mermaid
flowchart TD
    DV00["DV-00 baseline and audit"] --> DV01["DV-01 event delivery and JNI contract"]
    DV01 --> DV02["DV-02 session lifecycle"]
    DV02 --> DV03["DV-03 defensive security"]
    DV01 --> DV04["DV-04 architecture refactoring"]
    DV03 --> DV04
    DV04 --> DV05["DV-05 rendering and memory"]
    DV05 --> DV06["DV-06 touch, mouse, keyboard"]
    DV03 --> DV07["DV-07 Material 3 UI/UX"]
    DV04 --> DV07
    DV06 --> DV07
    DV01 --> DV08["DV-08 protocol and server compatibility"]
    DV03 --> DV08
    DV03 --> DV09["DV-09 advanced connection features"]
    DV04 --> DV09
    DV05 --> DV09
    DV06 --> DV10["DV-10 hardware and endurance qualification"]
    DV07 --> DV10
    DV08 --> DV10
    DV09 --> DV10
    DV01 --> DV11["DV-11 release engineering"]
    DV10 --> DV11
```

## DV-00 — Engineering baseline and audit

**Status:** Complete (static baseline only; runtime verification blocked — DV-RISK-024).

| Field | Detail |
|---|---|
| Objective | Establish an evidence-based engineering baseline and production-readiness assessment of Drishti VNC at `3b35f952` without changing product behaviour. |
| Scope | All first-party source (`app`, `session`, `data`, `vnc-core`, `native/src/vnc_jni.c`), build scripts, CI, host environment, build/test/lint attempts; 19 Markdown reports, 6 CSV inventories, 5 evidence files, 1 next-phase prompt. |
| Explicit exclusions | Product source, build, test and CI edits; dependency upgrades; runtime/device measurement; committing or pushing. |
| Prerequisites | Clean repository at `3b35f952`; read access to the repository. |
| Affected modules | None (documentation only). |
| Expected files | `docs/engineering/**` (31 files: README, 18 DV00 reports, 6 inventories, 5 evidence files, DV-01 prompt). |
| Technical approach | Static reading with `file:line` evidence; environment discovery; every attempted command recorded verbatim; risk register, compatibility inventory and this roadmap. |
| Risks | DV-RISK-024 (all execution blocked), DV-RISK-011 (orchestration untested), DV-RISK-014 (implicit prerequisites). |
| Automated tests | None executed; every Gradle, native and test command was blocked (`evidence/build-results.md`). |
| Manual acceptance tests | Not applicable; deliverable review only. |
| Performance requirements | None measured; static pixel-path review and proposed scenarios in `DV00_PERFORMANCE_BASELINE.md`. |
| Documentation requirements | Complete 31-file set with relative links, Mermaid diagrams, no credentials, explicit UNVERIFIED/BLOCKED labels. |
| Rollback strategy | Delete the untracked `docs/engineering/` directory; no tracked file was changed. |
| Entry criteria | Clean working tree at the baseline commit. |
| Exit criteria | All deliverables present; CSV, risk-ID and link checks pass; `git diff` empty. |
| Estimated effort | Complete (one audit pass). |
| Dependency relationships | None. |

## DV-01 — Event delivery and JNI contract hardening

**Checkpoints:** CP-0 verification unblock and repository hygiene (DV-RISK-024, 014, 010, 012, 011) → CP-1 non-dropping terminal events and error-kind contract (DV-RISK-001, 008).

| Field | Detail |
|---|---|
| Objective | Make verification real and reproducible; guarantee terminal session events are never dropped under frame bursts; make the Kotlin↔C error-kind contract and JNI callback surface explicit and tested. |
| Scope | CP-0: provisioned verification run, Gradle preflight task, CI lint/static analysis with SHA-pinned actions and dependency verification, README correction. CP-1: separate non-dropping terminal event path from conflatable frame notifications in `VncSession`; single-sourced error-kind ordinals with a contract test; callback-name contract check against `native/src/vnc_jni.c`. |
| Explicit exclusions | Prompt secret handling and FLAG_SECURE/clipboard (DV-03); broker stale-answer and SSH retry cap (DV-02); accessibility (DV-07); ViewModel/C refactoring (DV-04); new features. |
| Prerequisites | DV-00 accepted. A provisioned environment or CI runner for CP-0: JDK 17, Linux/WSL2 or `ubuntu-24.04`, SDK `platforms;android-37.1`, NDK `29.0.14206865`, CMake `3.22.1`, `dl.google.com` reachable. |
| Affected modules | `vnc-core`, `native`, root build/CI, `README.md`; `app` untouched. |
| Expected files | `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt`; `vnc-core/src/test/java/...` (new event and error-contract tests); `native/src/vnc_jni.c`; root `build.gradle.kts` or `scripts/` (preflight); `.github/workflows/native.yml`; `gradle/verification-metadata.xml`; `README.md`; `docs/engineering/evidence/DV01-build-results.md`. |
| Technical approach | Route terminal events (`Error`, `Disconnected`, `SecurityChanged`, clipboard/prompt events) through a non-dropping path (buffered channel or replay state) while `FramebufferUpdated` stays conflatable; keep the public `VncEvent` shape. Assert `VncErrorKind` ordinals against `DVNC_ERR_*` in `vnc_jni.c` from a JVM test. Add a Gradle preflight task with actionable messages. Add `lintDebug` to CI, pin actions by commit SHA, add dependency verification metadata. |
| Risks | DV-RISK-001, 008, 010, 011, 012, 014, 024. |
| Automated tests | Unit test: >64 `FramebufferUpdated` events followed by `Error`/`Disconnected` always deliver the terminal event. Error-ordinal contract test that fails if either side changes alone. JNI callback-name check. Full JVM unit suite, `assembleDebug`, `lintDebug`; CI lint job. |
| Manual acceptance tests | Preflight task prints exact missing SDK/NDK/CMake packages on an under-provisioned host. CI lint step fails on a synthetic lint violation. README status/features match `DV00_FEATURE_MATRIX.md`. |
| Performance requirements | Event dispatch stays O(1) per event; the conflated frame path keeps memory bounded under a 10,000-frame burst; first measured frame-dispatch numbers recorded in `DV01-build-results.md`. |
| Documentation requirements | `DV01-build-results.md` with real command output and pass/fail counts; README corrected; risk register statuses updated; follow-up prompt for DV-02. |
| Rollback strategy | One commit per checkpoint; each change independently revertible; `VncEvent` shape unchanged so callers need no migration. |
| Entry criteria | DV-00 accepted; provisioned host or CI available for CP-0. |
| Exit criteria | Definition of done in `prompts/DV01_IMPLEMENTATION_PROMPT.md`: recorded verification run; DV-RISK-001, 008, 010, 012, 014 closed; DV-RISK-024 closed or still explicitly BLOCKED with cause; DV-RISK-011 advanced by the first real suite result. |
| Estimated effort | M — 4 to 6 dev-days (CP-0 2 to 3; CP-1 2 to 3) plus environment provisioning. |
| Dependency relationships | Depends on DV-00; CP-1 depends on the CP-0 green baseline; gates the test evidence of every later phase. |

## DV-02 — Session lifecycle and resource management

**Checkpoints:** CP-2 prompt answer identity and bounded SSH passphrase retries (DV-RISK-025, 022).

| Field | Detail |
|---|---|
| Objective | Eliminate stale prompt answers after a timeout and unbounded SSH key-passphrase retry loops; pin broker semantics with JVM tests. |
| Scope | `PasswordBroker` and `PromptBroker`: clear pending state on timeout, ignore `supply()` with no live waiter, or tag answers with a request id. SSH key-passphrase prompt loop capped at 3 attempts with a clear failure. Unit tests for both. |
| Explicit exclusions | Secret UI handling (DV-03); ViewModel split (DV-04); auto-reconnect and history (DV-09); framebuffer bounds (DV-05). |
| Prerequisites | DV-01 CP-0 green baseline. |
| Affected modules | `session`. |
| Expected files | `session/src/main/java/com/vittix/drishtivnc/session/PasswordBroker.kt`, `PromptBroker.kt`, `SessionViewModel.kt` (SSH retry loop); `session/src/test/java/com/vittix/drishtivnc/session/PasswordBrokerTest.kt`, `PromptBrokerTest.kt`, SSH retry test. |
| Technical approach | Monotonic request ids or timeout clearing in both brokers; retry counter around `openSshTunnel`; no API signature change for callers. |
| Risks | DV-RISK-025, DV-RISK-022. |
| Automated tests | Request → timeout → late supply → next request blocks/returns only a fresh answer (both brokers). SSH passphrase cap test with a fake tunnel. Existing 6 broker tests stay green. |
| Manual acceptance tests | On device: let a password prompt time out, then trigger the next prompt — the stale value must not auto-submit. Wrong SSH passphrase stops after 3 attempts with a clear message. |
| Performance requirements | No new threads; the existing 120 s prompt timeout is unchanged. |
| Documentation requirements | Broker contract noted in KDoc; risk register statuses; run evidence. |
| Rollback strategy | Revert per commit; broker API unchanged. |
| Entry criteria | DV-01 CP-1 merged and green. |
| Exit criteria | DV-RISK-025 and DV-RISK-022 closed with passing tests; full JVM suite green. |
| Estimated effort | S — 1 to 2 dev-days. |
| Dependency relationships | Depends on DV-01; precedes DV-03 (prompt secret handling) and DV-04 (`PromptAnswerStore` extraction). |

## DV-03 — Defensive security and credential management

**Checkpoints:** CP-3 prompt secret handling and screen privacy (DV-RISK-002, 004, 016) → CP-4 downgrade policy, trust vectors, clipboard consent, advisories (DV-RISK-003, 020, 021, 019).

| Field | Detail |
|---|---|
| Objective | Close the P1 secret-in-saved-state leak and screen-capture privacy gaps; make plain-VNC fallback and phone→server clipboard upload explicit; cover trust-decision edge cases with test vectors; add advisory tracking for native dependencies. |
| Scope | CP-3: replace `rememberSaveable` in `PasswordPrompt`/`SecretPrompt` with `remember`, clear state on dismiss/answer, zero `CharArray`s, document Kotlin `String` limits, set `FLAG_SECURE` on the session window. CP-4: one-time confirmation for `PREFER_ENCRYPTED` plain fallback or `ENCRYPTED_ONLY` default; RFC 6125 hostname/chain test vectors; clipboard sync becomes an explicit per-transfer or per-session action; scheduled CVE advisory review and patch-provenance record. |
| Explicit exclusions | Architecture refactor (DV-04); full string-resource extraction beyond touched prompts (DV-07); server-compatibility execution (DV-08); dependency version upgrades beyond advisory process. |
| Prerequisites | DV-02 merged (broker semantics); DV-01 CP-0. |
| Affected modules | `app`, `session`, `vnc-core`, `data`, `native/versions.cmake` (documentation of pins). |
| Expected files | `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`; `app/src/main/java/com/vittix/drishtivnc/MainActivity.kt`; `session/.../SessionViewModel.kt`; `vnc-core/.../Security.kt`; `vnc-core/src/test/.../SecurityTest.kt`; `data/.../ConnectionProfile.kt`; `app/src/androidTest/...` (clipboard, window flags); `native/versions.cmake` provenance note. |
| Technical approach | `remember` instead of `rememberSaveable` with explicit clearing; zero `CharArray` after `broker.supply`; `FLAG_SECURE` while a session is active; explicit clipboard send control; downgrade confirmation dialog or stricter default; parameterised RFC 6125 vector table; quarterly advisory review documented in a checklist. |
| Risks | DV-RISK-002, 003, 004, 016, 019, 020, 021. |
| Automated tests | Compose/unit test that prompt state is cleared and absent from saveable state; `SecurityTest` vectors for IDN, IPv4/IPv6 SAN, wildcards, expired chains and CN fallback; instrumented plain-fallback confirmation test; instrumented clipboard-consent test; window `FLAG_SECURE` assertion. |
| Manual acceptance tests | Rotate the device during a prompt — typed secret is gone. Recents snapshot of the session is blank. With clipboard sync enabled, copying an OTP does not upload it without user action. Connecting to a plain-only server under `PREFER_ENCRYPTED` shows a confirmation. |
| Performance requirements | None; no hot-path change. |
| Documentation requirements | Security section of `README.md` updated; advisory review schedule recorded; risk register statuses. |
| Rollback strategy | One commit per checkpoint; `FLAG_SECURE` and the downgrade default are isolated changes that revert cleanly. |
| Entry criteria | DV-02 merged and green. |
| Exit criteria | DV-RISK-002, 003, 004, 016, 019, 020, 021 closed with tests or a documented recurring procedure. |
| Estimated effort | M — 4 to 6 dev-days. |
| Dependency relationships | Depends on DV-02; DV-07 prompt UI work and DV-09 export build on its secret handling. |

## DV-04 — Architecture and maintainability refactoring

**Checkpoints:** CP-5 pure helper extraction and JVM tests (DV-RISK-007, 011) → CP-6 SessionViewModel split, C file split, Room schema export (DV-RISK-007, 023).

| Field | Detail |
|---|---|
| Objective | Reduce the `SessionViewModel` (976 lines) and `vnc_jni.c` (1,089 lines) hubs without behaviour change; give orchestration JVM test coverage; export the Room schema and cover the migration with a test. |
| Scope | R2: extract `AttemptTracker`, `PromptAnswerStore`, `SshConnectPolicy`, `CertificateTrustCoordinator`. R3: split `SessionViewModel` into focused collaborators (connection runner, session event handler, prompt coordinator, clipboard bridge, session archiver, lifecycle guard). R5: split `vnc_jni.c` into session/callbacks/commands/errors units. R6: enable Room schema export and add a `MigrationTestHelper` test for 1→2. |
| Explicit exclusions | UI/composable changes including R4 `SessionScreen` split (DV-07); rendering/teardown changes (DV-05); new features; wire-protocol changes. |
| Prerequisites | DV-01, DV-02 and DV-03 merged and green. |
| Affected modules | `session`, `native`, `data`, `vnc-core` tests. |
| Expected files | `session/.../SessionViewModel.kt` and new collaborator files; `native/src/vnc_jni.c` → `vnc_session.c/.h`, `vnc_callbacks.c`, `vnc_commands.c`, `vnc_errors.c`, `vnc_jni.c`; `native/CMakeLists.txt`; `data/.../DrishtiDatabase.kt`; `data/schemas/...json`; `data/src/androidTest/.../MigrationTest.kt`. |
| Technical approach | Extract pure helpers first with JVM tests (R2); then staged ViewModel delegation keeping the public `StateFlow` API; split C by responsibility with host tests for pure functions; enable `exportSchema` and add the migration test. No behaviour change. |
| Risks | DV-RISK-007, DV-RISK-011 (new tests), DV-RISK-023. |
| Automated tests | JVM tests for each extracted collaborator; existing 75 JVM and instrumented tests stay green; `MigrationTestHelper` 1→2 test; host C unit checks for classifier/queue. |
| Manual acceptance tests | Password, TLS and SSH connection flows; profile create/edit/delete; rotation, background grace period and disconnect unchanged. |
| Performance requirements | No measurable regression against the DV-01 recorded run; allocations per event unchanged. |
| Documentation requirements | Refactoring notes appended to evidence; risk register statuses; architecture review updated where structure changed. |
| Rollback strategy | Each extraction is a separate commit with an unchanged public API; revert individually. |
| Entry criteria | DV-01–DV-03 merged and green. |
| Exit criteria | DV-RISK-007 and DV-RISK-023 closed; DV-RISK-011 advanced by new JVM tests; all existing tests pass. |
| Estimated effort | L — 8 to 12 dev-days. |
| Dependency relationships | Depends on DV-01–DV-03; DV-05, DV-07 and DV-09 rely on its structure. |

## DV-05 — Rendering and memory optimization

**Checkpoints:** CP-7 framebuffer bounds, teardown order, off-main persistence (DV-RISK-005, 006, 017).

| Field | Detail |
|---|---|
| Objective | Bound framebuffer memory from server-advertised dimensions; remove main-thread thumbnail and persistence work; shorten frame-lock hold time and close the socket before persistence. |
| Scope | Cap desktop width/height and total bytes before native allocation and `Bitmap.createBitmap`, fail closed and close the session on allocation failure; move `makeThumbnailPng` and usage persistence to `Dispatchers.IO` after native close; narrow `frameLock` scope or double-buffer. |
| Explicit exclusions | New encodings and protocol compatibility (DV-08); adaptive quality (DV-09); UI changes (DV-07). |
| Prerequisites | DV-01 event contract; DV-04 `SessionArchiver`/event-handler structure. |
| Affected modules | `vnc-core`, `native`, `session`. |
| Expected files | `vnc-core/.../VncSession.kt`; `native/src/` resized-size guards; `session/.../SessionArchiver.kt`; `app/src/androidTest/.../PerfInstrumentedTest.kt`; `scripts/perf-summary.py`. |
| Technical approach | Configurable maximum pixels/bytes rejected with a clear error; allocation failure closes the session; close socket first, then thumbnail/persist on IO; double buffer or copy only dirty regions under lock. |
| Risks | DV-RISK-005, 006, 017. |
| Automated tests | Unit test: oversized resize is rejected and closes the session; archiver test asserts close precedes persistence and runs off Main; perf scenario run on emulator/device with large dirty rects and each quality preset. |
| Manual acceptance tests | Connect to an oversized/hostile server — clear error, no OOM. Rapid rotate/resize. Disconnect during heavy framebuffer updates — no ANR. |
| Performance requirements | No thumbnail or database work on Main (asserted by test); first-frame, frame-pacing and jank numbers recorded with `PerfInstrumentedTest` against the DV-00 scenarios; gates are set from that first measured baseline. |
| Documentation requirements | Performance results in DV-05 evidence; risk register statuses. |
| Rollback strategy | Revert per commit; size limits are configuration constants. |
| Entry criteria | DV-01 and DV-04 merged and green. |
| Exit criteria | DV-RISK-005, 006, 017 closed with tests and recorded performance numbers. |
| Estimated effort | M — 3 to 5 dev-days. |
| Dependency relationships | Depends on DV-01 and DV-04; precedes DV-06 input dispatch and DV-09 adaptive quality. |

## DV-06 — Touch, mouse and keyboard improvements

**Checkpoints:** CP-8 hardware keyboard, mouse wheel/hover/middle click, immersive mode (DV-RISK-018).

| Field | Detail |
|---|---|
| Objective | Support external hardware keyboards and mice fully and add an immersive fullscreen toggle. |
| Scope | `onKeyDown` forwarding with modifier state; `onGenericMotionEvent` for hover, wheel and right/middle click; immersive mode via `WindowInsetsController`; tests for dispatch and mapping. |
| Explicit exclusions | Touchpad gesture redesign; accessibility semantics and strings (DV-07); physical-device qualification (DV-10). |
| Prerequisites | DV-05 merged (input dispatch path stable). |
| Affected modules | `app`. |
| Expected files | `app/.../ui/RemoteSurfaceView.kt`; `app/.../ui/SessionScreen.kt`; `app/.../input/KeySyms.kt` (mapping helpers); `app/src/androidTest/.../InputInstrumentedTest.kt`. |
| Technical approach | Forward hardware key events with meta state; map generic motion axes to scroll; handle button state for right/middle click; add immersive toggle; touch path unchanged. |
| Risks | DV-RISK-018. |
| Automated tests | Instrumented tests for key/motion dispatch; unit tests for mapping helpers; existing gesture tests stay green. |
| Manual acceptance tests | USB/Bluetooth keyboard and mouse on phone and tablet: Esc/Tab/Ctrl combos, wheel scroll, right/middle click, immersive toggle. |
| Performance requirements | No per-event allocation regression; frame delivery unchanged. |
| Documentation requirements | Input section of `DV00_INPUT_REVIEW.md` follow-up recorded; feature matrix and risk statuses updated. |
| Rollback strategy | Revert per commit; handlers are isolated in `RemoteSurfaceView`. |
| Entry criteria | DV-05 merged and green. |
| Exit criteria | DV-RISK-018 closed with tests; hardware behaviour confirmed in DV-10. |
| Estimated effort | M — 3 to 5 dev-days. |
| Dependency relationships | Depends on DV-05; DV-07 builds on the new control surface; DV-10 validates on hardware. |

## DV-07 — Material 3 UI/UX modernization

**Checkpoints:** CP-9 accessible session controls and string resources (DV-RISK-009) → CP-10 SessionScreen decomposition and adaptive layouts (DV-RISK-009).

| Field | Detail |
|---|---|
| Objective | Bring session UI to Material 3 accessibility expectations (≥48 dp targets, roles, labels, live regions, string resources) and adapt layout to landscape, tablet and foldable sizes with decomposed composables. |
| Scope | CP-9: shared ≥48 dp touch-target component with `Role.Button` and `contentDescription`; 11 sp labels raised to readable size; session strings into `res/values/strings.xml`; error live region; theme tokens instead of hardcoded colours. CP-10: R4 `SessionScreen` composable split and responsive layouts. |
| CP-9 status | Host qualified 2026-12-22 (`evidence/DV07-CP9-verification.md`; `DV07_CP9_IMPLEMENTATION_REPORT.md`, `DV07_CP9_EXIT_REVIEW.md`): 342/342 JVM tests (app 74), lint 0/9/2, APKs signed and 16 KB aligned; device acceptance pending. |
| CP-10 status | Host qualified 2026-12-22 (`evidence/DV07-CP10-verification.md`; `DV07_CP10_ENTRY_REVIEW.md`, `DV07_CP10_DESIGN_SYSTEM.md`, `DV07_CP10_ADAPTIVE_LAYOUTS.md`, `DV07_CP10_COMPONENT_ARCHITECTURE.md`, `DV07_CP10_SCREEN_SPECIFICATIONS.md`, `DV07_CP10_ACCESSIBILITY_MATRIX.md`, `DV07_CP10_TEST_MATRIX.md`, `DV07_CP10_DEVICE_ACCEPTANCE.md`, `DV07_CP10_EXIT_REVIEW.md`, mockups `docs/design/dv07-cp10/mockups-v2.1.html`, V2.1-R2 browser validation 225/225; `V2_1_R2_ACCEPTANCE_REPORT.md`, `ANDROID_DESIGN_SYSTEM.md`, `ANDROID_COMPONENT_MAPPING.md`): 355/355 JVM tests (app 87), lint 0/9/2, APKs signed and 16 KB aligned; full Android adoption and two-pane expanded layout planned in CP-17 (`prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md`); manual aesthetic approval and device acceptance pending. |
| Explicit exclusions | New features; input handling (DV-06); protocol; prompt secret behaviour (DV-03). |
| Prerequisites | DV-03, DV-04 and DV-06 merged. |
| Affected modules | `app`. |
| Expected files | `app/.../ui/SessionScreen.kt`; new composables under `app/.../ui/`; `app/src/main/res/values/strings.xml`; Compose UI/semantics tests in `app/src/androidTest/`. |
| Technical approach | Shared accessible control component; extract composables and strings; replace hardcoded colours with theme tokens; responsive layout for landscape/tablet/foldable. |
| Risks | DV-RISK-009. |
| Automated tests | Compose semantics tests asserting `Role.Button`, `contentDescription` and ≥48 dp touch size for toolbar and extra-key controls; existing `ConnectionFlowUiTest` stays green; token contrast check. |
| Manual acceptance tests | TalkBack walkthrough; 200% font scale; landscape, tablet and foldable layouts; contrast spot check. |
| Performance requirements | No additional recomposition; startup and session frame metrics unchanged from the DV-05 baseline. |
| Documentation requirements | UI audit follow-up, string-resource ownership, risk register statuses. |
| Rollback strategy | Each decomposition or restyle is a separate commit; revert restores the previous UI. |
| Entry criteria | DV-03, DV-04 and DV-06 merged and green. |
| Exit criteria | DV-RISK-009 closed with tests and accessibility evidence; `SessionScreen` decomposition complete. |
| Estimated effort | L — 6 to 9 dev-days. |
| Dependency relationships | Depends on DV-03, DV-04 and DV-06; DV-10 runs device accessibility qualification. |

## DV-08 — VNC protocol and server compatibility

**Checkpoints:** CP-11 real-server compatibility matrix execution.

| Field | Detail |
|---|---|
| Objective | Replace EXPECTED/UNKNOWN classifications in `inventory/compatibility.csv` with measured results against real VNC servers, and fix or document every incompatibility. |
| Scope | Run `scripts/start-vnc-servers.sh`, `scripts/start-ssh-servers.sh`, `scripts/smoke-test.sh`, the native smoke program and instrumented Security/SSH/VncSession tests in CI against TigerVNC, x11vnc, RealVNC, TightVNC, UltraVNC, LibVNCServer/QEMU and macOS ARD where available; record negotiated security and encodings per server; add regression tests and fixes for failures. |
| Explicit exclusions | Advanced connection features (DV-09); dependency upgrades (handled by the DV-03 advisory process). |
| Prerequisites | DV-01 CP-0 CI runner; DV-03 transport policy merged. |
| Affected modules | `native`, `vnc-core`, `app` androidTest, `scripts`, compatibility inventory. |
| Expected files | `scripts/start-vnc-servers.sh`, `scripts/start-ssh-servers.sh`, `scripts/smoke-test.sh`, `native/smoke/vnc_smoke.c`, `app/src/androidTest/...`, `docs/engineering/inventory/compatibility.csv`, new DV-08 compatibility results document. |
| Technical approach | Containerised server fixtures in CI; one matrix job per server; capture server logs and app results; turn outcomes into automated tests; fix code where compatibility fails. |
| Risks | No new risk ID; addresses the gaps listed in `DV00_SERVER_COMPATIBILITY.md`; reuses the DV-RISK-021 transport tests. |
| Automated tests | Host native smoke run; SSH instrumented cases against fixtures; per-server connect/clipboard/resize tests; compatibility matrix CI job. |
| Manual acceptance tests | Connect from a device to at least TigerVNC, x11vnc and RealVNC; verify resize, clipboard, encodings and key input. |
| Performance requirements | Record frame throughput and latency per encoding (Tight, ZRLE, raw) against the DV-00 scenario. |
| Documentation requirements | Compatibility inventory rows move to VERIFIED with server versions; DV-08 results recorded. |
| Rollback strategy | Fixture and test additions are additive; protocol fixes revert per commit. |
| Entry criteria | DV-01 CI green; DV-03 merged. |
| Exit criteria | Every compatibility row measured or explicitly marked UNSUPPORTED with reason; regressions covered by tests. |
| Estimated effort | M to L — 5 to 8 dev-days plus fixture provisioning. |
| Dependency relationships | Depends on DV-01 and DV-03; runs in parallel with DV-04–DV-07; informs DV-09. |

## DV-09 — Advanced connection and remote desktop features

**Checkpoints:** CP-12 bounded auto-reconnect, manual retry, connection history (DV-RISK-015) → CP-13 profile import/export and adaptive quality controls.

| Field | Detail |
|---|---|
| Objective | Add bounded auto-reconnect with backoff, manual retry, connection history, secret-free profile import/export, and measured adaptive quality/bandwidth controls. |
| Scope | CP-12: capped exponential backoff with visible countdown and cancel; manual Retry from error state; history list (Room). CP-13: JSON profile export/import that excludes secret references; multi-session evaluation; adaptive quality/frame-rate behind a default-off flag. |
| Explicit exclusions | Protocol compatibility (DV-08); physical endurance measurement (DV-10); cloud relay. |
| Prerequisites | DV-03 (secret handling), DV-04 and DV-05 merged. |
| Affected modules | `session`, `data`, `app`, `vnc-core`. |
| Expected files | `session/.../SessionViewModel.kt` or its DV-04 collaborators; `data/.../ProfileRepository.kt`; `app/.../ui/ConnectionListScreen.kt`; new backoff policy, history entity, export/import code; tests. |
| Technical approach | Backoff policy as a pure class with JVM tests; history persisted in Room; export serialises profile fields only, never secret refs or values; adaptive thresholds derived from DV-05/DV-08 measurements. |
| Risks | DV-RISK-015. |
| Automated tests | Unit tests for backoff policy, history storage and export/import round-trip (asserting no secret refs); instrumented reconnect after network drop; existing tests stay green. |
| Manual acceptance tests | Background >30 s, airplane-mode toggle, server restart; import a profile on a clean install; multi-session smoke. |
| Performance requirements | Reconnect delay bounded by policy; adaptive controls framed by recorded DV-05/DV-08 metrics; no regression when disabled. |
| Documentation requirements | Feature matrix, README, risk register statuses. |
| Rollback strategy | Feature flags default off; revert per commit. |
| Entry criteria | DV-03, DV-04 and DV-05 merged and green. |
| Exit criteria | DV-RISK-015 closed; export excludes secrets proven by test; adaptive controls documented and gated. |
| Estimated effort | L — 8 to 12 dev-days. |
| Dependency relationships | Depends on DV-03, DV-04 and DV-05; precedes DV-10. |

## DV-10 — Physical hardware and endurance qualification

**Checkpoints:** CP-14 physical device, accessibility and endurance qualification.

| Field | Detail |
|---|---|
| Objective | Qualify the release candidate on physical hardware for performance, battery, thermal endurance, accessibility and input. |
| Scope | Device matrix (phones, tablets, foldables; supported Android versions; 16 KB page-size devices; hardware keyboard/mouse); DV-00 performance scenarios; 30-minute soak; TalkBack and large font; `scripts/check-16kb.sh`. |
| Explicit exclusions | Feature development; defects found return to their owning phase. |
| Prerequisites | DV-06, DV-07, DV-08 and DV-09 complete; device lab access. |
| Affected modules | None directly; evidence, `scripts/perf-summary.py`, `scripts/run-emulator-tests.sh`, `scripts/check-16kb.sh`. |
| Expected files | `docs/engineering/DV10_DEVICE_QUALIFICATION.md` and evidence logs; fixes in owning modules. |
| Technical approach | Run the instrumented suite on each device; record first-frame, frame pacing, CPU, memory, battery and thermal figures over the soak; run the 16 KB check on packaged libraries. |
| Risks | No new risk ID; validates DV-RISK-006, 009, 017, 018. |
| Automated tests | Instrumented suite on devices; emulator performance scenarios; 16 KB alignment check; scripted soak. |
| Manual acceptance tests | TalkBack, 200% font, landscape/foldable, USB and Bluetooth keyboard/mouse, biometric prompt, rotation during session. |
| Performance requirements | Gates set from the DV-05/DV-08 measured baseline: no ANR, no OOM, no thermal shutdown over a 30-minute soak, 16 KB alignment, and no regression against baseline. |
| Documentation requirements | DV-10 qualification report; README device notes. |
| Rollback strategy | Not applicable (verification phase); a failing device blocks DV-11. |
| Entry criteria | DV-06–DV-09 merged and green. |
| Exit criteria | Every matrix device passes or has an approved documented exception. |
| Estimated effort | M — 5 to 8 dev-days plus soak time. |
| Dependency relationships | Depends on DV-06, DV-07, DV-08 and DV-09; gates DV-11. |

## DV-11 — Release engineering and distribution

**Checkpoints:** CP-15 release pipeline, signing and versioning (DV-RISK-013) → CP-16 release hardening and distribution readiness (DV-RISK-013).

| Field | Detail |
|---|---|
| Objective | Produce signed, reproducible, distributable release artefacts with versioning policy, changelog and release-gate automation. |
| Scope | Signing configuration from protected secrets; release workflow for APK/AAB; `CHANGELOG.md`, tags and version-bump policy; R8/minify and ProGuard verification; 16 KB alignment in CI; release checklist and store metadata readiness. |
| Explicit exclusions | Store submission decisions (need owner approval); marketing material. |
| Prerequisites | DV-01 CI; DV-10 qualification; P1 and P2 risks closed or formally accepted by the owner. |
| Affected modules | `app` build and ProGuard rules, `.github/workflows/`, release documentation. |
| Expected files | `app/build.gradle.kts`; `app/proguard-rules.pro`; `.github/workflows/release.yml`; `CHANGELOG.md`; `docs/engineering/DV11_RELEASE_CHECKLIST.md`. |
| Technical approach | Signing via protected CI secrets; `versionCode` derived from tag; minified release with tested rules; full test/lint gates; checksums and dependency list in the release. |
| Risks | DV-RISK-013. |
| Automated tests | Release workflow dry-run produces an artefact; `apksigner verify` passes; `check-16kb.sh` on packaged `.so` files; lint and unit gates. |
| Manual acceptance tests | Install the signed artefact on a clean device; upgrade over a previous version preserving profiles and secrets; release performance compared with debug on the DV-00 scenarios. |
| Performance requirements | Minified release no worse than the previous release on recorded scenarios; startup and frame metrics recorded. |
| Documentation requirements | `CHANGELOG.md`, release notes, version policy, install and rollback notes. |
| Rollback strategy | Tags immutable; previous signed artefact remains available; hotfix by patch version; signing keys never rotated without a migration plan. |
| Entry criteria | DV-10 exit met; signing secrets provided by the owner; verification pipeline green. |
| Exit criteria | Signed artefact reproducible in CI; checklist complete; DV-RISK-013 closed. |
| Estimated effort | M — 3 to 5 dev-days. |
| Dependency relationships | Depends on DV-01, DV-03 and DV-10. |

## Risk-to-phase map

All 25 register risks are assigned to exactly one primary phase; DV-RISK-011 also lists test work in DV-04.

| Phase | Risks |
|---|---|
| DV-01 | DV-RISK-001, DV-RISK-008, DV-RISK-010, DV-RISK-011, DV-RISK-012, DV-RISK-014, DV-RISK-024 |
| DV-02 | DV-RISK-022, DV-RISK-025 |
| DV-03 | DV-RISK-002, DV-RISK-003, DV-RISK-004, DV-RISK-016, DV-RISK-019, DV-RISK-020, DV-RISK-021 |
| DV-04 | DV-RISK-007, DV-RISK-023 |
| DV-05 | DV-RISK-005, DV-RISK-006, DV-RISK-017 |
| DV-06 | DV-RISK-018 |
| DV-07 | DV-RISK-009 |
| DV-08 | — |
| DV-09 | DV-RISK-015 |
| DV-10 | — |
| DV-11 | DV-RISK-013 |

## Programme exit criteria

1. Every checkpoint exit criterion met and recorded in `docs/engineering/evidence/`.
2. All P1 risks closed; P2 risks closed or accepted by the owner with a written decision; P3 tracked.
3. Release candidate passes the DV-10 qualification and the DV-11 release gates.
4. No open UNVERIFIED item remains in any phase hand-off.
