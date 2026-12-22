# DV-07 CP-10 — Component Architecture

## Before → after

`SessionScreen.kt` (1,619 lines) is split by demonstrated responsibility with
pure code motion (no behaviour change):

| File | Lines | Contents |
|---|---|---|
| `SessionScreen.kt` | 945 | Route, lifecycle/clipboard bridge, remote surface host, connecting/error sheet, disconnect dialog, `ImeInputField` |
| `SessionToolbar.kt` | 294 | `SessionToolbar`, `ScrollStrip`, `ExtraKeysRow`, `StickyKey`, extra-key tables |
| `SessionDialogs.kt` | 363 | `CertificatePrompt`, `SecretPrompt`, `PasswordPrompt` |
| `SessionPlatform.kt` | 100 | `openAppSettings`, phone clipboard helpers, biometric unlock launcher |

Public entry signature `SessionScreen(...)` is unchanged. `SessionViewModel`
ownership, prompt identity, secure-window ownership (`ScreenPrivacy`,
`SecureFlagOwners`), surface lifecycle, hardware keyboard and mouse routing,
and fullscreen behaviour are untouched.

## Boundaries

- `com.vittix.drishtivnc.ui` internal composables remain package-visible;
  extracted entry composables changed `private` → `internal`.
- Presentation helpers stay pure (`SessionPresentation`, `AdaptiveLayout`,
  `DrishtiTokens`) and are covered by JVM tests.
- No ViewModel is passed to leaf composables; leaves take state and lambdas.
- `RemoteSurfaceView` is still created once by the session host; high-frequency
  framebuffer updates are not routed through the toolbar/dialog files.

## Contract test updates

Because CP-9 source-contract tests scanned only `SessionScreen.kt`:
- `SessionUiContractTest.sessionScreen()` now concatenates `SessionScreen.kt`,
  `SessionToolbar.kt`, `SessionDialogs.kt`, `SessionPlatform.kt`; the CP-9
  assertions (no literal colours/sp/text, live-region error, ≥ 8
  `SessionControl`, theme light/dark schemes) are unchanged.
- `SessionPromptStateContractTest` scans `SessionScreen.kt` + `SessionDialogs.kt`
  and matches `fun SecretPrompt(` / `fun PasswordPrompt(`; secret-lifetime
  assertions are unchanged.
- `SessionUiContractTest` theme marker relaxed from `darkColorScheme()` to
  `darkColorScheme(` because CP-10 passes brand tokens into the scheme.
