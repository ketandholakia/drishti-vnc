# Drishti VNC — CP-17 Design Adoption Matrix

Status of V2.1-R2 design elements in production Android UI after CP-17
subphases A and B (2026-12-22, baseline `485d230` / `99f77f5`).
Statuses: **adopted** (in production code, host-verified), **compiled**
(in production code + instrumentation compiled, not executed on device),
**deferred** (future subphase), **prototype-only** (not authorised).

## Design system (Phase A)

| Design element | Status | Location |
|---|---|---|
| Indigo/teal palette + semantic tokens (incl. containers, muted, divider) | adopted | `ui/DrishtiTokens.kt` |
| Material 3 light/dark schemes with container roles | adopted | `ui/DrishtiTheme.kt` |
| Typography hierarchy (existing CP-9 scale) | adopted | `ui/DrishtiTheme.kt` |
| Spacing scale 4–32 dp | adopted | `DrishtiSpacing` |
| Radius scale 8/12/16/20 dp | adopted | `DrishtiRadius` |
| Elevation hierarchy (2 levels) | adopted | `DrishtiElevation` |
| Monoline icon set matching prototype SVG symbols | adopted | `ui/DrishtiIcons.kt` |
| Icon buttons (48 dp), primary/secondary buttons (≥48 dp) | adopted | `ui/DrishtiComponents.kt` |
| Switch with ≥48 dp touch target | adopted | `DrishtiSwitch` |
| Status badges (OK/WARN/ERROR/NEUTRAL) | adopted | `DrishtiBadge` |
| Connection thumbnails with fallback | adopted | `ConnectionThumbnail` |
| Search field component | adopted | `DrishtiSearchField` |
| Empty, loading skeleton, accessible error states | adopted | `DrishtiEmptyState`, `DrishtiLoadingState`, `DrishtiErrorBanner` |
| Adaptive layout helpers (width classes, gutters, caps) | adopted | `ui/AdaptiveLayout.kt` |

## Connection dashboard (Phase B)

| Design element | Status | Notes |
|---|---|---|
| Modern header + About action | adopted | String resources, 48 dp target |
| Search with existing filter behaviour + clear action | adopted | Uses existing `ProfileRepository.filter` |
| Responsive connection cards (stacked / compact / wide) | adopted | Pure policy in `ConnectionPresentation`, container-aware |
| Thumbnail: saved frame or gradient server fallback | adopted | Device-rendered check pending |
| Name (2 lines) + monospace host:port (IPv6 bracketed, no ellipsis) | adopted | |
| Stored metadata + security policy badge + SSH tunnel badge | adopted | Derived only from stored fields |
| Accessible contextual action menu (Edit / Delete) | adopted | 48 dp menu items, destructive colour |
| Add-connection FAB | adopted | 48 dp+, string resource label |
| Empty profile state, empty search state, loading skeleton | adopted | |
| Light/dark appearance | adopted | Token driven |
| Adaptive phone/landscape/tablet single column + gutters + 720 dp cap | adopted | Two-pane list/detail deferred (subphase G) |
| Restrained fade state transition | adopted | 180 ms in / 120 ms out, opacity only |
| Rendered visual parity vs HTML mockup | emulator, compared 2026-12-24 | `DV07_CP17_DEVICE_ACCEPTANCE.md` |
| TalkBack / font scale / rotation device checks | font scale and rotation pass on emulator; TalkBack open | `DV07_CP17_DEVICE_ACCEPTANCE.md` |

## Deferred to later CP-17 subphases

| Element | Subphase | Dependency |
|---|---|---|
| Profile editor grouped-card modernisation | C | Done, see `DV07_CP17_C_EXIT_REVIEW.md` |
| Session floating toolbar compact/overflow variant and shared bottom container | D | **adopted 2026-12-24** (`DV07_CP17_D_EXIT_REVIEW.md`); device acceptance pending |
| Extended keyboard redesign and modifier styling | E | Done, see `DV07_CP17_E_EXIT_REVIEW.md` |
| Certificate/auth dialog styling (neutral previous fingerprint block, new emphasis) | F | Done, see `DV07_CP17_F_EXIT_REVIEW.md` |
| Expanded two-pane list/detail, landscape/two-pane session layouts | G | Done, see `DV07_CP17_G_EXIT_REVIEW.md` |
| Accessibility/performance sweep and visual comparison | H, I | H done, see `DV07_CP17_H_EXIT_REVIEW.md`; I emulator qualified, open items in `DV07_CP17_DEVICE_ACCEPTANCE.md` |

## Prototype-only (explicitly not implemented; require separate approval)

| Feature | Why deferred | Requirement if approved |
|---|---|---|
| Favourites (star, filter by favourite) | Not in CP-10/CP-17 authorised scope; no stored field | Room schema change + migration + exported schema + tests |
| Persistent recent metadata (relative "last connected" text, dedicated recent model) | Existing recent ordering preserved; new persistence not authorised | Room schema change if new fields/tables |
| Grid/list view preference | No stored preference; UI toggle nonfunctional without persistence | DataStore preference + product approval |
| Search filter button/chips (security/SSH facets) | No defined semantics beyond existing search filter | Product approval; can be computed in memory |
| Synthetic status ("Connected", live activity) | Would be fabricated data | Never — status must come from real session state |
| Tabbed/tablet workflow sketches beyond approved layouts | Outside approved V2.1-R2 adoption scope | Separate approval |
