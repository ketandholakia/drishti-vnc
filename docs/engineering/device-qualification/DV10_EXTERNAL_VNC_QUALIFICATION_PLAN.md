# DV-10 — External VNC / SSH Qualification Plan

Date: 2026-12-22 (UTC); reviewed in DV-10-E1 and tooling implemented in DV-10-E2 on 2026-12-23 (UTC)
Status: **DV-10-E2 TOOLING IMPLEMENTED — LIVE EXECUTION NOT EXECUTED (DEFERRED TO OPERATOR)**

Eight instrumentation classes (14 tests) could not run in the emulator
qualification because they need live external VNC/SSH servers, credentials or
instrumentation arguments. This plan defines how to run them without touching
physical devices, user data or the host network beyond loopback. (The earlier
"15 tests" wording was an arithmetic error; source and the table below define
14 test methods. See `DV10_E1_EXTERNAL_TEST_MATRIX.md`.)

## 1. Prerequisites (host side)

- Linux/WSL2 host able to bind loopback ports only.
- Fixture packages (install only after explicit approval; not installed by
  any script): `tigervnc-standalone-server`, `tigervnc-tools`, `x11vnc`,
  `xvfb`, `x11-utils`, `imagemagick`, `feh`, `openssl`, `xclip`,
  `openssh-server`, `openssh-client`.
- `scripts/start-ssh-servers.sh` also creates two throwaway local users
  (`dvncpw`, `dvnckey`) and uses `sudo`; run only after explicit approval and
  remove those accounts afterwards.
- Throwaway credentials exported in the shell only (never committed or
  logged): `VNC_PASSWORD`, `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE`.
- Android emulator or physical test device reached through explicit
  `ADB_BIN` and `ANDROID_SERIAL`. Prefer a disposable emulator.

## 2. Fixture servers

`scripts/start-vnc-servers.sh` starts loopback-only TigerVNC/x11vnc fixtures:

| Port | Server | Auth | Purpose |
| --- | --- | --- | --- |
| 5971 | TigerVNC :71 | VncAuth | UI/session tests, key log |
| 5972 | x11vnc on Xvfb :72 | VncAuth | session tests |
| 5973 | TigerVNC :73 | None | session tests (None auth) |
| 5974 | TigerVNC :74 | None | 1920×1080 Tight/ZRLE perf baseline |
| 5975 | TigerVNC :75 | X509Vnc (cert A) | first-use trust |
| 5976 | TigerVNC :76 | TLSVnc | encrypted, unverified |
| 5977 | TigerVNC :77 | X509Vnc (cert B) | cert-swap / changed pin |
| 5978 | TigerVNC :78 | None | clipboard round trip with `xclip` |

From the emulator the host loopback is `10.0.2.2` on a same-host Linux CI
runner. For the local WSL2 + Windows emulator topology this assumption must be
validated: see `DV10_E1_NETWORK_TOPOLOGY.md` for the preferred loopback +
`adb reverse` path; do not rely on `10.0.2.2` reaching WSL2 loopback without
validation.

`scripts/start-ssh-servers.sh` starts two throwaway OpenSSH daemons on the
host: `:2222` (host key A, password + Ed25519 key users, TCP forwarding
allowed) and `:2223` (host key B, host-key-change test).

Neither script is run by `scripts/verify-host.sh`; both were left untouched
in this qualification.

## 3. Blocked classes and required arguments

Run each class through `scripts/qualify-instrumentation.py` (or the WSL-safe
orchestrator `scripts/run-external-qualification.sh`, which invokes it) with
explicit `ADB_BIN`/`ANDROID_SERIAL`. In the local WSL2 + Windows emulator
topology the runner passes `vncHost=127.0.0.1` and `sshHost=127.0.0.1` with
validated per-port `adb reverse` mappings; the `10.0.2.2` values shown in some
older CI notes apply only to same-host Linux CI. Arguments below are the
instrumentation `-e` keys read by each class.

| # | Class | Tests | Server / args | Expected outcome |
| --- | --- | --- | --- | --- |
| 1 | `ClipboardIncomingInstrumentedTest` | 1 | Port 5978; `-e vncHost 10.0.2.2 -e vncPort 5978 -e clipboardPrefix <prefix>`; `xclip` sets the server cut text | Server cut text appears in Android clipboard under allowed consent |
| 2 | `ClipboardOutgoingInstrumentedTest` | 1 | Port 5978; `-e vncHost 10.0.2.2 -e vncPort 5978 -e clipboardToken <token>` | Send-clipboard button delivers Latin-1 cut text to server |
| 3 | `ConnectionFlowUiTest` | 1 | Port 5900/5971-style VNC; `-e vncHost <host> -e vncPort <port> -e vncPassword <pw>` | Add profile, connect, type keys, disconnect |
| 4 | `PerfInstrumentedTest` | 2 | Port 5974 (busy 1920×1080 slideshow); `-e vncHost 10.0.2.2 -e vncPort 5974` | Tight and ZRLE frame metrics recorded |
| 5 | `SecretLeakInstrumentedTest` | 1 | Port 5971; `-e vncHost 10.0.2.2 -e vncPort 5971 -e vncPassword <pw>` | Password absent from logcat during connect |
| 6 | `SecurityInstrumentedTest` | 3 | Ports 5975/5977/5976/5971; `-e vncHost 10.0.2.2 -e vncPassword <pw>` (optional `vncPort`, `vncChangedCertPort`, `vncTlsVncPort`, `vncPlainPort`) | First-use pin, changed-pin block/update, encrypted-only hint |
| 7 | `SshTunnelInstrumentedTest` | 3 | `-e sshHost <host> -e sshPassword <pw> -e sshKeyPassphrase <pp>`; optional `sshPort` 2222, `sshChangedPort` 2223, `vncHostTunnel`, `vncPort` 5971, `vncPassword`; push test key to `/data/local/tmp/dvnc_ed25519` | Password tunnel + TOFU host-key change block; encrypted Ed25519 key; distinct errors |
| 8 | `VncSessionInstrumentedTest` | 2 | Port 5971; `-e vncHost 10.0.2.2 -e vncPort 5971 -e vncPassword <pw>` | First frame, clicks, disconnect; 20 reconnects without thread/native leaks |

## 4. Execution sequence

1. Confirm no host build/test is running and `build/verify-host.lock` is free.
2. Record `git rev-parse HEAD` and `git status --porcelain`.
3. Start fixture servers (after package installation approval).
4. Build/install APKs with `scripts/qualify-emulator.sh` preflight/install, or
   reuse the installed debug + androidTest APKs.
5. Run each class individually into a fresh `--out-dir`, capturing per-test
   results, raw runner output and exit codes.
6. Stop fixture servers and remove throwaway SSH users and credentials.
7. Record results in `DV10_ACCEPTANCE_MATRIX.md`,
   `DV10_INSTRUMENTATION_RESULTS.md` and the DV-10 evidence document; update
   `DV10_ACCEPTANCE_INVENTORY.json`.

## 5. Data-preservation and safety rules

- Never run `pm clear`, `adb uninstall`, `adb shell pm uninstall` or
  `adb emu wipe-data` against a device that may hold user data;
  `scripts/lib/adb.sh` blocks these command patterns and returns exit code 2.
  Emulator-only reset requires explicit operator approval and a disposable
  AVD.
- Install only with `adb install -r`; do not split/install other packages.
- Permission changes made by tests must be isolated and restored afterwards
  (see the local-network denial procedure in `scripts/qualify-instrumentation.py`).
- No firewall changes, no binding ADB/SSH/VNC beyond loopback, no global
  package installs without approval.
- If an operator-boundary violation occurs, stop, restore state, record it in
  the exit review and risk register, and re-run the affected verification.

## 6. Exit criteria for external qualification

- All 14 blocked tests executed with a recorded exit code; pass/fail honest
  and non-zero exit on failure; skipped required tests are not counted as
  passes.
- Fixture servers stopped and host state restored.
- Matrix rows previously marked `BLOCKED` updated with evidence or an
  explicit failure.
- Remaining manual checklist items (M1–M41) and physical-device items stay
  separately tracked; this plan does not claim them.

## 7. DV-10-E2 tooling and operator runbook (qualified 2026-12-24)

Implemented and mocked-verified tooling:

- `scripts/start-vnc-servers.sh` / `scripts/stop-vnc-servers.sh`: private
  `0700` state, `0600` password/key/log files, `-passwdfile` (no VNC password
  argv), explicit `-interface 127.0.0.1`/`-listen 127.0.0.1`, loopback
  assertions, tracked PID/PGID/start-time/cmdline metadata, bounded readiness,
  failure trap cleanup, verified idempotent stop.
- `scripts/start-ssh-servers.sh` / `scripts/stop-ssh-servers.sh`: loopback
  `ListenAddress 127.0.0.1`, encrypted client key via forced askpass helper
  and private `0600` secret file (no `ssh-keygen -N` argv), account prechecks,
  immediate daemon recording, bounded readiness, port `5999` closed assertion,
  cleanup only of accounts/PIDs/`/run/sshd` created by this run.
- `scripts/lib/adb.sh`: serial-scoped `reverse --list`/conflict
  check/add/verify/remove-recorded helpers, rejection of `--remove-all` and
  changed mappings, guarded Windows-path `push` restricted to
  `/data/local/tmp/<file>`, and the narrow operator-approved exact-path
  cleanup helper for `/data/local/tmp/dvnc_ed25519` while preserving the
  generic shell `rm` guard.
- `scripts/qualify-instrumentation.py`: `--arg`, `--arg-env`,
  `--expect-class`, `--redact-env`, fresh output directory, local-network
  permission restore, skip/incomplete/crashed/failed/blocked non-qualification,
  private `0600` artifacts, and destructive-argument refusal.
- `scripts/run-external-qualification.sh`: validates all ten WSL fixture
  listeners, Windows `127.0.0.1` forwarding banners, pre-existing reverse
  mappings, and device-side reachability before any test; runs the 8 classes /
  14 methods with per-class fresh evidence; performs clipboard/keylog/perf/
  secret host checks; always removes only recorded reverse mappings and the
  pushed key in an `EXIT`/`INT`/`TERM` trap; scans evidence for raw secrets.
- `scripts/verify-teardown-external.sh`: read-only verification of WSL and
  Windows fixture ports, displays/locks, state directories, known fixture
  process command lines (including clipboard helpers), accounts, optional
  `/run/sshd`, reverse snapshot restoration, pushed-key absence, and evidence
  secret scan.

### Operator prerequisite: no system sshd

`start-ssh-servers.sh` refuses to run while a system sshd is running, active or
enabled, and preflight reports this as BLOCKED. Installing `openssh-server`
enables `ssh.socket` automatically. If SSH into this WSL host is not needed:

```bash
sudo systemctl disable --now ssh.socket
```

### Operator execution command (interactive WSL bash from repository root)

The script generates fresh random throwaway credentials unless
`VNC_PASSWORD`, `SSH_PASSWORD` and `SSH_KEY_PASSPHRASE` are already exported.
Never supply production credentials.

```bash
bash scripts/live-external-qualification.sh
```

On exit, the trap always runs the stop scripts for any started fixture steps
and `scripts/verify-teardown-external.sh` (checking accounts `dvncpw`/`dvnckey`,
`/run/sshd` when it was absent before the run, fixture processes, WSL/Windows
ports, displays/locks, state directories, reverse snapshot, pushed-key
absence, and raw-secret scan). A cleanup or teardown verification failure
forces a non-zero exit even if tests passed. If sudo blocks or refuses
interactively, stop and rerun the printed sub-command after resolving sudo;
never grant passwordless sudo or weaken the preflight contract.
