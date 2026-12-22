# DV-07 CP-10 — Device Acceptance

Device acceptance remains **pending** under DV-10.

Preflight on 2026-12-22: `bash scripts/verify-device.sh --preflight` →
`outcome: BLOCKED`, `reason: no usable authorised Android target`,
`exit_code: 2`.

## Required runtime checks (not yet run)

1. TalkBack traversal of session toolbar, extended keys and prompts.
2. Font scale 1.3, 1.5, 2.0 on connection list, session toolbar and dialogs.
3. Widths 320 / 360 / 411 / 600 / 840 / 1280 dp and portrait/landscape flip
   mid-session without session recreation.
4. Split-screen / resizable window: remote surface stays usable, toolbar
   scrolls, connection list remains centred and capped.
5. Fullscreen entry/exit and system-key coexistence with hardware keyboard.
6. Existing CP-9 instrumented accessibility tests (4).

No device or emulator was attached; nothing above is claimed as passed.
