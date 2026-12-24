# DV-10-E2 — Implementation Prompt: External VNC/SSH Qualification Hardening and Execution

You are continuing DV-10 after the completed DV-10-E1 preparation stage. Read
these repository documents first:

- `docs/engineering/device-qualification/DV10_E1_ENVIRONMENT_INVENTORY.md`
- `docs/engineering/device-qualification/DV10_E1_DEPENDENCY_MATRIX.md`
- `docs/engineering/device-qualification/DV10_E1_NETWORK_TOPOLOGY.md`
- `docs/engineering/device-qualification/DV10_E1_EXTERNAL_TEST_MATRIX.md`
- `docs/engineering/device-qualification/DV10_E1_FIXTURE_ISOLATION_REVIEW.md`
- `docs/engineering/device-qualification/DV10_E1_EXIT_REVIEW.md`
- `docs/engineering/device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`
- `scripts/start-vnc-servers.sh`, `scripts/start-ssh-servers.sh`,
  `scripts/lib/adb.sh`, `scripts/qualify-instrumentation.py`,
  `scripts/run-emulator-tests.sh`
- the eight external test classes under `app/src/androidTest/java/com/vittix/drishtivnc/`

Current baseline: `main` at `c5ad5eeb859521c1ca61dcb25779d1871fb4074b` with
uncommitted E1 preparation changes. No packages installed, no OS accounts
created, no fixture servers started, no external tests executed. The actual
external inventory is **8 classes / 14 tests**; missing-argument skips are not
passes.

## 1. Hard constraints

- Do not modify Android application source, resources, build configuration, or
  instrumentation tests unless a genuine test defect is found and explicitly
  approved by the operator. Do not start CP-17D.
- Preserve DV-RISK-026: never run `pm clear`, `adb uninstall`,
  `emulator wipe-data`, delete app databases, delete unrelated profiles, or use
  destructive ADB commands. Run every device command through the guarded
  `scripts/lib/adb.sh` with an explicit Windows `ADB_BIN` and
  `ANDROID_SERIAL`.
- No production credentials. Use only throwaway values supplied at execution
  time via environment; never commit, print, or leave them in logs/artifacts.
- Never bind fixtures to `0.0.0.0`/`::`, open firewall ports, or make global
  network changes without a new explicit operator approval. Fixtures remain
  loopback-only.
- Do not enable or start a system sshd service. Do not commit or push unless
  the operator explicitly asks after reviewing results.
- Do not suppress, skip, or misreport missing dependencies or failed tests.
  Missing prerequisites stay BLOCKED; non-zero exit on failure.

## 2. Operator approvals required before privileged execution

Stop and obtain explicit approval for each of the following before executing it:

1. `sudo apt-get update` and `sudo apt-get install -y` for the eight missing
   packages listed in `DV10_E1_DEPENDENCY_MATRIX.md`.
2. Interactive sudo, creation of throwaway accounts `dvncpw`/`dvnckey`,
   `/run/sshd`, and verified account removal on teardown; or an explicitly
   chosen isolated alternative if host account creation is refused.
3. Throwaway credentials exported only in the execution environment:
   `VNC_PASSWORD`, `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE`.
4. Disposable target `emulator-5554` with Windows `adb.exe`, temporary
   `adb reverse` mappings, and handling of `/data/local/tmp/dvnc_ed25519`
   (guarded shell `rm` is blocked; document disposal strategy).
5. Per-port Windows→WSL loopback validation and the preferred topology. If
   validation fails, stop and report BLOCKED; any fallback requires separate
   approval.

Script/document hardening and mocked tests may be implemented after reading the
E1 docs, but do not execute privileged installs/accounts/servers/tests until
approvals are explicit.

## 3. Implementation tasks

### A. Harden VNC fixtures (`scripts/start-vnc-servers.sh` + stop script)

- Protect state directory (`umask 077`/`chmod 700`) and permission sensitive
  files (`passwd`, generated credentials, logs) as `0600`.
- Remove `VNC_PASSWORD` from `x11vnc` argv; use a `0600` password file and
  x11vnc's password-file option, validating behavior after installation.
- Record PID/PGID plus start-time/cmdline metadata for every fixture process
  (TigerVNC, Xvfb, x11vnc, xev, feh, clipboard children).
- Add failure-path `trap` cleanup, bounded readiness polling for every port and
  display, and collision prechecks consistent with preflight.
- Add an idempotent stop script that verifies process ownership before kill,
  cleans only fixture-recorded processes/IPC/state, and checks displays/locks
  and state directories. No broad `pkill -f` patterns.
- Update topology comments to reflect the validated `127.0.0.1` +
  `adb reverse` path on WSL2 (keep `10.0.2.2` reference scoped to same-host CI
  Linux only).

### B. Harden SSH fixtures (`scripts/start-ssh-servers.sh` + stop script)

- Keep `ListenAddress 127.0.0.1`; assert listeners are loopback-only before
  reporting ready.
- Remove `SSH_KEY_PASSPHRASE` from `ssh-keygen` argv using a validated
  non-argv mechanism (e.g., forced askpass helper reading a `0600` secret file,
  cleaned afterwards).
- Keep state/log permissions restrictive (`0700` dir, `0600` logs/keys);
  avoid `chmod 644` logs.
- Add bounded readiness polling, prechecks, and `trap` cleanup; record only
  owned sshd PIDs.
- Record pre-existing account state; create `dvncpw`/`dvnckey` only after
  approval; provide verified cleanup (`userdel -r` only for accounts created by
  this run; restore pre-existing state if any). Verify `/run/sshd` and no system
  sshd interference; never enable system sshd services.
- Ensure port `5999` on the WSL SSH host remains closed for the refused-forward
  test.

### C. Guarded ADB reverse/push helper (`scripts/lib/adb.sh`)

- Add explicit serial-scoped helpers to list/add/remove `adb reverse` mappings
  with Windows path/executable handling via `ADB_BIN`.
- Reject conflicting pre-existing mappings and blanket `reverse --remove-all`;
  record mappings created by the run and remove only those exact ports in
  cleanup.
- Add a guarded `adb push` helper with correct Windows host-path conversion for
  `client_ed25519` → `/data/local/tmp/dvnc_ed25519`; never use destructive
  cleanup.
- Preserve all existing destructive-command guards and add mocked tests for the
  new helpers (including refusal paths and teardown behavior).

### D. External runner support (`scripts/qualify-instrumentation.py` or dedicated runner)

- Support per-class `-e` instrumentation arguments for the eight external
  classes, with fresh per-group output directories, raw logs, JSON/TSV summary,
  process exit status, expected vs recorded test counts, and explicit skipped
  count.
- Treat skipped required tests (missing args/assumeTrue), incomplete/crashed
  runs, failures, and blocked classes as non-passing qualification results.
- Preserve local-network permission state capture/restore and destructive ADB
  guards.
- Implement WSL-safe orchestration equivalent to the CI runner's host-side
  duties for the 14 tests: xclip feed/watcher for clipboard, xev key-log check
  for `abc1`, SSH key push, perf logcat + `scripts/perf-summary.py`, secret
  logcat checks. Do not blindly reuse `run-emulator-tests.sh` (it hardcodes
  Linux `adb`, `10.0.2.2`, and broad `pkill`/emulator stop).
- Avoid exposing secrets in long-lived process argv/logs where possible;
  redact captured logs; verify artifacts do not contain raw credentials.

### E. Topology validation and execution

Only after approvals and preflight PASS:

1. Run `scripts/preflight-external-vnc.sh` with explicit `ADB_BIN` and
   `ANDROID_SERIAL`; record exit code and output. Require PASS (exit 0), not
   BLOCKED/FAIL.
2. Start approved fixtures securely; verify WSL listeners are loopback-only.
3. Validate every required fixture port from Windows (`TcpClient` to
   `127.0.0.1:<port>`, expect TCP connect and RFB/SSH banner where applicable).
4. Record pre-existing `adb reverse --list`; add mappings via guarded helper;
   verify device-side reachability from `emulator-5554`; stop if any port fails.
5. Run the 8 classes / 14 methods with explicit arguments using `127.0.0.1` and
   guarded reverse mappings; capture per-test evidence and verify executed
   count = 14, zero skipped/failed/errors, exit 0.
6. In `finally`/trap cleanup: stop fixtures, remove only created reverse
   mappings, delete fixture state, remove only created accounts, and verify
   ports/processes/displays/accounts/reverse/state restoration. Confirm logs and
   artifacts contain no raw credentials.

## 4. Documentation and evidence deliverables

- Update `DV10_ACCEPTANCE_MATRIX.md`, `DV10_INSTRUMENTATION_RESULTS.md`,
  `DV10_ACCEPTANCE_INVENTORY.json`, and the DV-10 evidence document with honest
  results, commands, exit codes, per-test counts, environment/topology
  validation, cleanup verification, and blocked/failed/skipped anomalies.
- Add or update fixture-setup/runbook documentation with exact commands and
  teardown steps (no secrets).
- Update the E1 exit review or add an E2 exit review recording approvals,
  executed privileged operations, verification, residual risks, and any
  deviations.
- Keep manual checklist (M1–M41) and physical-device items separately tracked;
  do not claim them from emulator/external execution.

## 5. Verification checklist

```bash
bash -n scripts/preflight-external-vnc.sh
bash -n scripts/tests/preflight-external-vnc-test.sh
bash -n scripts/start-vnc-servers.sh
bash -n scripts/start-ssh-servers.sh
bash scripts/tests/preflight-external-vnc-test.sh
# plus mocked tests for new cleanup/reverse/runner helpers
ADB_BIN="<approved Windows adb.exe>" ANDROID_SERIAL=emulator-5554 \
  bash scripts/preflight-external-vnc.sh   # must be PASS (exit 0) before execution
# execute external qualification and require exit 0 with 14 executed, 0 skipped/failed/errors
# teardown verification: ss -ltn, netstat.exe -ano, id dvncpw/dvnckey, state dirs,
# adb reverse --list, no fixture processes, no secrets in artifacts
git diff --check
```

## 6. Acceptance criteria

- All open High/Medium findings in `DV10_E1_FIXTURE_ISOLATION_REVIEW.md`
  resolved or explicitly accepted by operator with documented rationale.
- Preflight mocked tests and real preflight PASS before execution.
- Topology validation passes for all required ports; no firewall/non-loopback
  binding changes.
- All 8 external classes / 14 tests execute non-skipped with documented
  pass/fail evidence and honest exit codes; total executed = 14 with zero
  failures/errors/skips for a clean qualification.
- Teardown fully verified: no fixture processes/ports/displays/state dirs,
  no created accounts left, reverse mappings restored, no secret leakage.
- No Android app source changes, no CP-17D, no destructive ADB commands, no
  commits/pushes without explicit operator request.
