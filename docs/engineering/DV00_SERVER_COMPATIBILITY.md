# DV-00 Server Compatibility (Task L)

**Rule applied:** a server is never marked verified without test evidence from this audit. No server was exercised in DV-00 (build/emulator/native smoke were BLOCKED/NOT RUN). Statuses below are therefore classification of what the client *supports by code*, not test results.

Status vocabulary: `EXPECTED`, `PARTIAL`, `UNSUPPORTED`, `UNKNOWN`.

## 1. RFB security types

| Type | Name | Client support | Status | Notes |
|---|---|---|---|---|
| 1 | None | Yes | EXPECTED | Plain; badge "Not encrypted" |
| 2 | VNC Authentication (DES challenge) | Yes (LibVNCClient) | EXPECTED | Protocol-limited 8-byte password |
| 5 | RA2 | No | UNSUPPORTED | Not referenced |
| 16 | Tight (security type) | No | UNSUPPORTED | README states LibVNCClient does not support TightVNC security type 16 |
| 18 | TLS (VeNCrypt style) | Not enabled directly | UNKNOWN | VeNCrypt negotiated via type 19 |
| 19 | VeNCrypt | Yes: X509None, X509Vnc (+ patch: client-certificate and security preference) | EXPECTED | Needs TLS server cert; TOFU/pin/system CA trust |
| 30 | Apple Remote Desktop (ARD) | Yes (flag captured, username passed) | EXPECTED (untested) | Username/password; no test/fixture in repo |
| 113 | UltraVNC MS Logon II | No | UNSUPPORTED | Not referenced |
| 256+ | VeNCrypt sub-types via patch | as built by patched LibVNCClient | EXPECTED | Not exhaustive in repo docs |

## 2. Encodings

Client preference string: `tight zrle hextile copyrect raw` (`VncConfig.DEFAULT_ENCODINGS`).

| Encoding | Support | Status |
|---|---|---|
| Raw | Yes | EXPECTED |
| CopyRect | Yes | EXPECTED |
| RRE / CoRRE / Hextile | Yes (LibVNCClient) | EXPECTED |
| TRLE / ZRLE | Yes | EXPECTED; covered by `PerfInstrumentedTest` scenario (not run) |
| Tight (JPEG quality configurable + zlib level) | Yes | EXPECTED; preset maps 3/1, 6/5, 9/9 |
| Tight cursor / DesktopSize / ExtendedDesktopSize pseudo-encodings | Yes (LibVNCClient) | EXPECTED |
| JPEG (7) / others | Not preferred | UNKNOWN |
| H.264 / other vendor encodings | No | UNSUPPORTED |

## 3. Server matrix

| Server | Version | Security types | Encodings | Status | Evidence / notes |
|---|---|---|---|---|---|
| TigerVNC | README/CI fixture; version not pinned in repo | None, VncAuth, VeNCrypt | Tight/ZRLE/Raw per LibVNC | PARTIAL | Used in CI host-smoke and emulator fixture (README + workflow); **not executed in DV-00** |
| x11vnc | README/CI fixture; version not pinned | None, VncAuth | Raw/CopyRect/Tight | EXPECTED | Used for clipboard/smoke fixture in CI; not run in DV-00 |
| RealVNC Server | not tested | Likely None/VncAuth/VeNCrypt | LibVNC set | UNKNOWN | No evidence |
| TightVNC (server) | not tested | None/VncAuth; security type 16 unsupported | Tight/ZRLE | UNKNOWN (type-16 PARTIAL/UNSUPPORTED) | Known limitation from README |
| UltraVNC | not tested | MS Logon II unsupported | Ultra/Raw/ZRLE | UNKNOWN | No evidence |
| LibVNCServer-based (e.g., QEMU VNC, x11vnc) | not tested | None/VncAuth/VeNCrypt | LibVNC set | UNKNOWN | No evidence |
| Apple Remote Desktop / macOS Screen Sharing | not tested | ARD type 30 | LibVNC set | UNKNOWN | Code path exists (ard flag, username); untested |
| noVNC / WebSocket endpoints | n/a | Raw TCP only | n/a | UNSUPPORTED | Needs a WebSocket-to-TCP proxy in front |
| SSH tunnel to any above | README fixtures | Passthrough | Passthrough | EXPECTED | `SshTunnelInstrumentedTest` exists (not run) |

## 4. Known protocol limitations (from README, confirmed in code/docs)

1. TightVNC security type 16 unsupported (LibVNCClient).
2. Horizontal scroll relies on server support for wheel buttons 6/7.
3. Clipboard is Latin-1 only.
4. Desktop sizes are unbounded (DV-RISK-005).
5. No RDP/VNC gateway, no WebSocket transport.

## 5. What would make a server classification real

For each server row, run the existing instrumented tests (`VncSessionInstrumentedTest`, `SecurityInstrumentedTest`, `Clipboard*InstrumentedTest`, `PerfInstrumentedTest`) against a pinned server version in CI and record: version, negotiated security type, chosen encoding, certificate outcome, pass/fail. Until then, classifications stay EXPECTED/UNKNOWN.
