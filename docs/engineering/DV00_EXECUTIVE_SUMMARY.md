# DV-00 Executive Summary — Drishti VNC

**Baseline:** branch `main`, HEAD `3b35f952e3b26b1c7e0b3ef61bb9b5b9e653b7b2`, 2026-12-16, clean tree.
**Audit date:** 2026-12-20.
**Scope:** documentation-only engineering baseline. No source, build or test files were modified.

## Assessment in one paragraph

Drishti VNC is a well-separated five-module Android VNC client (Jetpack Compose UI, Kotlin session orchestration, Room + Tink data layer, JNI core, CMake/NDK native LibVNCClient superbuild). The code shows deliberate engineering: Android-free pure logic with unit tests, an explicit state machine, careful native memory ownership, certificate TOFU/fingerprint pinning, an SSH tunnel, and encrypted credentials. It is **not production-verified**: on this host Gradle cannot configure because the Android SDK lacks platform `android-37.1`, NDK `29.0.14206865` and CMake `3.22.1`, `dl.google.com` is unreachable and WSL2 is not installed — so **no build, test or lint ran in DV-00**. Static review found 25 tracked risks, including three P1 items that should be closed before a release: terminal events can be evicted from a `DROP_OLDEST` channel (`DV-RISK-001`), prompt secrets are stored in `rememberSaveable` state (`DV-RISK-002`), and accessibility of the session toolbar/keys is below the 48 dp target (`DV-RISK-009`). A further P1 risk (`DV-RISK-024`) is the verification gap itself.

## Health scorecard (evidence-based)

| Area | Rating | Basis |
|---|---|---|
| Repository hygiene | Good | Clean tree, no TODO/FIXME, no `GlobalScope`, no `printStackTrace`, no submodules, no stray sources (`evidence/lint-results.md`) |
| Module architecture | Good | Clear dependency direction `app → session → vnc-core/data`, `native` only referenced from `app`; pure logic kept Android-free |
| Build reproducibility | **Blocked / weak** | Configuration blocked here; requires implicit SDK/NDK/CMake/WSL2 prerequisites (`DV-RISK-014`, `DV-RISK-024`) |
| Test coverage | Moderate (unverified) | 75 JVM + 16 instrumented + 1 host smoke test exist; no JVM tests for `SessionViewModel`/`VncSession`; 0 executed in DV-00 (`DV-RISK-011`) |
| Security posture | Good foundations, P1 leaks | Tink+Keystore secrets, cert TOFU/pinning, SSH tunnel, `allowBackup=false`, no secret logging found; but prompt secrets in saveable state, clipboard auto-push, no `FLAG_SECURE` (`DV-RISK-002/003/004/020`) |
| Reliability | Moderate | Explicit state machine and idempotent cleanup; DROP_OLDEST channel, no reconnect/history, unbounded server framebuffer size (`DV-RISK-001/005/015`) |
| Performance | Good design, unmeasured | Hardware-canvas SurfaceView with GPU Matrix transform and dirty-rect accounting; no runtime numbers; main-thread bookkeeping and lock-held copy (`DV-RISK-006/017`) |
| Input / UX | Functional, gaps | Direct touch, touchpad, pinch, extra keys, IME, sticky modifiers work in code; no hardware keyboard, mouse wheel/hover, middle click, immersive mode (`DV-RISK-018`) |
| Accessibility | **Weak** | ~24–28 dp clickable labels, 11 sp text, no `Role`/`contentDescription`, hardcoded strings, not screen-reader tested (`DV-RISK-009`) |
| Documentation / release | Weak | README status is stale; no CHANGELOG, no release/signing workflow, no tags (`DV-RISK-012`, `DV-RISK-013`) |

## Top risks (full register: `DV00_RISK_REGISTER.md`)

| ID | Severity | Summary |
|---|---|---|
| DV-RISK-001 | P1 | Terminal events (`Error`, `Disconnected`, `SecurityChanged`) share a 64-slot `DROP_OLDEST` channel with `FramebufferUpdated` — a burst can evict them and leave the UI stuck (`VncSession.kt:105-108`). |
| DV-RISK-002 | P1 | `PasswordPrompt` / `SecretPrompt` keep the secret in `rememberSaveable` (`SessionScreen.kt:879,926`), so it survives rotation and is written to saved instance state. |
| DV-RISK-009 | P1 | Session toolbar/extra keys are `clickable` `Text` with 6–8 dp padding, 11 sp, no button role or description (`SessionScreen.kt:516-560`). |
| DV-RISK-024 | P1 | Baseline verification is BLOCKED on this host; no build/test/lint evidence exists yet. |
| DV-RISK-003 | P2 | When clipboard sync is enabled, the phone clipboard is auto-pushed to the server on first frame and every resume (`SessionScreen.kt:129-180`). |
| DV-RISK-004 | P2 | No `FLAG_SECURE`: remote screen appears in recents and screenshots. |
| DV-RISK-005 | P2 | Server-provided desktop dimensions are unbounded → native + Bitmap allocation risk. |
| DV-RISK-006 | P2 | Session events and PNG thumbnail generation run on the main thread; `close()` waits behind a Room write. |
| DV-RISK-007 | P2 | `SessionViewModel.kt` is a 976-line god class with untested lifecycle paths. |
| DV-RISK-010 | P2 | No lint/static analysis in CI; GitHub Actions pinned to tags, not SHAs; no Gradle dependency verification. |
| DV-RISK-014 | P2 | Build prerequisites are implicit and not enforced. |
| DV-RISK-015 | P2 | No auto-reconnect/history; 30 s background grace disconnects the session. |
| DV-RISK-008 | P2 | Error codes are duplicated by ordinal between Kotlin and C. |

## What is verified / partially verified / unverified / blocked

- **Verified (static, by code inspection):** architecture and module boundaries; all file/line findings in the reports; dependency versions and pinning; 91 test cases + 1 smoke program exist; manifest backup/export settings; CI workflow structure.
- **Observed (host):** git baseline; Gradle 9.6.0 wrapper works; SDK/NDK/CMake/WSL2 gaps; `dl.google.com` unreachable.
- **Partially verified / inferred:** runtime behaviour of session lifecycle, performance, memory and accessibility — reasoned from code, not executed.
- **Blocked:** Gradle configuration, build, JVM unit tests, lint, native superbuild, instrumented tests, emulator/perf runs.
- **Not applicable:** none.

## Recommended next checkpoint

**DV-01 — "Event delivery and JNI contract hardening":** CP-0: establish a reproducible verification environment (Linux/WSL2 + SDK 37.1 + NDK/CMake), capture a first green build/test/lint, add lint/static analysis to CI (DV-RISK-010), add a Gradle preflight check (DV-RISK-014), and fix README drift (DV-RISK-012). CP-1: make terminal session events non-droppable (DV-RISK-001) and turn the Kotlin↔C error-kind ordinals into a tested contract (DV-RISK-008). The other P1 items remain scheduled: DV-RISK-002 in DV-03 and DV-RISK-009 in DV-07 (`DV00_DEVELOPMENT_ROADMAP.md`). Full details in [prompts/DV01_IMPLEMENTATION_PROMPT.md](prompts/DV01_IMPLEMENTATION_PROMPT.md).
