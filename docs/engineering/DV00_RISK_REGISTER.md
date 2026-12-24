# DV-00 Risk Register (Task O)

Central register for Drishti VNC at HEAD `3b35f952`. Machine-readable copy: `inventory/risks.csv`. Phase and checkpoint targets follow `DV00_DEVELOPMENT_ROADMAP.md` (phases DV-00 … DV-11, checkpoints CP-0 … CP-16).

**Severity:** P0 release blocker · P1 high priority · P2 medium · P3 low · P4 enhancement.
**Evidence classification:** CONFIRMED · OBSERVED · INFERRED · REQUIRES RUNTIME VERIFICATION · BLOCKED · PARTIALLY VERIFIED.
**Confidence in the finding:** High (static evidence at the cited lines, no plausible alternative) · Medium (static gap confirmed; exploitability or runtime impact depends on execution) · Low (hypothesis only).

## Summary

| Severity | Count | IDs |
|---|---:|---|
| P0 | 0 | — |
| P1 | 4 | DV-RISK-001, DV-RISK-002, DV-RISK-009, DV-RISK-024 |
| P2 | 14 | DV-RISK-003, 004, 005, 006, 007, 008, 010, 011, 012, 013, 014, 015, 020, 025 |
| P3 | 7 | DV-RISK-016, 017, 018, 019, 021, 022, 023 |
| **Total** | **25** | — |

No P0 defect was confirmed. Release readiness is nevertheless **not established** because runtime verification was blocked (DV-RISK-024) and no release pipeline exists (DV-RISK-013).

## Register

### DV-RISK-001 — Terminal session events share a DROP_OLDEST channel with framebuffer updates
- **Category:** Session Reliability · **Severity:** P1 · **Likelihood:** Low · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `vnc-core/.../VncSession.kt:105-108`
- **Description:** `Channel<VncEvent>(capacity = 64, onBufferOverflow = DROP_OLDEST)` carries `FramebufferUpdated` together with `Error`, `Disconnected`, `SecurityChanged` and clipboard events.
- **Impact:** A burst of >64 frame events before the collector drains can evict a terminal event; UI can stay in Connecting/Running without error.
- **Remediation:** Separate non-dropping terminal path from frame notifications; add a unit test with >64 frame events + one Error.
- **Required tests:** Unit test in `vnc-core`: emit >64 `FramebufferUpdated` events followed by `Error` and `Disconnected`; the collector must always receive the terminal events.
- **Target:** DV-01 (CP-1) · **Status:** Closed (DV-01-R2, 2026-12-20)
- **R2 evidence:** `SessionEvents` no longer shares a dropping path with frame updates; worst-case queue bound 23. `SessionEventsTest` (26 tests) passes in the full suite and in 20/20 repeated focused runs; see `DV01_R2_EVENT_REVIEW.md` and `evidence/DV01-R2-test-results.md`.

### DV-RISK-002 — Secrets typed in prompt dialogs are persisted in saved instance state
- **Category:** Security · **Severity:** P1 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `app/.../ui/SessionScreen.kt:921,996` (`SecretPrompt`, `PasswordPrompt`)
- **Description:** Password/passphrase inputs were held in `rememberSaveable`, surviving rotation and saved instance state.
- **Impact:** Secrets lingered in process memory/system saved state and reappeared after recreation.
- **Remediation:** Use `remember`; clear state on dismiss; zero `CharArray` on submit; never place secrets in saveable state.
- **CP-3 implementation:** Secret input is request-scoped `remember(promptId)` (non-saveable), cleared on submit/cancel by `DisposableEffect(promptId)` on prompt replacement/timeout/disposal, and submitted as a `CharArray` that the receiver owns and zeroes on rejection/consumption (`SessionViewModel.submitPassword/submitSshPassword/submitSshPassphrase`, `PromptCoordinator.supply`). See `DV03_CP3_SECRET_LIFETIME.md`.
- **Required tests:** JVM `SecretHygieneTest` (19 cases, includes stale/rejected/timeout/replacement clearing); source-contract `SessionPromptStateContractTest` (no `rememberSaveable` in secret prompts); on-device rotation/saved-state check in `DV03_CP3_DEVICE_ACCEPTANCE.md` (**pending**, no device).
- **Target:** DV-03 (CP-3) · **Status:** Mitigated (host qualified 2026-12-20) — device verification pending

### DV-RISK-003 — Clipboard auto-push sends phone clipboard to server on session start and every resume
- **Category:** Privacy/Security · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `app/.../ui/SessionScreen.kt:129-180` (`pushClipboardFromPhone`), `SessionViewModel`
- **Description:** When clipboard sync is enabled, the phone clipboard is pushed on first Running frame and `ON_RESUME` without a per-transfer confirmation.
- **Impact:** OTPs, passwords or personal text copied on the phone can leak to the remote host.
- **Remediation:** Make phone→server sync explicit (user action per transfer or per session), exclude sensitive clip types, show what was sent.
- **Required tests:** Instrumented test: enabling clipboard sync does not upload the phone clipboard until the user confirms a transfer.
- **Target:** DV-03 (CP-4) · **Status:** Open
- **Status: Mitigated (host qualified 2026-12-21, DV03_CP4_IMPLEMENTATION_REPORT.md); device qualification pending (no device).** Four-mode per-profile clipboard policy (Room 2→3 migration), session-scoped direction/background/echo/revoke policy, explicit toolbar send, tappable stop badge; auto-push requires configured upload direction.

### DV-RISK-004 — No FLAG_SECURE; remote screen and secrets visible in recents and screenshots
- **Category:** Security · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `app/.../ui/ScreenPrivacy.kt` (`ScreenPrivacy`, `SecureScreen`), `SessionScreen.kt:102`, `ProfileEditorScreen.kt:66`
- **Description:** No `WindowManager.LayoutParams.FLAG_SECURE` was set; Android task snapshot captured the session UI; screenshots/screen recording allowed.
- **Impact:** Remote desktop contents (and any open prompt) visible in task switcher and screen capture.
- **Remediation:** Set `FLAG_SECURE` on the activity window (optionally only while a session is active).
- **CP-3 implementation:** Token-owned `FLAG_SECURE` registry with weak window keys; `SecureScreen()` applied to `SessionScreen` (connecting prompts + remote content) and `ProfileEditorScreen` (credentials/key import); persistent pre-existing flags preserved; nested surfaces keep protection; `secureDialogProperties()` (`SecureFlagPolicy.SecureOn`) for sensitive Compose dialogs. See `DV03_CP3_SCREEN_PRIVACY_POLICY.md`.
- **Required tests:** JVM `SecureFlagOwnersTest` (8 cases: nested ownership, pre-existing flag preservation, idempotent acquire/release, concurrent access); instrumented `ScreenPrivacyInstrumentedTest` (6 cases, compiled — **device run pending**); manual recents check on a device (**pending**).
- **Target:** DV-03 (CP-3) · **Status:** Mitigated (host qualified 2026-12-20) — device verification pending

### DV-RISK-005 — Server-advertised framebuffer size is unbounded
- **Category:** Robustness/Performance · **Severity:** P2 · **Likelihood:** Low · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `vnc-core/.../VncSession.kt` resize handler; `native/src/vnc_jni.c` framebuffer allocation
- **Description:** Desktop dimensions come from the server; no upper bound before native `w*h*4` malloc and `Bitmap.createBitmap`. Bitmap allocation failure is reported as an error but does not close the native session.
- **Impact:** Memory exhaustion/OOM on hostile or misconfigured servers; possible stuck half-state.
- **Remediation:** Cap dimensions/total bytes; fail closed and close the session on allocation failure; test with large resize.
- **Required tests:** Unit test: resize beyond the configured dimension/byte cap is rejected and closes the session; `Bitmap` allocation failure closes the native session.
- **Target:** DV-05 (CP-7) · **Status:** Mitigated (host accepted, CP-7) — shared Kotlin/C limits 4096 / 8,294,400 px, checked allocation, terminal failure; DCI-4K and ultrawide limits documented in `DV05_CP7_FRAMEBUFFER_LIMITS.md`; device resize/OOM verification pending

### DV-RISK-006 — Main-thread event handling and PNG thumbnail generation during release
- **Category:** Performance · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `session/.../SessionViewModel.kt:645` (`handleEvent`), `909-942` (`releaseSession`)
- **Description:** Session events/invalidation union run on Main; `makeThumbnailPng()` runs synchronously on the caller thread (usually Main) and `session.close()` is deferred behind a Room write/thumbnail save.
- **Impact:** Jank/ANR risk on close, delayed socket teardown, main-thread latency under heavy updates.
- **Remediation:** Move thumbnail/recordUsage to `Dispatchers.IO` after closing the native session; keep event handling light or on Default dispatcher.
- **Required tests:** Dispatcher test asserting `close()` precedes thumbnail/persist and that both run off Main.
- **Target:** DV-05 (CP-7) · **Status:** Mitigated (host accepted, CP-7) — thumbnail preview capture off Main before close, PNG encoding and persistence after native close/tunnel close; duplicate teardown guarded; device timing pending

### DV-RISK-007 — SessionViewModel is a 976-line god class
- **Category:** Maintainability · **Severity:** P2 · **Likelihood:** High · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `session/.../SessionViewModel.kt`
- **Description:** Connect flow, SSH, cert prompts, password broker, clipboard, lifecycle and thumbnails in one class; hard to test/reason about.
- **Impact:** Regression risk; slows all future session work.
- **Remediation:** Staged extraction per `DV00_REFACTORING_PLAN.md` (R2/R3).
- **Required tests:** JVM tests for each extracted collaborator; existing 75 JVM tests stay green.
- **Target:** DV-04 (CP-5, CP-6) · **Status:** Mitigated (host — DV-04 CP-6, 2026-12-21)
- **CP-5 evidence:** five pure helpers extracted with JVM tests (`ConnectionErrorEnricher`, `ConnectionValidation`, `TransportConsentPolicy`, `CertificateDecisionPolicy`, `SessionPresentation`); `SessionViewModel` 1185→1120 LOC, `SessionScreen` 1241→1220 LOC; 29 new JVM tests (224/224 pass); see `DV04_CP5_ARCHITECTURE_BEFORE_AFTER.md`, `DV04_CP5_EXIT_REVIEW.md`.
- **CP-6 evidence:** collaborators extracted from `SessionViewModel` (1120→1071 LOC) — `ClipboardBridge`, `LifecycleGuard`, `SessionArchiver` — with 16 new JVM tests; `native/src/vnc_jni.c` (1108 LOC) split into `vnc_jni.c` (JNI entry points), `vnc_callbacks.c`, `vnc_session.c`, `vnc_commands.c`, `vnc_errors.c`, `vnc_classify.c`, `vnc_queue.c` with 8 host C unit tests; public API unchanged; see `DV04_CP6_IMPLEMENTATION_REPORT.md`, `DV04_CP6_EXIT_REVIEW.md`.
- **CP-6-R1 evidence:** `SessionViewModel` gains an internal `VncSessionFactory` seam (`VncSession` is `open`; production constructor unchanged) enabling 9 orchestration tests (`SessionOrchestrationTest`, `cp6S17`–`cp6S23`) covering connect, stale-event isolation, saved-password clearing, thumbnail archive/usage, lifecycle grace and consent/certificate prompts; JNI contract scanner is now comment-aware with 8 fixture tests; see `DV04_CP6_R1_EXIT_REVIEW.md`.

### DV-RISK-008 — Error-kind ordinal duplicated between Kotlin and C
- **Category:** Maintainability · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `vnc-core/.../VncSession.kt:39-59`; `native/src/vnc_jni.c:48-55`
- **Description:** `DVNC_ERR_*` defines and `VncErrorKind` rely on matching ordinals by comment only.
- **Impact:** Misclassified errors after any one-sided edit.
- **Remediation:** Single source of truth or a test asserting each numeric value.
- **Required tests:** JVM contract test asserting every `VncErrorKind` ordinal equals its `DVNC_ERR_*` value parsed from `native/src/vnc_jni.c`.
- **Target:** DV-01 (CP-1) · **Status:** Closed (DV-01-R2, 2026-12-20)
- **R2 evidence:** `SessionContractsTest` (6 tests, passing) asserts every `VncErrorKind` ordinal against `native/src/vnc_jni.c` `DVNC_ERR_*` and the callback descriptor wiring; see `evidence/DV01-R2-test-results.md`.

### DV-RISK-009 — Accessibility: small targets, 11 sp labels, no roles, hardcoded strings
- **Category:** Accessibility · **Severity:** P1 · **Likelihood:** High · **Confidence:** High (static); runtime conformance unverified · **Evidence:** CONFIRMED (code) / runtime unverified
- **Affected component:** `app/.../ui/SessionScreen.kt:516-560, 866-930`
- **Description:** Toolbar/extra keys are `clickable` `Text` with 6–8 dp padding, 11 sp, no `Role.Button`/`contentDescription`; 67 hard-coded `Text("…")` strings; no live-region error announcements.
- **Impact:** Hard to tap and poor TalkBack/localisation experience; likely fails accessibility conformance.
- **Remediation:** 48 dp minimum interactive components with role/description; move strings to `strings.xml`; TalkBack + contrast checks.
- **Required tests:** Compose semantics test: session controls expose `Role.Button`, `contentDescription` and ≥48 dp touch target; literal strings replaced by string resources; TalkBack and 200% font manual check.
- **Target:** DV-07 (CP-9, CP-10) · **Status:** Mitigated (DV-07 CP-9, CP-10, CP-17, 2026-12-24) — TalkBack not tested, accepted by the operator 2026-12-24
- **CP-9 evidence:** `SessionControl.kt` (≥48 dp, `Role.Button`, `contentDescription`, state semantics), `SessionColors.kt` + `DrishtiTypography` tokens, strings in `strings.xml`, error `LiveRegionMode.Assertive`; 21 JVM contract tests (`SessionColorsTest`, `SessionUiContractTest`) pass in 342/342; `SessionAccessibilityInstrumentedTest` (4) compiled. Open: DV-10 instrumented semantics run and manual TalkBack / 200 % font scale / landscape checks; CP-10 adaptive layouts.
- **CP-10 evidence:** `DrishtiTokens.kt` semantic light/dark tokens with `DrishtiTokensTest` (4, all text pairs ≥ 4.5:1, focus ≥ 3:1), `AdaptiveLayout.kt` width classifier (compact/medium/expanded) with `AdaptiveLayoutTest` (9, including 320–1280 dp and 599/600, 839/840 boundaries), connection list capped at 720 dp and centred; `SessionScreen.kt` split into `SessionToolbar.kt`/`SessionDialogs.kt`/`SessionPlatform.kt` and contract tests extended to the split set; 355/355 JVM tests pass. V2.1-R2 design baseline browser-validated 225/225 (`docs/design/dv07-cp10/evidence/drishti-v2.1-r2-validation.json`, SHA-256 `711ba84e12f992e5ada89173f5fc07a98b3cfccd8067e89ba72082ebb37607d5`); full Android adoption planned in CP-17; CP-17-A design components and CP-17-B connection dashboard adopted host-side (376/376 JVM tests, instrumentation compiled but not executed). **DV-10 emulator evidence (2026-12-22):** `SessionAccessibilityInstrumentedTest` 4/4, `ConnectionDashboardInstrumentedTest` 8/8 and `ScreenPrivacyInstrumentedTest` 6/6 passed on `emulator-5554`; dashboard screenshots at 100 % and 130 % font scale, portrait and landscape reviewed (`docs/engineering/evidence/dv10-screenshots/`). Open: manual TalkBack/focus-order walkthrough, 200 % font scale, rotation/split-screen on a physical device; rendered Android comparison pending.
- **CP-17 evidence:** `AccessibilityAuditInstrumentedTest` (names, roles, 48 dp, no cut-off text at 100 to 200 % text size, 320 dp) passes on `emulator-5554`; rotation, window resize, light and dark checked there; large text tried informally on a Redmi Note 9S. See `DV07_CP17_H_EXIT_REVIEW.md` and `DV07_CP17_DEVICE_ACCEPTANCE.md`.

### DV-RISK-010 — No lint or static analysis in CI; actions pinned to tags; no dependency verification
- **Category:** Build/CI · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `.github/workflows/native.yml`, `gradle/`
- **Description:** No `lintDebug`/detekt/ktlint; GitHub actions pinned by tag (`actions/checkout@v7.0.1`, etc.); no `verification-metadata.xml`.
- **Impact:** Regressions/security supply-chain drift go unnoticed.
- **Remediation:** Add lint job, pin actions by commit SHA, enable Gradle dependency verification.
- **Required tests:** CI lint job fails on a synthetic lint violation; workflow check that every action is pinned to a commit SHA; dependency verification enabled.
- **Target:** DV-01 (CP-0) · **Status:** Partially Mitigated (DV-01-R2, 2026-12-20)
- **R2 evidence:** GitHub Actions pinned to commit SHAs, `lint` job present, `:app:lintDebug` + library `lintDebug` pass with 0 errors, and a synthetic lint violation aborts the build (see `evidence/DV01-R2-lint-results.md`). Still open: `gradle/verification-metadata.xml` dependency verification is not yet enabled.

### DV-RISK-011 — No JVM unit tests for session orchestration; test execution blocked on this host
- **Category:** Testing · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** Medium · **Evidence:** PARTIALLY VERIFIED
- **Affected component:** `session/.../SessionViewModel.kt`, `session/src/test`, `vnc-core/src/test`
- **Description:** 75 JVM unit tests exist but none target `SessionViewModel`/`VncSession`; Gradle execution blocked here.
- **Impact:** Orchestration/lifecycle regressions not caught fast.
- **Remediation:** Add JVM/Robolectric tests for orchestration; run suite on provisioned host/CI.
- **Required tests:** First provisioned run of the 75 JVM tests recorded; new JVM/Robolectric tests for session orchestration added in DV-04.
- **Target:** DV-01 (CP-0, run) / DV-04 (tests) · **Status:** Mitigated on host (DV-01-R2, 2026-12-20; DV-04 CP-5, 2026-12-21; DV-04 CP-6-R1, 2026-12-21); device execution pending
- **R2 evidence:** Host execution unblocked on Linux/WSL2: 107/107 JVM tests pass (baseline 101/101 plus 6 new `SessionEventsTest` cases); see `evidence/DV01-R2-test-results.md`.
- **CP-5 evidence:** 224/224 JVM tests pass (195 baseline + 29 new tests for five extracted pure helpers: `ConnectionErrorEnricherTest` 10, `ConnectionValidationTest` 5, `TransportConsentPolicyTest` 5, `CertificateDecisionPolicyTest` 6, `SessionPresentationTest` 3); 10/10 repeated concurrency-sensitive runs pass; see `evidence/DV04-CP5-test-results.md`.
- **CP-6 evidence:** `ClipboardBridge` (5 tests), `LifecycleGuard` (6 tests) and `SessionArchiver` (5 tests) extracted from `SessionViewModel` with JVM tests; total 240/240 JVM tests pass; see `evidence/DV04-CP6-test-results.md`.
- **CP-6-R1 evidence:** direct `SessionViewModel` orchestration tests added (`SessionOrchestrationTest`, 9 tests, `cp6S17`–`cp6S23`) using a fake `VncSession` subclass injected through an internal `VncSessionFactory` seam and in-memory stores; total 257/257 JVM tests pass (vnc-core 67, session 138, data 22, app 30); see `DV04_CP6_R1_EXIT_REVIEW.md`. Still open: device/instrumented execution.

### DV-RISK-012 — README status and feature description are stale
- **Category:** Documentation · **Severity:** P2 · **Likelihood:** High · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `README.md:5-7`
- **Description:** "Status: phase 2 (MVP, unencrypted plain VNC…)" contradicts implemented TLS/TOFU, SSH, encrypted secrets, biometric gate.
- **Impact:** Misleads users/contributors and security reviewers.
- **Remediation:** Update status/feature/limitation sections to match the code.
- **Required tests:** Documentation review: README status, features and limitations match `DV00_FEATURE_MATRIX.md`.
- **Target:** DV-01 (CP-0) · **Status:** Closed (DV-01-R2, 2026-12-20)
- **R2 evidence:** `README.md` status and feature list were rewritten in CP-0 to describe plain VNC, VeNCrypt/TLS, SSH and encrypted secrets, and the Linux/WSL2 build and verification commands; reviewed in DV-01-R2.

### DV-RISK-013 — No release/signing workflow, CHANGELOG or versioning policy
- **Category:** Release · **Severity:** P2 · **Likelihood:** High · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `app/build.gradle.kts:23-30`, `.github/workflows/`
- **Description:** Release build unminified with no signing config; no release workflow, tags or CHANGELOG.
- **Impact:** Cannot produce a trustworthy release artefact or trace changes.
- **Remediation:** Add release workflow with signing secrets, AAB/APK artefacts, CHANGELOG and version bump policy.
- **Required tests:** Release workflow dry-run produces a signed artefact; `apksigner verify` passes; CHANGELOG updated per tag.
- **Target:** DV-11 (CP-15, CP-16) · **Status:** Open

### DV-RISK-014 — Undocumented/unenforced build prerequisites
- **Category:** Build · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `native/build.gradle.kts:9,23-27`, `native/CMakeLists.txt:13`
- **Description:** Requires platform `android-37.1`, NDK `29.0.14206865`, CMake `3.22.1`, Linux/WSL2 host; not checked by Gradle nor documented in a bootstrap script.
- **Impact:** Blocked builds for new contributors/hosts (as observed here).
- **Remediation:** Gradle preflight check with actionable messages + bootstrap script.
- **Required tests:** Gradle preflight test: a host missing the SDK platform, NDK or CMake fails with an actionable message naming the missing package.
- **Target:** DV-01 (CP-0) · **Status:** Partially Mitigated (DV-01-R2, 2026-12-20)
- **R2 evidence:** `scripts/android-preflight.sh` exists and is invoked by the CI lint/build jobs; README documents the Linux/WSL2 prerequisites; a provisioned host passes preflight (see `evidence/DV01-R2-environment.md`). Still open: a Gradle preflight task with an actionable missing-package test.

### DV-RISK-015 — No automatic reconnect or connection history; 30 s background grace terminates session
- **Category:** UX/Reliability · **Severity:** P2 · **Likelihood:** High · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `SessionViewModel.kt` (`GRACE_PERIOD_MS` ≈ 30 s), `ConnectionListScreen`
- **Description:** Backgrounding >30 s force-disconnects; no reconnect button/auto-retry; no history list.
- **Impact:** Losing sessions on calls/app switches; manual re-entry friction.
- **Remediation:** Bounded auto-reconnect with backoff, manual retry, optional history.
- **Required tests:** Unit tests for backoff policy and history storage; instrumented reconnect test after a network drop.
- **Target:** DV-09 (CP-12) · **Status:** Open

### DV-RISK-016 — Secret hygiene: CharArray not zeroed and Strings retained
- **Category:** Memory Hygiene · **Severity:** P3 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `session/.../SessionPrompt.kt:39` (`SshSecretInput`), `SessionViewModel.kt:776,861,876,955`, `PromptCoordinator.kt`, `PasswordBroker.kt`, `vnc-core/.../VncSession.kt:422`, `ProfileEditorScreen.kt:94,344,512`
- **Description:** `CharArray` was not cleared after `broker.supply`; `SshSecretInput` was a data class whose generated `toString` exposed the secret and used an immutable String; SSH key plaintext String lingered in Compose state; Kotlin Strings are immutable.
- **Impact:** Reduced secret lifetime in memory and potential log/diagnostic exposure via `toString`.
- **Remediation:** Zero chars after use; clear state on dismiss/save; document String limitation.
- **CP-3 implementation:** `SshSecretInput` is backed by a mutable buffer with redacted `toString`, `clear()`, `charsCopy()`, ownership-transferring `takeChars()`; `PromptCoordinator.supply` zeroes rejected/stale/mismatched/closed answers; `SessionViewModel` clears consumed inputs in `finally`, uses `CharArray` submission overloads with separate persistence snapshot, releases the obsolete broker on disconnect; `VncSession.onPasswordRequested` zeroes the provider buffer in `finally`; profile editor clears pending key text on dispose/save. See `DV03_CP3_SECRET_LIFETIME.md`.
- **Required tests:** JVM `SecretHygieneTest` (19 cases), `PasswordProviderHygieneTest` (5 cases), `SessionPromptStateContractTest` (4 cases); device checks in `DV03_CP3_DEVICE_ACCEPTANCE.md` (**pending**).
- **Target:** DV-03 (CP-3) · **Status:** Mitigated (host qualified 2026-12-20) — device verification pending

### DV-RISK-017 — frameLock held during native pixel copy; thumbnail created before socket close
- **Category:** Performance · **Severity:** P3 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `VncSession.kt:342-360`, `SessionViewModel.kt:927-935`
- **Description:** UI `drawFrame` waits on `frameLock` while C copies the rect; close ordering keeps native thread/socket alive until persistence.
- **Impact:** Frame drops/jank on large dirty rects; slower teardown.
- **Remediation:** Reduce lock scope or double-buffer; close first, persist off main thread.
- **Required tests:** Instrumented/perf test: large dirty-rect copy does not block `drawFrame` beyond the frame budget; archiver test proves socket close precedes persistence.
- **Target:** DV-05 (CP-7) · **Status:** Partially mitigated (host accepted, CP-7) — resize allocation moved outside `frameLock`; thumbnail preview snapshot (bounded 160x100) before close, PNG encode after socket/tunnel close; frameLock remains for native copy; device lock-contention measurement pending

### DV-RISK-018 — Input gaps: no hardware keyboard, mouse wheel/hover, middle click or immersive fullscreen
- **Category:** Feature/UX · **Severity:** P3 · **Likelihood:** High · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `RemoteSurfaceView.kt`, `SessionScreen.kt`
- **Description:** No `onGenericMotionEvent`/`onKeyDown`; no middle button; no `WindowInsetsController` immersive mode.
- **Impact:** Limited usability with external peripherals and on small screens.
- **Remediation:** Add hover/wheel/button support, hardware key forwarding, immersive toggle.
- **Required tests:** Instrumented input tests: hardware key forwarding, wheel scroll, hover, right/middle click and immersive toggle.
- **Target:** DV-06 (CP-8) · **Status:** Mitigated on host and emulator (2026-12-22) — hardware key forwarding with meta-state modifiers, repeat and key-up plus release on focus loss/session change; external mouse hover/right/middle/wheel mapped into the RFB pointer path; immersive toolbar toggle restores system bars and leaves FLAG_SECURE ownership unchanged; 22 new JVM tests (`HardwareInputTest`); `InputInstrumentedTest` 7/7 and `GestureInstrumentedTest` 1/1 passed on `emulator-5554` (DV-10, 2026-12-22). Open: physical-keyboard/mouse hardware walkthrough (M26–M30).

### DV-RISK-019 — Native third-party dependencies need CVE tracking
- **Category:** Dependencies · **Severity:** P3 · **Likelihood:** Medium · **Confidence:** Medium · **Evidence:** CONFIRMED
- **Affected component:** `native/versions.cmake`, `native/patches/libvncserver/series`
- **Description:** OpenSSL 3.5.5, libjpeg-turbo 3.1.3, libvncserver 0.9.15 pinned with SHA-256 + 6 patches; no advisory/update process.
- **Impact:** Future unpatched CVEs.
- **Remediation:** Scheduled CVE check, documented patch provenance, easy bump procedure.
- **Required tests:** Dated advisory-review record at the agreed cadence and a provenance list for every pinned native version and patch.
- **Target:** DV-03 (CP-4) · **Status:** Open
- **Status: Mitigated (2026-12-21) — recurring monthly advisory review and patch provenance recorded in `DV03_CP4_ADVISORY_REVIEW.md`; next review 2027-01-21.**

### DV-RISK-020 — Default PREFER_ENCRYPTED can silently fall back to unencrypted VNC
- **Category:** Security · **Severity:** P2 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `vnc-core/.../Security.kt:10-25`, `data/.../ConnectionProfile.kt:53`
- **Description:** New profiles default to Prefer encrypted; a server without TLS yields a plain connection with only a badge.
- **Impact:** Users may believe traffic is encrypted/downgraded without noticing.
- **Remediation:** One-time confirmation on plain fallback, or default ENCRYPTED_ONLY for new profiles.
- **Required tests:** Unit test: `PREFER_ENCRYPTED` fallback to plain requires confirmation, or new profiles default to `ENCRYPTED_ONLY`; instrumented downgrade flow.
- **Target:** DV-03 (CP-4) · **Status:** Open
- **Status: Mitigated (host qualified 2026-12-21, DV03_CP4_IMPLEMENTATION_REPORT.md); device qualification pending.** Native `ConfirmUnencryptedAuth` callback (patch 2002) before credentials; `ENCRYPTED_ONLY` hard-blocks; `PREFER_ENCRYPTED` prompts once; SSH-tunnel sessions exempt; deny fails closed with `TRANSPORT_CONSENT_DENIED`.

### DV-RISK-021 — Custom hostname matcher/trust edge cases lack targeted tests
- **Category:** Security/Testing · **Severity:** P3 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED (gap)
- **Affected component:** `vnc-core/.../Security.kt:125-215`, `SecurityTest.kt` (5 cases)
- **Description:** No test vectors for IDN, IPv6, partial wildcards, expired chains, multi-SAN mismatches.
- **Impact:** Trust-decision regressions undetected.
- **Remediation:** Add RFC 6125 test-vector table and chain/expiry cases.
- **Required tests:** JVM RFC 6125 vector table: IDN, IPv4/IPv6 SAN, partial wildcard, expired chain, multi-SAN mismatch.
- **Target:** DV-03 (CP-4) · **Status:** Open
- **Status: Mitigated (host qualified 2026-12-21)** — validity-window check before trust/pins plus RFC 6125/9525 hostname vectors (wildcard, IDN A-label, IPv4 SAN, CN fallback suppression, trailing dot/uppercase) in `SecurityTest`.

### DV-RISK-022 — SSH key passphrase prompt loop has no attempt cap
- **Category:** Reliability · **Severity:** P3 · **Likelihood:** Low · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `SessionViewModel.kt:270-290`
- **Description:** `while (true)` on `SshKeyLockedException` re-prompts indefinitely.
- **Impact:** Endless prompt loop on some key failures; each wait blocks a thread up to 120 s.
- **Remediation:** Cap attempts (e.g., 3) and fail with clear message.
- **Required tests:** JVM test: SSH passphrase prompt stops after the attempt cap (3) with a clear error.
- **Target:** DV-02 (CP-2) · **Status:** Closed (DV-02 CP-2, 2026-12-20)
- **CP-2 evidence:** `SshKeyAuthFlow.kt` enforces `MAX_SSH_PASSPHRASE_ATTEMPTS = 3` with a clear exhaustion message and cancellation handling; `SshPassphrasePolicyTest` (16 cases) and `PromptIdentityTest` (16 cases) pass on host (144/144 total JVM tests); see `DV02_IMPLEMENTATION_REPORT.md` and `evidence/DV02-test-results.md`.

### DV-RISK-023 — Room schema export disabled; migration not covered by schema tests
- **Category:** Data · **Severity:** P3 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `data/.../DrishtiDatabase.kt` (`exportSchema = false`, `MIGRATION_1_2`)
- **Description:** No generated schema; hand-written SQL migration unverified by test.
- **Impact:** Data loss/upgrade failures on future schema changes.
- **Remediation:** Enable export and add `MigrationTestHelper` test.
- **Required tests:** Room migration test for `MIGRATION_1_2`/`MIGRATION_2_3`; exported schema JSON committed under `data/schemas`.
- **Target:** DV-04 (CP-6) · **Status:** Mitigated (host; instrumented test pending)
- **CP-6 evidence:** `exportSchema = true` with `room.schemaLocation = data/schemas`; Room schema v3 JSON committed. `DrishtiDatabaseMigrationTest` (3 instrumented tests) runs `MIGRATION_1_2` and `MIGRATION_2_3` on a real SQLite database and compares `PRAGMA table_info` with the exported v3 schema, without adding the Room testing dependency. Instrumented execution pending (no device).
- **CP-6-R1 evidence:** actual Room-open migration tests added: `RoomMigrationInstrumentedTest` (3 tests) builds historical v1/v2 databases on a disposable file via the new `DrishtiDatabase.build(context, databaseName)` seam (production default `drishti.db` unchanged), opens them through the real Room builder, and asserts version 3, columns, preserved rows/defaults/nullable fields/secret refs/pins and `clipboardPolicy` mapping via `ProfileDao.all()`. Instrumented tests compile into the androidTest APK; execution pending (no device).

### DV-RISK-024 — Baseline build/test/lint execution BLOCKED on this host
- **Category:** Verification · **Severity:** P1 · **Likelihood:** High · **Confidence:** High · **Evidence:** BLOCKED
- **Affected component:** build environment
- **Description:** Missing `platforms;android-37.1`, NDK `29.0.14206865`, CMake `3.22.1`, WSL2, reachable `dl.google.com`; no emulator. No build/test/lint ran in DV-00.
- **Impact:** Baseline is static-only; CI green status is unverified.
- **Remediation:** Run the recorded command set on a provisioned Linux/WSL2 host or GitHub Actions; attach results.
- **Required tests:** Provisioned run of the recorded verification command set with results attached under `docs/engineering/evidence/`.
- **Target:** DV-01 (CP-0) · **Status:** Closed (DV-01-R2, 2026-12-20)
- **R2 evidence:** Provisioned Ubuntu 24.04/WSL2 host (WSL2 kernel 6.18.58.1, Android SDK 37.1, NDK 29.0.14206865): preflight, 3-ABI native build, 107/107 JVM tests, 20/20 repeated focused runs, lint (0 errors) and debug APK verification all recorded under `docs/engineering/evidence/`. Device/emulator tests remain BLOCKED (no device attached), tracked separately in the R2 exit review.

### DV-RISK-025 — Late prompt answer after timeout can be consumed by the next request
- **Category:** Session Reliability · **Severity:** P2 · **Likelihood:** Low · **Confidence:** High · **Evidence:** CONFIRMED
- **Affected component:** `PasswordBroker.kt:17-43`, `PromptBroker.kt:15-36`
- **Description:** `supply()` stores the answer even when the waiter has already timed out; the next `request()` returns it immediately (stale password or certificate trust decision).
- **Impact:** Wrong credential sent on a later attempt; a stale "accept" could trust a certificate the user did not review for that prompt.
- **Remediation:** Clear the pending value on timeout, ignore supply with no live waiter, or tag answers with a request id.
- **Required tests:** JVM tests for `PasswordBroker` and `PromptBroker`: request → timeout → late supply → the next request never receives the stale answer.
- **Target:** DV-02 (CP-2) · **Status:** Closed (DV-02 CP-2, 2026-12-20)
- **CP-2 evidence:** Brokers clear pending state on timeout and ignore late supply; `PromptCoordinator` tags every prompt with a unique `PromptId` and `PromptKind` and only accepts a matching answer. `PasswordBrokerTest` (7 cases), `PromptBrokerTest` (4 cases) and `PromptIdentityTest` (16 cases) pass on host; see `DV02_IMPLEMENTATION_REPORT.md` and `evidence/DV02-test-results.md`.

### DV-RISK-026 — Automated device scripts could clear installed app data
- **Category:** Data / Operations · **Severity:** P1 · **Likelihood:** Medium · **Confidence:** High · **Evidence:** CONFIRMED (DV-10)
- **Affected component:** `scripts/lib/adb.sh`, `scripts/qualify-emulator.sh`, `scripts/qualify-instrumentation.py`, `scripts/verify-device.sh`
- **Description:** An earlier DV-10 attempt ran `pm clear` on `emulator-5554` to reset app state, violating the operator boundary that installed app data must be preserved. The AVD contained only synthetic qualification profiles.
- **Impact:** Potential loss of profiles/secrets on a device with real user data if such a script is run against it.
- **Remediation:** `scripts/lib/adb.sh` unconditionally rejects destructive ADB commands (`pm clear`, `pm uninstall`, `uninstall`, `emu wipe-data`, shell `rm`) with exit code 2; tests restore permission flags they change.
- **Required tests:** Unit check of the destructive-command guard; re-run `verify-host.sh --fresh` and the emulator qualification on the cleaned scripts.
- **Target:** DV-10 · **Status:** Mitigated (guard in place; emulator re-qualification evidence reviewed)
