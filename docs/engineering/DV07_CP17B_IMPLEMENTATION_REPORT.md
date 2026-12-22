# DV-07 CP-17-B — Connection Dashboard Implementation Report

Date: 2026-12-22 · Branch: `main` · Baseline: `485d230` / `99f77f5`

## What changed

`app/src/main/java/com/vittix/drishtivnc/ui/ConnectionListScreen.kt` rebuilt on
the CP-17-A components, with the public parameters unchanged plus
`loading: Boolean = false`. `MainActivity.kt` now collects the profile flow
with a nullable initial value so the genuine first-frame state shows the
loading skeleton instead of a false empty state.

### Dashboard features

- **Header**: "Connections" title (tokenised `titleLarge`) with a 48 dp About
  icon button (`aboutButton` test tag preserved).
- **Search**: tokenised pill search field (`searchField`) with clear action
  (`searchClear`), using the existing `ProfileRepository.filter` behaviour
  (name, host, username). No filter button, grid/list switch or favourites —
  those are not functional in production and remain deferred.
- **Connection cards** (`ConnectionPresentation.cardLayout`):
  - STACKED below 300 dp container width (phone 320 dp viewport yields a
    288 dp card): thumbnail, name + overflow, full-width metadata rows,
    trailing connect button.
  - COMPACT 300–380 dp: 60 × 56 dp thumbnail.
  - WIDE ≥ 381 dp: 84 × 54 dp thumbnail.
  - Name up to two lines; host:port in monospace with tabular numerals and
    no line cap or ellipsis; bare IPv6 hosts are bracketed for display
    (`[2001:db8::10]:5900`).
  - Metadata shows only stored data: username (when set), quality preset
    label, security policy badge (TLS required / TLS preferred / Unencrypted
    allowed) and SSH tunnel badge when `sshEnabled`. No fabricated status,
    recent activity or last-connected text.
  - Thumbnail uses the saved last-frame PNG when present, otherwise a tonal
    gradient with the server icon.
  - Card click connects (`connectionItem-<name>` test tag preserved); a 48 dp
    trailing chevron button also connects; a 48 dp overflow menu exposes
    Edit and Delete (`editProfile`, `deleteProfile` test tags preserved).
  - Delete opens the confirmation dialog (`confirmDelete` preserved).
- **Add connection**: 48 dp+ Material 3 FAB (`addProfile` preserved),
  primary colour, 20 dp radius, bottom-end above the list's 96 dp bottom
  padding.
- **States**: loading skeleton (`loadingState`, content description "Loading
  connections"), empty profile state with next-step "Add connection" action
  (`emptyState`, `emptyAddProfile`), empty search state naming the query with
  "Clear search" action (`emptySearchState`, `clearSearch`). Body state
  changes use a short fade (180 ms in / 120 ms out, fade only).
- **Layout**: `WindowInsets.safeDrawing`, `imePadding()`, adaptive gutter
  (16/20/24 dp) and the existing 720 dp readable cap centred on medium and
  expanded windows; single readable column at 840/1280 dp (two-pane list/detail
  is deferred to subphase G by the CP-17 prompt).
- **Strings**: every user-facing string added to `strings.xml`
  (`connection_*`); no literals in dashboard or component code.
- **Appearance**: light and dark themes come from the Material 3 schemes and
  app tokens; no one-off colours.

### Preserved behaviour

Connection, add, edit, delete and profile management callbacks unchanged;
existing navigation and `MainActivity` flows unchanged; delete confirmation
preserved. Untouched files include all session, security, native, data and
session-lifecycle code (`FLAG_SECURE`, secret handling, certificate
verification, SSH auth, clipboard consent, transport consent, hardware input,
framebuffer limits, teardown ordering, database schema).

### Prototype-only items kept out

Favourites, persistent recent metadata, grid/list view preference, search
filter chip, and "last connected" relative text. The existing "Recent" section
(order by `lastUsedAt` from the existing repository query) is preserved as
existing functionality; no schema change.

## Tests

- `ConnectionPresentationTest` (8 JVM tests): card layout at required
  viewports, thumbnail sizes, IPv6/long host formatting, metadata derived
  only from stored fields, security/SSH indicators.
- `DashboardUiContractTest` (10 JVM source contracts, shared with Phase A):
  test tags preserved, string resources, adaptive container usage, no
  ellipsis on hostnames, no prototype-only features, no WebView.
- `ConnectionDashboardInstrumentedTest` (8 Compose instrumented tests,
  compiled in the instrumentation APK; **not executed** — no device):
  rendering and selection, search/empty-search/clear, action menu edit and
  delete confirmation, empty and loading states, long names/hostnames/IPv6 at
  320 dp and 2.0× font scale, 48 dp targets and semantics, compact and
  expanded widths, light and dark themes.

## Exit status

Host-side **qualified**; device execution of the instrumentation suite and
rendered visual comparison are **pending** (DV-10 blocked). Visual parity
with the HTML prototype is not claimed.
