# DV-07 CP-17 — Before/After Component Inventory

Baseline comparison for CP-17 subphases A and B (Android baseline `99f77f5`,
design baseline `485d230`).

## Design system (Phase A)

| Area | Before (CP-10) | After (CP-17-A) |
|---|---|---|
| App tokens | 17 semantic roles (core colours, status, toolbar, focus) | +14 V2.1-R2 roles (primary/secondary containers, surface-2/3 tones, muted, divider, error/connected/warning containers) |
| Elevation | none | `DrishtiElevation` levels 1 dp and 6 dp |
| Theme schemes | primary/secondary/background/surface/outline/error | + primaryContainer, onPrimaryContainer, secondaryContainer, onSecondaryContainer, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest, surfaceTint, outlineVariant, errorContainer, onErrorContainer |
| Icons | none (Material icons only inside session) | `DrishtiIcons` 14 monoline vectors matching prototype SVG symbols |
| Buttons | ad hoc Material buttons in screens | `DrishtiIconButton` (48 dp), `DrishtiPrimaryButton`, `DrishtiSecondaryButton` (min 48 dp) |
| Switch | none | `DrishtiSwitch` (≥48 dp touch area, 52 dp track minimum) |
| Badges | none | `DrishtiBadge` with OK/WARN/ERROR/NEUTRAL tones |
| Thumbnail | raw `Image`/placeholder box inside card | `ConnectionThumbnail` with bitmap or server-icon gradient fallback |
| Search | plain `OutlinedTextField` with floating label | `DrishtiSearchField` (48 dp pill, clear action, focus border, min-width 0) |
| Empty / loading / error | inline `Text` only | `DrishtiEmptyState`, `DrishtiLoadingState` (accessible skeleton), `DrishtiErrorBanner` (polite live region, optional retry) |
| Adaptive helpers | width classifier, content cap, session gutter | + dashboard gutter (16/20/24 dp) and dashboard content cap |

## Connection dashboard (Phase B)

| Element | Before | After |
|---|---|---|
| Header | `Text("Drishti VNC")` + `TextButton("About")` (hardcoded strings) | "Connections" title + 48 dp About icon button (string resources, `aboutButton` tag kept) |
| Search | `OutlinedTextField(weight(1f))`, hardcoded label | `DrishtiSearchField` full width, clear button, placeholder, string resources (`searchField`, `searchClear`) |
| Add action | inline `Button("Add")` next to search | 48 dp+ primary FAB bottom-end (`addProfile` tag kept) |
| Card layout | single fixed Row, image 120 dp wide | Container-aware: STACKED < 300 dp, COMPACT 300–380 dp, WIDE ≥ 381 dp (`BoxWithConstraints`) |
| Thumbnail | fixed bitmap/Box | 56/60/84 dp by layout; decoded PNG or server-icon gradient fallback; decoded on `lastUsedAt` change |
| Name | single-line text | `titleMedium`, up to two lines (`Ellipsis` only beyond two lines) |
| Address | plain host:port text | Monospace tabular numerals, full wrap (no maxLines/ellipsis), IPv6 bracketed |
| Metadata | username/quality text | Stored metadata line + security badge (TLS required / TLS preferred / Unencrypted allowed) + SSH tunnel badge |
| Actions | card click + inline Edit/Delete `TextButton`s | Card click + 48 dp connect button + 48 dp overflow `DropdownMenu` with Edit and Delete (`editProfile`, `deleteProfile` tags kept) |
| Delete confirmation | `AlertDialog` with hardcoded strings | `AlertDialog` with string resources, 48 dp actions, error-coloured confirm (`confirmDelete` kept) |
| States | "No connections" text / search-miss text | Loading skeleton; empty state with Add action; empty search state naming query with Clear action; fade transition 180/120 ms |
| Layout | 720 dp cap, no adaptive gutter | Safe-drawing + IME insets, adaptive gutter, 720 dp cap, compact/medium/expanded single readable column |
| Strings | hardcoded English | `strings.xml` (`connection_*`) |
