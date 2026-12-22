# Drishti VNC — DV-07 CP-10 V2.1-R2 Design Baseline Acceptance Report

Date: 2026-12-22 · Branch: `main` · Android baseline HEAD: `4469d88` (DV-07 CP-9)

This report closes the standalone HTML prototype qualification for CP-10 and
separates the three acceptance layers: automated browser qualification
(complete), manual aesthetic approval (operator), and Android runtime
qualification (DV-10, pending).

## 1. Validation progression

| Stage | Evidence | Total | Passed | Failed | Rate |
|---|---|---|---|---|---|
| V2.1 first browser run | `drishti-v2.1-validation.json` | 224 | 176 | 48 | 78.57 % |
| V2.1-R1 (after first remediation) | `drishti-v2.1-r1-validation.json` | 224 | 202 | 22 | 90.18 % |
| V2.1-R2 (final) | `evidence/drishti-v2.1-r2-validation.json` | **225** | **225** | **0** | **100 %** |

Artifacts: `mockups-v2.1.html` (prototype) and `validate-v2.1.html`
(validator), remediated in `V2_1_R1_REMEDIATION.md` and
`V2_1_R2_REMEDIATION.md`. The V1 (`mockups.html`) and V2 (`mockups-v2.html`)
prototypes and their operator JSONs are preserved unchanged.

## 2. Browser evidence (R2, accepted)

- File: `docs/design/dv07-cp10/evidence/drishti-v2.1-r2-validation.json`
  (byte-identical copy of the operator's `drishti-v2.1-r2-validation.json`).
- SHA-256: `711ba84e12f992e5ada89173f5fc07a98b3cfccd8067e89ba72082ebb37607d5`.
- `browserChecksExecuted: true`, executed at `2026-12-22T04:51:00.486Z`,
  file under test `mockups-v2.1.html`.
- Totals independently recomputed from the 225 individual `results` entries:
  225 executed, 225 passed, 0 failed; 12 result group prefixes, 38 unique
  check names.
- Coverage: 9 viewports (320/360/375/390/411/600/840/1280/1920 px) × light
  and dark themes; 15 fingerprint validator fixtures; 6 mockup fingerprint
  blocks; the rewritten interactive toolbar demo check; 22 explicit toolbar
  boundary widths (239–346 px); an automated toolbar geometry sweep across
  every integer container content width 230–360 px (131 widths) checking
  visible button count, 48 × 48 targets, containment, wrapping, modifier
  overlap and fullscreen availability; tablet boundaries 759/760/761 px.
- Thresholds recorded in the JSON: `toolbarFullMin: 315`,
  `toolbarCompactMax: 314`, `toolbarSingleRowMin: 258`,
  `tabletTwoPaneMin: 760` — identical to the shipped prototype CSS
  (`@container remote (max-width: 314px)`, `(width < 258px)`) and the
  validator constants (`TOOLBAR_FULL_MIN=315`, `TOOLBAR_COMPACT_MAX=314`,
  `TOOLBAR_SINGLE_ROW_MIN=258`, `TOOLBAR_INTRINSIC_FULL=315`,
  `TOOLBAR_INTRINSIC_COMPACT=258`, `TABLET_TWO_PANE_MIN=760`).

### Provenance limitations

The JSON records the file name, execution timestamp, thresholds and viewport
matrix, but not the SHA-256 of the prototype/validator at run time nor the
browser build. Metadata consistency (thresholds, boundary lists, sweep range,
timestamp after the last R2 file mtime) ties the evidence to the R2 files as
strongly as available metadata permits; a byte-hash binding was not produced
by the validator and is not claimed.

## 3. Resolved failure categories

All six categories from the original V2.1 run, plus the four R1 residuals,
are resolved. Causes and corrections are documented in full in
`V2_1_R1_REMEDIATION.md` and `V2_1_R2_REMEDIATION.md`; summary:

| Category | Original symptom | Confirmed cause | Correction |
|---|---|---|---|
| Switch touch targets | 52 × 32 px controls | The visible track was the button itself | 60 × 48 px transparent button, CSS pseudo-element track/thumb, semantics preserved |
| Toolbar button overflow | Disconnect outside toolbar bounds | Standalone demos in shrinkable flex items plus thresholds that did not match real geometry | Demo panels no longer shrink; thresholds derived from intrinsic widths (full 315 px, compact 258 px) applied identically in CSS and validator |
| Document horizontal overflow | 355 px scrollWidth at 320 px viewport | Implicit `auto` grid tracks with `min-width: auto` propagated the 315 px demo toolbar's intrinsic width | `minmax(0, 1fr)`, `min-width: 0`, contained figure/screen/panel elements |
| Connection card overflow | Text column and metadata off-screen at 320 px | Implicit text-column tracks; unwrappable badges/status | `minmax(0, 1fr)` text columns, wrapping metadata, stacked layout below 300 px container width |
| Modifier overlap | `.mods` over toolbar at 320 px | Absolute `bottom: 84px` assumed a single-row toolbar | Modifiers live inside the shared `.remote-bottom` layout container above the toolbar |
| Filter button shrink | 36 × 48 px | No `min-width`/`flex` on `.icon-btn` next to a flexible search field | `width/height/min-width/min-height: 48px; flex: 0 0 48px` |
| Office Workstation card | 16 px overflow at 320 px | 97 px text column vs 113 px intrinsic content | Stacked card grid below 300 px, wrapping name/host, star visible |
| Interactive toolbar expectation | Compact asserted at a full-width container | Expectation derived from the tested switch state, not the contract | Test derives expectations from exported contract constants at definitely-compact/definitely-full/boundary widths |
| Boundary aggregate | 242/243/299/300 px failed | R1 arithmetic ignored the actual `.remote-bottom` containing block | `.remote-bottom` made the explicit sizing container; available width = `@container remote` query width; thresholds 315/314/258 px |

## 4. Acceptance layers

| Layer | Status |
|---|---|
| Automated browser qualification (validator, 225 checks) | **PASSED** — operator-executed, evidence above |
| Manual aesthetic approval | **Pending operator** — the operator reviews the rendered prototype (visual identity, rhythm, imagery) separately from the automated checks |
| Android runtime qualification | **Pending DV-10** — no authorised device attached (`verify-device.sh --preflight` exit 2); TalkBack, font scale, rotation and split-screen checks outstanding |

The Android implementation (`DrishtiTokens.kt`, `AdaptiveLayout.kt`,
`DrishtiTheme.kt`, session split) is host-qualified separately; see
`docs/engineering/DV07_CP10_EXIT_REVIEW.md`. HTML browser validation alone
does not constitute Android visual acceptance.

## 5. Android adoption

Mapping to Compose components: `ANDROID_COMPONENT_MAPPING.md`. Design system
tokens for Android: `ANDROID_DESIGN_SYSTEM.md`. Remaining adoption work is
planned in the next-phase implementation prompt (see
`docs/engineering/prompts/DV07_CP15_V2_1_ANDROID_ADOPTION_PROMPT.md`).
