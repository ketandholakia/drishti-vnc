# DV-10-E1 — Fixture Isolation and Cleanup Review

Date: 2026-12-23 (UTC)
Status: **E2 REMEDIATION IMPLEMENTED + MOCKED-VERIFIED — LIVE FIXTURES NOT EXECUTED**
(see `DV10_E2_EXIT_REVIEW.md` section 5 for finding disposition)

Review scope: `scripts/start-vnc-servers.sh`,
`scripts/start-ssh-servers.sh`, `scripts/lib/adb.sh`,
`scripts/qualify-instrumentation.py`, `scripts/run-emulator-tests.sh`, and
the CI wiring in `.github/workflows/native.yml`. This review was static plus
read-only process/port/account inspection. No fixture server, account, install,
or firewall action was performed.

One repository configuration defect was fixed during E1:
`scripts/start-ssh-servers.sh` wrote `ListenAddress 0.0.0.0`; it now writes
`ListenAddress 127.0.0.1`. DV-10-E2 subsequently implemented the remediations
below in the fixture/ADB/runner/teardown scripts and covered them with mocked
non-privileged tests; live fixture/account/topology execution remains pending
operator action (see `DV10_E2_EXIT_REVIEW.md`). The original findings are kept
for traceability; RUN-3 remains a documented residual risk (transient
instrumentation `-e` argv/adbd exposure, mitigated by throwaway values,
redaction, and artifact scans).

## 1. `scripts/start-vnc-servers.sh`

Positive controls observed:

- TigerVNC commands pass `-localhost`; `x11vnc` passes `-localhost`.
- Xvfb uses `-nolisten tcp`.
- Dedicated displays `:71`–`:78` and ports `5971`–`5978` avoid normal desktop
  displays/ports.
- X.509 private keys are written with `chmod 600`.

Open findings:

| ID | Severity | Finding | Impact | Required E2 remediation |
| --- | --- | --- | --- | --- |
| VNC-1 | High | No stop/cleanup script, no PID/PGID files, no trap on startup failure. Servers are launched with `setsid ... &` and survive the script. | Partial failures or test failures leave VNC/Xvfb/x11vnc/feh/xev processes, display locks, and listeners running; later runs collide or leak resources. | Add explicit PID/PGID + start-time/cmdline metadata per process, a `trap` cleanup for failure paths, and an idempotent stop script that verifies ownership before signalling only its own processes (no broad `pkill`). |
| VNC-2 | High | `x11vnc -passwd "$VNC_PASSWORD"` puts the throwaway VNC password in the process command line. | Any same-host process listing/log can observe the credential. | Write an x11vnc password file with `0600` permissions under a `0700` state directory and pass the file path via x11vnc's password-file option; validate syntax after install. Do not put secrets in argv. |
| VNC-3 | Medium | `rm -rf build/vnc-servers` followed by `mkdir -p "$STATE"` recreates the state directory with default umask; `passwd` and logs have no explicit restrictive permissions. Only X.509 keys are `chmod 600`. | TigerVNC password file and fixture logs can be readable by other local users under a common `0022` umask; state directory is not protected. | Set `umask 077` (or explicit `chmod 700` on state dir and `chmod 600` on password/credential/log files); avoid broad `rm -rf` without verifying the resolved state path is inside the repository build directory and owned by the current user. |
| VNC-4 | Medium | No port/display collision precheck, no readiness wait beyond fixed `sleep 2`/`sleep` calls, and errors after spawning some processes can leave a mixed partial state. | Slow startup can fail intermittently; collisions can start on unintended displays or leave earlier servers alive. | Reuse preflight checks; poll each port/display readiness with bounded timeouts; fail fast and invoke the trap cleanup if any fixture fails. |
| VNC-5 | Medium | `feh`, `xev`, and `xclip` child processes launched from the script are not tracked or cleaned up. The CI runner separately uses `pkill -f "xclip -selection clipboard"` and `xclip` feed/watch background loops. | Orphaned X clients keep displays/clipboards alive after teardown and can interfere with later runs. | Track fixture-owned child PIDs/PGIDs; restrict cleanup to recorded/verified ownership; do not use broad `pkill` patterns. |
| VNC-6 | Low/Medium | Comments claim "Android emulator reaches runner loopback through 10.0.2.2"; this is CI-Linux-topology specific and unvalidated for WSL2 + Windows emulator with Windows `adb.exe`. | E2 could point tests at an unreachable host and misdiagnose failures. | Update comments/runner documentation to the validated topology in `DV10_E1_NETWORK_TOPOLOGY.md` (`127.0.0.1` + guarded `adb reverse` on WSL2; `10.0.2.2` only on same-host CI Linux). |
| VNC-7 | Low | Generated slideshow assets in `build/vnc-servers` are left after exit; no cleanup removes them. | Disk residue and stale state across runs. | Teardown removes fixture state dir after server ownership check; keep generated assets isolated under `build/vnc-servers`. |

## 2. `scripts/start-ssh-servers.sh`

Positive controls observed:

- Config limits `AllowUsers` to the two throwaway users, disables root login,
  uses `UsePAM no`, `PidFile` under fixture state, and now binds
  `ListenAddress 127.0.0.1` after the E1 fix.
- Host keys are distinct for ports 2222/2223; `ssh-keygen` host keys have no
  passphrase; client key is encrypted with a passphrase.

Open findings:

| ID | Severity | Finding | Impact | Required E2 remediation |
| --- | --- | --- | --- | --- |
| SSH-1 | High | Original `ListenAddress 0.0.0.0` exposed both fixture sshd instances on all host interfaces. | Network exposure beyond the isolated loopback/emulator boundary. **Repository config fixed in E1 to `127.0.0.1`; runtime not yet exercised.** | Keep `127.0.0.1` binding; verify via `ss -ltn` in E2 before starting tests; add a startup assertion that each listener is loopback-only. |
| SSH-2 | High | Creates persistent OS accounts `dvncpw` and `dvnckey` with `sudo useradd`/`chpasswd`; no stop/account-removal script and no `trap` cleanup. | Host accounts and home directories persist after qualification/failure; repeated runs reuse stale accounts. Requires privileged interactive sudo approval. | Require explicit operator approval before execution. Track whether each account existed before the run; on teardown remove only accounts created by this run (`userdel -r`) and verify absence, including on failures. Never touch unrelated profiles/accounts. If the operator requires zero host-account mutation, use an approved isolated alternative (disposable WSL distro/container or namespace with private passwd) rather than modifying normal WSL accounts. |
| SSH-3 | High | `ssh-keygen -N "$SSH_KEY_PASSPHRASE"` exposes the client-key passphrase in process arguments. | Same-host process inspection can read the throwaway passphrase. | Generate the encrypted client key without the passphrase in argv (for example an askpass helper supplied by file descriptor/file with `SSH_ASKPASS_REQUIRE=force`, `0600` helper/secret files, or another validated non-argv mechanism). Verify generated key remains encrypted and clean helper files. |
| SSH-4 | Medium | `sudo chmod 644 build/ssh-servers/sshd-*.log` makes verbose logs world-readable; state directory permissions are set `700` (good) but logs are loosened. | Verbose auth/connection metadata could be read by other local users. | Keep logs `0600` inside `0700` state; avoid widening permissions. |
| SSH-5 | Medium | No port collision precheck, no readiness wait beyond `sleep 1`, no trap/signal cleanup, and `rm -rf "$STATE"` runs before validating the path/environment. | Partial startup can leave sshd processes; collisions or failed configs can leave stale state; broad removal risk if root/repo path is misconfigured. | Reuse preflight port/state checks; verify resolved state path is under repository `build/`; poll both ports for SSH banner with timeout; trap cleanup on any failure; record only owned sshd PIDs. |
| SSH-6 | Medium | `sudo mkdir -p /run/sshd` and `sshd -t`/`sshd -f` use privileged host paths; no check for an existing system sshd or pre-existing `/run/sshd` ownership. | Host mutation beyond the fixture state; potential interaction with a host sshd if installed later. | Verify no system sshd is running/enabled before fixture start; document the privileged `/run/sshd` creation; clean up only fixture PIDs; never enable a system sshd service or open firewall rules. |
| SSH-7 | Medium | Counterpart VNC password for tests (`vncPassword`) is separate; SSH fixture uses `echo "$PW_USER:$SSH_PASSWORD" | sudo chpasswd` and gives key user a throwaway password. | Password handling on stdin is preferable to argv, but shell tracing/xtrace or error output could leak if `set -x`/verbose logging is added; user accounts are globally visible. | Keep secrets out of argv/logs/traces; avoid `set -x`; validate no secret appears in logs before teardown; document residual instrumented-argument exposure (see section 5). |
| SSH-8 | Low | `sshd` config sets `StrictModes no`, `UsePAM no`, `AllowTcpForwarding yes`, `PasswordAuthentication yes` for loopback tests. | Acceptable only because listeners are loopback-only and users are throwaway; loosening would raise risk if binding regresses. | Keep config scoped to fixture state, assert loopback binding, restrict permissions, and remove throwaway users/state on cleanup. |

## 3. ADB guard and qualification runner gaps

| ID | Severity | Finding | Impact | Required E2 remediation |
| --- | --- | --- | --- | --- |
| ADB-1 | Medium | `scripts/lib/adb.sh` has strong destructive guards for `pm clear`, `uninstall`, `emu wipe-data`, and shell `rm`, and handles Windows path conversion for install, but has no `adb reverse` helper. | E2 external topology depends on temporary reverse mappings that must be explicit, conflict-checked, serial-scoped, and cleaned up exactly. | Add a guarded helper that lists current mappings, refuses conflicts, adds only explicit serial-scoped ports, records mappings created by this run, and removes only those mappings. |
| ADB-2 | Medium | `drishti_adb_checked` does not reject `reverse --remove-all` or similar blanket cleanup. | A broad cleanup could remove unrelated user/device mappings. | Reject `reverse --remove-all` (or explicitly never call it) and use per-port `reverse --remove tcp:<port>` only for recorded fixture mappings. |
| ADB-3 | Medium | `drishti_adb_install_path` uses `wslpath -w` for install paths, but E2 also needs to `adb push` `client_ed25519` to `/data/local/tmp/dvnc_ed25519`; no push helper/wrapper exists and Windows `adb.exe` needs host-path handling. | Wrong path or unguarded device residue. | Add a guarded push helper with explicit serial and proper host path conversion; document that `/data/local/tmp/dvnc_ed25519` is throwaway encrypted test key on a disposable emulator. The existing guard blocks shell `rm`, so do not attempt destructive cleanup; operator must approve disposable-emulator residue or a non-destructive cleanup mechanism. |
| RUN-1 | High | `scripts/qualify-instrumentation.py` has no external `-e` argument support and treats skipped tests as non-problematic (`any_problem` ignores `skipped`). | Running external classes would either skip everything or report a false pass without exercising fixtures. | Extend the runner (or add a dedicated external runner) to pass per-class instrumentation args, require expected executed test counts, fail on skipped required tests, capture raw outputs/JSON/TSV, and preserve destructive guards/permission-state restore. |
| RUN-2 | High | `scripts/run-emulator-tests.sh` hardcodes `adb` on PATH and `HOST=10.0.2.2`, passes credentials via Gradle `-P` command-line properties, uses broad `pkill`/emulator-stop commands, and assumes same-host Linux fixtures. | Unsafe/misleading in local WSL2 + Windows `adb.exe` topology; credentials can appear in host process arguments; broad kills can impact unrelated emulator processes. | Do not reuse unmodified for local E2. Use explicit `ADB_BIN`/serial and `127.0.0.1` + validated `adb reverse`; avoid Gradle property secrets if possible; track only owned processes; keep runner reference commands for clipboard/key-log/perf checks but re-implement WSL-safe orchestration. |
| RUN-3 | Medium | Secret exposure through instrumentation `-e` arguments is inherent to the test design: CI notes that adbd logs the `am instrument` command line and filters adbd lines when scanning logcat; Gradle properties also carry the secret in host argv. | Throwaway credentials may transiently appear in process listings/adbd logs. | Use only throwaway credentials, never production secrets; keep lifetime short; avoid xtrace/echo; redirect/redact runner logs; verify captured artifacts contain no secret; retain the adbd-line filter only where justified and document residual exposure. |

## 4. Isolation alternatives and recommendation

| Approach | Host-account mutation | Package/network mutation | Assessment |
| --- | --- | --- | --- |
| Approved WSL fixture packages + throwaway `dvncpw`/`dvnckey` with strict trap/finally cleanup | Creates two local accounts during run (operator-approved) | Global WSL package install; no firewall change; loopback-only listeners | **Recommended E2 path if operator approves**: lowest script change, matches CI semantics; requires mandatory verified cleanup. |
| Disposable WSL distro/container with private `/etc/passwd` and sshd | Avoids normal WSL user accounts | Requires installing fixture packages into separate environment and networking through WSL/Windows topology; extra complexity | Consider only if operator refuses normal WSL account creation; requires separate approval/design. |
| Chroot/namespace with private passwd | May avoid host accounts | Stock sshd/account tooling inside isolated root still needs packages/mounts/privileges; more failure modes | Not selected for E2 without a dedicated design. |

Regardless of choice, E2 teardown must verify:

- no fixture ports (`5971`–`5978`, `2222`, `2223`) remain listening on WSL or
  Windows (`ss -ltn`, `netstat.exe -ano`);
- no fixture processes remain (recorded PIDs/PGIDs and verified command lines
  only; no broad pattern kills);
- displays `:71`–`:78` and X locks are absent;
- `build/vnc-servers` and `build/ssh-servers` are removed;
- fixture accounts `dvncpw`/`dvnckey` are absent (or restored to pre-run
  state if they existed before, which preflight currently reports);
- `adb reverse --list` matches the recorded pre-run state;
- logs/artifacts contain no raw credentials and `git status` has no generated
  secrets/state.

## 5. Credential and privileged-operation summary

Secrets required only as throwaway test values at execution time:
`VNC_PASSWORD`, `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE`. They must be supplied
via environment (never committed, never in docs/Git, never printed by
preflight). E2 must eliminate argv exposure in `x11vnc` and `ssh-keygen`,
restrict file permissions, and minimize/record instrumentation-argument
exposure.

Privileged operations requiring explicit operator approval before E2:

1. `sudo apt-get update` and `sudo apt-get install -y ...` for the eight
   missing packages (exact command in `DV10_E1_DEPENDENCY_MATRIX.md`).
2. `sudo` account creation (`dvncpw`, `dvnckey`), `/run/sshd` creation, and
   encrypted-key setup for `start-ssh-servers.sh`; plus account removal on
   teardown.
3. Starting/stopping loopback-only fixture daemons and any temporary
   `adb reverse` mappings (no firewall/global network changes).
4. Any fallback topology choice if Windows→WSL loopback forwarding validation
   fails.
