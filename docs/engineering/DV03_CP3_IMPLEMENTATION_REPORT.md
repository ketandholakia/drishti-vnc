# DV-03 CP-3 — Implementation Report

Checkpoint: **CP-3 — Prompt secret handling and screen privacy**
Risks: DV-RISK-002, DV-RISK-004, DV-RISK-016
Baseline: HEAD `6d99b08` (DV-02), 144 JVM tests, lint 0 errors, VERIFY-HOST PASS
Result: **HOST QUALIFIED — DEVICE ACCEPTANCE PENDING** (2026-12-20)

## Scope delivered

### DV-RISK-002 — secret prompt state (`SessionScreen.kt`)

- `SecretPrompt` (:921) and `PasswordPrompt` (:996): `value`/`password`, `save`
  and `submitted` moved from `rememberSaveable` to non-saveable
  `remember(promptId)`, keyed to the active prompt identity; rotation and
  process-state restore can no longer bring plaintext back.
- `DisposableEffect(promptId)` clears the text on prompt replacement, timeout,
  cancellation and on leaving the composition.
- Submission builds a `CharArray`, hands ownership to the ViewModel and zeroes
  the scratch copy; the composable clears its text immediately after
  submit/cancel.
- Callback signatures take `(PromptId, CharArray, Boolean)`; the
  `String`-based convenience overloads in `SessionViewModel` convert, zero on
  every rejection and preserve the DV-02 prompt-identity guarantees
  (`PromptId`/`PromptKind` matching) and the existing encrypted persistence
  path (`SecretsRepository`).

### DV-RISK-016 — secret hygiene (session + core + editor)

- `SessionPrompt.kt:39`: `SshSecretInput` rewritten on a mutable buffer with
  redacted `toString()`, content-based `equals`/`hashCode` (copies zeroed),
  `charsCopy()`, ownership-transferring `takeChars()` and idempotent `clear()`.
  Existing `(String, Boolean)` construction kept for compatibility; every copy
  is zeroable.
- `PromptCoordinator.supply`: rejected answers (stale id, mismatched kind,
  closed coordinator, broker refusal, answered-after-cancel/timeout/replacement)
  are zeroed via `clearIfSecret()` before returning `false`.
- `SessionViewModel`: SSH password (:298) and passphrase (:402) consumption
  clears the `SshSecretInput` in `finally` after persistence/auth extraction;
  `submitPassword(promptId, chars, save)` (:776) owns the buffer, zeroes it on
  rejection and supplies it to the broker in the persistence coroutine's
  `finally` (buffer never zeroed while the async consumer may read it);
  `disconnect()` (:955) nulls the cancelled `passwordBroker` for reconnect
  isolation. The three-attempt SSH passphrase policy is unchanged.
- `VncSession.onPasswordRequested` (:422): provider `CharArray` zeroed in
  `finally` on success, hook failure and provider exception; the returned
  `String` is documented as not erasable.
- `ProfileEditorScreen`: `pendingKeyText`/`pendingKeyName` are non-saveable
  `remember` and are cleared on dispose (:66 in the `DisposableEffect`) and
  after a successful encrypted save (:512).

### DV-RISK-004 — FLAG_SECURE screen privacy

- New `app/.../ui/SecureFlagOwners.kt`: pure-Kotlin token ownership per window
  (first token sets the flag, last release clears it, pre-existing flags owned
  by other components are never cleared, idempotent per token).
- New `app/.../ui/ScreenPrivacy.kt`: `WeakHashMap<Window, WindowState>`
  registry whose values hold no Window/Activity/View references; Compose
  `SecureScreen()` acquires a per-composition token in `DisposableEffect`
  (before first frame) and releases on dispose; window lookup supports
  activity windows and Compose dialog windows (`DialogWindowProvider`);
  flag mutation on the UI thread; cleanup idempotent.
- `secureDialogProperties()` returns `DialogProperties(securePolicy =
  SecureFlagPolicy.SecureOn)` (supported in the pinned Compose BOM
  2026.12.00 / ui 1.13.1) for sensitive Compose dialogs.
- Applied to `SessionScreen` (connecting sheet, all credential prompts, remote
  content — one shared window) and `ProfileEditorScreen` (credential and
  private-key entry).

### DV-02 report layout fix

- `reports/DV02_FINAL_VERIFICATION.html`: APK table uses `table-layout: fixed`
  with explicit column widths and `overflow-wrap: anywhere` on hash cells;
  SHA-256 values remain complete. Markup validated (well-formed, no stray
  end tags, both checksums present).

## Files changed

Production:
- `session/src/main/java/com/vittix/drishtivnc/session/SessionPrompt.kt`
- `session/src/main/java/com/vittix/drishtivnc/session/PromptCoordinator.kt`
- `session/src/main/java/com/vittix/drishtivnc/session/SessionViewModel.kt`
- `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/SessionScreen.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/SecureFlagOwners.kt` (new)
- `app/src/main/java/com/vittix/drishtivnc/ui/ScreenPrivacy.kt` (new)

Tests:
- `session/src/test/.../SecretHygieneTest.kt` (new, 19)
- `vnc-core/src/test/.../PasswordProviderHygieneTest.kt` (new, 5)
- `app/src/test/.../ui/SecureFlagOwnersTest.kt` (new, 8)
- `app/src/test/.../ui/SessionPromptStateContractTest.kt` (new, 4)
- `app/src/androidTest/.../ScreenPrivacyInstrumentedTest.kt` (new, 6)

Scripts/docs: `scripts/verify-host.sh` (baseline 180), the six DV03_CP3_*
documents, `docs/engineering/evidence/DV03-*.md`, risk register, risks.csv,
roadmap, engineering README, and the DV-02 HTML report.

## Verification summary

- `bash scripts/verify-host.sh --fresh` → exit 0, `VERIFY-HOST: PASS`
- JVM suites: **180/180** (vnc-core 57, session 77, data 19, app 27), 0 failures/errors
- Lint: 0 errors, 9 warnings, 2 hints (unchanged set)
- Debug APK 49,262,178 B SHA-256 `5cf36089750377bd7135535f2f170b8d78bc28d742bc9bdba1ad74e3f45a07ec`, signed, 16 KB OK
- AndroidTest APK 1,409,223 B SHA-256 `39d77c0e400cb241a3667b141938626b41dfc18b68f47fde8e258d5f04158b82`, signed
- Repeats: 10/10 iterations of `SecretHygieneTest` + `SecureFlagOwnersTest` (`--rerun-tasks`), exit 0
- `adb devices -l`: no device → device acceptance pending
- `git diff --check`: clean

## Out of scope (not started)

CP-4 (DV-RISK-003/019/020/021): plain-fallback confirmation, RFC 6125 trust
vectors, clipboard consent, CVE advisory record.
