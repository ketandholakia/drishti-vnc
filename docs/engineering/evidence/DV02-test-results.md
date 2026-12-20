# DV-02 CP-2 — Test Results

## Full JVM suite (final working tree)

Command: `bash scripts/run-gradle.sh --no-daemon :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest` (part of the combined Gradle invocation in `DV02-build-results.md`), exit 0.

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 52 | 0 | 0 | 0 |
| session | 58 | 0 | 0 | 0 |
| data | 19 | 0 | 0 | 0 |
| app | 15 | 0 | 0 | 0 |
| **Total** | **144** | **0** | **0** | **0** |

## Repeated focused runs

Command: `:session:testDebugUnitTest --rerun`, 10 iterations, each via `scripts/run-gradle.sh --no-daemon`.

| Iteration | Exit | Session tests | Failures | Errors |
|---|---|---|---|---|
| 1 | 0 | 58 | 0 | 0 |
| 2 | 0 | 58 | 0 | 0 |
| 3 | 0 | 58 | 0 | 0 |
| 4 | 0 | 58 | 0 | 0 |
| 5 | 0 | 58 | 0 | 0 |
| 6 | 0 | 58 | 0 | 0 |
| 7 | 0 | 58 | 0 | 0 |
| 8 | 0 | 58 | 0 | 0 |
| 9 | 0 | 58 | 0 | 0 |
| 10 | 0 | 58 | 0 | 0 |

Total: 10/10 runs exit 0; 580 focused test executions, 0 failures/errors.

## CP-2 test coverage

| Test class | Cases | Covers |
|---|---|---|
| `PasswordBrokerTest` | 7 | request/supply, cancel, timeout, duplicate supply, **supply after cancel**, **supply after timeout** |
| `PromptBrokerTest` | 4 (2 new: `timeoutClearsPendingStateAndRejectsLateSupply`, `supplyBeforeArmIsRejected`) | **DV-RISK-025** direct broker timeout stale-answer regression |
| `PromptIdentityTest` | 16 | request identity (monotonic id), stale-response rejection, coordinator single-pending/close semantics, late response after timeout |
| `SshPassphrasePolicyTest` | 16 | **DV-RISK-022** attempt cap 3, exhaustion failure message, cancellation, counter reset per sequence, key error classification, cleanup |

## Instrumented / on-device

**BLOCKED** — `adb devices -l` showed no attached device. Manual checks required on a device:

1. Let a VNC password/trust prompt time out, then trigger the next prompt: the stale answer must not auto-submit.
2. Enter a wrong SSH key passphrase three times: the flow stops with a clear failure message and no fourth prompt.
3. Cancel the passphrase prompt: connection ends with a cancellation message and no further prompts.
