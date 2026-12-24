# DV-07 CP-10 — Accessibility and Localization Matrix

Host-side requirements are asserted by CP-9/CP-10 tests. Runtime checks require
a device under DV-10. Emulator results from CP-17H are named as such; see
`DV07_CP17_H_EXIT_REVIEW.md`.

| Requirement | Host evidence | Runtime status |
|---|---|---|
| ≥ 48 dp touch targets | `SessionControl.kt` `sizeIn(minWidth = 48.dp, minHeight = 48.dp)`; contract test ≥ 8 uses | Emulator audit pass (cp-17h) |
| Semantic roles / descriptions | CP-9 `SessionControl` `Role.Button`, localized labels via `stringResource` | Emulator audit pass (cp-17h); pending TalkBack |
| Toggle state descriptions | `selected` + `stateDescription` in toolbar/extra keys | Pending TalkBack |
| Error live region | Assertive live region preserved in session error and certificate prompts (source contract) | Pending TalkBack |
| Reading order / focus traversal | Explicit focus requesters on prompts; 48 dp rows | Pending device |
| No secret-bearing descriptions | Password fields masked; secret state non-saveable (`SessionPromptStateContractTest`) | Pending device |
| Theme contrast | `SessionColorsTest` (32 pairs ≥ 4.5/3), `DrishtiTokensTest` (light/dark pairs ≥ 4.5, focus ≥ 3) | n/a (static) |
| Typography scale | `DrishtiTypography` all ≥ 12 sp; system font scaling preserved | Emulator pass at 1.3/1.5/2.0 (CP-17H) |
| Long translated labels | Toolbar/key rows scroll horizontally; dialogs use full-width fields | Pending device |
| RTL readiness | `Row` layouts use start/end padding patterns via Compose defaults; no hard-coded left/right in new files | Pending device |
| No text clipping / overlap | Scrollable rows and dialogs | Emulator audit pass (cp-17h); pending phone |
| No hard-coded colours/strings/sp in session UI | CP-9 source contract extended to all session files | n/a (static) |

## Planned runtime matrix (DV-10)

Widths: 320, 360, 411, 600, 840, 1280 dp.
Font scale: 1.0, 1.3, 1.5, 2.0.
Orientations: portrait and landscape; split-screen and resizable windows where
the device supports them.
