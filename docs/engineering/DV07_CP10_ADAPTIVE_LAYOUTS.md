# DV-07 CP-10 — Adaptive Layouts

Classification uses available window width in dp, not device type or
orientation (`AdaptiveLayout.kt`, `rememberWindowWidthDp` via
`LocalConfiguration.screenWidthDp`).

| Class | Width | Session | Connection list / forms |
|---|---|---|---|
| COMPACT | < 600 dp | Single remote surface; horizontally scrollable toolbar rows; sheets scroll inside the window | Full-width content, 16 dp gutter |
| MEDIUM | 600–839 dp | Same single surface; wider session gutter (16 dp) | Content capped at 720 dp, centred |
| EXPANDED | ≥ 840 dp | Same single surface; gutter 24 dp | Content capped at 720 dp, centred |

Rules preserved:
- Connection behaviour, scaling/fit mode and viewport are independent of width.
- Portrait ↔ landscape reclassifies from the new width without recreating the
  session (window width is not stored in saved state).
- System bars and display cutouts use existing `safeDrawing` / `imePadding`
  insets; fullscreen hiding remains owned by `ImmersiveMode`.
- Compact layouts have no sideways page scroll: only toolbar and key rows
  scroll horizontally inside their own containers.

Implemented in CP-10: classifier (`AdaptiveLayout.classify`,
`contentMaxWidthDp`, `sessionGutterDp`), `rememberAdaptiveContentMaxWidth`,
connection list width cap/centring. Session gutter and two-pane list/profile
layout are specified and mocked, not yet applied to production composables.

Tests: `AdaptiveLayoutTest` (cp10A01–cp10A09), including the required widths
320 / 360 / 375 / 390 / 411 / 600 / 840 / 1280 dp, the 599/600 and 839/840
boundaries, content-cap invariants over 1–2560 dp and session gutters. These
are deterministic policy tests only; they do not prove rendered behaviour on a
device (pending DV-10).
