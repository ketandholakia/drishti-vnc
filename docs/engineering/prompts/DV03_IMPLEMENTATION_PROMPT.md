# DV-03 Implementation Prompt — Defensive Security and Credential Management (CP-3, CP-4)

You are a senior Android/Kotlin and security engineer working on **Drishti VNC** in a Linux/WSL2 environment.

## 1. Project Context

- DV-00 baseline is committed.
- DV-01 (CP-0, CP-1, R1, R2, R3) is conditionally accepted (host qualified, device qualification pending).
- DV-02 CP-2 (prompt answer identity, stale-answer fix, bounded SSH passphrase retries) is host qualified and pending commit; `PromptCoordinator` / `PromptIdentity` own prompt identity. Do not reimplement it.
- DV-03 closes DV-RISK-002, 003, 004, 016, 019, 020, 021 in two checkpoints: CP-3 (prompt secret handling and screen privacy) and CP-4 (downgrade policy, trust vectors, clipboard consent, advisories).

## 2. Ground Rules

- Use the opened repository as working directory; resolve root with `git rev-parse`.
- Read `docs/engineering/DV00_DEVELOPMENT_ROADMAP.md` (DV-03 section), `DV00_RISK_REGISTER.md`, and `DV00_SECURITY_REVIEW.md` before editing.
- Run the baseline suite before editing: `bash scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest`.
- Do not weaken/delete existing tests; do not commit/push/reset/clean unless asked.
- On-device checks only if `adb devices -l` shows an authorized device; otherwise mark BLOCKED with a manual checklist.

## 3. CP-3 Scope — Prompt Secret Handling and Screen Privacy

Risks: DV-RISK-002, DV-RISK-004, DV-RISK-016.

- Replace `rememberSaveable` with `remember` in `PasswordPrompt` / `SecretPrompt` (`app/.../ui/SessionScreen.kt`), clearing state on dismiss/answer; zero `CharArray` buffers after `broker.supply`; document Kotlin `String` limits.
- Set `FLAG_SECURE` on the session window while a session is active (`MainActivity.kt` / session host); clear on teardown.
- Do not save secret prompt input in saved state across configuration change/process death.
- Tests: state cleared/dismissed and absent from saveable state; `FLAG_SECURE` window flag assertion (instrumented where Compose/window flags require a device); JVM tests for any pure helper extracted.

## 4. CP-4 Scope — Downgrade Policy, Trust Vectors, Clipboard Consent, Advisories

Risks: DV-RISK-003, DV-RISK-020, DV-RISK-021, DV-RISK-019.

- Explicit one-time confirmation before falling back to plain VNC under `PREFER_ENCRYPTED` (or stricter default `ENCRYPTED_ONLY`), with clear copy.
- RFC 6125 hostname/chain verification test vectors (`vnc-core/.../Security.kt`, `SecurityTest.kt`): wildcards, IDN, IPv4/IPv6 SAN, CN fallback, expired chain.
- Clipboard sync becomes an explicit per-transfer or per-session user action; copying a secret/OTP must not upload without consent.
- Add scheduled CVE advisory review record and patch-provenance note for native pins (`native/versions.cmake`, security docs).

## 5. Required Verification

- Baseline + after: full JVM suite; at least 10 repeated focused `--rerun` runs of changed tests.
- `:app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug` — 0 errors.
- `:app:assembleDebug` and inspect APK (`aapt`, `apksigner verify`, `unzip -l`, `scripts/check-16kb.sh`).
- `adb devices -l` before any instrumented test; mark BLOCKED if none.
- Report only commands actually run with real exit status and counts.

## 6. Required Deliverables

- `docs/engineering/DV03_IMPLEMENTATION_REPORT.md`
- `docs/engineering/DV03_EXIT_REVIEW.md`
- `docs/engineering/evidence/DV03-build-results.md`, `DV03-test-results.md`, `DV03-lint-results.md`, `DV03-apk-verification.md`
- Updated `DV00_RISK_REGISTER.md`, `inventory/risks.csv` (close 002/003/004/016/019/020/021 only with passing evidence or documented recurring procedure)
- Updated `DV00_DEVELOPMENT_ROADMAP.md`, `docs/engineering/README.md`, `README.md` security section
- `docs/engineering/prompts/DV04_IMPLEMENTATION_PROMPT.md`
