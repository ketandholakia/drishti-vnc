# DV-10-E2 — Exit Review

Date: 2026-12-23 (UTC)
Stage: DV-10-E2 external VNC/SSH qualification hardening and execution support
Status: **EXTERNAL QUALIFICATION PASSED ON EMULATOR - 14/14 (section 12)**.
Sections 1-7 describe the state before live execution.
Baseline: `main` at `c5ad5eeb859521c1ca61dcb25779d1871fb4074b`
Changes: uncommitted, unpushed; no Android application source changes; six
instrumentation tests updated with operator approval (sections 10-11); no
CP-17D work.

## 1. Scope and handoff boundary

DV-10-E2 implemented the fixture lifecycle, credential-argv hardening, guarded
ADB reverse/push/key-cleanup helpers, WSL-safe external runner, teardown
verification, and mocked regression tests required by
`../prompts/DV10_E2_IMPLEMENTATION_PROMPT.md`.

The assistant did **not** execute live fixture startup, account creation,
reverse mapping changes, device instrumentation, or teardown against the real
host/emulator. Live execution is intentionally deferred to the operator using
the exact trap-guarded command in
`DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md` section 7. No external test is marked
passed in this stage; the 8 external classes / 14 tests remain **NOT EXECUTED**
until operator evidence exists.

## 2. Approvals and privileged operations

Approvals accepted from operator for this stage:

1. Fixture packages were installed externally by the operator; no `apt-get`
   was run by the assistant.
2. Interactive `sudo` is approved for throwaway accounts `dvncpw`/`dvnckey`,
   `/run/sshd` creation/removal, and verified cleanup; the assistant did not
   grant or request passwordless sudo.
3. Throwaway credentials are supplied only via execution environment variables
   `VNC_PASSWORD`, `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE`; no values are stored
   in scripts, docs, or Git.
4. Target `emulator-5554` via explicit Windows `ADB_BIN` and
   `ANDROID_SERIAL=emulator-5554`; temporary per-port `adb reverse` mappings;
   exact-path cleanup helper for `/data/local/tmp/dvnc_ed25519`, preserving the
   generic shell `rm` guard and all DV-RISK-026 prohibitions (`pm clear`,
   `adb uninstall`, `emu wipe-data`, app DB/profile deletion).
5. Loopback-only WSL fixtures + Windows→WSL loopback validation + device-side
   reachability check; stop/report BLOCKED on any port failure without firewall,
   mirrored-networking, or non-loopback changes.
6. No commit/push without explicit operator review.

Privileged operations executed by the assistant during this stage: **none**.
Live account deletion/creation and fixture sshd startup will be performed by
the operator command under `sudo -v` and `trap` cleanup.

## 3. Changes delivered

- `scripts/lib/fixture-common.sh` — owned state/process metadata helpers,
  loopback/closed-port assertions, pipefail/SIGPIPE-safe
  `fixture_command_output_contains` helper (used for `x11vnc -help`
  `-passwdfile` detection), detached recorded launch with exec-chain
  stabilization, verified termination (no broad pattern kills), state removal.
- `scripts/lib/ssh-askpass.sh`,
  `scripts/lib/ssh-keygen-encrypted.sh` — non-argv encrypted client key
  generation via forced askpass and private `0600` secret file removed on all
  exit paths.
- `scripts/start-vnc-servers.sh`, `scripts/stop-vnc-servers.sh` — `0700`
  state, `0600` password/keys/logs, `x11vnc -passwdfile` (plaintext first-line
  password file, capability check via the pipefail-safe helper), explicit
  `-interface 127.0.0.1` / `-listen 127.0.0.1`, prechecks, tracked
  PID/PGID/start-time/cmdline metadata for TigerVNC/Xvfb/x11vnc/xev/feh,
  bounded readiness, failure trap, loopback and `5999`-closed assertions,
  ownership-checked idempotent stop with post-stop port/display checks.
- `scripts/start-ssh-servers.sh`, `scripts/stop-ssh-servers.sh` — loopback
  `ListenAddress 127.0.0.1`, stale-account/system-sshd/service refusals,
  intent-before-add account bookkeeping, stdin `chpasswd`, immediate daemon
  recording after each start, bounded SSH banner readiness, loopback/`5999`
  assertions, removal only of recorded sshd PIDs/descendants and accounts and
  `/run/sshd` created by this run.
- `scripts/lib/adb.sh` — serial-scoped reverse list/normalize/conflict/add/
  verify/remove-recorded helpers, `--remove-all` rejection, exact-mapping
  removal refusal for changed mappings, guarded Windows-path push restricted to
  `/data/local/tmp/<file>`, online-device checks, and the narrow exact-path
  cleanup helper for `/data/local/tmp/dvnc_ed25519` while generic `rm` remains
  blocked.
- `scripts/qualify-instrumentation.py` — `--arg`, `--arg-env`,
  `--expect-class`, `--redact-env`, fresh per-class output dirs, per-class
  timeout, private `0600` artifacts, redaction, local-network permission
  capture/restore, destructive argument refusal, explicit skip/incomplete/
  crashed/failed/blocked/count-mismatch non-qualification, and secret env
  removal before adb children.
- `scripts/secret-tools.py` — secret-safe filter, adbd-filtered logcat check,
  and artifact scan with `0600` output.
- `scripts/run-external-qualification.sh` — topology validation for all ten
  ports (WSL listeners, Windows banners, pre-existing reverse conflicts,
  device-side banners), fresh per-class runs of the 8 classes / 14 methods,
  clipboard feed/watcher, xev `abc1` key log check, SSH encrypted-key push,
  port `5999`-closed check, perf logcat + `perf-summary.py`, secret logcat
  checks, `trap` cleanup removing only created reverse mappings/key/processes,
  reverse snapshot restoration check, and evidence secret scan.
- `scripts/verify-teardown-external.sh` — read-only teardown verification for
  WSL/Windows fixture ports, displays/locks, state dirs, fixture processes
  including clipboard helpers, accounts, optional `/run/sshd`, reverse
  snapshot, pushed key absence, and evidence secret scan.
- `scripts/preflight-external-vnc.sh` — updated config assertions for explicit
  loopback bind flags and transport-prefixed reverse conflict parsing; checks
  the installed `x11vnc -help` advertises `-passwdfile` using the shared
  pipefail-safe helper; removed all `| grep -q`/`| head -1` pipelines from
  fixture/preflight/teardown/ADB paths.
- Tests: `scripts/tests/dv10-e2-fixture-adb-test.sh`,
  `scripts/tests/dv10-e2-python-tools-test.py`,
  `scripts/tests/dv10-e2-external-runner-test.sh`,
  `scripts/tests/dv10-e2-external-teardown-test.sh`, plus extended
  `scripts/tests/preflight-external-vnc-test.sh`.

## 4. Non-privileged verification results (executed)

| Command | Result |
| --- | --- |
| `bash -n scripts/*.sh scripts/lib/*.sh scripts/tests/*.sh` | exit 0 |
| `python3 -m py_compile scripts/qualify-instrumentation.py scripts/secret-tools.py scripts/perf-summary.py` | exit 0 |
| `bash scripts/tests/preflight-external-vnc-test.sh` | exit 0: `preflight tests: 14 cases passed` |
| `bash scripts/tests/dv10-e2-fixture-adb-test.sh` | exit 0: `dv10-e2 fixture/adb tests: all checks passed` |
| `bash scripts/tests/dv10-e2-external-runner-test.sh` | exit 0: `dv10-e2 external runner tests: all checks passed` |
| `bash scripts/tests/dv10-e2-external-teardown-test.sh` | exit 0: `dv10-e2 external teardown tests: all checks passed` |
| `python3 scripts/tests/dv10-e2-python-tools-test.py` | exit 0: `dv10-e2 python tool tests: all 60 checks passed` |
| Real preflight without credentials and without cached sudo: `bash scripts/preflight-external-vnc.sh` | **exit 2 (BLOCKED)**: `checks: pass=93 blocked=4 fail=0` (unset `VNC_PASSWORD`/`SSH_PASSWORD`/`SSH_KEY_PASSPHRASE` plus non-interactive sudo; packages/commands/ADB/device/port/preflight guards all PASS) |
| `git diff --check` | exit 0 |

Mocked coverage includes: large (>256 KiB), non-zero exiting `x11vnc -help`
stub advertising `-passwdfile` (and missing-flag preflight failure), direct
command-output helper regression checks, success path with 8 classes / 14 methods, topology
WSL/Windows/device failure and reverse-conflict/add rollback paths, skipped
test non-qualification, cleanup failure forcing non-zero exit, reverse snapshot
restoration, exact per-port reverse removal and no `--remove-all`, exact pushed
key deletion and generic `rm` refusal, offline device key-absence failure,
teardown checks for each residue category, evidence secret scanning without
printing secret values, and fixture lifecycle/launch/stop refusal paths.

## 5. E1 finding disposition

| Finding IDs | Disposition |
| --- | --- |
| VNC-1, VNC-2, VNC-3, VNC-4, VNC-5, VNC-6, VNC-7 | **Resolved in implementation + mocked verification**; live fixture startup/teardown still requires operator execution. |
| SSH-1, SSH-2, SSH-3, SSH-4, SSH-5, SSH-6, SSH-7, SSH-8 | **Resolved in implementation + mocked verification** (SSH-2/SSH-6 privileged mutation deferred to approved operator command); live runtime proof pending. |
| ADB-1, ADB-2, ADB-3 | **Resolved in implementation + mocked verification**; exact-path `/data/local/tmp/dvnc_ed25519` deletion uses operator-approved narrow helper while generic shell `rm` remains blocked. |
| RUN-1, RUN-2 | **Resolved in implementation + mocked verification** (WSL-safe orchestrator replaces unmodified CI runner). |
| RUN-3 | **Residual risk accepted/documented**: instrumentation `-e` arguments inherently pass throwaway credentials in adb/instrument process argv and adbd logcat lines; use only short-lived throwaway values, redact all captured artifacts/raw logs/JSON/TSV, keep adbd-line filtering limited to logcat checks, and verify artifacts with `secret-tools.py scan-dir`. Do not use production credentials. |

## 6. Residual risks and honest limitations

- Live external qualification has **not** run; all 8 classes / 14 tests remain
  blocked/unverified and must not be reported as passed until the operator
  records a clean exit 0 with 14 executed, 0 skipped/failed/errors, topology
  PASS, and teardown PASS.
- Windows→WSL loopback forwarding is validated only for a sample port pair (see
  section 8), not yet for the real fixture ports;
  the runner deliberately stops with BLOCKED (exit 2) if any port fails and
  reverts any reverse mappings it created. No fallback/firewall/mirrored
  networking change was made.
- `adb reverse` mappings and `/data/local/tmp/dvnc_ed25519` are device-side
  temporary state; the guarded helpers clean only exact recorded mappings and
  the exact approved key path, and teardown verifies absence. If the device is
  disconnected mid-run, cleanup reports failure rather than claiming success.
- Instrumentation argv/adbd logcat secret exposure (RUN-3) is inherent to the
  test design; short-lived throwaway values and redaction/scans mitigate but do
  not eliminate transient same-device exposure.
- `sudo` must remain interactive for account setup/removal; passwordless sudo
  was not configured. If sudo refuses/blocks, stop and complete the printed
  steps after resolving sudo, then rerun teardown verification.
- Manual checklist M1–M41 and physical-device items remain separately tracked;
  this stage does not claim them.

## 7. Required next operator step

Run the exact trap-guarded interactive command in
`DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md` section 7, then record the real
preflight output, topology validation, per-test evidence, cleanup/teardown
verification, and any failures/skips/anomalies in
`DV10_INSTRUMENTATION_RESULTS.md`,
`docs/engineering/evidence/DV10-20261222-emulator-qualification.md`, and the
acceptance matrix/inventory. Do not commit or push until the operator reviews
the completed evidence.

## 8. Addendum — readiness re-check (2026-12-23)

Supersedes the preflight counts in section 4. No fixtures, accounts, reverse
mappings or device tests were run, and no sudo was used.

- **New blocker: system `ssh.socket` is active and enabled** on port 22 (all
  interfaces). It appeared when the `openssh-server` fixture package was
  installed on 2026-12-23. `start-ssh-servers.sh` refuses to run beside it, but
  preflight did not check for it, so the section 7 command would have aborted
  after the VNC fixtures had started.
- **Fix**: `fixture_system_sshd_conflicts` in `scripts/lib/fixture-common.sh`
  is now used by both preflight (BLOCKED, exit 2) and `start-ssh-servers.sh`
  (refusal). The refusal rule itself is unchanged.
- **Operator action before the run**: `sudo systemctl disable --now ssh.socket`.
  Skip this if SSH into this WSL host is in use, and decide on an alternative
  first. Undo with `sudo systemctl enable --now ssh.socket`.
- **Loopback probe**: temporary `127.0.0.1` listeners on WSL ports 5901 and
  2222 were both reached from Windows via `127.0.0.1`, with banner received.
  Ports 5971–5978 and 2223 and the device-side `adb reverse` leg remain
  untested until the live run.
- **Verification**: all five mocked suites exit 0 (preflight now 16 cases).
  Real preflight with placeholder credentials: exit 2,
  `pass=96 blocked=3 fail=0` (`ssh.socket` active, `ssh.socket` enabled,
  interactive sudo).

## 9. First live attempt and unprivileged rehearsal (2026-12-23)

**Live attempt (operator, 23:28 UTC): no tests ran.** `ssh.socket` was disabled,
preflight passed (`pass=98 blocked=0 fail=0`), then `x11vnc` failed to launch.
Teardown passed (9/9).

**Rehearsal (23:31 UTC): not a qualification run.** The same script ran against
`emulator-5554` with a stand-in for `sudo`, so no accounts were created and the
SSH login tests could not pass. Topology passed for all ten ports from WSL,
Windows and the device. Result: 14 executed, 2 passed, 12 failed, 0 skipped.
Evidence: `build/device-verification/dv10-external-20261223T233136Z/`.

### Tooling defects found and fixed

| Defect | Fix |
| --- | --- |
| `x11vnc` exits silently when WSLg sets `WAYLAND_DISPLAY` | Variable unset for that process |
| `-localhost` adds a `[::1]` listener, which the loopback assertion rejects | `-UseIPv6=0` (TigerVNC), `-no6` (x11vnc) |
| Banner probes trip TigerVNC's failed-login lockout ("Too many security failures") | `-UseBlacklist=0` on the throwaway servers |
| Only the first `adb reverse` mapping was removed, because `adb.exe` drains the loop's stdin | Record read on fd 3; regression test added |
| `sudo` could drain the account-removal loop's stdin in `stop-ssh-servers.sh` (not observed) | `privileged` runs with stdin from `/dev/null` |

The nine reverse mappings left by the rehearsal were removed and verified.

### Test failures still open

Commit `7a383e4` made unencrypted connections require approval. These tests
connect without giving it, so the app refuses them as designed.
`GestureInstrumentedTest` already handles the prompt. Changing tests needs
operator approval.

| Tests | Cause |
| --- | --- |
| ClipboardIncoming (1), ClipboardOutgoing (1), Perf (2) | Consent dialog never answered |
| SecretLeak (1) | `driveSession` denies consent by default |
| VncSession (2) | No consent handler supplied, so the session fails closed (inferred from code; the test only reports a timeout) |
| ConnectionFlowUi (1) | `performScrollTo` on `saveProfile`, which is no longer in a scroll container; the consent step is also missing |
| Security `encryptedOnlyRejects...` (1) | Server lockout; fixed above, re-run pending |
| SshTunnel (3) | Expected without accounts; needs the real run |

## 10. Test updates and further rehearsals (2026-12-23)

The operator approved updating the six test files listed as outdated in
section 9. Application source is unchanged (debug APK SHA-256 still
`ca4051b3...`). Test APK at the time of the results below was rebuilt and
installed with `install -r`.

- ClipboardIncoming, ClipboardOutgoing, Perf, ConnectionFlowUi: accept the
  unencrypted-connection prompt. SecretLeak, VncSession: supply consent in code.
- ConnectionFlowUi: no longer scrolls to the pinned Save button; scrolls the
  lazy, name-sorted connection list to the new profile.
- Runner: the device-side banner probe keeps stdin open, because device `nc`
  quits at end-of-input (seen when the script ran without a terminal).

| Rehearsal (no sudo, not a qualification run) | Result |
| --- | --- |
| `dv10-external-20261223T234809Z` | Blocked at the device probe, 0 tests; cleanup and teardown PASS |
| `dv10-external-20261223T234946Z` | 10/14 passed; ConnectionFlowUi and the 3 SSH tests failed; cleanup and teardown PASS |
| ConnectionFlowUi alone, after the list fix | First attempt killed by a startup ANR while the host was busy after a build; second attempt passed, `abc1` seen by xev |

All 11 non-SSH tests have therefore passed, but not yet in one run. The 3
SshTunnel tests need the real accounts. **Qualification still requires a single
operator run with 14/14.** Start it on an idle machine to avoid startup ANRs.

Perf sample (emulator, 1920x1080 slideshow): Tight 6.37 fps, median 57.8 ms,
p95 337 ms; ZRLE 1.23 fps, median 46.3 ms, p95 104.9 ms.

**Teardown verifier defect fixed.** The leftover-process check never read the
process list (its Python program replaced the `ps` pipe on stdin), so its PASS
in every earlier teardown, including the first live attempt, proved nothing. It
now detects a decoy process, and a corrected run on 2026-12-24 found no
leftovers. The mocked suite had passed only by timing and failed once under
load; it then passed three parallel runs.

Known side effect: these tests save profiles and do not delete them, so each run
adds entries to the emulator's connection list. None were deleted (DV-RISK-026).

## 11. Second live attempt (operator, 2026-12-24 00:06 UTC) - NOT QUALIFIED

First live run with real SSH accounts. Topology passed; 14 executed,
**13 passed, 1 failed**, 0 skipped. Runner cleanup passed; accounts, state
directories and `/run/sshd` were confirmed absent afterwards. The operator's
teardown console output was not captured.
Evidence: `build/device-verification/dv10-external-20261224T000628Z/`.

- All 3 SshTunnel tests passed (password with host-key change block, encrypted
  Ed25519 key, distinct auth/forward errors). 12 of 13 host checks passed.
- `ConnectionFlowUiTest` failed waiting for the session; the `keylog` host check
  failed as a result. The password was entered but never submitted: the Connect
  tap coincided with the keyboard sliding in and moving the sheet. The app lifts
  the sheet above the keyboard (`imePadding`), so this is a test race.
- Fix: the test taps again only while the button is still enabled (10 s limit).
  Eight consecutive standalone runs passed with `abc1` received each time; run 7
  needed a second tap, which shows the race and the recovery.
- Perf sample: Tight 4.96 fps, median 95.5 ms, p95 516 ms; ZRLE 1.77 fps, median
  44.2 ms, p95 72.6 ms.

Every external test has now passed at least once, but no single run is 14/14.
**One more operator run is required to qualify.** Matrix rows stay unpromoted.

## 12. Qualifying run (operator, 2026-12-24 00:36 UTC) - PASS

`bash scripts/live-external-qualification.sh` on `emulator-5554` (API 37):
**14 executed, 14 passed, 0 failed, 0 skipped; 13/13 host checks; runner cleanup
PASS; `qualified=True`.** All ten ports reachable from the device.

- Evidence: `build/device-verification/dv10-external-20261224T003655Z/`
  (`external-summary.json` SHA-256 `9f04959a...403a58dd`). `build/` is not in Git.
- Debug APK SHA-256 `ca4051b3...301926ba` (the CP-17C build, unchanged);
  androidTest APK `94e12d7a...4d288246`.
- Teardown re-checked afterwards with `verify-teardown-external.sh`: 9/9 PASS,
  reverse mappings match the pre-run state. The operator's own console output
  and exit code were not captured.
- Script suites re-run after the last change: all five pass.

### Open items (not covered by this qualification)

- Physical-device and manual checklist items.
- **Performance has no numeric threshold.** `DV10_PERFORMANCE_PROCEDURE.md`
  refers to the DV-05 report, which defines none. Emulator results vary and
  dropped on this run: Tight 3.00 fps, median 264.6 ms, p95 1087.7 ms; ZRLE
  1.17 fps, median 57.8 ms, p95 107.0 ms (Tight was 6.37 and 4.96 fps earlier).
- Several matrix rows cited tests that cover them only partly, or not at all;
  they are marked PARTIAL or MANUAL PENDING rather than passed.
- Tests leave saved profiles in the emulator app (section 10).

## 13. Re-qualification with the display fix (operator, 2026-12-24 02:27 UTC) - PASS

Repeated after removing the per-rectangle `prepareToDraw()` call
(`DV05_CP7_FRAME_SYNCHRONIZATION.md`), the only application source change.
**14/14 passed, 0 skipped, 13/13 host checks, `qualified=True`, exit code 0;
runner cleanup PASS; teardown 10/10 PASS including the secret scan.**

- Evidence: `build/device-verification/dv10-external-20261224T022703Z/`
  (`external-summary.json` SHA-256 `0574e371...dda3d777bd`).
- Debug APK SHA-256 `d9229c96...80b42c65`, confirmed as the installed build;
  androidTest APK unchanged from section 12.
- Tight 7.70 fps, median 36.6 ms, p95 89.7 ms (section 12: 3.00, 264.6, 1087.7).
  ZRLE 1.90 fps, median 35.1 ms, p95 94.1 ms (section 12: 1.17, 57.8, 107.0).
  Emulator runs vary widely, so these are not proof of a frame-rate gain.
