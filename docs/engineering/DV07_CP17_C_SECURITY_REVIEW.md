# DV-07 CP-17C — Profile Editor Security Review

Date: 2026-12-23 (UTC)
Scope: `app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt`,
`ProfileEditorSections.kt`, `ProfileEditorPresentation.kt`, `DrishtiIcons.kt`,
`app/src/main/res/values/strings.xml` and the CP-17C tests.

## 1. Screen protection

- The profile editor stays inside the existing FLAG_SECURE owner contract
  (`SecureFlagOwners` / `ScreenPrivacy`); CP-17C neither adds nor removes a
  secure-flag owner, and no screenshot was captured from the protected editor.
- No WebView or HTML embedding is used; all UI is native Jetpack Compose.
- `ScreenPrivacyInstrumentedTest` passed 6/6 on the final emulator run,
  including protected-screen checks; FLAG_SECURE was never disabled.

## 2. Secret handling

- Credentials, private key text and passphrases are held only in transient
  `remember` state (not `rememberSaveable`) and are excluded from saved-state
  bundles and navigation arguments; the source contract test
  `cp17C12_editorPreservesSecurityHardeningContract` enforces this.
- In-flight save state (`saving`) is also non-saveable, so a rotated
  composition cannot restore a disabled state; the old composition drops key
  text on dispose.
- Private key import keeps the existing 64 KB cap, PEM/PuTTY detection and
  encrypted storage path (`SecretsRepository.sshKeyKey(id)`); key text is
  cleared from memory after successful encrypted storage.
- Existing credential references (`vncPasswordRef`, `sshPasswordRef`,
  `sshKeyPassphraseRef`, `sshKeyRef`) are carried over on save unless the user
  explicitly removes or disables them, matching the previous editor.
- Removing a key, disabling password saving, or changing host/SSH host still
  clears the corresponding stored secret or trusted fingerprint; flags, key
  removal and host-key pin are snapshotted before background IO.

## 3. Failure handling and state integrity

- Validation runs through `ProfileRepository.validate` before any write; the
  first invalid field receives focus and an inline error with a live-region
  summary.
- `saving` guards against duplicate submits; the save button is disabled and
  back is blocked while a write is in progress.
- New-profile key storage failure rolls back the inserted profile row so a
  retry cannot create a duplicate.
- Existing-profile key replacement is staged under a distinct secret
  reference when the active standard slot is occupied, and the profile is
  saved once with the staged reference. If that write fails or is cancelled
  before commit, the staged key is removed and the old key/profile remain
  intact. The old key and passphrase are removed only after the profile
  references the replacement.
- Null-safe secret cleanup avoids masking save failures.
- Room schema and native protocol behavior are unchanged.

## 4. Accessibility and privacy presentation

- Errors use `liveRegion` and visible text, not colour alone.
- Switch and radio rows expose `Role.Switch` / `Role.RadioButton` inside a
  `selectableGroup`; interactive targets are at least 48 dp; expandable
  sections expose expanded/collapsed state descriptions.
- No analytics, logging or telemetry of editor input was added.

## 5. Residual risks

- Physical-device TalkBack, rotation during in-flight save and biometric
  re-prompt behaviour are covered by existing device acceptance and remain
  pending on hardware.
- The protected editor cannot produce runtime screenshots; visual review of
  the editor relies on Compose runtime layout/semantics measurements plus the
  approved V2.1 design baseline.
