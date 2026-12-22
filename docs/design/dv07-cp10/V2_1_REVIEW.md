# Drishti VNC — DV-07 CP-10 V2.1 Visual Qualification Review

Standalone HTML prototype and validator only. No Android production source, tests, Gradle configuration or build outputs were modified, no dependencies were installed, and nothing was committed or pushed. `mockups.html` (V1) and `mockups-v2.html` (V2) are preserved unchanged.

Deliverables:

- `docs/design/dv07-cp10/mockups-v2.1.html` — refined standalone prototype
- `docs/design/dv07-cp10/validate-v2.1.html` — local browser validation helper (with JSON / plain-text export)
- `docs/design/dv07-cp10/V2_1_REVIEW.md` — this review

Preserved from V2: indigo/teal palette and light/dark token sets, typography scale, SVG icon sprite, section structure and the exact 32-byte fingerprint values.

## 1. Qualification corrections applied

### Task 1 — Hidden toolbar controls

- The validator now filters `.s-icon-btn` through `visible()` before measuring dimensions and containment, so CSS-hidden (for example `.toolbar-full` in compact containers) controls are not measured as targets.
- Every visible toolbar control must be ≥ 48 × 48 px and inside its toolbar box; remote toolbars must also stay inside their `.remote` container.
- Expected visible control counts are asserted per variant: full `.toolbar-float` = 6, compact `.toolbar-float` = 5, `.landscape-toolbar` = 5, and the fullscreen button's visibility must match the container width (hidden at ≤ 314 px, shown at ≥ 315 px; corrected in R2 — see `V2_1_R1_REMEDIATION.md` and `V2_1_R2_REMEDIATION.md`).

### Task 2 — Fingerprint validation

- Removed the incorrect "32 unique bytes" requirement. `validateFingerprint(value, lines, ariaLabel)` now checks:
  - exactly 32 bytes separated by single colons;
  - every byte is exactly two hexadecimal digits (malformed or single-digit bytes rejected);
  - exactly four display groups, each with exactly eight bytes;
  - the four groups reconstruct the original value;
  - the accessible label contains the complete space-separated value;
  - repeated byte values are accepted (no uniqueness check).
- 15 deterministic fixtures ship inside the validator and run automatically: 3 valid (unique, all-`00`, repeated `AB:CD` pattern) and 12 invalid (31 bytes, 33 bytes, `GG`, single-digit byte, no colons, 3 groups, 5 groups, 7-byte group, 9-byte group, display/value mismatch, missing value in label, missing value).
- Fixtures were also executed under Node against the extracted shipped function: 15/15 pass, and all 6 fingerprint blocks in `mockups-v2.1.html` (4 static blocks + 2 JS dialog templates) pass the same function.

### Task 3 — Breakpoint consistency

Breakpoints are defined on inner container content width, never browser viewport width:

| Component | CSS rule | Threshold | Behaviour |
|---|---|---|---|
| Tablet preview stage | `@container tablet (max-width: 759.98px)` | `< 760 px` | compact single-pane (1 column) + fallback note |
| Tablet preview stage | same | `≥ 760 px` | expanded two-pane (2 columns), note hidden |
| Floating toolbar | `@container remote (max-width: 314px)` | `≤ 314 px` | compact 5 controls, fullscreen hidden (R2-corrected) |
| Floating toolbar | same | `≥ 315 px` | full 6 controls, fullscreen shown (R2-corrected) |
| Floating toolbar | `@container remote (width < 258px)` | `< 258 px` | compact wraps to two centred rows (R2-corrected) |

- The tablet CSS now uses `759.98px` instead of `760px`, so 760 px is unambiguously the two-pane layout; the validator asserts `< 760` → 1 column, `≥ 760` → 2 columns.
- The validator sets explicit inner container widths (not the iframe width) for boundary checks: `.tablet-stage` at 759 / 760 / 761 px and the demo `.remote` content box at 239–346 px (22 boundary widths), plus an automated 230–360 px geometry sweep, adapting the outer shell width by the measured padding delta.

### Task 4 — Minimum supported compact width

- R2 geometry: the full six-control toolbar is 6 × 48 + 6 × 2 px gaps + divider 5 + 8 px padding + 2 px border = 315 px; the compact five-control toolbar is 5 × 48 + 4 × 2 px gaps + 8 + 2 = 258 px. `.remote-bottom` is the explicit sizing container: its 12 px side padding mirrors `.remote`'s padding, so its content width equals the `@container remote` content width, and the toolbar's `max-width: 100%` resolves to that exact width. Full fits at content ≥ 315 px and compact single row at 258–314 px.
- Below a 258 px content box the toolbar wraps into centred rows at the same 48 × 48 px target; no control is dropped, shrunk or clipped. Buttons remain `flex: 0 0 48px`. See `V2_1_R1_REMEDIATION.md` and `V2_1_R2_REMEDIATION.md`.
- Keyboard rows keep 48 × 48 px keys and scroll horizontally inside the panel; demo dialogs, certificate lines, dialog actions and connection cards are checked at 320 px and 390 px viewports (and all nine viewports).

## 2. Changes from V2 (design)

- Container-aware floating toolbar: compact five-control variant (Keyboard, Mouse mode, Fit, More, Disconnect); fullscreen moves into the overflow menu while the top-right exit button stays visible; landscape toolbar compacts its chip/divider under a narrow container.
- Extended keyboard: `flex: 1 0 48px`, `min-width`/`min-height: 48px`, row-local horizontal scroll, pressed modifier ring, 3 px `:focus-visible` outline.
- Connection cards: `minmax(0, 1fr)` text column, compact 60 × 56 px thumbnails (64 px grid card height) at ≤ 380 px containers, larger thumbnails otherwise, two-line names, wrapping hostnames, unclipped favorite stars, 48 px actions; five synthetic profiles including `Production Design Workstation 01` and `workstation.department.example.net:5901`.
- Certificate warning: no strikethrough; neutral "Previously trusted / Not current" block and primary-tinted "New certificate" block; four 8-byte lines, exact values and accessible labels; no ellipsis; Cancel remains the primary action.
- Tablet previews span the gallery width and fall back to a single-pane layout below 760 px; landscape previews stay contained.
- Section 9 interactive demo (synthetic data, local JS only): theme toggle, list/grid, favorites, search + empty state, width slider, toolbar overflow, keyboard toggle, modifier state, dialogs with Cancel/Escape dismissal.

## 3. Validator checks (strengthened)

For each of the nine viewports (320, 360, 375, 390, 411, 600, 840, 1280, 1920 px) in light and dark themes:

- document-level horizontal overflow (`scrollWidth` vs `clientWidth`);
- visible interactive targets ≥ 48 × 48 px;
- visible toolbar button dimensions, containment, and expected visible control counts per variant;
- keyboard key dimensions and scrolling containment (rows scroll inside `.kbd`, no ancestor clip, `.kbd` itself has no horizontal overflow);
- certificate structure via `validateFingerprint`, plus `scrollWidth`/`clientWidth` of the certificate, fingerprint block and each display line, no ellipsis, no strikethrough, lines contained;
- connection card containment, unclipped favorite stars and thumbnails, action buttons ≥ 48 px;
- tablet/landscape containment and breakpoint classification matching the actual container width;
- visible dialog clipping (stage containment, horizontal scroll, button containment);
- clipped control text / off-screen controls;
- toolbar overlap with top pill, modifier row or add button.

Separately, the validator runs:

- fingerprint fixtures (15);
- interactive demo actions at 390 px (container-aware toolbar, search, empty reset, list/grid, favorites, keyboard toggle, modifier state, overflow + Escape, dialog Cancel/Escape, theme toggle);
- demo dialog fit at 320 and 390 px viewports;
- explicit-width container boundary checks (tablet 759/760/761 px; toolbar 239–346 px) and an automated 230–360 px toolbar geometry sweep.

Results can be filtered to failures only and exported as JSON or plain text (file name, timestamp, thresholds, viewport/container lists, every result row).

## 4. Verification on the build machine

Browser rendering is not available here (`playwright` Python module missing, Node `require('playwright')` fails, no Chromium binary). The browser helper was **not executed**, so **no rendered check is reported as passed**.

Executed static checks (all passed):

- HTML structure: both `mockups-v2.1.html` and `validate-v2.1.html` parse with balanced tags; `git diff --check` exits 0.
- JavaScript syntax: `node --check` passes on both extracted scripts; the mockup script contains no `fetch`, `XMLHttpRequest`, `WebSocket`, `localStorage` or `sessionStorage`.
- CSS variables: every `var(--…)` used in both files is defined.
- Fingerprint fixtures: 15/15 pass under Node; all 6 mockup fingerprint blocks pass `validateFingerprint`.
- Static responsive rules: `--touch: 48px`, no 44 px touch minimum, `.s-icon-btn` min 48 px, `.key` min 48 px with `flex: 1 0 48px`, `.kbd-row` `overflow-x: auto`, container queries `remote` (314 px, < 258 px), `tablet` (759.98 px), `screen` (380 px and 300 px), no `line-through`/`ellipsis` on `.fingerprint`. R2 adds static checks for the 60 × 48 px switch button, `minmax(0, 1fr)` containment, the `.remote-bottom` sizing container, the 48 px non-shrinking `.icon-btn`, the narrow stacked connection card and validator/CSS threshold agreement.
- Repository: only the three V2.1 files under `docs/design/dv07-cp10/` were created/updated by this work; existing uncommitted CP-10 files were left untouched.

## 5. Local browser testing instructions

1. Open `docs/design/dv07-cp10/validate-v2.1.html` directly in a desktop browser (Chrome, Edge, Firefox or Safari; no server or install needed).
2. Choose `docs/design/dv07-cp10/mockups-v2.1.html` in the file picker, then press **Run validation**.
3. Review the table; switch "Show" to "Failures only" if anything fails.
4. Press **Export JSON** or **Export text** to save the rendered report for review.
5. Optionally open `mockups-v2.1.html` directly and check dark mode, the interactive demo width slider (320 px compact, 420 px full) and the tablet fallback by resizing the window.

## 6. Remaining visual acceptance requirements

- Run `validate-v2.1.html` locally and review any failures at 320, 360 and 390 px in both themes.
- Visually confirm toolbar spacing and the compact/full/wrapped transitions, keyboard row scroll affordance, two-line names, favorite star alignment, certificate contrast in both themes, tablet single-pane fallback, and the interactive demo.
- Confirm the narrow-container wrapped toolbar fallback (below 258 px container) is acceptable as the accessible compact fallback.
- Confirm the V2.1 interactive demo remains clearly outside CP-10 Android scope.
- DV-10 device acceptance remains pending (no Android device attached).

## 7. Production Android adoption matrix

Current CP-10 Android source (for grounding): `DrishtiTokens.kt`, `DrishtiTheme.kt`, `AdaptiveLayout.kt` (window-width classes < 600 / 600–839 / ≥ 840 dp, readable max width 720 dp), `SessionToolbar.kt`, `SessionDialogs.kt`, `SessionPlatform.kt`, `ImmersiveMode.kt`, `ConnectionListScreen.kt`, `ProfileEditorScreen.kt`.

### Already implemented in CP-10 Android UI

| Area | CP-10 source |
|---|---|
| Design tokens: spacing 4–32 dp, radii 8–20 dp, light/dark semantic colours | `DrishtiTokens.kt`, `DrishtiTheme.kt`, `SessionColors.kt` |
| Readable content width cap (720 dp) and window-width classes on connection list | `AdaptiveLayout.kt`, `ConnectionListScreen.kt` |
| Session screen decomposition into toolbar, dialogs and platform helpers | `SessionToolbar.kt`, `SessionDialogs.kt`, `SessionPlatform.kt` |
| Toolbar keyboard and fullscreen controls, content descriptions and test tags | `SessionToolbar.kt` |
| Immersive mode and screen-privacy flags | `ImmersiveMode.kt`, `ScreenPrivacy.kt` |
| Dialog/prompt composition for authentication and certificates | `SessionDialogs.kt`, `SessionPrompt` state |

### Prototype-only visual refinements (design guidance, no new logic)

| Refinement | Notes for later adoption |
|---|---|
| Indigo/teal visual polish, active modifier ring, focus ring styling | Token-level and Compose `indication`/focus styling; no behaviour change |
| Certificate "New certificate" / "Previously trusted · Not current" block styling | Visual grouping only; data already supplied by verification flow |
| Two-line name typography, thumbnail sizing at narrow widths | Layout-only changes on existing connection data |
| Tablet single-pane fallback below 760 px container | Current CP-10 uses window classes; adopt only if product approves a container-based breakpoint |

### Features requiring additional application logic

| Feature | Required work |
|---|---|
| Container-aware toolbar (full ≥ 315 px, compact 258–314 px, wrapped fallback < 258 px content width) | `BoxWithConstraints`/`SubcomposeLayout` in the session; move fullscreen into overflow menu; keep hardware back/top-bar exit |
| Extended keyboard 48 dp minimum keys with row-local horizontal scroll and modifier state | Inspect existing keyboard implementation; may need `Row` `horizontalScroll`, `minWidth` constraints and pressed-state handling |
| Favorites, search filtering, list/grid view mode | ViewModel state, persistence decision, empty-state handling, accessibility labels |
| Dialog dismissal and focus return semantics | Harden existing prompt coordinator if not already covered; verify with accessibility tests |
| Connection card wrapping of long hostnames / two-line names | Verify current `Text` overflow policy; change only if product approves wrap vs ellipsis |

### Features requiring database changes

| Feature | Required work |
|---|---|
| Persisted favorites | If favorites are stored, add a non-destructive Room migration to the connection database (profile table column or new table) and export the updated schema; requires explicit approval |
| Persisted view mode / last search | Prefer not persisted; if required, DataStore or profile table change with migration |
| Any new connection metadata shown in cards | Only if fields are not already in the profile entity; otherwise no migration |

No database file was opened or modified in this task.

### Features requiring separate future approval

| Feature | Reason |
|---|---|
| Any Android UI/source change arising from V2.1 | Outside this HTML-only task; requires a new implementation prompt |
| New Room schema migration (favorites) | Device-qualified migration testing and data-preservation review |
| Device acceptance of the prototype design | DV-10 qualification still pending; no device attached |
| CP-11 or later roadmap checkpoints | Explicitly out of scope |

## 8. Repository state

- Modified: none of the existing Android, Gradle, test or engineering documents.
- Updated/created: `docs/design/dv07-cp10/mockups-v2.1.html`, `docs/design/dv07-cp10/validate-v2.1.html`, `docs/design/dv07-cp10/V2_1_REVIEW.md`.
- `mockups.html` (V1) and `mockups-v2.html` (V2) are unchanged.
