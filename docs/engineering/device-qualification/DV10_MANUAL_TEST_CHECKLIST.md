# DV-10 — Manual Test Checklist

Complements the automated groups in `DV10_ACCEPTANCE_MATRIX.md`. Run on an
authorised target with synthetic test credentials only. Record results with
`DV10_EVIDENCE_TEMPLATE.md`.

## Startup and profiles

- [ ] M1 Launch app: profile list or empty state appears, no crash.
- [ ] M2 Create profile (name, host, port, password) via UI; appears in list.
- [ ] M3 Edit profile; invalid host/port rejected with inline message.
- [ ] M4 Force-stop and relaunch: profile persists.
- [ ] M5 Rotate / change configuration: current screen state preserved.
- [ ] M6 Kill process from recents, relaunch: profiles persist.
- [ ] M7 Fresh install on emulator: database created, empty state shown.
- [ ] M8 Migrate a v1/v2 fixture database (see migration tests): existing
  profiles and saved secret references remain usable.

## Authentication

- [ ] M9 Password authentication against disposable VNC server succeeds.
- [ ] M10 Cancel while connecting returns cleanly to list; no dangling
  session or dialog.
- [ ] M11 Prompt timeout: leave password prompt open until timeout; prompt
  closes, secret rejected, reconnect prompts again.
- [ ] M12 SSH tunnel: wrong passphrase fails with clear error; correct
  passphrase connects; second wrong attempt behaves the same.
- [ ] M13 Disconnect and reconnect (and reconnect after auth failure).

## Security and privacy

- [ ] M14 FLAG_SECURE: screenshot attempt fails/blank; recents preview shows
  no remote desktop or prompt text.
- [ ] M15 Certificate prompt: title/message readable; reject keeps session
  closed; changed fingerprint on :5977 raises the changed-cert error.
- [ ] M16 Plain fallback: PREFER_ENCRYPTED prompts consent for :5973;
  ALLOW_UNENCRYPTED connects silently; ENCRYPTED_ONLY blocks; cancel shows
  `TRANSPORT_CONSENT_DENIED` message.
- [ ] M17 Clipboard: cycle all four per-profile modes; verify blocked notice
  when disabled; confirm text from session A never appears in session B.

## Rendering and input

- [ ] M18 Resize desktop (`xrandr` on test server or restart server at new
  size); rotate device portrait/landscape; frame remains correct.
- [ ] M19 Pinch zoom and pan; double-tap; remote coordinates still map under
  zoom and pan.
- [ ] M20 Rendering under heavy load during disconnect (busy :5974).
- [ ] M21 4K framebuffer displays; oversized framebuffer (if injectable)
  rejected with error, session terminal.
- [ ] M22 Busy 1920×1080 server: disconnect while frames streaming; clean
  teardown.
- [ ] M23 Touch mode and touchpad mode: single and double click at corners.
- [ ] M24 Long press behaviour matches touchpad policy.
- [ ] M25 Drag: press, move, release — remote drag completes.
- [ ] M26 External mouse: move/hover, left, right, middle click, drag;
  button combinations; touch + mouse coexist.
- [ ] M27 Mouse wheel: vertical up/down and horizontal left/right scroll in a
  scrollable remote app; direction matches host desktop convention.
- [ ] M28 Physical keyboard: typing, Ctrl+C/V, Alt+Tab (or documented server
  handling), Shift/Alt/Ctrl/Meta combinations, Back/Home/Recents still work.
- [ ] M29 Focus loss: hold a key/button, switch app or unplug device; remote
  key/button released, nothing stuck on reconnect.
- [ ] M30 Immersive mode: toolbar toggle enters/exits fullscreen; system bars
  restored on exit; rotate in fullscreen; background/foreground; back
  navigation leaves fullscreen first; session end restores bars; FLAG_SECURE
  unchanged.
- [ ] M31 Software keyboard appears when a text field is focused and hides
  cleanly on session screen.

## Lifecycle

- [ ] M32 Home → return: session resumes or reconnects per policy, no crash.
- [ ] M33 Toggle airplane mode/Wi-Fi during session: error surfaced,
  reconnect works.
- [ ] M34 Rapid connect–cancel repeated 10×: no leak, no stuck dialog.
- [ ] M35 Session replacement: start B while A connected; A tears down.
- [ ] M36 Disconnect: thumbnail saved where policy expects; no crash.
- [ ] M37 Kill app mid-session; relaunch: clean state.

## Performance

- [ ] M38–M41 see `DV10_PERFORMANCE_PROCEDURE.md`.
