# DV-07 CP-10 — Test Matrix

## New JVM tests (13)

| ID | Class | Assertion |
|---|---|---|
| cp10T01 | `DrishtiTokensTest` | Light app token text pairs ≥ 4.5:1 |
| cp10T02 | `DrishtiTokensTest` | Dark app token text pairs ≥ 4.5:1 |
| cp10T03 | `DrishtiTokensTest` | Focus indicator vs surface/background ≥ 3:1 (light/dark) |
| cp10T04 | `DrishtiTokensTest` | Spacing (4–32) and radius (8–20) scales match spec |
| cp10A01 | `AdaptiveLayoutTest` | Width < 600 dp → COMPACT |
| cp10A02 | `AdaptiveLayoutTest` | Width 600–839 dp → MEDIUM |
| cp10A03 | `AdaptiveLayoutTest` | Width ≥ 840 dp → EXPANDED |
| cp10A04 | `AdaptiveLayoutTest` | Content max width caps medium/expanded at 720 dp |
| cp10A05 | `AdaptiveLayoutTest` | Session gutter grows 8 → 16 → 24 dp |
| cp10A06 | `AdaptiveLayoutTest` | Widths 320/360/375/390/411/599 → COMPACT, 600/720/768/839 → MEDIUM, 840/1280 → EXPANDED; 599.99/600 and 839.99/840 boundaries |
| cp10A07 | `AdaptiveLayoutTest` | Content max width at 320/375/411/599 = window width, 600 = 600, 720/839/840/1280 = 720 dp |
| cp10A08 | `AdaptiveLayoutTest` | For widths 1–2560 dp: max width > 0, ≤ window, ≤ 720 at ≥ 600 dp, monotonic non-decreasing |
| cp10A09 | `AdaptiveLayoutTest` | Session gutter 8 dp at 320/599, 16 dp at 600/839, 24 dp at 840/1280 |

## Preserved CP-9 tests

- `SessionColorsTest` (9): session light/dark contrast pairs unchanged.
- `SessionUiContractTest` (12): now scans the four split session files; same
  assertions (no literal colours/sp/strings, live regions, ≥ 8 controls,
  light/dark theme schemes).
- `SessionPromptStateContractTest` (4): scans `SessionScreen.kt` +
  `SessionDialogs.kt`; secret prompts stay non-saveable and submit mutable
  buffers with the same signatures.
- `SessionAccessibilityInstrumentedTest` (4, instrumentation): unchanged,
  compiled into instrumentation APK, pending device execution.

## Behaviour preservation

Pure code motion for `SessionToolbar`, `ScrollStrip`, `ExtraKeysRow`,
`StickyKey`, `CertificatePrompt`, `SecretPrompt`, `PasswordPrompt` and the
platform helpers; verified line-by-line against the original before removal.
