# DV-07 CP-10 — Screen Specifications

Mockups: `docs/design/dv07-cp10/mockups.html` (standalone HTML, light/dark
toggle, synthetic profiles: Office Workstation, Design PC, Development Server).
Mockups are design reference only; only items marked **implemented** are in
production code.

## Connection list (spec; adaptive width **implemented**)

Material 3 top app bar, search field, existing thumbnails, title + host:port
(tabular numerals), security badge (TLS/SSH vs Unencrypted), row context menu,
add-connection action, empty state with next step, loading skeleton, error with
retry. Compact: single pane. Expanded: list pane + selected-profile pane
(spec only).

## Profile editor (spec)

Sections in order: General, Server connection, Authentication, Security, SSH
tunnel, Display, Input, Clipboard, Advanced. Collapsed sections for optional
groups (SSH tunnel, Advanced). Existing validation and persistence unchanged.
Production form is not restructured in CP-10.

## Remote session (**implemented** via existing toolbar; visual direction)

One status line, one-row toolbar on compact/landscape, two scrollable rows on
portrait. Actions: Keys, Extra, Scroll, Fit/100%, Fullscreen, Ctrl+Alt+Del,
Send clipboard, Disconnect (destructive, confirmed). Extended keys keep
normal / selected-modifier / pressed semantics; no stuck modifiers; no key
changes. No auto-hide or repositioning added.

## Dialogs

Authentication (VNC password, SSH password, SSH passphrase), certificate
identity (changed fingerprint shown in full, never truncated), transport
consent, clipboard consent, connection error, disconnect confirmation.
Unified structure: title (heading), supporting text, single full-width secure
field, 48 dp checkbox rows, primary + secondary actions, scrollable content,
error text in `colorScheme.error` with live-region on blocking prompts.
Secret state remains request-scoped and non-saveable.

## About / settings (spec)

App identity, version, existing legal text, acknowledgements, existing
configuration actions. No new database-backed features.

## Deferred

Two-pane expanded connection list, profile editor sectioning, toolbar overflow
menu, zoom controls beyond Fit/100%, extended-keyboard visual redesign.
