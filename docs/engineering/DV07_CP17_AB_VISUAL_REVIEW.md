# DV-07 CP-17 A/B — Android Runtime Visual Review

Date: 2026-12-22
Device: `emulator-5554` — `sdk_gphone64_x86_64`, API 37, x86_64, 1080×2400 px, 420 dpi
Source under review: `main` at `cf9db58` (dashboard implementation `680eedd`)
plus the two CP-17 A/B runtime fixes listed below
Screenshots: `docs/engineering/evidence/cp17-ab-screenshots/` (16 files, fresh)
Baselines compared: `docs/design/dv07-cp10/mockups-v2.1.html`,
`docs/design/dv07-cp10/ANDROID_DESIGN_SYSTEM.md`,
`docs/design/dv07-cp10/ANDROID_COMPONENT_MAPPING.md`

All screenshots were captured on `emulator-5554` against the final APK
(`app-debug.apk` SHA-256 `4172cd69…4002a`) after the runtime fixes, using
synthetic profiles prefixed `CP17-AB`. No old DV-10 screenshots were reused.

## 1. Design brief carried into the runtime review

- User: self-hosted VNC users saving several servers and picking one quickly.
- Screen job: find, scan and act on saved connections in one scrollable list.
- Mood: calm, precise, trustworthy.
- Direction: the accepted V2.1-R2 indigo/teal design system, translated natively
  to Jetpack Compose Material 3 (no WebView, no HTML embedding).
- Memorable element: indigo-to-teal gradient connection thumbnail with compact
  security/auth status pills.

## 2. Review categories

| Area | Finding | Classification | Status |
|---|---|---|---|
| Indigo/teal colour system | Light primary `#3949AB`, background `#F7F8FC`, surface `#FFFFFF`; dark primary `#B4BAFF`, background `#111318`, surface `#171A21`; connected `#146C2E`/`#6DD58C`, warning `#8F4E00`/`#FFD54F` render as specified. Thumbnail gradient moves indigo → teal in both themes. | Matches baseline | Accepted |
| Header hierarchy | “Connections” `headlineMedium` top-left, info action 48 dp top-right, system bar insets respected (no overlap with status bar in portrait or cutout in landscape). | Matches baseline | Accepted |
| Search field | Placeholder and icons were vertically correct, but **typed text rendered at the top edge of the 48 dp field**, overlapping the top outline. Root cause: `heightIn(min = 48.dp)` applied directly to `BasicTextField`, which top-aligns its internal text. Fixed with a `decorationBox` that centres the inner field inside a `heightIn(min = 48.dp)` box. | Visual inconsistency → **fixed** (`DrishtiComponents.kt`) | Verified in 08, 09 |
| Connection cards | Compact/expanded row: 56–64 dp thumbnail, two-line title, monospace host:port, quality line, status pills, 48 dp overflow and connect targets. At ≤ 300 dp card width the stacked layout previously put the chevron on its own trailing row, leaving a dead band. Fixed so metadata and chevron share one row, chevron vertically centred. | Visual inconsistency → **fixed** (`ConnectionListScreen.kt`) | Verified in 15 |
| Thumbnail presentation | Gradient box with server glyph, stored-only custom thumbnail path still supported with fallback (`connection_thumbnail_frame` description). No placeholder/blank boxes observed. | Matches baseline | Accepted |
| Typography | One display/text hierarchy from Material 3 scale (`headlineMedium`, `titleMedium`, `bodyMedium`, `labelMedium`); host:port and counts use tabular/monospace numerals; name clamps to 2 lines with ellipsis (`06`). | Matches baseline | Accepted |
| Padding and spacing | 16 dp screen gutters, 4–32 dp token scale, 12/16 dp radii, outlined cards with elevation level 1. Content capped at 720 dp on wide screens. | Matches baseline | Accepted |
| FAB position | 56 dp indigo FAB bottom-end, clear of system navigation bar and not overlapping card actions; remains reachable in landscape and at 320 dp. | Matches baseline | Accepted |
| Light and dark themes | Both themes captured (01/02, 04/05, 07); semantic tokens swap correctly, badges keep ≥ 4.5:1 text contrast. | Matches baseline | Accepted |
| Empty states | No-connections state (`01`, `02`) and no-search-results state (`09`) show icon, specific copy and a single primary CTA (Add connection / Clear search). | Matches baseline | Accepted |
| Long profile names | Two-line clamp with ellipsis; no horizontal overflow or clipping (`06`). | Matches baseline | Accepted |
| IPv6 formatting | Bracketed `[2001:db8:4a2f::17]:5900`, never ellipsized (`07`, `04`, `15`). At 411 dp portrait the port wraps to a second line starting with `:5900`; long hostnames wrap mid-label (`06`). This follows the baseline rule to wrap rather than truncate, but the break is visually unpolished. | Visual inconsistency (cosmetic) | Deferred — safe wrapping, no data loss |
| Landscape layout | 914 dp wide viewport keeps capped single column (`11`), header, search and cards aligned, FAB clear of content. | Matches baseline | Accepted |
| Large font scaling | 130% (`12`) and 150% (`13`) reflow cleanly. At 200% (`14`) host:port wraps, status pill labels break mid-word (“Unencrypte / d allowed”) inside their container; nothing is clipped or overlapped. | Visual inconsistency at extreme scale | Deferred — readable, no clipping |
| Accessibility | 48 dp targets for info, search clear, overflow, connect, FAB, empty CTAs; content descriptions present (`About Drishti VNC`, `More actions for …`, `Connect to …`); search field exposes set-text action; 48 dp targets asserted by `ConnectionDashboardInstrumentedTest` at compact/expanded widths. | Verified (instrumented suite) | Accepted |
| System bar insets | Edge-to-edge pads via `WindowInsets.safeDrawing`; status and navigation bars do not overlap header, FAB or last card in portrait/landscape. | Matches baseline | Accepted |
| Touch target sizes | Overflow/connect/info/FAB/search clear controls measured and asserted at ≥ 48×48 dp; instrumented suite green. | Matches baseline | Accepted |

## 3. Defects corrected in this qualification

1. **Search field typed-text alignment** — `app/src/main/java/com/vittix/drishtivnc/ui/DrishtiComponents.kt`,
   `DrishtiSearchField`: moved the 48 dp minimum height into a `decorationBox`
   with `Alignment.CenterStart`. Before: typed text touched the top outline
   (first capture, not kept as evidence). After: `08-search-results.png`,
   `09-search-empty.png` show text centred on the icon and placeholder line.
2. **Stacked card chevron row** — `app/src/main/java/com/vittix/drishtivnc/ui/ConnectionListScreen.kt`,
   `ConnectionCard` STACKED branch: metadata and connect button now share a
   `Row` (`ProfileMetadata` with `Modifier.weight(1f)`, chevron centred). After:
   `15-compact-width-320.png` shows cards without the trailing empty row.

Both are pinned by new JVM contract tests in
`app/src/test/java/com/vittix/drishtivnc/ui/DashboardUiContractTest.kt`:
`cp17ABR1_searchFieldCentersTypedTextInside48DpTarget` and
`cp17ABR1_stackedCardKeepsConnectTargetBesideMetadata`.

No critical, functional or accessibility defects were found on the tested
surface. No favourites, new persistence, Room schema changes or unrelated
functionality were introduced.

## 4. Intentional Android adaptations and deferred features

- Section label “All connections · N” is rendered in primary colour, sentence
  case (prototype `.listhead` is muted uppercase) — Android Material list
  header adaptation; left as is to preserve accepted identity.
- Filter control is integrated into the search field (clear button) rather than
  the prototype’s separate filter icon button; search filtering is functional
  in CP-17 B (`08`, `09`).
- Overflow menu (Edit/Delete) replaces prototype’s per-card star; favourites
  remain prototype-only (need Room persistence) per component mapping.
- List/grid segmented switch and two-pane tablet detail are prototype-only;
  840 dp renders the single capped readable column (`16`).
- Profile editor, session, certificate and keyboard surfaces were out of scope
  for this dashboard pass and are not re-reviewed here.

## 5. Verdict

Runtime visual acceptance for the CP-17 A/B dashboard is **PASS with minor
deferred cosmetic notes** (IPv6/long-host line-break position and 200% font
pill word-break). Evidence package:
`reports/Drishti-CP17-AB-Visual-Review.zip`.
