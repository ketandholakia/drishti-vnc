# DV-10 — Server and Fixture Test Matrix

Disposable test servers are started by the existing scripts (host side):

## VNC fixtures (`scripts/start-vnc-servers.sh`)

| Port | Server / auth | Resolution | Used by |
|---|---|---|---|
| 5971 | TigerVNC, VncAuth | 1024×768 | `ConnectionFlowUiTest`, `VncSessionInstrumentedTest`, input/smoke |
| 5972 | x11vnc on Xvfb, VncAuth | 1024×768 | `VncSessionInstrumentedTest` |
| 5973 | TigerVNC, None auth | 1024×768 | transport consent / None auth session test |
| 5974 | TigerVNC, None auth, busy JPEG slideshow | 1920×1080 | `PerfInstrumentedTest` (Tight, ZRLE), rendering-under-load |
| 5975 | TigerVNC, X509Vnc, self-signed cert A | 1024×768 | first-use trust / cert reject (`SecurityInstrumentedTest`) |
| 5976 | TigerVNC, TLSVnc (anonymous TLS) | 1024×768 | encrypted unverified path |
| 5977 | TigerVNC, X509Vnc, self-signed cert B | 1024×768 | cert-swap / changed fingerprint |
| 5978 | TigerVNC, None auth, xclip | 1024×768 | clipboard round trip (`Clipboard*InstrumentedTest`) |

## SSH fixtures (`scripts/start-ssh-servers.sh`)

| Port | Fixture | Used by |
|---|---|---|
| 2222 | sshd host key A, password + Ed25519 users, TCP forwarding | `SshTunnelInstrumentedTest` |
| 2223 | sshd host key B (changed host key) | TOFU change test |

## Credentials

- Disposable synthetic values only; the scripts generate/accept test-only
  passwords and keys. Never use personal credentials.
- Pass VNC coordinates to `verify-device.sh` via `--vnc-host/--vnc-port` and
  `VNC_PASSWORD` (or `--vnc-password`); the runner never echoes them and
  filters password/secret lines out of collected logcat.

## Network topology

| Target | Reachability |
|---|---|
| Linux emulator on same host | `10.0.2.2` (as in `scripts/run-emulator-tests.sh`) |
| Windows emulator (WSL host server) | run servers on Windows or forward; see `DV10_WINDOWS_WSL_SETUP.md` |
| USB physical device | `adb reverse tcp:5971 tcp:5971` etc., then `--vnc-host 127.0.0.1` |
| Wireless device | host LAN IP on a trusted network only |
| SSH tunnel tests | require SSH ports 2222/2223 reachable the same way |

## Per-class server requirements

| Instrumented class | Needs live server |
|---|---|
| `ConnectionFlowUiTest` | 5971 (+ SSH 2222 for tunnel path) |
| `VncSessionInstrumentedTest` | 5971, 5972, 5973 |
| `GestureInstrumentedTest` | 5971 |
| `InputInstrumentedTest` | 5971 (if session required) |
| `PerfInstrumentedTest` | 5974 |
| `ClipboardIncoming/OutgoingInstrumentedTest` | 5978 |
| `SecurityInstrumentedTest` | 5973, 5975, 5976, 5977 |
| `SshTunnelInstrumentedTest` | 2222, 2223 |
| `ScreenPrivacyInstrumentedTest`, `SecretLeakInstrumentedTest` | 5971 |
| `LocalNetworkPermissionUiTest` | API 37+ target |
| `RoomMigrationInstrumentedTest`, `DrishtiDatabaseMigrationTest` | none (local Room only) |

## Rules

- Start servers with the repository scripts only; stop the ones you started.
- 4K rendering (REN-07) has no fixture today; use an authorised remote 4K
  server and record it in the evidence, or add a fixture in a later change.
- Never point tests at production or personal remote desktops.
