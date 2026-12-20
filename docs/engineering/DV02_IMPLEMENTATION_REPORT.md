# DV-02 CP-2 Implementation Report — Prompt Answer Identity and Bounded SSH Passphrase Retries

Date: 2026-12-20
Branch: `main`
Base checkpoint: `f385def9431f9745dc6d2c798fbee66f184d004c` (DV-01 final reconciliation; DV-01 checkpoint `1a593e7` is an ancestor)
Status: implemented and host-verified; working-tree changes not committed (per DV-02 prompt constraint).

## Objective

Eliminate stale prompt answers after a timeout and unbounded SSH key-passphrase retry loops; pin broker semantics with deterministic JVM tests.

## Changes

### 1. Broker timeout / stale-answer fix (DV-RISK-025)

- `session/src/main/java/com/vittix/drishtivnc/session/PasswordBroker.kt`
- `session/src/main/java/com/vittix/drishtivnc/session/PromptBroker.kt`

A timed-out or cancelled request clears its pending state. A late `supply()` with no live waiter is ignored (returns `false`), so the next `request()` can never receive a stale password, certificate decision or other answer. One-shot prompt brokers accept a `PromptId` + `PromptKind` so answers can be matched to the request that produced them. Existing public API signatures used by callers are preserved (new identity parameters are overloads/defaults). KDoc on the broker contract (valid answers, cancellation, timeout, close) was updated to match.

### 2. Prompt identity and coordinator

- `session/src/main/java/com/vittix/drishtivnc/session/PromptIdentity.kt` (new)
  - `PromptId` — process-wide monotonic id; `PromptKind` — certificate, SSH password, SSH passphrase, unlock secrets, VNC password; `PendingPrompt` — id + kind + prompt.
- `session/src/main/java/com/vittix/drishtivnc/session/PromptCoordinator.kt` (new)
  - Owns the single active blocking prompt. Each prompt gets a fresh id and kind; `supply(id, kind, value)` resolves only the active prompt when both id and kind match, so answers from replaced prompts, earlier connection attempts, other prompt types or cancelled prompts are rejected. Exposes `pending: StateFlow<PendingPrompt?>`; `close()` releases any waiter.

### 3. Bounded SSH key-passphrase retries (DV-RISK-022)

- `session/src/main/java/com/vittix/drishtivnc/session/SshKeyAuthFlow.kt` (new)
  - `MAX_SSH_PASSPHRASE_ATTEMPTS = 3`; classification of `SshKeyLockedException` vs permanent key failure; outcomes `Connected`, `Cancelled`, `Exhausted(attempts)`, `Failed(kind, message)`; clear exhaustion/cancellation messages; per-sequence attempt counter reset and cleanup of pending prompt state.
- `session/src/main/java/com/vittix/drishtivnc/session/SessionViewModel.kt`
  - SSH connection path uses the bounded flow (replacing the unbounded `while (true)` re-prompt loop); 3 failed passphrase attempts or cancellation end the connection with a clear message.
- `session/src/main/java/com/vittix/drishtivnc/session/SshTunnel.kt`
  - Exposes key-lock vs permanent failure to the flow.
- `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`
  - Identity-aware one-shot prompt plumbing; prompt answers routed through the coordinator with the active id/kind; stale answers are dropped.

## Tests

| Test class | Cases | Notes |
|---|---|---|
| `session/.../PasswordBrokerTest.kt` | 7 | 3 new/updated broker tests (supply after cancel, supply after timeout, one-shot semantics) |
| `session/.../PromptBrokerTest.kt` | 4 | 2 new: `timeoutClearsPendingStateAndRejectsLateSupply`, `supplyBeforeArmIsRejected` |
| `session/.../PromptIdentityTest.kt` | 16 | new: ids, stale/replaced/wrong-kind rejection, late answer after timeout, close/cancel release |
| `session/.../SshPassphrasePolicyTest.kt` | 16 | new: cap 3, exhaustion message, cancel, failed key, failed backend, counter reset, cleanup |

No existing tests were weakened or deleted. Earlier DV-01 tests (including the six restored by `f385def`) all still pass.

## Verification (all run on the final working tree in this task)

See `evidence/DV02-build-results.md`, `evidence/DV02-test-results.md`, `evidence/DV02-lint-results.md`, `evidence/DV02-apk-verification.md`.

| Check | Result |
|---|---|
| Preflight | exit 0 |
| Full JVM suite (baseline before CP-2 at `f385def`: 107/107) | **144/144** (vnc-core 52, session 58, data 19, app 15), 0 failures/errors/skipped |
| Repeated focused session runs (`--rerun`, 10x) | 10/10 exit 0, 58 tests each (580 executions) |
| Lint (4 modules) | 0 errors, 9 warnings, 2 hints (same totals as DV-01 baseline) |
| Debug APK | 49,255,376 B, SHA-256 `9ee6e5262e1305e574d263ff86e1733cc00302fb22db37a7a549b38276583761`, v2 signed, 4 ABIs in badging (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`), 16 KB aligned, 11/11 `.so` `OK 0x4000` |
| Instrumentation APK | compiles: 1,336,947 B, SHA-256 `a5afd59ec6da92c400c39ecd5aabbc234b578a5e1e5968826a3d00241067a4a4`, v2 signed |
| `git diff --check` | clean |
| Device (`adb devices -l`) | no device attached — on-device / instrumented checks **BLOCKED** (manual checklist in `DV02_EXIT_REVIEW.md`) |

## Assumption

`MAX_SSH_PASSPHRASE_ATTEMPTS = 3` — the prompt and risk register said "e.g., 3"; three attempts per key authentication sequence was chosen and is pinned by `SshPassphrasePolicyTest`.
