# DV-10-E1 — Isolated Emulator ↔ WSL2 Fixture Network Topology

Date: 2026-12-23 (UTC)
Status: **DESIGN + VALIDATION PLAN — NOT EXECUTED**
Constraints: fixtures bind loopback only; no firewall changes; no global
network changes; no production credentials; do not assume the Android emulator
can reach WSL2 loopback.

## 1. Observed topology

- WSL2 is in NAT mode (`/mnt/c/Users/ketan/.wslconfig` has
  `localhostForwarding=true`, `dnsTunneling=true`, `autoProxy=true`, no
  `networkingMode=mirrored`).
- WSL2 address observed during probing: `172.25.85.121` (dynamic; not stable
  across restarts).
- Linux and Windows ADB servers are independent:
  - Linux `adb` on `127.0.0.1:5037` sees no devices.
  - Windows `adb.exe` is connected to `emulator-5554` online.
- The Android emulator is a Windows process; from inside that emulator,
  `10.0.2.2` is the emulator host loopback (Windows), **not** WSL2 loopback.
- No fixture listeners exist yet (packages not installed), so forwarding has
  only been probed against unrelated WSL listeners:
  - An earlier Windows `TcpClient` probe to WSL loopback port `17048` returned
    connection refused.
  - Later probes from Windows connected to `127.0.0.1:49374`,
    `127.0.0.1:46175`, and `localhost:49374`, while connecting to the WSL IP
    `172.25.85.121:49374` was refused.
- Conclusion: `localhostForwarding=true` is present, but behavior is not
  uniform enough to assume it works for every future WSL fixture port/IPv6
  socket. Per-port validation in DV-10-E2 is mandatory.

The existing CI workflow/runner (`scripts/run-emulator-tests.sh`, Linux GitHub
runner) uses `HOST=10.0.2.2` because the fixtures and emulator run on the same
Linux host. That assumption does **not** directly hold for local
WSL2 + Windows emulator + Windows `adb.exe` and must not be copied unverified.

## 2. Preferred candidate topology

Fixtures stay inside WSL2 on IPv4 loopback only:

| Service | WSL bind | Purpose |
| --- | --- | --- |
| TigerVNC | `127.0.0.1:5971`, `:5973`, `:5974`, `:5975`, `:5976`, `:5977`, `:5978` | UI/session, None auth, perf, X509/TLS, clipboard |
| x11vnc on Xvfb | `127.0.0.1:5972` | optional session auth variant |
| OpenSSH fixtures | `127.0.0.1:2222`, `127.0.0.1:2223` | SSH tunnel / host-key-change tests |

Proposed path for each fixture port:

```text
Android app in emulator-5554
  -> device loopback 127.0.0.1:<port>
  -> adb reverse tcp:<port> tcp:<port>   (device -> Windows adb server)
  -> Windows 127.0.0.1:<port>            (Windows adb server)
  -> Windows localhost forwarding        (requires per-port validation)
  -> WSL2 127.0.0.1:<port>               (fixture server)
```

Key properties:

- No fixture binds `0.0.0.0` or `::`. WSL listeners remain loopback-only.
- No firewall rule is opened; `adb reverse` is an outbound tunnel initiated by
  the existing device connection, not a host inbound listener beyond the
  existing ADB server.
- Android instrumentation receives `vncHost=127.0.0.1` and
  `sshHost=127.0.0.1` on the device side, not `10.0.2.2`.
- For `SshTunnelInstrumentedTest`, the SSH forward target is also
  `vncHostTunnel=127.0.0.1`, `vncPort=5971`. The forward is resolved by sshd
  inside WSL2, so it reaches the WSL loopback VNC fixture directly; the
  reverse mapping is only needed for the device→sshd leg on 2222/2223.
- The SSH tunnel test's refused-forward check targets port `5999` on the WSL
  side; it must remain closed (no fixture or unrelated WSL listener on 5999).

Fixture ports needed by the 14 external test methods are `5971`, `5974`,
`5975`, `5976`, `5977`, `5978`, `2222`, `2223`. Ports `5972`/`5973` are
available for optional `VncSessionInstrumentedTest` auth-matrix repetition
(see external test matrix), and preflight checks all ten fixture ports.

## 3. E2 validation procedure (must pass before any test)

After explicit operator approval, package installation, and fixture startup:

1. **WSL listener check**: confirm `ss -ltn` shows each required fixture port
   bound to `127.0.0.1` and not `0.0.0.0`/`*`/`::`. Confirm displays `:71`–`:78`
   used only by the fixture processes.
2. **Windows→WSL forwarding check**: from Windows PowerShell/.NET, connect a
   `TcpClient` to `127.0.0.1:<port>` for every required port. Read the fixture
   banner where applicable (`RFB` for VNC, `SSH-2.0` for SSH). Record each
   success/failure. A failure blocks qualification for that port.
3. **Guarded reverse mappings**: record the pre-existing
   `adb reverse --list` (must be empty or free of fixture ports). Add mappings
   one port at a time with the explicit Windows `adb.exe` and serial; verify
   `adb reverse --list`. E2 must fail rather than overwrite a conflicting
   existing mapping.
4. **Device-side reachability check**: from `emulator-5554`, verify
   `127.0.0.1:<port>` reaches the expected RFB/SSH banner (using an approved
   non-destructive device mechanism; no destructive `pm clear`/`uninstall`/shell
   `rm`). Only then run instrumentation with `127.0.0.1` hosts.
5. **Cleanup**: remove only the mappings created by this run with
   `adb reverse --remove tcp:<port>`; never use `adb reverse --remove-all`
   (it could remove unrelated mappings). Verify `adb reverse --list` returns to
   its pre-run state.

If step 2 or step 4 fails on any required port:

- Stop and report **BLOCKED**; do not run tests that cannot reach their
  fixture.
- Do not open firewall rules, do not bind fixtures to non-loopback
  interfaces, and do not alter host networking without a new explicit
  operator decision.
- Remove any reverse mappings created during the failed attempt.

## 4. Fallback options (not selected; require explicit approval)

| Option | Trade-off | Decision |
| --- | --- | --- |
| WSL2 mirrored networking (`networkingMode=mirrored` in `.wslconfig`, restart WSL) | Shares loopback but is a global WSL network change affecting other services; requires WSL restart and operator approval | Fallback only; not used in E1/E2 default |
| Windows-side TCP relay from Windows loopback to WSL | Needs an extra binary/script and a reachable non-loopback WSL endpoint or WSL-side relay; adds a new listener/process to manage | Not preferred; requires approval |
| Linux `adb` in WSL connecting to Windows emulator | Linux adb sees no devices; Windows emulator ADB endpoints are loopback-only; would require changing emulator bind/firewall or extra port forwarding | Not selected |
| Run fixtures on Windows | Windows toolchain differs from reviewed Linux scripts, requires separate installs/approval | Out of scope |

## 5. Security and cleanup invariants

- Bind only `127.0.0.1` in WSL; no `0.0.0.0`, `::`, or firewall rules.
- Use explicit `ADB_BIN` (Windows) and `ANDROID_SERIAL=emulator-5554`; never
  rely on an implicit device selection.
- Use the guarded `scripts/lib/adb.sh`; never run `pm clear`, `adb uninstall`,
  `emu wipe-data`, or shell `rm`. Adding/removing `adb reverse` must be a
  narrow, explicit, serial-scoped helper added in E2.
- Reverse mappings are temporary device state; clean them in a `finally`/
  `trap` path even when tests fail.
- Record all host/device state changes and failures in the E2 qualification
  evidence; leave no fixture processes, accounts, state directories, or
  reverse mappings behind.
