# DV-07 CP-10 — Drishti Design System

Direction: modern professional remote-desktop utility — restrained, high
hierarchy, quiet chrome during sessions, one accent, calm neutrals.

Implementation: `app/src/main/java/com/vittix/drishtivnc/ui/DrishtiTokens.kt`,
wired into `DrishtiTheme.kt` (`LightColorScheme`, `DarkColorScheme`,
`LocalDrishtiAppColors`). Session surfaces keep `SessionColors.kt` tokens.

## Colour tokens (semantic)

| Token | Light | Dark |
|---|---|---|
| primary | `#3949AB` | `#B4BAFF` |
| onPrimary | `#FFFFFF` | `#0B1A66` |
| secondary | `#00796B` | `#4DB6AC` |
| onSecondary | `#FFFFFF` | `#003731` |
| background | `#F7F8FC` | `#111318` |
| onBackground | `#111318` | `#E6E8EF` |
| surface | `#FFFFFF` | `#171A21` |
| onSurface | `#111318` | `#E6E8EF` |
| surfaceContainer | `#EEF0F8` | `#1F232C` |
| outline | `#74777F` | `#8E9199` |
| connected / secureConnection | `#146C2E` | `#6DD58C` |
| connecting | `#0B57D0` | `#A8C7FA` |
| disconnected | `#5F6368` | `#9A9AA0` |
| warning / unencryptedConnection | `#8F4E00` | `#FFD54F` |
| error | `#B3261E` | `#FFB4AB` |
| toolbarBackground | `#F7F7F2` | `#1B1B1F` |
| toolbarContent | `#1B1B1F` | `#F5F5F5` |
| activeModifier | `#FFD54F` | `#FFD54F` |
| onActiveModifier | `#1B1B1F` | `#1B1B1F` |
| focusIndicator | `#0B57D0` | `#A8C7FA` |

The candidate secondary `#00897B` has ≈4.1:1 contrast against white, below
WCAG AA for text; it was darkened to `#00796B` (≈5.0:1) for the light
text/control role. Primary `#3949AB` and both backgrounds were kept as
proposed.

## Spacing and corner scales

`DrishtiSpacing`: 4, 8, 12, 16, 20, 24, 32 dp (`xs`…`xxxl`).
`DrishtiRadius`: 8 (small control), 12 (standard component), 16 (card),
20 (prominent surface).

## Typography

`DrishtiTypography` (CP-9) remains the single scale; all styles ≥ 12 sp;
system font scaling is preserved. No decorative gradients or new shadows.

## Contrast validation

`DrishtiTokensTest` (CP-10):
- `cp10T01` / `cp10T02`: every foreground/background pair in light and dark ≥ 4.5:1.
- `cp10T03`: focus indicator vs surface and background ≥ 3:1.
- `cp10T04`: spacing and radius scales match the spec exactly.
