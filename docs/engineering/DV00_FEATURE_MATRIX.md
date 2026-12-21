# DV-00 Feature Matrix (Task K)

Status values: **IMPLEMENTED** (code path complete by inspection), **PARTIAL** (works for a subset or depends on external support), **ABSENT** (no code), **UNVERIFIED** (cannot confirm without runtime).
Verification: static inspection at `3b35f952` only; runtime verification was BLOCKED (`DV00_BUILD_VERIFICATION.md`). Machine-readable copy: `inventory/features.csv`.

## Connections and profiles

| Feature | Status | Notes | Evidence |
|---|---|---|---|
| Create / edit / delete connection | IMPLEMENTED | Validation, save flow, error display | `ProfileEditorScreen.kt`, `ProfileRepository.kt` |
| Connection list, search, recent ordering | IMPLEMENTED | Search by name/host; `lastUsedAt` ordering | `ConnectionListScreen.kt`, `ProfileStore.kt` |
| Connection thumbnails | IMPLEMENTED | Last-frame PNG stored per profile, generated at release (on Main thread — DV-RISK-006) | `VncSession.makeThumbnailPng`, `FileThumbnailStore`, `SessionViewModel.releaseSession` |
| Multiple simultaneous connections | ABSENT | One `SessionViewModel` / one session | `MainActivity.kt` |
| Automatic reconnect | ABSENT | No retry loop; manual leave + reconnect | `SessionViewModel.kt` |
| Connection history | ABSENT | Only last-used ordering | `ProfileRepository.kt` |
| Import / export | ABSENT | — | — |
| Wake-on-LAN / discovery | ABSENT | — | — |

## Authentication and encryption

| Feature | Status | Notes | Evidence |
|---|---|---|---|
| None (security type 1) | IMPLEMENTED | — | `vnc_jni.c`, `VncSession.kt` |
| VNC password (type 2, DES challenge) | IMPLEMENTED | 8-char DES truncation is protocol-limited | `vnc_jni.c` classifier; README |
| VeNCrypt TLS (X509None / X509Vnc) | IMPLEMENTED | Requires server support; policy enforced | `Security.kt`, patches |
| ARD / Apple security type 30 + username credential | IMPLEMENTED (static) | `onSecurityChanged(state, ard)`, ARD badge; no test evidence | `NativeCallbacks.java`, `SessionScreen.kt` |
| Certificate fingerprint pinning & change detection | IMPLEMENTED | Stored pin always wins; mismatch prompts | `Security.kt:109-123`, `SessionViewModel.kt:585-600` |
| First-use trust (TOFU) with fingerprint display | IMPLEMENTED | Prompt shows subject/issuer/validity/SHA-256 | `SessionViewModel`, `SessionScreen` |
| System CA trust | IMPLEMENTED | Chain validated by `X509TrustManager` + custom hostname matcher | `Security.kt:126-215` |
| Security policy Allow / Prefer / Encrypted only | IMPLEMENTED | Default Prefer; Prefer falls back to plain | `SecurityPolicy`, `ConnectionProfile.kt:53` |
| User-visible encryption indicators | IMPLEMENTED | Badge text "Not encrypted" / "Encrypted, server not verified" / "Encrypted and verified" | `Security.kt:32-35`, `SessionScreen` |
| SSH tunnel (password or key, optional passphrase) | IMPLEMENTED | sshj; TOFU host-key pinning; loopback forwarder | `SshTunnel.kt` |
| SSH host-key change detection | IMPLEMENTED | `SSH_HOST_KEY_CHANGED` | `SshTunnel.kt:118-142` |

## Clipboard

| Feature | Status | Notes | Evidence |
|---|---|---|---|
| Server → phone clipboard | IMPLEMENTED | Sets Android primary clip while foreground | `SessionScreen` LaunchedEffect |
| Phone → server clipboard | IMPLEMENTED | Auto-push on first Running frame + `ON_RESUME` when enabled; toolbar button | `pushClipboardFromPhone` |
| Clipboard toggle per profile | IMPLEMENTED | `clipboardEnabled`, default `false` | `ConnectionProfile.kt:55` |
| Latin-1 only | PARTIAL | Non-Latin-1 code points become `?` | `Security.kt:219-230` |

## Input

See `DV00_INPUT_REVIEW.md` for detail.

| Feature | Status |
|---|---|
| Direct touch tap/drag, pinch zoom, pan, double-tap fit/100 % | IMPLEMENTED |
| Touchpad mode (relative pointer, right-click two-finger tap, long-press drag, scroll, pinch) | IMPLEMENTED |
| Extra keys row, sticky Ctrl/Alt/Super, F1–F12, Ctrl+Alt+Del | IMPLEMENTED |
| IME text → keysyms | IMPLEMENTED (Latin-1 + table) |
| Middle click | IMPLEMENTED (host-qualified; device pending) — mouse middle button via `MouseInputMapper` (`BUTTON_TERTIARY` → RFB button 2); touchpad gesture unchanged |
| Hardware keyboard | IMPLEMENTED (host-qualified; device pending) — `HardwareKeyInput.kt`, `RemoteSurfaceView.onKeyDown/onKeyUp` with Shift/Ctrl/Alt/Meta, repeat and release |
| External mouse hover / wheel / right / middle | IMPLEMENTED (host-qualified; device pending) — `ExternalMouseInput.kt`, `RemoteSurfaceView.onGenericMotionEvent` + touch-source mouse routing |
| Immersive fullscreen toggle | IMPLEMENTED (host-qualified; device pending) — `ImmersiveModeController` and `immersiveButton` toolbar toggle; restores bars on exit/session end |

## Display and quality

| Feature | Status | Notes | Evidence |
|---|---|---|---|
| Hardware-canvas SurfaceView, GPU Matrix zoom/pan | IMPLEMENTED | No CPU rescale | `RemoteSurfaceView.kt` |
| Remote cursor overlay | IMPLEMENTED | ARGB cursor Bitmap scaled | `RemoteSurfaceView.drawCursor` |
| Desktop resize | IMPLEMENTED | No size cap (DV-RISK-005) | `VncSession.kt`, `vnc_jni.c` |
| Quality presets (Fast/Balanced/Best) | IMPLEMENTED | JPEG/zlib 3/1, 6/5, 9/9 | `QualityPreset` |
| Encoding list | IMPLEMENTED (fixed) | `tight zrle hextile copyrect raw` | `VncConfig.DEFAULT_ENCODINGS` |
| Color depth selection, adaptive quality, bandwidth monitor, FPS cap, low-bandwidth mode | ABSENT | — | — |
| Immersive / fullscreen | ABSENT | Edge-to-edge only | `MainActivity.kt` |

## Session lifecycle

| Feature | Status | Notes |
|---|---|---|
| State machine with explicit states | IMPLEMENTED | `SessionStateMachine.kt` |
| Background grace period (30 s) then disconnect | IMPLEMENTED | `SessionViewModel.onAppBackgrounded/onAppForegrounded` |
| Rotation survival | IMPLEMENTED | ViewModel + saveable screen state |
| Process-death reconnect | IMPLEMENTED (static) | `LaunchedEffect(profile.id)` reconnect from Closed (commit `3b35f952`) |
| Distinct error titles for VNC vs SSH vs TLS | IMPLEMENTED | `errorTitle`, `enrichError`, `SshTunnel` error kinds |
| Auto-reconnect / retry in running state | ABSENT | DV-RISK-015 |
| Local network permission (API 37+) | IMPLEMENTED | Rationale, denied state, Open settings |

## Persistence and app security

| Feature | Status | Notes |
|---|---|---|
| Room profiles + migration 1→2 | IMPLEMENTED | Schema export disabled (DV-RISK-023) |
| Tink AES-256-GCM secret store | IMPLEMENTED | Keystore master key, DataStore ciphertext |
| Biometric gate for saved secrets | IMPLEMENTED (static) | `requireBiometric` + `BiometricPrompt` |
| Backup exclusion | IMPLEMENTED | `allowBackup=false` + rules |
| Screen capture protection (`FLAG_SECURE`) | ABSENT | DV-RISK-004 |

## Diagnostics

| Feature | Status | Notes |
|---|---|---|
| About screen with native build info | IMPLEMENTED | `AboutScreen`, `VncLibrary.buildInfo()` |
| `DrishtiPerf` timing logs | IMPLEMENTED | `RemoteSurfaceView.kt:365,371` |
| Native build version reporting | IMPLEMENTED | `NativeVnc.buildInfo()` |
