# DV-07 CP-10 — Entry Review

Date: 2026-12-22 · Branch: `main` · Expected HEAD: `4469d88` (DV-07 CP-9)

## Accepted baseline

| Gate | CP-9 baseline |
|---|---|
| Working tree | clean at `4469d88` |
| JVM tests | 342/342 (vnc-core 98, session 148, data 22, app 74) |
| Native C suites | 16/16 |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | signed, 16 KB ELF aligned |
| Instrumentation APK | signed, 16 KB ELF aligned |
| Instrumented tests | 4 accessibility tests compiled, not run (no device) |
| Device preflight | `BLOCKED` (exit 2, no authorised device attached) |

## CP-10 entry gate

The approved DV-07 plan permits host-side CP-10 implementation (UI design
system, decomposition, adaptive layout, mockups, tests) while DV-10 device
acceptance remains pending. `bash scripts/verify-device.sh --preflight` returned
exit 2 (`no usable authorised Android target`, `adb devices` empty). Device
acceptance is therefore **not** claimed; runtime TalkBack, font-scale, rotation
and multi-window checks stay pending under DV-10.

## UI architecture inventory (before CP-10)

| File | Lines | Responsibility | State owner |
|---|---|---|---|
| `SessionScreen.kt` | 1,619 | Session route, lifecycle observer, clipboard bridge, connecting/error sheet, toolbar, extra keys, scroll strip, prompts, platform helpers | `SessionViewModel` |
| `ConnectionListScreen.kt` | 225 | Profile list, search, delete confirm, thumbnails | hoisted callbacks |
| `ProfileEditorScreen.kt` | 632 | Profile form and validation | local + repository |
| `AboutScreen.kt` | 107 | App identity and legal text | none |
| `RemoteSurfaceView.kt` | 574 | Bitmap rendering, touch/pointer input, hardware key routing | session + input helpers |
| `SessionControl.kt` | 136 | CP-9 shared 48 dp accessible control | stateless |
| `SessionColors.kt` | 120 | CP-9 session light/dark colour tokens + contrast util | `LocalDrishtiSessionColors` |
| `DrishtiTheme.kt` | 65 | Typography scale and session tokens | theme |
| `ImmersiveMode.kt` | 38 | System bar hiding | host activity |

Observed CP-10 gaps:

- One 1,619-line session file mixed route, chrome, dialogs and Android platform helpers.
- Brand colour scheme defaulted to Material baseline (purple) rather than the product palette.
- No spacing/radius token scale; many literal dp values across screens.
- No window width classification; list/editor stretch to full window width on tablets.
- No adaptive layout rules documented or tested.

## Scope split

**Mandatory CP-10 implementation (done):** cohesive file split of `SessionScreen`,
CP-10 semantic colour/spacing/radius tokens with contrast tests, window width
classification with tests, adaptive content width on the connection list,
design documentation and standalone mockups.

**Explicitly deferred:** connection list and profile editor full visual
modernisation (spec and mockups only), remote-session toolbar overflow menu and
zoom controls beyond existing actions, extended-keyboard redesign, database or
authentication changes, CP-11 work.
