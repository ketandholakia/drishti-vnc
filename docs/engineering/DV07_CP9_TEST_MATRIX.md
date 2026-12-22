# DV-07 CP-9 — Test Matrix

Date: 2026-12-22 · Branch: `main` · Parent: DV-10 preparation commit `c838885e4dd472de4fac97d6fe0e81ff0d734c2f`

## New CP-9 JVM tests (21)

| ID | Test | Suite | Asserts |
|---|---|---|---|
| cp9S01 | Light theme text token pairs meet WCAG AA | `SessionColorsTest` | 11 pairs ≥ 4.5:1 |
| cp9S02 | Dark theme text token pairs meet WCAG AA | `SessionColorsTest` | 11 pairs ≥ 4.5:1 |
| cp9S03 | Light theme overlay pairs meet WCAG AA | `SessionColorsTest` | 5 pairs ≥ 4.5:1 |
| cp9S04 | Dark theme overlay pairs meet WCAG AA | `SessionColorsTest` | 5 pairs ≥ 4.5:1 |
| cp9S05 | Light pairs opaque and self-composited | `SessionColorsTest` | alpha 1.0, composite identity |
| cp9S06 | Dark pairs opaque and self-composited | `SessionColorsTest` | alpha 1.0, composite identity |
| cp9S07 | Focus indicator meets non-text contrast | `SessionColorsTest` | ≥ 3:1 both themes |
| cp9S08 | Themes differ so dark mode is not light | `SessionColorsTest` | surface/content differ, luminance ordering |
| cp9S09 | Luminance bounded and monotonic | `SessionColorsTest` | 0..1 bounds, equal-colour ratio 1.0 |
| cp9A01 | Typography never drops below 12 sp | `SessionUiContractTest` | all M3 styles ≥ 12 sp, lineHeight ≥ fontSize |
| cp9A02 | Shared control meets minimum touch target | `SessionUiContractTest` | `SessionControlMinTarget` ≥ 48 dp |
| cp9A03 | Shared control exposes role and semantics | `SessionUiContractTest` | `Role.Button`, description, state, disabled, focus |
| cp9A04 | SessionScreen uses tokens, no hardcoded colours | `SessionUiContractTest` | no `Color(0x…)` literals |
| cp9A05 | SessionScreen uses typography, no literal sp | `SessionUiContractTest` | no `N.sp` literals |
| cp9A06 | No hardcoded user-facing literals | `SessionUiContractTest` | no `text = "…"`, `label = "…"`, `contentDescription = "…"` |
| cp9A07 | Every referenced string resource exists | `SessionUiContractTest` | `R.string.*` ⊆ `strings.xml` |
| cp9A08 | Error state announced via live region | `SessionUiContractTest` | `LiveRegionMode.Assertive`/`Polite` present |
| cp9A09 | Theme provides session tokens and typography | `SessionUiContractTest` | `LocalDrishtiSessionColors provides`, M3 schemes |
| cp9A10 | Shared control defaults are accessible | `SessionUiContractTest` | clickable, indication, border, child semantics cleared |
| cp9A11 | Toolbar and extra keys route through shared control | `SessionUiContractTest` | ≥ 8 `SessionControl(` call sites, sticky keys, tags |
| cp9A12 | Formatted strings use positional arguments | `SessionUiContractTest` | no non-positional `%s`/`%d` in `strings.xml` |

## New CP-9 instrumented tests (4, compiled; run in DV-10)

| Test | Suite | Asserts |
|---|---|---|
| Shared control exposes button role and touch target | `SessionAccessibilityInstrumentedTest` | `Role.Button`, width/height ≥ 48 dp |
| Shared control announces content description | `SessionAccessibilityInstrumentedTest` | `ContentDescription` equals expected |
| Toggle control exposes toggle state and action | `SessionAccessibilityInstrumentedTest` | `OnClick` present, `StateDescription` set |
| Disabled control does not expose click action | `SessionAccessibilityInstrumentedTest` | no `OnClick` when disabled |

## Existing suites preserved

| Suite | Expected count |
|---|---|
| vnc-core | 98 |
| session | 148 |
| data | 22 |
| app | 74 (was 53; +9 `SessionColorsTest`, +12 `SessionUiContractTest`) |
| Total JVM | 342 |
| Native C | 16 (`vnc_unit_tests`, `vnc_framebuffer_tests`) |

Manual checks deferred to DV-10: TalkBack traversal, 200 % font scale, high-contrast mode, landscape/tablet layouts (CP-10).
