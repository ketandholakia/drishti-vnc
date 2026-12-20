# DV-03 CP-3 — Test Matrix

All 36 new JVM tests plus the 6 new instrumented tests map to CP-3
requirements. The 144 pre-existing JVM tests are preserved unchanged.

## JVM regression tests (executed on host)

### `session/src/test/.../SecretHygieneTest.kt` — 19 tests

| Case | Scenario | Requirement |
|---|---|---|
| cp3S01 | `SshSecretInput.toString()` redacts secret | DV-RISK-016 secret-free representation |
| cp3S02 | `clear()` zeroes owned buffer, idempotent | Buffer cleanup |
| cp3S03 | `takeChars()` transfers ownership, input left cleared | Ownership transfer |
| cp3S04 | Constructor copies caller buffer | Ownership isolation |
| cp3S05 | `equals` compares content, `toString` leaks nothing | Representation |
| cp3S06 | Stale identity supply rejected and cleared; valid supply accepted | Stale response rejection / prompt replacement |
| cp3S07 | Mismatched-kind supply rejected and cleared | Stale response rejection |
| cp3S08 | Duplicate supply clears second secret | Rejection cleanup |
| cp3S09 | Cancelled prompt rejects late secret and clears it | Prompt cancellation |
| cp3S10 | Timed-out prompt rejects late secret and clears it | Prompt timeout |
| cp3S11 | Replaced prompt rejects old prompt's secret | Prompt replacement |
| cp3S12 | Closed coordinator rejects and clears secret | Lifecycle |
| cp3S13 | `PasswordBroker` timeout rejects/zeroes late supply | Timeout cleanup |
| cp3S14 | `PasswordBroker.cancel()` zeroes stored secret | Cancellation cleanup |
| cp3S15 | Duplicate `PasswordBroker.supply` zeroes second buffer | Rejection cleanup |
| cp3S16 | `PasswordBroker.request` transfers ownership once | Consumption cleanup |
| cp3S17 | Old and new broker isolated across disconnect/reconnect | Disconnect/reconnect isolation |
| cp3S18 | `finally` clears buffer on consumer exception | Exception-path cleanup |
| cp3S19 | 8 concurrent supplies: one wins, all losers zeroed | Concurrency |

### `vnc-core/src/test/.../PasswordProviderHygieneTest.kt` — 5 tests

| Case | Scenario | Requirement |
|---|---|---|
| cp3V01 | Provider buffer zeroed after `onPasswordRequested` | Consumption cleanup |
| cp3V02 | Each callback zeroes its own buffer | Repeated consumption |
| cp3V03 | Null provider returns null | Edge case |
| cp3V04 | Auth hook throwing returns null without consuming | Exception path |
| cp3V05 | Provider throwing returns null | Exception path |

### `app/src/test/.../ui/SecureFlagOwnersTest.kt` — 8 tests

| Case | Scenario | Requirement |
|---|---|---|
| cp3P01 | First acquire sets flag | Screen privacy |
| cp3P02 | Nested acquire keeps flag; last release clears | Nested ownership |
| cp3P03 | Pre-existing flag preserved | Existing flags preserved |
| cp3P04 | Repeated acquire idempotent, repeated release no-op | Repeated acquisition/release |
| cp3P05 | Release without acquire is no-op | Idempotent cleanup |
| cp3P06 | Re-acquire after release sets flag again | Lifecycle |
| cp3P07 | Closing dialog token does not release session token | Dialog/session nesting |
| cp3P08 | 8 threads x 200 acquire/release cycles stay consistent | Concurrency |

### `app/src/test/.../ui/SessionPromptStateContractTest.kt` — 4 tests

| Case | Scenario | Requirement |
|---|---|---|
| cp3U01 | `SecretPrompt`/`PasswordPrompt` use `remember(promptId)`, `DisposableEffect`, clearing, no `rememberSaveable` | Saved-state exclusion |
| cp3U02 | Prompt callbacks take `CharArray`, not `String` | Mutable buffer handoff |
| cp3U03 | `SessionScreen` and `ProfileEditorScreen` apply `SecureScreen()`; key text cleared | Sensitive screen wiring |
| cp3U04 | `SshSecretInput` is not a data class and overrides `toString()` | Secret-free representation |

## Instrumented tests (compiled; device execution pending)

`app/src/androidTest/.../ScreenPrivacyInstrumentedTest.kt` — 6 tests:

| Case | Scenario | Requirement |
|---|---|---|
| cp3I01 | `SecureScreen` sets FLAG_SECURE and clears on dispose | Sensitive screen lifecycle |
| cp3I02 | Pre-existing FLAG_SECURE survives release | Existing flags preserved |
| cp3I03 | Nested `SecureScreen` keeps flag until last releases | Nested ownership |
| cp3I04 | Activity recreation re-applies protection | Activity recreation |
| cp3I05 | Repeated `ScreenPrivacy.acquire/release` idempotent | Repeated acquisition/release |
| cp3I06 | Compose `Dialog` with `secureDialogProperties()` has FLAG_SECURE on its own window | Dialog window protection |

Instrumentation execution status: **pending** — no Android device/emulator
attached. See `DV03_CP3_DEVICE_ACCEPTANCE.md`.

## Coverage notes

- Asynchronous credential persistence ownership is verified by code review of
  `SessionViewModel.submitPassword(promptId, chars, save)` (independent
  persistence snapshot, buffer not zeroed while the IO consumer reads it,
  broker supply in `finally`) and the broker/cancellation tests above; a full
  ViewModel persistence test would require an Android runtime and is listed
  under device acceptance.
- Immutable `String` snapshots are explicitly not claimed to be erased; see
  `DV03_CP3_SECRET_LIFETIME.md`.
- Synthetic credentials only are used in all tests.
