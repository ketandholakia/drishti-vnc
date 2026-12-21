# DV-00 Input Review (Task I)

Sources: `app/.../input/TouchpadController.kt` (393), `app/.../ui/RemoteSurfaceView.kt`, `app/.../ui/SessionScreen.kt`, `vnc-core/.../KeySyms.kt`, `session/.../SessionViewModel.kt`.
Static review only — **no gesture or input test was executed in DV-00** (instrumented `GestureInstrumentedTest` exists, not run).

## 1. Touch (direct mode)

| Capability | Status | Evidence |
|---|---|---|
| Direct touch pointer (down/move/up) | Implemented | `RemoteSurfaceView` maps view coordinates through the inverse Matrix to framebuffer coordinates; sends button-mask pointer events via `SessionViewModel.sendPointer` |
| Single tap = left click | Implemented | Down/up pointer sequence |
| Drag | Implemented | Move events with button held |
| Double tap = zoom toggle (fit ↔ 100 %) | Implemented | Touchpad controller and/or view gesture recognizer; `TouchpadListener.toggleZoom()` |
| Long press | In touchpad mode: long-press drag holds the left button (see §2). In direct mode, long-press-drag is simply a drag | Static |
| Right click | Touchpad: two-finger tap. Direct: not exposed (no long-press menu) | `TouchpadController` Mode.TWO tap handling |
| Middle click | **Absent** | No gesture maps to button mask bit 2 (`MIDDLE`) |
| Pinch zoom | Implemented (two-finger scale, clamped limits) | `TouchpadListener.zoomBy(factor, focusX, focusY)` |
| Pan | Implemented (two-finger drag in direct mode; one-finger drag moves pointer in touchpad mode; zoomed view can also be panned) | `panBy(dx, dy)` |
| Two-finger scrolling (touchpad) | Implemented — vertical = wheel buttons 4/5; horizontal = buttons 6/7 when the server supports wheel horizontal | `TouchpadListener` scroll callbacks; README limitation: horizontal scroll depends on server wheel support |
| Gesture cancellation | Implemented — `cancel()` resets mode/pointers and releases held buttons | `TouchpadController.cancel()` |

## 2. Touchpad mode specifics (`TouchpadController`)

- `viewportScale` scales pointer deltas to framebuffer pixels (`oneFingerDragMovesPointerRelativeToViewportScale` test).
- Single finger drag = relative pointer move; tap = left click; double-tap-drag (when within timeout) = drag-lock style left-button hold; **two-finger tap = right click**; long-press then drag = left button held until lift.
- Mode state: `NONE → ONE → TWO` with pointer bookkeeping (`pointers` map keyed by pointer id); `moveAll(positions, timeMs)` handles multi-finger transitions.
- Pointer motion is coalesced before reaching native (`sendPointer` queued/coalesced in `VncSession`/`vnc_jni.c` command pump).

## 3. Mouse (external)

| Capability | Status | Evidence |
|---|---|---|
| USB/Bluetooth mouse hover, right-click, wheel, middle-click | **Absent** | No `onGenericMotionEvent`, no `ACTION_HOVER_*`, no `BUTTON_SECONDARY` handling anywhere in `app/src/main` (grep = 0) |
| External mouse treated as touch | Falls back to touch/OS pointer emulation only | — |

→ **DV-RISK-018** (P3).

## 4. Keyboard

| Capability | Status | Evidence |
|---|---|---|
| On-screen IME text field → keys | Implemented | `BasicTextField` in `SessionScreen`; text changes mapped character-by-character to X11 keysyms via `KeySyms` and sent as `sendKey(keysym, down/up)` |
| Keysym mapping | Implemented | Latin-1 code points map directly; higher keysyms via a small table in `KeySyms.kt` (BACKSPACE, TAB, RETURN, ESC, arrows, F1–F12, Home/End/PgUp/PgDn/Del, modifiers) |
| Extra keys row | Implemented | Esc, Tab, sticky Ctrl/Alt/Super, arrows, Home, End, PgUp, PgDn, Del, F1–F12, Ctrl+Alt+Del (`ExtraKey` list, `SessionScreen.kt:541+`) |
| Sticky modifiers | Implemented | Tapping Ctrl/Alt/Super toggles active state; applied to next key/text and then cleared |
| Ctrl+Alt+Del | Implemented | Button sends chord via `sendKey` down/up sequence |
| Hardware keyboard | **Absent** | No `onKeyDown`, `onPreviewKeyEvent`, or `KeyEvent` handling in main source (grep = 0) |
| Physical modifier keys (Ctrl+C etc. from hardware keyboard) | **Absent** | Not handled |

## 5. Input dispatch architecture

```
RemoteSurfaceView / TouchpadController      SessionScreen (IME, extra keys)
                 │                                        │
                 ▼                                        ▼
      SessionViewModel.sendPointer / sendKey / sendCutText / clipboard
                 │
                 ▼
            VncSession  ──► NativeVnc.sendPointer / sendKey / sendCutText
                 │
                 ▼ (queue_lock in vnc_jni.c)
        LibVNCClient SendPointerEvent / SendKeyEvent / SendClientCutText
```

- Pointer events are coalesced (latest position per pump) to avoid queue flooding during fast drags; button presses and key events are queued FIFO so chords are not reordered.
- Input is ignored/closed-guarded when no session is running (`VncSession` closed check).
- Sticky modifiers live in Compose state; rotation preserves them (only `permissionDenied`/screen state is saveable; modifier state is recreated).

## 6. Input validation and error presentation

- `SessionViewModel.reportInputError(message)` surfaces invalid-input errors while no session runs.
- Text conversion drops/`?`-replaces non-Latin-1 characters for clipboard; key text for code points > 0xFF depends on the keysym table.
- `TouchpadController` unit tests (15) cover drag scaling, two-finger scroll, pinch zoom, cancel, double-tap; they were **not executed** in DV-00 (BLOCKED).

## 7. Findings

| ID | Severity | Finding |
|---|---|---|
| DV-RISK-018 | P3 | No hardware keyboard support, no external mouse hover/wheel/right/middle, no middle-click gesture, no immersive mode |
| DV-RISK-009 | P1 | Extra-keys/toolbar targets are clickable text ~24–30 dp high, 11 sp — hard to hit accurately on phones |
| — | P3 | No long-press context-menu/right-click in direct-touch mode (only touchpad two-finger tap) |
| — | P3 | Non-Latin input relies on table coverage in `KeySyms.kt`; not verified for all scripts (requires runtime verification) |

## 8. Proposed verification scenarios (not executed)

1. Direct-touch tap/drag/pinch/double-tap on a real device against TigerVNC with `xev` logging button and motion events.
2. Touchpad: one-finger move, tap, two-finger tap (expect button 3), long-press drag, two-finger scroll vertical/horizontal (expect buttons 4/5 and 6/7).
3. Extra keys: sticky Ctrl + `c` sends Ctrl+C chord (verify in `xev`).
4. External USB mouse: hover, wheel, right/middle (expected currently: no effect → confirms gap).
5. Hardware keyboard: verify current no-op behaviour before implementing.

## 9. CP-8 follow-up (DV-06, 2026-12-21)

Implemented on host and pending device/hardware acceptance:

- Hardware keyboard: `HardwareKeyInput.kt` maps Android key codes (letters, digits,
  punctuation, Enter, Backspace, Tab, Esc, arrows, Home/End, PgUp/PgDn, Insert, Delete,
  F1–F12, keypad, modifiers) and meta state (Shift, Ctrl, Alt, Meta) to X11 keysyms;
  `HardwareKeyDispatcher` sends modifier presses/releases, key repeat (up+down) and key-up,
  and releases held keys on focus loss, session change and detach. Events are ignored and
  not consumed when no session exists.
- External mouse: `ExternalMouseInput.kt` maps hover movement (relative AXIS_X/AXIS_Y scaled
  by viewport scale, clamped to the desktop), `AXIS_VSCROLL`/`AXIS_HSCROLL` wheel notches
  (buttons 4/5 and 6/7, fractional accumulation) and `BUTTON_PRIMARY/SECONDARY/TERTIARY`
  to the RFB mask (buttons 1/3/2). Unchanged events send nothing.
- Immersive mode: `ImmersiveModeController` hides system bars with
  `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`; the toolbar `Full`/`Exit full` button toggles it,
  and bars are restored on toggle-off, session end and screen disposal. `FLAG_SECURE`
  ownership remains with `ScreenPrivacy`.
- Touch path unchanged: finger/touchpad events still go through `TouchpadController`.
- Device scenarios above remain pending (no Android target attached); see
  `DV06_CP8_DEVICE_ACCEPTANCE.md`.
