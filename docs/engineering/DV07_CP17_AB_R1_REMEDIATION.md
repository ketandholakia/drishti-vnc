# DV-07 CP-17 A/B R1 — Dashboard Visual Refinement and Accessibility Remediation

Date: 2026-12-22 (UTC)
Branch: `main` · HEAD `cf9db58` · Dashboard implementation `680eedd`
Base review: `docs/engineering/DV07_CP17_AB_VISUAL_REVIEW.md` (CONDITIONAL PASS — REMEDIATION REQUIRED)
Device: `emulator-5554` via Windows ADB
(`ADB_BIN=/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe`,
`ANDROID_SERIAL=emulator-5554`), API 37, x86_64, 420 dpi

Scope: CP-17 A/B R1 only. No CP-17C work, no Room schema change, no native
protocol change, no HTML design baseline change, no commits or pushes.

## 1. Entry baseline

- HEAD `cf9db58`; working tree carried the uncommitted CP-17 A/B runtime fixes
  (`ConnectionListScreen.kt`, `DrishtiComponents.kt`,
  `DashboardUiContractTest.kt`), preserved.
- Host: 378 JVM tests, 16 native tests, lint clean, both APKs signed/16 KB
  aligned.
- Emulator: 33/33 self-contained instrumentation tests, 16 screenshots in
  `docs/engineering/evidence/cp17-ab-screenshots/`.
- Design contract: `docs/design/dv07-cp10/ANDROID_DESIGN_SYSTEM.md`,
  `ANDROID_COMPONENT_MAPPING.md`, `mockups-v2.1.html` (untouched).

## 2. Root cause of each P1 issue and correction

### P1-1 Large-font cards broke address and badge text

Root cause: `ConnectionPresentation.cardLayout(containerWidthDp)` chose the
card variant from width alone (stacked < 300 dp, compact < 381 dp, wide ≥
381 dp). It ignored font scale, the actual address length, and the width fixed
by the thumbnail, overflow and connect targets. At 1.3×–2.0× the compact
horizontal metadata column shrank to ~160 dp and forced mid-token breaks
(`10.20.30.55:59` / `00`, `Unencrypte` / `d allowed`) while the 320 dp stacked
layout kept information readable.

Correction (`app/src/main/java/com/vittix/drishtivnc/ui/ConnectionPresentation.kt`,
`ConnectionListScreen.kt`):
- `cardLayout(containerWidthDp, fontScale, addressLength)` keeps a horizontal
  layout only when the computed metadata column (card minus padding, thumbnail,
  two 48 dp targets and gaps) can hold both the address at the current font
  scale and a readable minimum metadata width (`140 dp × fontScale`); otherwise
  it stacks. No device-specific conditions or hardcoded font thresholds.
- Stacked cards now follow the required four-row structure: row 1 thumbnail +
  title + overflow; row 2 full-width address; row 3 quality line with the
  connect chevron at its end (so the chevron no longer steals address width);
  row 4 wrapping badges.
- Card heights grow naturally; no font-size reduction and all targets stay
  48 dp.
- `LocalDensity.current.fontScale` and the measured address length feed the
  decision at composition time.

### P1-2 FAB overlapped card actions

Root cause: the FAB floated at bottom-end over the `LazyColumn`, and only the
list's inner `contentPadding` reserved 96 dp. Content still rendered beneath
the FAB, so a visible chevron could sit under the floating button at
intermediate scroll positions and the last card could only be judged by
padding arithmetic.

Correction (`ConnectionListScreen.kt`, `ConnectionPresentation.kt`):
- The list viewport now reserves a dedicated bottom strip of
  `FAB_CLEARANCE_DP = 56 dp FAB + 24 dp bottom margin + 8 dp safety gap =
  88 dp` via `Modifier.padding(bottom = …)`; `LazyColumn` content is clipped
  above the FAB zone at every scroll position. Inner content padding adds a
  final 8 dp gap.
- The FAB remains in its approved bottom-end position; safe-drawing insets
  remain applied on the outer container.
- Instrumentation proves the list viewport ends above the FAB, the final card
  scrolls fully clear of it, and its connect/overflow actions remain displayed
  and clickable in portrait, landscape and 200% font.

### P1-3 Arbitrary splitting of network addresses

Root cause: the address was a single monospace string with no break
opportunities except spaces. Android's line breaker therefore emergency-broke
the string at an arbitrary character, splitting IPv4 octets, port digits,
IPv6 groups and hostname labels (`10.20.30.55:` / `5900`,
`archive-lisbon-01.i` / `nternal.example.com` / `:5900`).

Correction (`ConnectionPresentation.addressPresentation` / `addressDisplay`,
used by `ProfileAddress` in `ConnectionListScreen.kt`):
- The canonical address (`formatHostPort`) is unchanged for display semantics
  and any copy value. Presentation splits it into indivisible segments:
  - IPv4: octets stay glued; the port is its own `:5900` segment.
  - IPv6: brackets are preserved; segments break only after colon boundaries,
    with `]` attached to the last group and the port kept intact.
  - Hostnames: segments break after `.` and `-` separators; the port stays
    intact.
- Segments are joined with zero-width spaces (U+200B), which give Compose line
  breaking preferred boundaries while keeping the text one accessible node.
  The plain address is recovered by stripping U+200B; instrumentation verifies
  complete normalized semantics text and the rendered line boundaries.
- Tabular monospace typography is retained; no horizontal overflow or
  ellipsis.

### P1-4 Security badge intra-word break at 200% font

Root cause: the badge was constrained by the narrow horizontal metadata column
at large font scale; `Unencrypted allowed` had to wrap inside the word
`Unencrypted`.

Correction (`DrishtiComponents.kt` `DrishtiBadge`, `ConnectionListScreen.kt`
`ProfileBadges`):
- Stacking at large font gives badges the full card width.
- Badge text wraps naturally at word boundaries (`softWrap = true`, no
  `maxLines`, no ellipsis); icon top-aligns to the first text line when a
  badge wraps. All badge wording, icons, tones and security policies are
  unchanged; contrast tokens are preserved.
- Instrumentation asserts the badge text layout breaks only between
  `Unencrypted` and `allowed`, never inside a word.

### P1-5 Visual polish

Restrained changes in `ConnectionListScreen.kt` / `DrishtiComponents.kt`:
- Thumbnail vertically centred with the title row on stacked cards.
- Title receives all remaining header width (`weight(1f)`, `min = 0.dp`).
- Address, secondary line and badges grouped with consistent token spacing
  (`xs`/`sm`, extra `xs` above badges).
- Section header uses the token spacing (`sm` top, `xs` bottom) and fills the
  column.
- Action columns remain aligned; overflow and connect keep 48 dp targets.
- Indigo/teal tokens, light/dark themes, radii, elevation and the overall
  dashboard layout are unchanged. No favourites, grid view, history
  persistence, schema change, new dependency or navigation change.

## 3. Files changed

- `app/src/main/java/com/vittix/drishtivnc/ui/ConnectionPresentation.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/ConnectionListScreen.kt`
- `app/src/main/java/com/vittix/drishtivnc/ui/DrishtiComponents.kt`
- `app/src/test/java/com/vittix/drishtivnc/ui/ConnectionPresentationTest.kt`
- `app/src/test/java/com/vittix/drishtivnc/ui/DashboardUiContractTest.kt`
- `app/src/androidTest/java/com/vittix/drishtivnc/ConnectionDashboardInstrumentedTest.kt`
- Evidence and review documents under `docs/engineering/`,
  `docs/engineering/evidence/cp17-ab-r1-screenshots/`
- `reports/Drishti-CP17-AB-R1-Visual-Review.zip`

## 4. Test coverage added

JVM (`ConnectionPresentationTest`, `DashboardUiContractTest`):
- Layout decisions across widths 320/360/390/411/600/840 dp and font scales
  1.0/1.3/1.5/2.0 with IPv4, IPv6 and long-hostname address lengths.
- Metadata width accounting for all action targets; FAB clearance arithmetic.
- IPv4 octet/port segmentation, IPv6 bracket/colon segmentation, hostname
  separator segmentation, canonical plain text preservation for all fixtures.
- Contract checks: font scale and address length passed to `cardLayout`,
  full-width stacked address, no trailing chevron row, FAB reservation.

Instrumentation (`ConnectionDashboardInstrumentedTest`):
- Compact 411 dp layout, stacked 320 dp/411 dp at 1.3×–2.0×, wide 840 dp.
- Measured bounds (unmerged semantics) for address/title columns, viewport
  containment, badge text layout line words, IPv4/IPv6/hostname line
  boundaries, 48 dp targets, complete normalized address semantics.
- FAB/list/card bounds and clickable final-card actions in portrait, landscape
  and 200% font, in light and dark themes.

## 5. Final qualification

See §5 of `DV07_CP17_AB_R1_EXIT_REVIEW.md` for the recorded host,
instrumentation, APK and screenshot results.
