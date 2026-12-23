# Drishti VNC — DV-00 Engineering Baseline

This directory holds the DV-00 engineering audit of Drishti VNC at HEAD `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2` (branch `main`, 2026-12-16, clean working tree).

**What DV-00 did:** reviewed the repository, build configuration, CI, every first-party source file, and the Android/native toolchain; ran every verification command the host allowed; wrote this baseline documentation.
**What DV-00 did not do:** change any production code, build file, test or CI workflow; install tools; or claim a runtime result it could not observe.

> **Verification status on this host:** Gradle project configuration is **BLOCKED** (Android SDK `platforms;android-37.1`, NDK `29.0.14206865`, CMake `3.22.1` missing; `dl.google.com` unreachable; WSL2 not installed). No build, unit test, lint or device test ran during DV-00. Everything not run is labelled **BLOCKED**, **UNVERIFIED** or **NOT RUN** — see `evidence/build-results.md`.

## Evidence classification

| Class | Meaning |
|---|---|
| **CONFIRMED** / VERIFIED (static) | Directly observed in source or tool output, quoted with file and line |
| **OBSERVED** | Directly observed at runtime/tool level during DV-00 (environment, git) |
| **INFERRED** / PARTIALLY VERIFIED | Follows from static evidence plus reasoning; not exercised |
| **REQUIRES RUNTIME VERIFICATION** | Needs an emulator/device to settle |
| **BLOCKED** | Could not be executed because the environment lacks a prerequisite |
| **UNVERIFIED** / NOT RUN | Not checked in this audit |

## Document map

| Document | Scope |
|---|---|
| [DV00_EXECUTIVE_SUMMARY.md](DV00_EXECUTIVE_SUMMARY.md) | One-page assessment, health scorecard, top risks |
| [DV00_REPOSITORY_BASELINE.md](DV00_REPOSITORY_BASELINE.md) | Repository, modules, source inventory, docs, CI, release |
| [DV00_ENVIRONMENT_REPORT.md](DV00_ENVIRONMENT_REPORT.md) | Host/toolchain facts, requirements, compatibility matrix |
| [DV00_BUILD_VERIFICATION.md](DV00_BUILD_VERIFICATION.md) | Every build/test/lint attempt and its result |
| [DV00_ARCHITECTURE_REVIEW.md](DV00_ARCHITECTURE_REVIEW.md) | Module boundaries, data flow, layering, dependency direction |
| [DV00_SESSION_RELIABILITY.md](DV00_SESSION_RELIABILITY.md) | Connection lifecycle, scenarios, events, state transition table |
| [DV00_NATIVE_JNI_REVIEW.md](DV00_NATIVE_JNI_REVIEW.md) | C/JNI bridge, threads, memory, callbacks, error codes |
| [DV00_SECURITY_REVIEW.md](DV00_SECURITY_REVIEW.md) | Trust model, credentials, clipboard, TLS, SSH, logging |
| [DV00_PERFORMANCE_BASELINE.md](DV00_PERFORMANCE_BASELINE.md) | Pixel path, copies, invalidation, frame pacing, bottlenecks |
| [DV00_INPUT_REVIEW.md](DV00_INPUT_REVIEW.md) | Touch, touchpad, mouse, keyboard, modifiers, gestures |
| [DV00_UI_UX_AUDIT.md](DV00_UI_UX_AUDIT.md) | Screens, states, accessibility, layout, edge cases |
| [DV00_FEATURE_MATRIX.md](DV00_FEATURE_MATRIX.md) | Implemented / partial / absent features with evidence |
| [DV00_SERVER_COMPATIBILITY.md](DV00_SERVER_COMPATIBILITY.md) | RFB security/encoding support and per-server status |
| [DV00_TEST_COVERAGE.md](DV00_TEST_COVERAGE.md) | Test inventory, coverage map, gaps, CI test jobs |
| [DV00_REFACTORING_PLAN.md](DV00_REFACTORING_PLAN.md) | Large-file review and staged refactoring plan |
| [DV00_RISK_REGISTER.md](DV00_RISK_REGISTER.md) | Centralised DV-RISK-001 … DV-RISK-025 register |
| [DV00_DEVELOPMENT_ROADMAP.md](DV00_DEVELOPMENT_ROADMAP.md) | Dependency-aware implementation roadmap and checkpoints |
| [DV00_EXIT_REVIEW.md](DV00_EXIT_REVIEW.md) | DV-00 exit checklist (sections A–O) |
| [prompts/DV01_IMPLEMENTATION_PROMPT.md](prompts/DV01_IMPLEMENTATION_PROMPT.md) | Self-contained prompt for DV-01 (CP-0 / CP-1) |
| [DV01_R2_ENVIRONMENT_REPORT.md](DV01_R2_ENVIRONMENT_REPORT.md) | DV-01-R2 Linux/WSL2 environment qualification |
| [DV01_R2_BUILD_QUALIFICATION.md](DV01_R2_BUILD_QUALIFICATION.md) | DV-01-R2 build/test/lint/APK qualification matrix |
| [DV01_R2_IMPLEMENTATION_REPORT.md](DV01_R2_IMPLEMENTATION_REPORT.md) | DV-01-R2 code, test and documentation changes |
| [DV01_R2_EVENT_REVIEW.md](DV01_R2_EVENT_REVIEW.md) | DV-01-R2 session event delivery review (bounded, ordered, terminal-safe queue) |
| [DV01_R2_EXIT_REVIEW.md](DV01_R2_EXIT_REVIEW.md) | DV-01-R2 checkpoint decision and manual smoke checklist |
| [DV01_R3_FINAL_VERIFICATION.md](DV01_R3_FINAL_VERIFICATION.md) | DV-01-R3 final evidence verification, APK/device results and local checkpoint commit |
| [prompts/DV02_IMPLEMENTATION_PROMPT.md](prompts/DV02_IMPLEMENTATION_PROMPT.md) | Self-contained prompt for the next checkpoint (DV-02 / CP-2) |
| [DV02_IMPLEMENTATION_REPORT.md](DV02_IMPLEMENTATION_REPORT.md) | DV-02 CP-2 prompt identity and SSH passphrase policy implementation |
| [DV02_EXIT_REVIEW.md](DV02_EXIT_REVIEW.md) | DV-02 CP-2 checkpoint decision and manual on-device checklist |
| [DV02_FINAL_VERIFICATION.md](DV02_FINAL_VERIFICATION.md) | DV-02 final host verification via `scripts/verify-host.sh` and local checkpoint commit |
| [prompts/DV03_IMPLEMENTATION_PROMPT.md](prompts/DV03_IMPLEMENTATION_PROMPT.md) | Self-contained prompt for the next checkpoint (DV-03 / CP-3, CP-4) |
| [DV03_CP4_EXIT_REVIEW.md](DV03_CP4_EXIT_REVIEW.md) | DV-03 CP-4 checkpoint decision and pending device checks |
| [prompts/DV04_IMPLEMENTATION_PROMPT.md](prompts/DV04_IMPLEMENTATION_PROMPT.md) | Self-contained prompt for DV-04 / CP-5, CP-6 |
| [DV04_CP5_BASELINE_REVIEW.md](DV04_CP5_BASELINE_REVIEW.md) | DV-04 CP-5 baseline, APK size attribution, CP-4 coverage reconciliation |
| [DV04_CP5_APK_SIZE_ANALYSIS.md](DV04_CP5_APK_SIZE_ANALYSIS.md) | CP-3 → CP-4 APK size delta attribution (ZIP padding vs content) |
| [DV04_CP5_ARCHITECTURE_BEFORE_AFTER.md](DV04_CP5_ARCHITECTURE_BEFORE_AFTER.md) | CP-5 before/after architecture, extracted helpers, metrics |
| [DV04_CP5_OWNERSHIP_MATRIX.md](DV04_CP5_OWNERSHIP_MATRIX.md) | State, resource and concurrency ownership matrix |
| [DV04_CP5_TEST_MATRIX.md](DV04_CP5_TEST_MATRIX.md) | New JVM tests and preserved coverage |
| [DV04_CP5_IMPLEMENTATION_REPORT.md](DV04_CP5_IMPLEMENTATION_REPORT.md) | DV-04 CP-5 implementation summary |
| [DV04_CP5_EXIT_REVIEW.md](DV04_CP5_EXIT_REVIEW.md) | DV-04 CP-5 checkpoint decision and pending device checks |
| [DV04_CP6_IMPLEMENTATION_REPORT.md](DV04_CP6_IMPLEMENTATION_REPORT.md) | DV-04 CP-6 implementation: collaborators, JNI split, Room schema export/migration test |
| [DV04_CP6_EXIT_REVIEW.md](DV04_CP6_EXIT_REVIEW.md) | DV-04 CP-6 checkpoint decision and pending device checks |
| [DV04_CP6_R1_EXIT_REVIEW.md](DV04_CP6_R1_EXIT_REVIEW.md) | DV-04 CP-6-R1 corrective pass: comment-aware scanner, Room-open migration tests, SessionViewModel orchestration tests, verification lock |
| [DV05_CP7_IMPLEMENTATION_REPORT.md](DV05_CP7_IMPLEMENTATION_REPORT.md) | DV-05 CP-7 implementation: framebuffer limits, allocation safety, teardown order |
| [DV05_CP7_FRAMEBUFFER_LIMITS.md](DV05_CP7_FRAMEBUFFER_LIMITS.md) | Framebuffer limit policy and parity contract |
| [DV05_CP7_MEMORY_BUDGET.md](DV05_CP7_MEMORY_BUDGET.md) | Theoretical memory budgets and allocation ordering |
| [DV05_CP7_FRAME_SYNCHRONIZATION.md](DV05_CP7_FRAME_SYNCHRONIZATION.md) | frameLock scope and rendering synchronization |
| [DV05_CP7_TEARDOWN_ORDER.md](DV05_CP7_TEARDOWN_ORDER.md) | Resource ownership table and approved teardown sequence |
| [DV05_CP7_PERFORMANCE_REPORT.md](DV05_CP7_PERFORMANCE_REPORT.md) | Host evidence, budgets and pending device scenarios |
| [DV05_CP7_TEST_MATRIX.md](DV05_CP7_TEST_MATRIX.md) | CP7-F/R/T scenario to test mapping |
| [DV05_CP7_DEVICE_ACCEPTANCE.md](DV05_CP7_DEVICE_ACCEPTANCE.md) | Pending device/emulator acceptance procedure |
| [DV05_CP7_EXIT_REVIEW.md](DV05_CP7_EXIT_REVIEW.md) | DV-05 CP-7 checkpoint decision |
| `evidence/DV04-CP5-*.md` | CP-5 build, test, lint and APK verification evidence |
| `evidence/DV05-CP7-build-results.md` | CP-7 fresh host verification reconciliation and results |
| `evidence/DV05-CP7-jvm-tests.md` | CP-7 JVM totals and 10 sequential concurrency runs |
| `evidence/DV05-CP7-native-tests.md` | CP-7 native C suite results and coverage |
| `evidence/DV05-CP7-lint-results.md` | CP-7 Android lint totals |
| `evidence/DV05-CP7-apk-verification.md` | CP-7 APK sizes, hashes, signatures and alignment |
| `evidence/DV05-CP7-performance.md` | CP-7 host evidence; device measurements pending |
| [DV06_CP8_IMPLEMENTATION_REPORT.md](DV06_CP8_IMPLEMENTATION_REPORT.md) | DV-06 CP-8 implementation: hardware keyboard, external mouse, immersive mode |
| [DV06_CP8_TEST_MATRIX.md](DV06_CP8_TEST_MATRIX.md) | CP-8 JVM and instrumented test mapping |
| [DV06_CP8_DEVICE_ACCEPTANCE.md](DV06_CP8_DEVICE_ACCEPTANCE.md) | Pending device/hardware acceptance procedure |
| [DV06_CP8_EXIT_REVIEW.md](DV06_CP8_EXIT_REVIEW.md) | DV-06 CP-8 checkpoint decision |
| `evidence/DV06-CP8-build-results.md` | CP-8 fresh host verification results |
| `evidence/DV06-CP8-jvm-tests.md` | CP-8 JVM totals and focused repeated runs |
| `evidence/DV06-CP8-native-tests.md` | CP-8 native C suite results |
| `evidence/DV06-CP8-lint-results.md` | CP-8 Android lint totals |
| `evidence/DV06-CP8-apk-verification.md` | CP-8 APK sizes, hashes, signatures and alignment |
| [DV07_CP9_IMPLEMENTATION_REPORT.md](DV07_CP9_IMPLEMENTATION_REPORT.md) | DV-07 CP-9 implementation: accessible session controls, typography, string resources, tokens |
| [DV07_CP9_TEST_MATRIX.md](DV07_CP9_TEST_MATRIX.md) | CP-9 JVM and instrumented test mapping |
| [DV07_CP9_EXIT_REVIEW.md](DV07_CP9_EXIT_REVIEW.md) | DV-07 CP-9 checkpoint decision |
| `evidence/DV07-CP9-verification.md` | CP-9 fresh host verification results |
| `evidence/DV07-CP9-verify-host.log` | Raw `verify-host.sh --fresh` log |
| [DV07_CP10_IMPLEMENTATION_REPORT.md](DV07_CP10_IMPLEMENTATION_REPORT.md) | DV-07 CP-10 implementation: tokens, theme, adaptive layout, SessionScreen split |
| [DV07_CP10_ENTRY_REVIEW.md](DV07_CP10_ENTRY_REVIEW.md) | CP-10 entry gate and baseline review |
| [DV07_CP10_DESIGN_SYSTEM.md](DV07_CP10_DESIGN_SYSTEM.md) | CP-10 Android token/typography/theme summary |
| [DV07_CP10_ADAPTIVE_LAYOUTS.md](DV07_CP10_ADAPTIVE_LAYOUTS.md) | Window width classes and content caps |
| [DV07_CP10_COMPONENT_ARCHITECTURE.md](DV07_CP10_COMPONENT_ARCHITECTURE.md) | Session UI file split and component ownership |
| [DV07_CP10_SCREEN_SPECIFICATIONS.md](DV07_CP10_SCREEN_SPECIFICATIONS.md) | Screen and state specifications |
| [DV07_CP10_ACCESSIBILITY_MATRIX.md](DV07_CP10_ACCESSIBILITY_MATRIX.md) | Accessibility requirements and status |
| [DV07_CP10_TEST_MATRIX.md](DV07_CP10_TEST_MATRIX.md) | CP-10 JVM/instrumented test mapping |
| [DV07_CP10_DEVICE_ACCEPTANCE.md](DV07_CP10_DEVICE_ACCEPTANCE.md) | Pending device acceptance checklist (DV-10) |
| [DV07_CP10_EXIT_REVIEW.md](DV07_CP10_EXIT_REVIEW.md) | DV-07 CP-10 checkpoint decision |
| `evidence/DV07-CP10-verification.md` | CP-10 fresh host verification results |
| [DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md](prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md) | Next phase prompt: CP-17 Android adoption of V2.1-R2 design (subphases A–I) |
| [DV07_CP17A_IMPLEMENTATION_REPORT.md](DV07_CP17A_IMPLEMENTATION_REPORT.md) | CP-17-A design system implementation report |
| [DV07_CP17B_IMPLEMENTATION_REPORT.md](DV07_CP17B_IMPLEMENTATION_REPORT.md) | CP-17-B connection dashboard implementation report |
| [DV07_CP17_COMPONENT_INVENTORY.md](DV07_CP17_COMPONENT_INVENTORY.md) | CP-17 before/after component inventory |
| [DV07_CP17_DEVICE_ACCEPTANCE.md](DV07_CP17_DEVICE_ACCEPTANCE.md) | CP-17 pending device acceptance checklist |
| `evidence/DV07-CP17-host-verification.md` | CP-17 A/B fresh host verification evidence |
| `docs/design/dv07-cp10/CP17_DESIGN_ADOPTION_MATRIX.md` | CP-17 design adoption matrix and remaining gaps |
| [DV07_CP17_C_FUNCTIONALITY_MATRIX.md](DV07_CP17_C_FUNCTIONALITY_MATRIX.md) | CP-17C profile editor before/after functionality matrix |
| [DV07_CP17_C_IMPLEMENTATION_REPORT.md](DV07_CP17_C_IMPLEMENTATION_REPORT.md) | CP-17C profile editor modernization implementation report |
| [DV07_CP17_C_SECURITY_REVIEW.md](DV07_CP17_C_SECURITY_REVIEW.md) | CP-17C profile editor security and credential review |
| [DV07_CP17_C_VISUAL_REVIEW.md](DV07_CP17_C_VISUAL_REVIEW.md) | CP-17C visual review, evidence limitations and manual checklist |
| [DV07_CP17_C_EXIT_REVIEW.md](DV07_CP17_C_EXIT_REVIEW.md) | CP-17C exit decision and evidence |
| `evidence/DV07-CP17C-emulator-qualification.md` | CP-17C emulator instrumentation evidence |
| `reports/Drishti-CP17-C-Visual-Review.zip` | CP-17C review package (reports, matrix, checklist, evidence); SHA-256 `249e4e4f1bcf93cb9b8cbf274bc38bff9ed4e625410dc1ae09b85100e8631f7d` |
| `docs/design/dv07-cp10/V2_1_R2_ACCEPTANCE_REPORT.md` | V2.1-R2 browser validation acceptance (225/225) and evidence provenance |
| `docs/design/dv07-cp10/ANDROID_DESIGN_SYSTEM.md` | Android design system derived from the validated prototype |
| `docs/design/dv07-cp10/ANDROID_COMPONENT_MAPPING.md` | Prototype → Compose component mapping and prototype-only features |

## Supporting data

| Path | Contents |
|---|---|
| `inventory/modules.csv` | Module purpose, interfaces, dependencies, LOC |
| `inventory/dependencies.csv` | Direct Gradle + native dependencies, versions, pinning, licences |
| `inventory/features.csv` | Feature matrix with status and verification class |
| `inventory/tests.csv` | Every test file, case count, area, execution status |
| `inventory/risks.csv` | Machine-readable copy of the risk register |
| `inventory/compatibility.csv` | Server/VNC compatibility classifications |
| `evidence/environment.md` | Host facts and compatibility matrix |
| `evidence/build-results.md` | Build attempt log with verbatim key output |
| `evidence/test-results.md` | Test discovery and execution status |
| `evidence/lint-results.md` | Automated lint status + manual static sweep |
| `evidence/verification-commands.md` | Ordered list of every command run |
| `evidence/DV01-R2-environment.md` | DV-01-R2 host, toolchain and preflight evidence |
| `evidence/DV01-R2-native-build.md` | DV-01-R2 3-ABI native superbuild evidence |
| `evidence/DV01-R2-build-results.md` | DV-01-R2 command results table |
| `evidence/DV01-R2-test-results.md` | DV-01-R2 per-module test totals and 20× focused repeat |
| `evidence/DV01-R2-lint-results.md` | DV-01-R2 lint totals, findings, failure-propagation check, CI consistency |
| `evidence/DV01-R2-apk-verification.md` | DV-01-R2 debug APK metadata, libs, alignment, signature, SHA-256 |
| `DV03_CP3_IMPLEMENTATION_REPORT.md` | DV-03 CP-3 implementation summary and file inventory |
| `DV03_CP3_SECRET_LIFETIME.md` | DV-03 CP-3 secret buffer ownership and cleanup model |
| `DV03_CP3_SCREEN_PRIVACY_POLICY.md` | DV-03 CP-3 FLAG_SECURE policy and ownership registry |
| `DV03_CP3_TEST_MATRIX.md` | DV-03 CP-3 new JVM/instrumentation test matrix |
| `DV03_CP3_DEVICE_ACCEPTANCE.md` | DV-03 CP-3 on-device checklist (pending) |
| `DV03_CP3_EXIT_REVIEW.md` | DV-03 CP-3 exit decision and evidence |
| `evidence/DV03-build-results.md` | DV-03 CP-3 build verification |
| `evidence/DV03-test-results.md` | DV-03 CP-3 test totals and repeats |
| `evidence/DV03-lint-results.md` | DV-03 CP-3 lint totals |
| `evidence/DV03-apk-verification.md` | DV-03 CP-3/CP-4 APK checksums, signatures, alignment |
| `DV03_CP4_IMPLEMENTATION_REPORT.md` | DV-03 CP-4 implementation summary and file inventory |
| `DV03_CP4_EXIT_REVIEW.md` | DV-03 CP-4 exit decision and evidence |
| `DV03_CP4_ADVISORY_REVIEW.md` | Advisory review schedule and native patch provenance |

## How to reproduce the verification (Linux/WSL2)

Needs JDK 17, Android SDK `platforms;android-37.1`, `build-tools;36.0.0`, NDK `29.0.14206865`, CMake `3.22.1`, Ninja, NASM.

```bash
git rev-parse --show-toplevel
bash scripts/android-preflight.sh
bash scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
  :data:testDebugUnitTest :app:testDebugUnitTest
bash scripts/run-gradle.sh --no-daemon :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug
CMAKE_BUILD_PARALLEL_LEVEL=2 bash scripts/build-native.sh
bash scripts/run-gradle.sh --no-daemon :app:assembleDebug
bash scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk
```

Reusable host verification (preflight, four JVM test suites, lint, debug and instrumentation APKs, JUnit totals, APK checksums):

```bash
bash scripts/verify-host.sh --fresh
```

## Next step

DV-03 / CP-3 is host qualified (see `DV03_CP3_IMPLEMENTATION_REPORT.md`, `DV03_CP3_EXIT_REVIEW.md`, `DV03_CP3_SECRET_LIFETIME.md`, `DV03_CP3_SCREEN_PRIVACY_POLICY.md`, `DV03_CP3_TEST_MATRIX.md`, `DV03_CP3_DEVICE_ACCEPTANCE.md`, `evidence/DV03-*.md`); on-device checks are pending a device. CP-4 is host qualified (2026-12-21; see `DV03_CP4_IMPLEMENTATION_REPORT.md`, `DV03_CP4_EXIT_REVIEW.md`, `DV03_CP4_ADVISORY_REVIEW.md`); on-device checks remain BLOCKED (no device). DV-04 / CP-5 is host qualified (2026-12-21; see `DV04_CP5_IMPLEMENTATION_REPORT.md`, `DV04_CP5_EXIT_REVIEW.md`, `DV04_CP5_ARCHITECTURE_BEFORE_AFTER.md`, `DV04_CP5_APK_SIZE_ANALYSIS.md`, `evidence/DV04-CP5-*.md`); DV-04 / CP-6 is host qualified (2026-12-21; see `DV04_CP6_IMPLEMENTATION_REPORT.md`, `DV04_CP6_EXIT_REVIEW.md`, `evidence/DV04-CP6-*.md`); DV-04 / CP-6-R1 is host qualified (2026-12-21; 257/257 JVM tests, see `DV04_CP6_R1_EXIT_REVIEW.md`, `evidence/DV04-CP6-R1-*.md`); on-device checks remain BLOCKED (no device).

[prompts/DV03_IMPLEMENTATION_PROMPT.md](prompts/DV03_IMPLEMENTATION_PROMPT.md) scopes DV-03 / CP-3 and CP-4 (prompt secret handling and screen privacy; downgrade policy, trust vectors, clipboard consent, advisories) and references the risks it closes.
