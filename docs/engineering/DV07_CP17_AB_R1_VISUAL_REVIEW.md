# DV-07 CP-17 A/B R1 — Dashboard Visual Review

Date: 2026-12-22 (UTC)
Baseline: `docs/engineering/DV07_CP17_AB_VISUAL_REVIEW.md` (CONDITIONAL PASS — REMEDIATION REQUIRED)
Device: `emulator-5554`, 1080×2400 px, 420 dpi, Android API 37
Evidence: `docs/engineering/evidence/cp17-ab-r1-screenshots/` (15 new captures + 10 byte-identical `before/` copies + `manifest.json` + `contact-sheet.html`)
Archive: `reports/Drishti-CP17-AB-R1-Visual-Review.zip`

All 15 R1 screenshots were captured on the emulator against the R1 debug APK (SHA-256 `35fc6ccb…c66ec`) built from the current working tree. None of the earlier CP-17 A/B screenshots is reused as R1 evidence; the before images are kept only for side-by-side comparison. Synthetic profiles are prefixed `CP17-AB` and were removed after capture.

## 1. Screenshot set

| # | File | Viewport / state | Finding |
|---|---|---|---|
| 01 | `01-dashboard-light.png` | Light, 411 dp, 1.0× | Mixed compact and stacked cards; full IPv4 addresses on one line; 48 dp action targets aligned. |
| 02 | `02-dashboard-dark.png` | Dark, 411 dp, 1.0× | Same list on dark theme; indigo/teal tokens and contrast preserved. |
| 03 | `03-long-hostname.png` | Light, scrolled, 1.0× | Hostname wraps only at `.`/`-` separators; port `:5900` intact. |
| 04 | `04-ipv6-address.png` | Dark, scrolled, 1.0× | Bracketed IPv6 breaks only at colon boundaries; port intact. |
| 05 | `05-font-130.png` | Light, 411 dp, 1.3× | Cards stack so the address keeps full card width. |
| 06 | `06-font-150.png` | Light, 411 dp, 1.5× | Stacked cards; complete address lines. |
| 07 | `07-font-200.png` | Light, 411 dp, 2.0× | Stacked cards; security badges wrap between words. |
| 08 | `08-compact-320.png` | Light, 320 dp, 1.0× | Stacked cards with full-width address row. |
| 09 | `09-compact-320-font-150.png` | Light, 320 dp, 1.5× | Address and badges reflow without clipping. |
| 10 | `10-compact-320-font-200.png` | Light, 320 dp, 2.0× | Stacked rows; no clipped badges. |
| 11 | `11-landscape.png` | Light, landscape | Single capped column, FAB reserved strip visible. |
| 12 | `12-expanded-840.png` | Light, 840 dp, 1.0× | Wide horizontal cards with full addresses. |
| 13 | `13-final-card-fab-clearance.png` | Light, end of list | Final card and both actions scroll fully above the FAB. |
| 14 | `14-security-badges-large-font.png` | Light, 2.0× | `Unencrypted allowed` and `Ssh tunnel` wrap only between words. |
| 15 | `15-dashboard-dark-font-200.png` | Dark, 411 dp, 2.0× | Stacked cards and wrapping badges on dark theme. |

## 2. Resolution of the R1 findings

| Finding | Required | Evidence | Status |
|---|---|---|---|
| P1-1 Large-font cards split addresses and badges | Prefer stacked layout when the horizontal layout cannot hold content; no reduced font, no mid-token breaks | Screens 05–07, 09, 10, 15; layout decision from container width, font scale, address length, and 48 dp targets | Resolved |
| P1-2 FAB overlapped card actions | Actions never hidden under the FAB at any scroll position | Screens 11, 13; dedicated 88 dp bottom strip (`56 + 24 + 8`) outside the list clip; instrumentation covers portrait, landscape, 200% | Resolved |
| P1-3 Addresses split arbitrarily | IPv4 octets and port whole; IPv6 breaks only at colons; hostnames only at `.`/`-` separators | Screens 03, 04, 08–10, 12; U+200B preferred break points, plain semantics text preserved | Resolved |
| P1-4 Badge intra-word break at 200% | Wrap between words only | Screens 07, 14, 15; badge text layout asserted word-by-word | Resolved |
| P1-5 Visual polish | Thumbnail centred, title full width, consistent token spacing, aligned actions | Screens 01, 02, 12, 13 | Resolved |

## 3. Accessibility

- Touch targets for overflow, connect, info, search clear, FAB and empty CTAs are 48×48 dp minimum and asserted by JVM and instrumented contracts.
- Content descriptions are present for every icon action; the accessible address text contains the complete plain address (the zero-width break hints are stripped in semantics assertions).
- Security wording, icons, tones and policies are unchanged; light/dark contrast tokens are unchanged.
- No font-size reduction is used anywhere to fit text; large-font layout stacks instead.

## 4. Remaining notes

- Deferred by scope, unchanged from CP-17 A/B: prototype-only favourites and grid view, history persistence, Room schema changes, and external-server instrumentation (blocked on fixture servers).
- Visual assessment is based on the captured emulator screenshots and measured bounds in instrumentation; no interaction with an external VNC server was in scope.
- The contact sheet (`contact-sheet.html`) was rendered locally and checked for layout errors; before/after pairs are labelled and carry full pixel dimensions, dp size, theme, font scale and SHA-256 prefix.

## 5. Verdict

Visual review PASS for CP-17 A/B R1. All five finding categories are resolved in the current working tree; no new P1/P2 defects were identified in the 15 R1 captures.
