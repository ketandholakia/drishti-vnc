# DV-07 CP-17 A/B R1 — Exit Review

Date: 2026-12-22 (UTC)
Branch: `main` · HEAD `cf9db58` · R1 changes uncommitted in the working tree
Companion documents:
`docs/engineering/DV07_CP17_AB_R1_REMEDIATION.md`,
`docs/engineering/DV07_CP17_AB_R1_RUNTIME_REVIEW.md`,
`docs/engineering/DV07_CP17_AB_R1_VISUAL_REVIEW.md`

## 1. Scope

Remediation of the independent visual review's CONDITIONAL PASS for the CP-17 A/B dashboard: large-font adaptive cards, FAB/card clearance, address break segmentation, security badge word wrapping, and restrained visual polish. No Room schema change, no native change, no HTML design-baseline change, no CP-17C work, no push.

## 2. Entry gate

- HEAD `cf9db58`, clean baseline commit with the CP-17 A/B runtime work; earlier uncommitted CP-17 A/B fixes preserved.
- Design baseline untouched: `docs/design/dv07-cp10/mockups-v2.1.html`, `ANDROID_DESIGN_SYSTEM.md`, `ANDROID_COMPONENT_MAPPING.md`, `V2_1_R2_ACCEPTANCE_REPORT.md` (V2.1-R2 browser validation remains 225/225).
- Android device acceptance for the CP-17 A/B and R1 changes is on the emulator (`emulator-5554`); physical-device acceptance remains a separate DV-10 item.

## 3. Changes

| File | Change |
|---|---|
| `app/.../ui/ConnectionPresentation.kt` | `cardLayout(containerWidthDp, fontScale, addressLength)` with metadata-width accounting; `FAB_CLEARANCE_DP`; address segmentation (`addressPresentation` / `addressDisplay`) for IPv4, IPv6 and hostnames |
| `app/.../ui/ConnectionListScreen.kt` | Stacked four-row card structure; list viewport reserves the FAB strip; badges in a wrapping `FlowRow`; token spacing and thumbnail alignment |
| `app/.../ui/DrishtiComponents.kt` | `DrishtiBadge` wraps at word boundaries with top-aligned icon |
| `app/src/test/.../ui/ConnectionPresentationTest.kt` | Layout-decision matrix, FAB arithmetic, address segmentation and plain-text preservation |
| `app/src/test/.../ui/DashboardUiContractTest.kt` | Contract checks for layout inputs, full-width stacked address, no trailing chevron row, FAB reservation |
| `app/src/androidTest/.../ConnectionDashboardInstrumentedTest.kt` | 7 new measured-bounds R1 tests (15 in the class) |
| `docs/engineering/evidence/cp17-ab-r1-screenshots/` | 15 new captures, 10 before copies, manifest, contact sheet |
| `docs/engineering/DV07_CP17_AB_R1_*.md` | Remediation, runtime, visual and this exit review |
| `reports/Drishti-CP17-AB-R1-Visual-Review.zip` | Review package |

## 4. Test results summary

- JVM: 385 / 385 (vnc-core 98, session 148, data 22, app 117), 0 failed, 0 skipped.
- Native: 16 / 16.
- Lint: 0 errors.
- Instrumentation (emulator-5554): 8 classes, 40 tests, 40 passed (one transient launch-timing failure in `LocalNetworkPermissionUiTest` passed on documented single retry), 0 skipped; 8 external-server classes (15 tests) remain blocked on fixture servers.
- APKs: debug `35fc6ccb…c66ec` (59,721,974 bytes), androidTest `b361f7e5…2bf1` (1,467,870 bytes), both signed, 16 KB aligned.

## 5. Final qualification (recorded)

Host: `bash scripts/verify-host.sh --fresh` — exit 0, `VERIFY-HOST: PASS`.
Device: R1 debug + androidTest APKs installed with `install -r` (data preserved), cold launch clean; `cp17-ab-r1-final` 39/40 plus `cp17-ab-r1-netretry` 1/1 = 40/40.
Screenshots: 15 R1 captures in `docs/engineering/evidence/cp17-ab-r1-screenshots/`, reviewed in `DV07_CP17_AB_R1_VISUAL_REVIEW.md`.
Cleanup: five synthetic `CP17-AB` profiles deleted through the app UI (dashboard shows "No connections yet"); emulator font scale, density, size, rotation and night mode restored.

## 6. Decision

**DV-07 CP-17 A/B R1 — HOST AND EMULATOR QUALIFIED; PHYSICAL-DEVICE ACCEPTANCE PENDING.**

Open items:
- Physical-device acceptance and external-server VNC instrumentation (DV-10 external-server plan) remain pending; they are outside the R1 exit gate.
- The R1 changes remain uncommitted in the working tree; commit on request.
