# DV-03 CP-3 — Secret Lifetime and Buffer Ownership

Scope: DV-RISK-002, DV-RISK-016. Authoritative description of how credential
material moves through the UI, prompt layer, view model and core callback, and
who zeroes it.

## Ownership rules

1. Every transferred `CharArray` has exactly one owner at a time. Ownership is
   either retained by the producer, transferred by an explicit call
   (`SshSecretInput.takeChars`, `PasswordBroker.supply`, `PromptCoordinator.supply`)
   or dropped by zeroing.
2. A buffer is never zeroed while an asynchronous consumer may still read it.
   Where persistence and authentication need the value independently, each
   side gets its own copy and its own cleanup responsibility.
3. Rejection paths zero the secret before returning `false`.
4. Consumers using `finally` guarantee cleanup on exceptions and cancellation.
5. JVM `String` values are immutable and are **not** claimed to be erased.
   They are kept to the shortest scope required by the platform APIs (Android
   Keystore encryption API, sshj, native RFB password callback).

## Secret flows

| Secret | Transient copy | Owner while in flight | Cleared by | Residual immutable String |
|---|---|---|---|---|
| Prompt input text (Compose `TextField`) | `String` `value`/`password` | `SecretPrompt`/`PasswordPrompt` composable, keyed by `promptId`, non-saveable `remember` | `DisposableEffect(promptId)` on prompt replacement/timeout/leaving composition; cleared on submit and cancel before forwarding | The Compose `TextField` String itself cannot be zeroed; state is dropped immediately after submit/cancel/dispose |
| Submitted prompt input | `CharArray` scratch in UI + owned copy in `SshSecretInput` | UI scratch zeroed right after `onSubmit`; `SshSecretInput` copy owned by coordinator → consumer | `PromptCoordinator.supply` zeroes on stale id, mismatched kind, closed coordinator, replaced/cancelled/timed-out prompt, or broker refusal; `SessionViewModel` clears in `finally` after persistence/auth | One `String` snapshot per required API call (`input.value`) |
| VNC password | `CharArray` `submitPassword(promptId, chars, save)` | ViewModel on entry; rejected → zeroed in `submitPassword`; accepted → transferred to `PasswordBroker` | `PasswordBroker.cancel()`/timeout/duplicate supply zeroes; waiter owns the array and `VncSession.onPasswordRequested` zeroes it in `finally` after `String(chars)` | One `String` for the native RFB handshake; one transient `String(chars)` snapshot for encrypted persistence when saving (not zeroable) |
| VNC password persistence | `String` built from the auth buffer inside the IO coroutine | `SecretsRepository` (Android Keystore-backed encrypted storage) | Encrypted at rest by the repository; the in-memory String is not claimed to be erased | Yes (encrypted storage API) |
| SSH password (VNC-over-SSH tunnel) | `SshSecretInput` | Coordinator → `SessionViewModel.openSshTunnel` | Zeroed in `finally` after `applySshPasswordSave` and password extraction; `PromptCoordinator` zeroes rejected/stale inputs | `SshTunnelRequest.password` String required by sshj |
| SSH key passphrase | `SshSecretInput` | Coordinator → passphrase prompt closure in `SessionViewModel` | Zeroed in `finally` after `applySshPassphraseSave` and `SshPassphraseAnswer.Submitted` construction; the three-attempt policy in `SshKeyAuthFlow` is unchanged | `SshPassphraseAnswer.Submitted.passphrase` String required by sshj key loader |
| Imported SSH private key text | `pendingKeyText` String in `ProfileEditorScreen` | Composable state only, keyed to the profile id | `DisposableEffect(key)` on dispose/rotation; cleared on main thread after successful encrypted save | Compose String limitation; never stored in `rememberSaveable` |
| Saved-secret unlock | `SshSecretInput` / unlock answer | Coordinator | Rejected answers zeroed by coordinator; unlock flow is non-secret boolean/lifecycle path | n/a |

## Async persistence and authentication isolation

`SessionViewModel.submitPassword(promptId, chars, save)`:

- The authentication buffer (`chars`) stays owned by the ViewModel until
  `broker.supply(chars)` in the coroutine's `finally`, after persistence
  completes. It is not zeroed while the persistence step still needs it.
- Persistence reads its own `String(chars)` snapshot inside the IO coroutine;
  the snapshot is passed to `SecretsRepository.put` and not captured outside
  that closure.
- Rejection before launch zeroes `chars` immediately.

`SessionViewModel.submitSshPassword/Passphrase(CharArray)` pass ownership to a
`SshSecretInput`, which takes a defensive copy so the UI scratch buffer can be
zeroed immediately; the coordinator owns the copy and zeroes it on every
rejection path.

## Broker and coordinator guarantees

- `PromptCoordinator.supply`: rejects and zeroes stale ids, mismatched kinds,
  closed coordinators, duplicate supplies and answers arriving after
  cancellation/timeout/replacement (via broker refusal or missing active).
- `PasswordBroker`: rejects and zeroes duplicate/late supplies; `cancel()`,
  close, timeout and already-consumed states zero any stored buffer.
- `VncSession.onPasswordRequested`: zeroes the provider-owned array in
  `finally`, including when the authentication hook or provider throws.
- `SessionViewModel.disconnect()` cancels brokers and drops the obsolete
  `passwordBroker` reference so a reconnect creates a fresh, isolated latch;
  a stale answer aimed at the old broker is rejected and zeroed.

## Known limitations

- Immutable JVM Strings (TextField input, sshj password/passphrase arguments,
  native callback return value, encrypted-store input) cannot be erased
  deterministically; only mutable buffers are zeroed.
- Zeroing is best-effort against JIT copy/GC relocation; it shortens lifetime
  rather than guaranteeing physical memory erasure.
- The native C layer receives its own copy across JNI.
