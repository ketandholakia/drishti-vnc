# DV-07 CP-17C — Profile Editor Functionality Matrix

Date: 2026-12-23 (UTC)
Baseline: `main` at `bb886361a6b0acf0500b6da9aba8e18de6b528c2`

## 1. Fields, defaults and persistence

| Capability | Before (CP-17 A/B) | After (CP-17C) | Persistence path |
|---|---|---|---|
| Profile name | `profileName` text field, required | Same tag, required, inline error + focus; lives in Connection details card | `ConnectionProfile.name` via `ProfileRepository.save` |
| VNC host | `profileHost`, required, single flat form | Same tag, adaptive Host/Port row (stacks on narrow or large font), inline error + focus | `ConnectionProfile.host` |
| VNC port | `profilePort`, text field, default `5900`, validated 1..65535 | Same tag/default/validation, adaptive row | `ConnectionProfile.port` |
| Username | `profileUsername`, optional | Same tag, optional | `ConnectionProfile.username` |
| VNC password saving | `saveVncPassword` switch (credential ref preserved/cleared by existing logic) | Same tag and semantics; inside Authentication section; explicit kept/will-save/will-remove summary | `saveVncPassword` + `vncPasswordRef` |
| Biometric requirement | `requireBiometric` switch | Same tag and semantics | `requireBiometric` |
| Security policy | Radio rows `security-<key>` | Same tags, radio group with `selectableGroup` + `Role.RadioButton` | `ConnectionProfile.security` |
| Clipboard policy | Radio group `clipboardPolicyGroup`, `clipboardPolicy_<key>` | Same tags inside Clipboard and advanced settings | `ConnectionProfile.clipboardPolicy` |
| View quality | Radio rows `quality-<key>` | Same tags inside Display and performance | `ConnectionProfile.quality` |
| SSH enable | `sshEnabled` switch | Same tag, section summary on/off | `ConnectionProfile.sshEnabled` |
| SSH host/port/username | `profileSshHost`, `profileSshPort`, `profileSshUsername` | Same tags; adaptive SSH host/port row; username required when SSH enabled | `sshHost`, `sshPort`, `sshUsername` |
| SSH authentication mode | `sshAuth-password` / `sshAuth-key` | Same tags, radio group | `sshAuthMode` |
| SSH password saving | `sshSavePassword` switch | Same tag | `sshSavePassword` / credential ref |
| SSH private key | `importSshKey`, `sshKeyStatus`, remove/replace, 64 KB cap, PEM/PuTTY check | Same tags and logic; replacement staged under a distinct ref and committed in one profile update; old key removed only after the save references the new key; failed save cleans staged key; key text/passphrase never in saved state | `sshKeyRef` / pending key |
| SSH key passphrase saving | `sshSavePassphrase` switch | Same tag | `sshSavePassphrase` / credential ref |
| SSH host key trust | `sshHostKeyFingerprint`, `forgetSshHostKey` | Same tags; forgetting clears fingerprint on save; pin snapshotted before IO | `sshHostKeyFingerprint` |
| VNC certificate fingerprint | Shown from existing profile, cleared when host changes | Preserved unless connection details change (unchanged logic) | `certFingerprint` |
| Advanced settings summary | Flat form | `profile_advanced_expand`/collapse with summary reflecting credential state | UI-only |

## 2. Validation and defaults

| Item | Rule | Status |
|---|---|---|
| Name | Non-blank | Preserved |
| Host | Non-blank, no whitespace | Preserved |
| Port | Integer 1..65535 | Preserved |
| SSH username | Required when SSH enabled | Preserved |
| SSH host/port | Host blank falls back to VNC host; port 1..65535 | Preserved |
| SSH key required | Key auth with no saved or pending key is rejected | Preserved and explicitly validated |
| First-error focus | Focus moves to the field matching the error; `requestFocus` + `bringIntoView` | Retained and wired to inline errors |

## 3. Screen behavior

| Behavior | Before | After |
|---|---|---|
| Layout structure | Single scrolling form | Six V2.1 section cards: Connection details, Authentication, Security, SSH tunnel, Display and performance, Clipboard and advanced settings |
| Actions | Save / Cancel / Delete at end | Sticky bottom action bar with 48 dp targets; Delete only on existing profile |
| Error presentation | Single error text | Inline field errors plus `liveRegion` error summary (`profileError`) |
| Theming | Material 3 theme | Light/dark `DrishtiTheme`, indigo/teal tokens, spacing/radius/elevation tokens |
| Accessibility | Basic labels | Section headings, switch/radio roles, 48 dp targets, expandable state descriptions, error live region |
| Duplicate save guard | Not present | Save disabled while saving; back blocked during save; in-flight state resets on rotation |
| Saved state | Non-secret form state only | Same; credentials, key text and passphrases excluded |

## 4. Preservation statement

No profile editor field, validation rule, default value or persistence path was removed. Room schema, native protocol behavior, approved HTML baseline and CP-17 A/B dashboard code are unchanged.
