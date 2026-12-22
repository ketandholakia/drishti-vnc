# Drishti VNC — Android Design System (DV-07 CP-10 / V2.1-R2 baseline)

This document is the Android adoption contract derived from the
browser-validated `mockups-v2.1.html` prototype and the already-merged CP-10
Android tokens. CSS pixels are **not** translated blindly into dp: targets are
expressed in dp for Android, adaptive behaviour uses Compose constraints,
available window width and system insets, and text sizes are sp so system font
scaling applies.

## 1. Colour system — indigo primary, teal secondary

Brand: indigo primary `#3949AB` (light) / `#B4BAFF` (dark); teal secondary
`#00796B` (light) / `#4DB6AC` (dark). The light secondary was darkened from
the proposed `#00897B` (≈4.1:1 on white) to `#00796B` (≈5.0:1) for WCAG AA
text contrast.

### Android tokens (implemented, `DrishtiTokens.kt` / `DrishtiTheme.kt`)

| Role | Light | Dark |
|---|---|---|
| primary | `#3949AB` | `#B4BAFF` |
| onPrimary | `#FFFFFF` | `#0B1A66` |
| secondary | `#00796B` | `#4DB6AC` |
| onSecondary | `#FFFFFF` | `#003731` |
| background | `#F7F8FC` | `#111318` |
| onBackground / onSurface | `#111318` | `#E6E8EF` |
| surface | `#FFFFFF` | `#171A21` |
| surfaceContainer | `#EEF0F8` | `#1F232C` |
| outline | `#74777F` | `#8E9199` |
| connected / secureConnection | `#146C2E` | `#6DD58C` |
| connecting | `#0B57D0` | `#A8C7FA` |
| disconnected | `#5F6368` | `#9A9AA0` |
| warning / unencryptedConnection | `#8F4E00` | `#FFD54F` |
| error | `#B3261E` | `#FFB4AB` |
| toolbarBackground | `#F7F7F2` | `#1B1B1F` |
| activeModifier / onActiveModifier | `#FFD54F` / `#1B1B1F` | `#FFD54F` / `#1B1B1F` |
| focusIndicator | `#0B57D0` | `#A8C7FA` |

### Prototype tokens (V2.1 mockup, for reference)

Light: primary-container `#DEE0FF`, on-primary-container `#0B1A66`,
secondary-container `#B2DFDB`, on-secondary-container `#003731`, surface-2
`#EEF0F7`, surface-3 `#E3E6F0`, muted `#545A66`, outline `#5B606B`, divider
`#D5D9E3`, connected-container `#D3F1DC`, warning-container `#FFE2BF`,
error-container `#FFDAD6`. Dark: primary-container `#2A3796`, on-primary-container
`#DEE0FF`, secondary-container `#00504A`, on-secondary-container `#B2DFDB`,
surface-2 `#292E38`, surface-3 `#343A46`, muted `#A9AFBD`, outline `#8E95A5`,
divider `#363C48`, connected-container `#1E3F2A`, warning-container `#4A3312`,
error-container `#5C1A16`. Session screens use the fixed dark session palette
(`SessionColors.kt`): bg `#0F1115`, surface `#1B1D23`, text `#F1F2F6`,
accent `#B4BAFF`, teal `#4DB6AC`.

Container tokens without an Android counterpart yet (primary-container,
on-primary-container, surface-2/3, muted, divider, *-container status tints)
are adoption targets for subphase A of the next phase; the prototype values
above are the approved source.

## 2. Typography

Single scale (`DrishtiTypography`, CP-9), system font, no decorative faces:

| Style | Size / line height | Weight |
|---|---|---|
| titleLarge | 22 / 28 sp | SemiBold |
| titleMedium | 20 / 26 sp | SemiBold |
| bodyLarge | 16 / 24 sp | Normal |
| bodyMedium | 14 / 20 sp | Normal |
| bodySmall | 13 / 18 sp | Normal |
| labelLarge | 14 / 20 sp | Medium |
| labelMedium / labelSmall | 12 / 16 sp | Medium |

Prototype scale 11/12/14/16/20/24 px maps onto these styles; the 11 px tier is
deliberately not carried over (CP-9 raised 11 sp labels to ≥ 12 sp).
Hostnames, ports and certificate fingerprints use a monospace family with
tabular numerals. All text styles are sp and reflow under system font scaling.

## 3. Spacing, radius, elevation

- Spacing scale (`DrishtiSpacing`): 4, 8, 12, 16, 20, 24, 32 dp
  (prototype also uses a 48 px step for page-level insets; map to 32 dp +
  system bar insets on Android).
- Corner radius (`DrishtiRadius`): 8 (small control), 12 (standard component),
  16 (card), 20 (prominent surface). Prototype uses 10/20 px; the approved
  Android scale is the four-step 8/12/16/20 above.
- Elevation: two levels — level 1 for cards/chips (subtle shadow or tonal
  surface), level 2 for the floating session toolbar and dialogs. No
  decorative gradients.

## 4. Touch targets, states and motion

- Minimum interactive target **48 × 48 dp** (`SessionControl` enforces it with
  `Role.Button` and `contentDescription`). Switches keep a ~52 × 32 dp visual
  track inside a ≥ 48 dp interactive area (prototype: 60 × 48 px button).
- Every control exposes hover, focus-visible, active and disabled states;
  focus indicator contrast ≥ 3:1 (`focusIndicator` token, tested).
- Motion: 120–240 ms for feedback, 240–400 ms for layout, transform/opacity
  only, `prefers-reduced-motion` equivalent via
  `LocalAccessibilityManager`/animator duration scale; one signature moment
  per screen at most.

## 5. Responsive toolbar behaviour

Container-aware, derived from intrinsic widths — not viewport width:

- Full toolbar (6 direct controls: Keys, Extra, Scroll, Fit, Fullscreen,
  Disconnect): needs **315 px** container content width.
- Compact toolbar (5 controls: Keyboard, Mouse mode, Fit, More, Disconnect —
  fullscreen moves into the More/overflow menu): needs **258 px**.
- Below 258 px: wrapped compact fallback, no shrinking below 48 dp, no
  clipping; fullscreen exit stays reachable from the overflow menu.
- On Android, container width comes from the actual composable constraints
  (`BoxWithConstraints` / `constraints.maxWidth` including system insets and
  display cutouts), never from `LocalConfiguration` screen width alone —
  phone previews on desktop and split-screen must classify correctly.
- Portrait/landscape: one scrollable row in landscape; the wrapped fallback on
  very narrow portrait containers.

## 6. Connection cards

- Compact thumbnail 56–64 dp (larger where space permits); flexible text
  column with effective `minmax(0, 1fr)` semantics (Compose: `weight(1f)` +
  `widthIn(min = 0.dp)`); profile names may wrap to two lines; long hostnames
  wrap (never ellipsized for security-relevant values); status/security
  indicators remain readable; favourite star unclipped; action button ≥ 48 dp.
- Below ~300 dp container width: stacked card layout (thumbnail + name row,
  then full-width metadata rows).

## 7. Dialogs — certificate and authentication

- Certificate identity: the changed fingerprint is shown in full in four
  8-byte groups, monospace, wrapping (no ellipsis, no truncation); the
  previously trusted fingerprint is a neutral, clearly labelled block (no
  strikethrough); the new fingerprint gets distinct emphasis; Cancel remains
  prominent. Accessibility descriptions preserve the complete value.
- Authentication prompts: title, supporting text, single full-width secure
  field, 48 dp checkbox rows, primary + secondary actions, scrollable content,
  error text with live region; secrets stay request-scoped and non-saveable.

## 8. Keyboard and modifiers

- Extended keyboard keys: minimum 48 × 48 dp with spacing; row-local
  horizontal scrolling only (never page-level overflow); keys are never
  compressed below minimum.
- Modifier keys (Ctrl, Alt, Shift, Meta) show a clear selected state
  (`activeModifier`/`onActiveModifier`), visible focus, and release-safe
  sticky semantics; active-modifier indicators are laid out in the shared
  bottom container above the toolbar, never absolutely positioned over it.

## 9. Adaptive layouts

Window width classes (`AdaptiveLayout.kt`), from available window width:

| Class | Width | Session | List / forms |
|---|---|---|---|
| COMPACT | < 600 dp | single surface, scrollable rows | full width, 16 dp gutter |
| MEDIUM | 600–839 dp | single surface, 16 dp gutter | content capped 720 dp, centred |
| EXPANDED | ≥ 840 dp | single surface, 24 dp gutter | content capped 720 dp, centred |

Tablet/list-detail two-pane (840 dp+, prototype 760 px breakpoint) is
specified and mocked; application to production composables is future
subphase work.

## 10. Accessibility and font scaling

- All text in sp; layout must survive 1.3×, 1.5× and 2.0× font scale without
  clipping (dialog content scrolls; cards wrap).
- TalkBack: `Role.Button`/`Role.Switch` semantics, `contentDescription` on
  icon-only controls, live region on blocking errors.
- Contrast: all text pairs ≥ 4.5:1 in both themes (JVM-tested), focus
  indicators ≥ 3:1.
- Device-side validation of all of the above is DV-10 scope and remains
  pending.
