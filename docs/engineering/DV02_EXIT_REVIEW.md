# DV-02 CP-2 Exit Review

Date: 2026-12-20
Branch: `main`, base `f385def9431f9745dc6d2c798fbee66f184d004c` + uncommitted CP-2 changes.

## Decision

**ACCEPTED — HOST QUALIFIED, DEVICE QUALIFICATION PENDING.**

CP-2 scope is implemented and verified on the Linux/WSL2 host. On-device/manual acceptance checks are **BLOCKED** (no device attached). Working-tree changes are intentionally uncommitted per the DV-02 prompt constraint.

## Acceptance criteria

| Criterion | Status | Evidence |
|---|---|---|
| Stale timeout answer cannot reach the next request (`PasswordBroker`, `PromptBroker`) | Met | Code + `PasswordBrokerTest` (7), `PromptBrokerTest` (4), `PromptIdentityTest` (16) |
| Answers bound to request identity/kind | Met | `PromptIdentity.kt`, `PromptCoordinator.kt`; `PromptIdentityTest` |
| SSH key-passphrase retry capped at 3 with clear message | Met | `SshKeyAuthFlow.kt` (`MAX_SSH_PASSPHRASE_ATTEMPTS = 3`); `SshPassphrasePolicyTest` (16) |
| Broker KDoc documents contract | Met | `PasswordBroker.kt`, `PromptBroker.kt` |
| Existing public broker API signatures preserved | Met | Suite compiles and all pre-existing tests pass unchanged |
| No existing tests weakened/deleted | Met | Only additions made; full suite 144/144 |
| Baseline recorded before edits | Met | 107/107 at `f385def` (DV-01-R3 evidence) |
| Full suite passes after edits | Met | 144/144, exit 0 |
| ≥10 repeated focused `--rerun` runs | Met | 10/10 exit 0, 580 session test executions |
| Lint 0 errors | Met | 0 errors, 9 warnings, 2 hints |
| Debug APK built and inspected (`aapt`, `apksigner`, `unzip -l`, `check-16kb.sh`) | Met | `evidence/DV02-apk-verification.md` |
| DV-RISK-022 / DV-RISK-025 closed with passing evidence | Met | Risk register + `inventory/risks.csv` updated |
| Deliverables written | Met | Report, exit review, 4 evidence files, roadmap/index, DV-03 prompt |
| Instrumented / on-device checks | **BLOCKED** | `adb devices -l` empty; manual checklist below |

## Manual on-device checklist (pending a device)

1. Trigger a VNC password or certificate prompt, let it time out, then start the next connection: the timed-out answer must not be submitted automatically; the new prompt must require fresh input.
2. Enter an incorrect SSH key passphrase three times: the connection fails with the exhaustion message ("SSH key passphrase attempts exhausted (3)") and no fourth prompt appears.
3. Cancel the SSH key passphrase prompt: the connection ends with the cancellation message and no further prompts.
4. Rotate the screen while a prompt is waiting: the pending prompt remains correct (id/kind) and a response still resolves it.

## Open items / follow-ups

- On-device checks above (blocked: no device/emulator attached).
- Host qualification is based on the uncommitted working tree; a local checkpoint commit remains for the user to request (DV-02 prompt says do not commit).
- Lint still reports 9 warnings / 2 hints (pre-existing, unchanged).
- DV-03 (CP-3/CP-4) is next; see `prompts/DV03_IMPLEMENTATION_PROMPT.md`.
