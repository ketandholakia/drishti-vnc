# DV-07 CP-17 — Device Acceptance Checklist (Pending)

Status: **BLOCKED — no authorised Android device or emulator attached.**
Device preflight 2026-12-22: `verify-device.sh --preflight` exit 2, outcome
BLOCKED, "no usable authorised Android target". Host-side verification and
instrumentation compilation are complete; rendered Android evidence does not
exist yet, so visual parity with V2.1-R2 is **not claimed**.

## Required device checks (DV-10 / CP-17-I)

Run on an authorised device with `scripts/verify-device.sh` (no application
data is deleted by the runner):

- [ ] Instrumentation suites, including new
      `ConnectionDashboardInstrumentedTest` (8 tests: rendering/selection,
      search/empty/clear, overflow edit/delete confirmation, empty/loading
      states, long names/hostnames/IPv6 at 320 dp and 2.0× font, 48 dp
      targets/semantics, compact and expanded containers, light/dark themes).
- [ ] Existing suites: CP-9 `SessionAccessibilityInstrumentedTest` (4 tests),
      `ConnectionFlowUiTest`, privacy, clipboard, gesture, input, perf.
- [ ] TalkBack: header buttons, search field, connection card (name, address,
      badges, connect), overflow menu, FAB, empty-state action, dialog.
- [ ] Font scales 1.3×, 1.5×, 2.0×: header, search, cards, empty state,
      dialogs — no clipping or accidental horizontal scroll.
- [ ] Widths 320, 360, 375, 390, 411, 600, 840, 1280 dp (phone, foldable,
      tablet/emulator): stacked/compact/wide cards, 16/20/24 dp gutters,
      720 dp cap.
- [ ] System bars and display cutouts: content respects `safeDrawing` in
      portrait and both landscape orientations; IME does not cover search.
- [ ] RTL: logical padding and start/end alignment mirror correctly.
- [ ] Light and dark themes: contrast and surfaces match the approved tokens.
- [ ] Rotation and split-screen: state (search query, open menu/dialog)
      behaves sanely; no crash.
- [ ] Rendered visual comparison against `docs/design/dv07-cp10/mockups-v2.1.html`
      (dashboard, empty state, loading, long content, dark theme), with
      screenshots stored under `docs/engineering/evidence/`.

## Not yet covered on device

- Compose instrumentation executes only on a device/emulator; the 8 new
  tests are compiled but unexecuted.
- Motion (fade transition) and reduced-motion behaviour.
- Real thumbnail files written by a session (fallback path is tested in unit
  logic only).
