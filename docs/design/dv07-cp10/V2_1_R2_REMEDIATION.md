# Drishti VNC — DV-07 CP-10 V2.1-R2 Browser Validation Remediation

Prototype-only remediation of `mockups-v2.1.html` and `validate-v2.1.html` after the V2.1-R1 browser run. No Android source, Gradle configuration, dependencies or V1/V2 prototype was modified. Nothing was committed or pushed.

## 1. Baselines

| Run | Total | Passed | Failed | Pass rate |
|---|---|---|---|---|
| V2.1 original | 224 | 176 | 48 | 78.57 % |
| V2.1-R1 | 224 | 202 | 22 | 90.18 % |

R1 evidence: `docs/design/dv07-cp10/drishti-v2.1-r1-validation.json` (preserved as historical evidence). The original V2.1 JSON is also untouched.

## 2. Remaining failure categories and root causes

| # | Category | Failed checks | Root cause |
|---|---|---|---|
| 1 | Filter connections button 36 × 48 | 18 (9 viewports × 2 themes) | `.icon-btn` had `width/height: var(--touch)` but no `min-width`, `min-height` or `flex`; as a flex item in `.searchrow` next to the flexible `.search` field it shrank horizontally to 36 px. |
| 2 | Office Workstation card overflow at 320 px | 2 (1 viewport × 2 themes) | At 320 px the list card's text column was 97 px wide (thumbnail 56 + action 48 + gaps 16 + card padding/border 18 inside a 235 px card). The flex name row (`conn-name-text` + 18 px star + 8 px gap) and the long hostname token could exceed 97 px (`scrollWidth 113`). The `@container screen (max-width: 300px)` rule tightened padding but kept the single text column. |
| 3 | Interactive toolbar breakpoint expectation | 1 | The interaction check still asserted compact at a "320 px container" — valid for the old 345/344 px breakpoint, but under R1's 298/299 px rule (and R2's 315/314 px rule) a 320 px content container is full. The test also derived its expectation from the switch position it was testing rather than from the contract. |
| 4 | Toolbar boundary aggregate | 1 (widths 242, 243, 299, 300 failed) | The R1 arithmetic (`content + 24 − 8`) ignored that `.remote-bottom` was absolutely inset to `.remote`'s padding box (content + 24) and then padded 4 px per side with the toolbar's own `max-width: calc(100% - 8px)`: available width was actually `content + 8`, so full needed 307 px and compact needed 250 px — not 299 / 242. |

## 3. Corrections

### Task 1 — Filter connections button

- `.icon-btn` now has `width/height/min-width/min-height: var(--touch)` (48 px) with `flex: 0 0 var(--touch)` and `box-sizing: border-box`; the measured interactive button is 48 × 48 px in both themes, dashboard instances and interactive demo.
- `.searchrow` gets `min-width: 0; max-width: 100%` with `.searchrow > .icon-btn, .searchrow > .seg { flex: 0 0 auto }`.
- `.search` gets `flex: 1 1 0; min-width: 0`, so the field takes remaining width, cannot force its parent wider, and does not overlap the filter button.

### Task 2 — Connection card at 320 px

- `.conn-name-text` gets `flex: 1 1 0; min-width: 0; max-width: 100%; overflow-wrap: anywhere; word-break: break-word`.
- At `@container screen (max-width: 300px)` the card becomes a stacked grid:
  - `.conn > .conn-main { display: contents }` dissolves the single narrow text column.
  - Row 1: thumbnail (column 1) and profile name spanning columns 2–3 (≈153 px at 320 px, so "Office Workstation" wraps cleanly within two lines and the favorite star stays visible).
  - Metadata and status rows span columns 1–2 (≈161 px) with the 48 × 48 px action button in column 3; long hostnames, badges and "Last connected" now have room to wrap.
- `minmax(0, 1fr)` tracks, `min-width: 0`, and 48 px action targets are preserved; no `overflow: hidden` is used to conceal overflow. Synthetic profile data is unchanged.

### Tasks 3 & 4 — Toolbar geometry and thresholds

- `.remote-bottom` is now the explicit toolbar sizing container: `position: absolute; left: 0; right: 0` (against `.remote`'s padding box) with `padding: 0 var(--sp-3)`. Because `.remote` itself has 12 px padding, `.remote-bottom`'s content width equals `.remote`'s content width — the exact `@container remote` query width. The toolbar inside gets `max-width: 100%`, so its available width is that same value.
- New thresholds derived directly from intrinsic toolbar widths (no inset offset):

| Rule | R1 | R2 |
|---|---|---|
| Full toolbar minimum content width | 299 px | **315 px** |
| Compact single-row range | 242–298 px | **258–314 px** |
| Wrapped compact fallback | < 242 px | **< 258 px** |
| CSS `@container remote (max-width: …)` | 298 px | **314 px** |
| CSS `@container remote (width < …)` | 242 px | **258 px** |

- Intrinsic geometry (unchanged): full = 6×48 + 6×2 gaps + divider (1 + 4 margin) + 8 padding + 2 border = 315 px; compact = 5×48 + 4×2 gaps + 8 + 2 = 258 px.
- Interactive demo test rewritten: it measures the actual query-container content width after setting the shell width, derives the expected variant/fullscreen/wrap from the exported contract constants (`TOOLBAR_FULL_MIN`, `TOOLBAR_SINGLE_ROW_MIN`, `expectedToolbarVariant`, `expectedFullscreenVisible`) and exercises definite cases (280 px compact, 420 px full) plus both breakpoint pairs (314/315 px and 257/258 px).

### Task 5 — Boundary coverage

- `TOOLBAR_BOUNDARIES = [239, 240, 241, 242, 243, 244, 245, 256, 258, 260, 297, 298, 299, 300, 301, 302, 315, 320, 343, 344, 345, 346]` (all 22 required widths; previously failing 242/243/299/300 remain in the matrix).
- Added automated geometry sweep over every integer container content width from 230 to 360 px (131 widths), checking visible button count, 48 × 48 targets, horizontal and vertical containment inside toolbar and `.remote`, expected vs unexpected wrapping, modifier overlap and fullscreen availability.
- Per-viewport toolbar checks now reuse the same `toolbarLayout` contract check for every `.remote` session toolbar (portrait session, compact demo, interactive demo, landscape handled separately), so actual viewports use identical logic to the boundary fixtures.

### Task 6 — Validator diagnostics

- New `toolbarLayout(...)` failure records include: content width, `.remote` border-box width, toolbar width, parent selector and parent content width, visible button count, required intrinsic width, overflow amount, expected variant, actual variant, element selector, viewport width and theme.
- New `cardOverflowDetail(...)` lists exact overflowing descendants (selector, label, rect, parent, width, reasons such as "outside card by N px" or "scrollWidth N > clientWidth M") instead of only the parent text column; `display: contents` cards are checked through their child blocks.
- JSON and plain-text export are unchanged.

## 4. Regression protection

Preserved: switch 60 × 48 px target, document containment, certificate fingerprints and 15 fixtures, dialogs, keyboard key sizes and row-local scrolling, tablet 759/760 px fallback, modifier stacking in `.remote-bottom`, theme switching, search, favorites, grid/list switching and dialog dismissal. No check was removed or loosened. Total checks: 224 per-viewport/fixture/interaction/boundary checks plus 1 new sweep check = 225.

## 5. Static verification (final files)

| Check | Result |
|---|---|
| HTML tag balance (mockup, validator) | PASS |
| CSS variable definitions (mockup, validator) | PASS |
| JS syntax `node --check` (mockup, validator) | PASS |
| Fingerprint fixtures (Node) | 15/15 PASS |
| Mockup fingerprint blocks | 6/6 PASS |
| Toolbar CSS/validator geometry agreement (315 / 314 / 258) | PASS |
| Boundary list and 230–360 px sweep present | PASS |
| Icon button 48 px non-shrinking, search row containment | PASS |
| Narrow stacked connection card rules | PASS |
| `git diff --check` | exit 0 |

Static checks are not rendered verification; no browser renderer was available on this machine.

## 6. Browser revalidation procedure

1. Open `docs/design/dv07-cp10/validate-v2.1.html` in a desktop browser (Chrome, Edge, Firefox or Safari; no server or install).
2. Select `mockups-v2.1.html`.
3. Click **Run validation**. Expect 9 viewports × light/dark, 15 fingerprint fixtures, the rewritten interaction check, 22 toolbar boundary widths and the 131-width sweep.
4. Confirm zero failures and export **JSON** and **text** reports.
5. Spot-check visually at 320/360 px: filter button 48 px, stacked connection card with full-width metadata rows, wrapped toolbar with modifiers above it; at 1280 px: full toolbar and tablet two-pane preview.

## 7. Files changed

- `docs/design/dv07-cp10/mockups-v2.1.html`
- `docs/design/dv07-cp10/validate-v2.1.html`
- `docs/design/dv07-cp10/V2_1_REVIEW.md`
- `docs/design/dv07-cp10/V2_1_R2_REMEDIATION.md` (this file)

Untouched: `mockups.html`, `mockups-v2.html`, `drishti-v2.1-validation.json`, `drishti-v2.1-r1-validation.json`, Android sources.
