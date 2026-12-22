# Drishti VNC — Android Component Mapping (V2.1-R2 → Compose)

Maps each validated prototype component in `mockups-v2.1.html` to Compose and
the existing Drishti VNC UI layer (`com.vittix.drishtivnc.ui`). Status column:
**implemented** (in production code today), **adoption** (visual translation
only, next phase), or **prototype-only** (proposed future functionality that
needs product approval and possibly persistence).

## 1. Foundations

| Prototype | Compose / Android | Status |
|---|---|---|
| `:root` CSS custom properties (light/dark) | `DrishtiAppColors.Light/Dark` + `DrishtiTheme.kt` Material 3 `lightColorScheme`/`darkColorScheme`, `LocalDrishtiAppColors` | implemented (partial: container tokens pending) |
| `--sp-1…--sp-8`, `--r-s`, `--r-l`, `--r-full` | `DrishtiSpacing` (4–32 dp), `DrishtiRadius` (8/12/16/20 dp) | implemented |
| `.mono`, `font-variant-numeric: tabular-nums` | monospace `Text` for host:port and fingerprints; tabular numerals | implemented for session values, adoption for list |
| `.btn`, `.btn.primary`, `.btn.outline`, `.btn.danger` | Material 3 `Button` / `OutlinedButton` / destructive `Button`, ≥ 48 dp | adoption (session uses `SessionControl`) |
| `.icon-btn`, `.s-icon-btn` | `IconButton` / `SessionControl` wrapper with `Modifier.size(48.dp)` and no weighted shrink (`widthIn(min = 48.dp)`) | implemented (`SessionControl`), adoption for dashboard |
| `.switch`, `.switch-row` | Material 3 `Switch` (≥ 48 dp touch area, track centred) | adoption |
| `.badge`, `.badge.warn` | `AssistChip`/tonal `Surface` with `connected`/`warning`/`error` tokens | adoption |
| `.screen`, `.phone` device frames | not applicable to production (preview-only) | prototype-only |

## 2. Connection dashboard

| Prototype | Compose | Status |
|---|---|---|
| `.conn-list`, `.conn` (card) | `LazyColumn` + `Card`/`Surface` (radius 16 dp, elevation 1) | adoption |
| `.thumb` (56–64 compact / larger when wide) | `Box`/`Image` with `size(56.dp)` compact; adaptive larger size | adoption |
| `.conn-name`, `.conn-name-text` | `Text` `titleMedium`, max 2 lines, `Modifier.weight(1f).widthIn(min = 0.dp)` | adoption (effective `minmax(0, 1fr)`) |
| `.conn-meta`, `.conn-meta.num` | `Text` `bodySmall`, wrapping, tabular numerals | adoption |
| `.conn-status`, `.dot` | `Row` of status indicator + label using status tokens | adoption |
| `.conn-card` container query ≤ 300 px | `BoxWithConstraints` stacked (full-width metadata rows) vs side-by-side | adoption |
| `.searchrow`, `.search`, `.icon-btn` filter | `OutlinedTextField` (`Modifier.weight(1f)`), filter `IconButton` `flex: 0 0 48 dp` equivalent | prototype-only (filtering not in CP-10 scope) |
| `.seg` list/grid switch | segmented button / `SingleChoiceSegmentedButtonRow` | prototype-only (needs UI state + layout choice) |
| favourite star | `IconToggleButton` with `isFavorite` state | prototype-only (needs Room persistence) |
| `.dash-body` capped width | existing `Box` + `widthIn(max = rememberAdaptiveContentMaxWidth())` in `ConnectionListScreen.kt` | implemented |
| two-pane tablet (`.tablet-screen`, 760 px / 840 dp+) | `ListDetailPaneScaffold` or `Row` list + detail at `WindowWidthClass.EXPANDED` | adoption |

## 3. Profile editor

| Prototype | Compose | Status |
|---|---|---|
| `.group`, `.group-body`, `.section-head` | grouped `Card`s with collapsible headers (`AnimatedVisibility`) | adoption |
| `.field` | `OutlinedTextField` with existing validation/persistence unchanged | adoption |
| security/auth inputs | existing `ProfileEditorScreen.kt` validation and SSH/secret handling | implemented (flow unchanged) |

## 4. Live session and floating toolbar

| Prototype | Compose | Status |
|---|---|---|
| `.toolbar-float`, `.toolbar-demo` | `SessionToolbar.kt` (`SessionToolbar`) inside `BoxWithConstraints` sizing container; full ≥ 315 dp equivalent content width, compact ≥ 258 dp, wrapped below | implemented (row layout); adoption for compact/overflow |
| `.toolbar-divider` | `VerticalDivider` with 4 dp margins | adoption |
| all six controls direct | Keys, Extra, Scroll, Fit, Fullscreen, Disconnect (present) | implemented |
| compact 5-control variant + More overflow (`dropdown`) | `DropdownMenu` inside `Box`; fullscreen moved into overflow | adoption |
| fullscreen exit reachable | overflow menu entry + system back; `ImmersiveMode.kt` | implemented (toggle); adoption (overflow entry) |
| `.state`, `.state-label`, `.statusbar` | single status line `SessionScreen.kt` | implemented |
| `.mods`, `.mod` (active modifiers) | `FilterChip`/`AssistChip` row inside shared `.remote-bottom` equivalent `Column` above the toolbar | adoption |
| `.dialog` disconnect confirmation | `AlertDialog` in `SessionScreen.kt` | implemented |

## 5. Extended keyboard and modifiers

| Prototype | Compose | Status |
|---|---|---|
| `.kbd`, `.kbd-row` | `ExtraKeysRow` / `ScrollStrip` in `SessionToolbar.kt` with `LazyRow`/`horizontalScroll` per row | implemented |
| `.key` (≥ 48 × 48 dp, spacing) | `SessionControl` keys ≥ 48 dp, no compression | implemented |
| `.key.mod` selected state, `.key.accent` | `StickyKey` selected-state styling (`activeModifier`/`onActiveModifier`) | implemented |
| row-local scroll containment | `ScrollStrip` horizontal scroll; page never scrolls | implemented |

## 6. Authentication and certificate dialogs

| Prototype | Compose | Status |
|---|---|---|
| `.dialog` certificate change | `CertificatePrompt` in `SessionDialogs.kt` | implemented |
| `.fingerprint` 4 × 8-byte groups, full value, no ellipsis | monospace `Text`, wrapping (`softWrap = true`, no `maxLines`/ellipsis) | implemented (flow); adoption (neutral previous block, new emphasis) |
| neutral previous fingerprint block | labelled section without strikethrough | adoption |
| Cancel prominent | secondary action button always visible | implemented |
| VNC password / SSH password / passphrase | `SecretPrompt` / `PasswordPrompt` | implemented |
| transport consent, clipboard consent | existing consent prompts/policies (DV-03) | implemented |

## 7. Adaptive layout

| Prototype | Compose | Status |
|---|---|---|
| `@container screen (max-width: …)` equivalents | `AdaptiveLayout.classify` (< 600 / 600–839 / ≥ 840 dp) via `LocalWindowInfo.containerSize` | implemented |
| 720 px content cap | `AdaptiveLayout.READABLE_MAX = 720` dp | implemented |
| phone / landscape / tablet previews | rotation + split-screen: available window width drives class | implemented (classification); adoption (layouts) |
| tablet 760 px container query | 840 dp expanded breakpoint on Android (approved mapping) | adoption |

## 8. Prototype-only features (explicitly not implemented)

The following appear in the interactive demonstration only and are **not**
Android features: favourites, list/grid view switching, search filtering,
sort/filter controls, any "last connected" metadata. Adopting favourites,
search persistence or recent-connection history requires Room schema changes
and separate product approval (see the next-phase prompt).
