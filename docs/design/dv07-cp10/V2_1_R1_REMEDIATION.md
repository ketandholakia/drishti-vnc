# Drishti VNC — DV-07 CP-10 V2.1-R1 Browser Validation Remediation

Prototype-only remediation of `mockups-v2.1.html` and `validate-v2.1.html` after the operator ran the V2.1 validation helper in a real browser. No Android source, Gradle configuration or V1/V2 prototype was modified. Nothing was committed or pushed.

## 1. Baseline (operator browser run)

| Item | Value |
|---|---|
| Evidence | `docs/design/dv07-cp10/drishti-v2.1-validation.json` (preserved as historical evidence) |
| Checks | 224 total — 176 passed, 48 failed (78.57 %) |
| Viewports | 320, 360, 375, 390, 411, 600, 840, 1280, 1920 px |
| Themes | light and dark |
| Thresholds at run time | full ≥ 345, compact ≤ 344, single row ≥ 240, tablet two-pane ≥ 760 |

Note: the JSON run predates the earlier V2.1 edits to the switch CSS and container thresholds; R1 re-examined each failure against the current files before correcting it.

## 2. Failure categories and confirmed causes

| # | Category | Failed checks | Confirmed cause |
|---|---|---|---|
| 1 | Switch touch targets | 18 (9 widths × 2 themes) | `.switch` was a 52 × 32 px button (the visible track itself), below the 48 px minimum height. |
| 2 | Disconnect outside toolbar | 18 (9 × 2) | Two causes: (a) standalone demo toolbars live in shrinkable flex items (`.state` in `.panel-row`) while `.toolbar-float` kept `max-width: calc(100% - 8px)`, so the toolbar box became narrower than its 315 px content and buttons overflowed; (b) the compact threshold (344 px) did not match real geometry — the five-button toolbar is 258 px and needs 242 px of container content, not 240 px, and the full toolbar needs 299 px, not 345 px. |
| 3 | Document horizontal overflow | 4 (320/360 px × 2 themes); scrollWidth 355 vs clientWidth 305/345 | `.grid`/`figure`/`.panel`/`.dash-body`/`.kbd` used implicit `auto` grid tracks with `min-width: auto`, so the 315 px demo toolbar (+40 px panel padding ≈ 355 px) set the page's minimum width; `.phone` (340 px) and cards could exceed narrow tracks. |
| 4 | Connection card overflow | 8 (320/360 px × 2 themes) | `.conn-main` was a grid with an implicit `auto` column, letting long hostnames/badges set the column width; `.conn-status` and `.badge` did not wrap; at 320 px the text column was only ~84 px wide. |
| 5 | Active modifier overlap | 4 (320 px × 2 themes) | `.mods` used `position: absolute; bottom: 84px` assuming a single-row toolbar; when the compact toolbar wrapped to two rows at 320 px its top edge reached the modifier row. |
| 6 | (Sub-cases of 2–4) | counted above | Scroll-container toolbars, narrow card metadata, hidden-control measurement — addressed inside categories 2–4. |

## 3. Applied corrections

### Task 1 — Switch touch targets

- `.switch` is now a transparent 60 × 48 px `<button>` (still `role="switch"`, `aria-checked`, same accessible names and toggle behaviour).
- The 52 × 32 px track is drawn by `.switch::before` (centered at `left: 4px`, vertically centered) and the 20 × 20 px thumb by `::after`; checked state moves the thumb with `translate(20px, -50%)`.
- Hover, focus-visible outline and light/dark tokens are preserved. The measured interactive element is now 60 × 48 px; the validation threshold (48 px) is unchanged.

### Task 2 — Toolbar geometry and overflow

Computed with `box-sizing: border-box`:

| Variant | Calculation | Width |
|---|---|---|
| Full (6 buttons + divider) | 6 × 48 + 6 gaps × 2 + divider (1 + 4 margin) + 8 padding + 2 border | **315 px** |
| Compact (5 buttons) | 5 × 48 + 4 gaps × 2 + 8 padding + 2 border | **258 px** |

`.toolbar-float { max-width: calc(100% - 8px) }` resolves against `.remote`'s padding box (content + 24 px), so:

- full fits when content ≥ **299 px** (`299 + 24 − 8 = 315`);
- compact single row fits when content ≥ **242 px** (`242 + 24 − 8 = 258`);
- below 242 px content the compact toolbar wraps to two centered rows (no shrink, no clipping).

Thresholds applied identically in CSS and the validator:

| Rule | Before | After |
|---|---|---|
| Full toolbar minimum content | 345 px | **299 px** |
| Compact toolbar maximum content | 344 px | **298 px** |
| Compact single-row minimum content | 240 px | **242 px** |
| `@container remote (width < …)` wrap | 240 px | **242 px** |
| `@container remote (max-width: …)` compact | 344 px | **298 px** |

Other fixes: `.toolbar-demo .toolbar-float { max-width: none; width: max-content }` so standalone demo toolbars keep their 48 px targets and scroll locally inside `.toolbar-demo` (`overflow-x: auto`); UI labels updated to 299 px / 242–298 px.

Boundary fixtures: `TOOLBAR_BOUNDARIES = [241, 242, 243, 297, 298, 299, 300, 343, 344, 345, 346]` (immediately below, at and above both corrected boundaries, plus the previously requested 343–346 cases).

### Task 3 — Document horizontal overflow

- `.page`, `.section`, `.section-head`, `.grid`, `figure`, `.panel`, `.dash-body`, `.kbd`, `.kbd-wrap`, `.state`, `.demo-card`, `.conn-main` now use explicit `grid-template-columns: minmax(0, 1fr)` instead of implicit auto tracks.
- `.page > *`, `.section > *`, `.grid > *`, `figure > *`, `.demo-card > *` get `min-width: 0; max-width: 100%`.
- `@media (max-width: 400px)`: `.page` horizontal padding drops from 16 px to 12 px.
- No global `overflow-x: hidden`; only `.toolbar-demo`, `.kbd-row` and the preview frame scroll locally.

### Task 4 — Connection cards

- `.conn-main { grid-template-columns: minmax(0, 1fr); max-width: 100% }`; `.conn-name`, `.conn-meta`, `.conn-status` get `min-width: 0; max-width: 100%; overflow-wrap: anywhere` (`.conn-meta` also `word-break: break-word`).
- `.badge` gets `flex-wrap: wrap; max-width: 100%; min-width: 0; white-space: normal`.
- New `@container screen (max-width: 300px)` (covers 320 px and 360 px viewports): dashboard horizontal padding 12 px, `.conn` padding 8 px, thumbnail 56 × 56, badge padding 4 px and badge icon hidden. Text column at 320 px is ~97 px instead of ~69–84 px.
- Long synthetic profile names and hostnames are unchanged; all five fixtures remain in the prototype.

### Task 5 — Modifiers and toolbar overlap

- New `.remote-bottom` shared bottom stack (`position: absolute; bottom: 12px; display: flex; flex-direction: column; align-items: center; gap: 8px`) wraps `.mods` and `.toolbar-float` in flow in the portrait session and the interactive demo. Modifiers always sit 8 px above the toolbar, whatever height the wrapped toolbar takes.
- Toolbar and modifiers inside the stack are `position: static`; landscape keeps its top-right modifier placement.
- `.demo-menu` moved to `top: 60px` so it cannot collide with a wrapped bottom toolbar.

### Task 6 — Preserved passing components

Certificate fingerprints (32-byte values, four-line 8-byte grouping, aria-labels, fixtures), keyboard key sizes and row-local scrolling, dialog containment, tablet breakpoint (759.98 / 760 px) and existing demo behaviour were not weakened or removed.

## 4. Validator improvements (`validate-v2.1.html`)

- Constants synced with CSS: `TOOLBAR_FULL_MIN = 299`, `TOOLBAR_COMPACT_MAX = 298`, `TOOLBAR_SINGLE_ROW_MIN = 242`, `TABLET_TWO_PANE_MIN = 760`.
- All 224 original checks and their thresholds are retained (no check removed or loosened); the toolbar boundary row now tests the 11 boundary widths above.
- New `overflowOwners(doc, win, theme)` diagnostic: when document overflow occurs, the failure detail names the deepest offending elements with selector, visible text/accessible name, parent selector, element and parent width, left/right positions, overflow pixels, viewport width and theme. Elements inside intentional horizontal scrollers are excluded.
- Toolbar failures now report button geometry, toolbar geometry, parent selector, container values, viewport and theme.
- Connection-card, overlap and clipped-control failures include geometry, viewport and theme.
- JSON and plain-text export unchanged.

## 5. Static verification (run on the final files)

| Check | Result |
|---|---|
| HTML tag balance (mockup, validator) | PASS |
| CSS variables defined (mockup, validator) | PASS |
| JS syntax `node --check` (mockup, validator) | PASS |
| Fingerprint fixtures (Node) | 15/15 PASS |
| Mockup fingerprint blocks | 6/6 PASS (unchanged 32-byte values) |
| CSS/validator threshold agreement (299 / 298 / 242 / 760) | PASS |
| Touch targets (48 px, switch 60 × 48, key 48 × 48, no shrink) | PASS |
| Containment rules (`minmax(0, 1fr)`, `min-width: 0`, no global overflow-x hidden) | PASS |
| Modifiers wrapped in `.remote-bottom` (2 of 3 `.mods`; landscape excluded) | PASS |
| `git diff --check` | exit 0 |

Static checks are **not** rendered verification. Browser rendering was not available in this environment.

## 6. Remaining browser verification

1. Open `docs/design/dv07-cp10/validate-v2.1.html` in a desktop browser (Chrome, Edge, Firefox or Safari; no server or install).
2. Select `mockups-v2.1.html` when prompted.
3. Click **Run validation**; all 9 viewport widths (320, 360, 375, 390, 411, 600, 840, 1280, 1920 px) × light/dark themes plus toolbar (241–346 px) and tablet (759–761 px) container boundaries execute in an iframe.
4. Confirm zero failures; use **Export JSON** / **Export text** and save the new evidence file.
5. Visually confirm at 320 and 360 px: wrapped toolbar with modifiers above it, connection card text readable, switch track centered; at 1280 px: full toolbar and tablet two-pane preview.

## 7. Production Android implications

- **Switch**: Compose `Switch` currently has a 48 dp minimum touch target via `minimumInteractiveComponentSize`; the prototype shows the 52 × 32 dp track inside a 60 × 48 dp hit area. Verify Android's default touch-target enforcement matches before changing any component.
- **Toolbar**: the 299 / 242 px thresholds are CSS geometry for the prototype; in Compose, derive the compact/full switch from `BoxWithConstraints` maxWidth and move Fullscreen into the overflow menu below ~300 dp content width. Five 48 dp targets + gaps need exactly 258 dp; two-row wrap below 242 dp content.
- **Modifiers/toolbar**: use a shared bottom `Column` (modifier row above toolbar) in the session overlay instead of independent absolute offsets.
- **Connection cards**: Compose `Row` with `Modifier.weight(1f)` for the text column and `Modifier.widthIn(min = 0.dp)` semantics; name/badge wrapping relies on `softWrap = true` and `overflow = TextOverflow.Visible` for fingerprints (no ellipsis).
- **No database or new application logic** is implied by R1; all changes are prototype/validator only.

## 8. Files changed

- `docs/design/dv07-cp10/mockups-v2.1.html`
- `docs/design/dv07-cp10/validate-v2.1.html`
- `docs/design/dv07-cp10/V2_1_REVIEW.md`
- `docs/design/dv07-cp10/V2_1_R1_REMEDIATION.md` (this file)

Untouched: `mockups.html`, `mockups-v2.html`, `drishti-v2.1-validation.json`, Android sources.
