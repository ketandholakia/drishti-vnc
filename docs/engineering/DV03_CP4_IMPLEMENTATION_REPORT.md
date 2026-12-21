# DV-03 CP-4 Implementation Report — Transport Security, Certificate Identity and Clipboard Privacy

Date: 2026-12-21
Base commit: `6e5b4559e9a090fe058483823566c4c9d94a88df`
Status: Host qualified; on-device qualification BLOCKED (no device attached).

## Scope

| Risk | Improvement | Status |
|---|---|---|
| DV-RISK-020 | Explicit pre-auth confirmation before plaintext fallback; `ENCRYPTED_ONLY` hard-blocks | Mitigated (host) |
| DV-RISK-021 | Certificate validity window and RFC 6125 / 9525 hostname identity checks | Mitigated (host) |
| DV-RISK-003 | Four-mode clipboard consent, session-scoped policy, background pause, echo suppression, revoke control | Mitigated (host; device pending) |
| DV-RISK-019 | Advisory review record and native patch provenance | Mitigated (recurring procedure) |

## Implementation

- **Unencrypted transport consent (DV-RISK-020):** native patch `2002_unencrypted_transport_consent.patch` adds `ConfirmUnencryptedAuth` to libvncclient; the client invokes it after protocol negotiation but before any credentials are sent. Denial fails closed with the new Kotlin-only error kind `TRANSPORT_CONSENT_DENIED`. `SessionViewModel` maps `ALLOW_UNENCRYPTED` to allow, `ENCRYPTED_ONLY` to hard block, `PREFER_ENCRYPTED` to a one-time consent prompt (`SessionPrompt.UnencryptedTransport`), and trusts any host-key-verified SSH tunnel. `SessionScreen` renders the confirmation copy.
- **Certificate identity and validity (DV-RISK-021):** `Security.kt` validates `notBefore`/`notAfter` before any trust or pin decision (`CertificateEvaluation.Invalid` with `expired`/`notYetValid`), parses SAN dNSName / iPAddress entries, performs RFC 6125 / 9525 matching (exact, single left-most wildcard only over a partial non-`xn--` label, IP literals normalised, SAN presence disables CN fallback, trailing dot ignored).
- **Clipboard consent (DV-RISK-003):** `ClipboardPolicy` (Room column via migration 2→3, legacy `clipboardEnabled=true` maps to `BIDIRECTIONAL`) with four modes: disabled, upload only, download only, bidirectional. `ClipboardSessionPolicy` enforces per-attempt direction, background pause, echo suppression, size limit, stale-attempt rejection and revoke. `SessionScreen` gates push/pull on the session policy and shows a tappable clipboard badge that stops sharing. `ProfileEditorScreen` replaces the boolean switch with an explicit four-choice selector and persists both the policy key and legacy flag.
- **Advisories (DV-RISK-019):** `DV03_CP4_ADVISORY_REVIEW.md` records the scheduled review and provenance of the pinned libvncserver and patches.

## Files changed

- `vnc-core/src/main/java/com/vittix/drishtivnc/core/Security.kt`, `VncSession.kt`, `NativeCallbacks.java`
- `native/src/vnc_jni.c`, `native/patches/libvncserver/2002_unencrypted_transport_consent.patch`, `native/patches/libvncserver/series`
- `session/src/main/java/com/vittix/drishtivnc/session/SessionPrompt.kt`, `PromptIdentity.kt`, `SessionViewModel.kt`, `ClipboardSessionPolicy.kt`
- `data/src/main/java/com/vittix/drishtivnc/data/ClipboardPolicy.kt`, `ConnectionProfile.kt`, `DrishtiDatabase.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`, `ProfileEditorScreen.kt`
- `app/src/androidTest/java/com/vittix/drishtivnc/SessionTestDriver.kt`
- Tests: `vnc-core/.../SecurityTest.kt`, `SessionContractsTest.kt`, `session/.../ClipboardSessionPolicyTest.kt`, `data/.../ClipboardPolicyTest.kt`
- `scripts/verify-host.sh` expected counts updated to 59 / 87 / 22 / 27.

## Verification (2026-12-21)

- `bash scripts/verify-host.sh --fresh`: PASS (exit 0)
  - JVM tests: 195/195 (vnc-core 59, session 87, data 22, app 27)
  - Android lint: 0 errors, 9 warnings, 2 hints
  - Debug APK: 59,592,918 bytes, SHA-256 `edab793797e525aa4ec74529b483629fa6b34009b5e2ce082afa11dc05ed28b7`, signature verified
  - androidTest APK: 1,409,429 bytes, SHA-256 `607308d78115121844cb9e3ad3bbe766d6006fe6dfd25bdd5a4e5f1f33999dd6`, signature verified
  - 16 KB ELF alignment: OK
- 10 repeated focused reruns of `SecurityTest`, `ClipboardSessionPolicyTest`, `ClipboardPolicyTest`: see `evidence/DV03-test-results.md`.
- `adb devices -l`: no device attached; instrumented and on-device checks remain BLOCKED.

## Known limitations

- Kotlin `String` clipboard text and certificate fields cannot be zeroed (JVM string internals); buffers are avoided where ownership is ours.
- Per-transfer heuristic detection of OTP/secret clipboard content is not implemented; consent is per-session (profile policy) plus an explicit tap to send from the toolbar and a one-tap stop badge. Auto-push is gated by the configured upload direction and pauses in background.
- Native patch `2002` paths were corrected to `src/libvncclient/...`; clean builds apply `series` in order.
