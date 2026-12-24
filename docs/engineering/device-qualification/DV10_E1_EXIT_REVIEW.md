# DV-10-E1 — Exit Review

Date: 2026-12-23 (UTC)
Stage: DV-10-E1 external VNC/SSH qualification environment preparation
Status: **PREPARATION COMPLETE — EXTERNAL QUALIFICATION NOT EXECUTED (BLOCKED)**
Baseline: `main` at `c5ad5eeb859521c1ca61dcb25779d1871fb4074b`
Changes: uncommitted, unpushed, no Android application source changes, CP-17D
not started.

## 1. Summary

The external qualification environment was inventoried and reviewed without
installing packages, creating accounts, starting servers, modifying firewall
rules, or using production credentials. Deliverables:

- Non-mutating `scripts/preflight-external-vnc.sh` with PASS/BLOCKED/FAIL
  reporting and exit codes 0/2/1.
- Automated mocked test suite
  `scripts/tests/preflight-external-vnc-test.sh` (10 cases) covering success,
  missing dependency, invalid configuration, port conflicts, display conflict,
  low disk, ADB offline, existing reverse mapping, and unavailable sudo.
- Six E1 review documents plus the E2 implementation prompt:
  `DV10_E1_ENVIRONMENT_INVENTORY.md`, `DV10_E1_DEPENDENCY_MATRIX.md`,
  `DV10_E1_NETWORK_TOPOLOGY.md`, `DV10_E1_EXTERNAL_TEST_MATRIX.md`,
  `DV10_E1_FIXTURE_ISOLATION_REVIEW.md`, this exit review, and
  `../prompts/DV10_E2_IMPLEMENTATION_PROMPT.md`.
- One repository configuration defect fixed:
  `scripts/start-ssh-servers.sh` `ListenAddress 0.0.0.0` → `127.0.0.1`.
- External test count reconciled: actual source has **8 classes / 14 test
  methods**, not 15; plan wording corrected. Skipped required tests must not be
  counted as passes.

External qualification remains blocked by missing fixture packages/commands,
unset throwaway credentials, unavailable non-interactive sudo, and unvalidated
Windows→WSL loopback forwarding for fixture ports (topology validation belongs
to the next authorized stage).

## 2. File changes

Created:

- `scripts/preflight-external-vnc.sh`
- `scripts/tests/preflight-external-vnc-test.sh`
- `docs/engineering/device-qualification/DV10_E1_ENVIRONMENT_INVENTORY.md`
- `docs/engineering/device-qualification/DV10_E1_DEPENDENCY_MATRIX.md`
- `docs/engineering/device-qualification/DV10_E1_NETWORK_TOPOLOGY.md`
- `docs/engineering/device-qualification/DV10_E1_EXTERNAL_TEST_MATRIX.md`
- `docs/engineering/device-qualification/DV10_E1_FIXTURE_ISOLATION_REVIEW.md`
- `docs/engineering/device-qualification/DV10_E1_EXIT_REVIEW.md`
- `docs/engineering/prompts/DV10_E2_IMPLEMENTATION_PROMPT.md`

Modified:

- `scripts/start-ssh-servers.sh` — only `ListenAddress` changed from
  `0.0.0.0` to `127.0.0.1` to remove all-interface SSH exposure.
- `docs/engineering/device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`
  — corrected 15→14 test wording, added skip-is-not-pass wording, and added a
  topology note pointing to `DV10_E1_NETWORK_TOPOLOGY.md`.

Pre-existing untracked noise left untouched:
`docs/design/dv07-cp10/*:Zone.Identifier` (three files) and
`scripts/__pycache__/`.

## 3. Verification results

| Command | Result |
| --- | --- |
| `bash -n scripts/preflight-external-vnc.sh` | exit 0 |
| `bash -n scripts/tests/preflight-external-vnc-test.sh` | exit 0 |
| `bash -n scripts/start-ssh-servers.sh` | exit 0 |
| `bash scripts/tests/preflight-external-vnc-test.sh` | exit 0: `preflight tests: 10 cases passed` |
| Real preflight: `ADB_BIN="/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe" ANDROID_SERIAL=emulator-5554 bash scripts/preflight-external-vnc.sh` | **exit 2 (BLOCKED)**: `checks: pass=44 blocked=20 fail=0` |
| `git diff --check` | exit 0 (no whitespace errors) |
| Documentation consistency checks (all seven E1 documents present, 14 `@Test` methods in the eight external classes, corrected matrix heading `8 Classes / 14 Tests`) | exit 0 (see command in section 3.1) |

### 3.1 Documentation consistency check used

```bash
test -f docs/engineering/device-qualification/DV10_E1_ENVIRONMENT_INVENTORY.md
test -f docs/engineering/device-qualification/DV10_E1_DEPENDENCY_MATRIX.md
test -f docs/engineering/device-qualification/DV10_E1_NETWORK_TOPOLOGY.md
test -f docs/engineering/device-qualification/DV10_E1_EXTERNAL_TEST_MATRIX.md
test -f docs/engineering/device-qualification/DV10_E1_FIXTURE_ISOLATION_REVIEW.md
test -f docs/engineering/device-qualification/DV10_E1_EXIT_REVIEW.md
test -f docs/engineering/prompts/DV10_E2_IMPLEMENTATION_PROMPT.md
count=$(grep -h -c '^[[:space:]]*@Test' \
  app/src/androidTest/java/com/vittix/drishtivnc/{ClipboardIncomingInstrumentedTest,ClipboardOutgoingInstrumentedTest,ConnectionFlowUiTest,PerfInstrumentedTest,SecretLeakInstrumentedTest,SecurityInstrumentedTest,SshTunnelInstrumentedTest,VncSessionInstrumentedTest}.kt \
  | awk '{s+=$1} END {print s}')
test "$count" -eq 14
grep -q '8 Classes / 14 Tests' docs/engineering/device-qualification/DV10_E1_EXTERNAL_TEST_MATRIX.md
git diff --check
```

### 3.2 Real preflight output summary

Real preflight reported 20 BLOCKED checks:

- 8 missing packages: `tigervnc-standalone-server`, `tigervnc-tools`,
  `x11vnc`, `xvfb`, `imagemagick`, `feh`, `xclip`, `openssh-server`.
- 8 missing command checks: `Xtigervnc`, `tigervncpasswd`, `x11vnc`, `Xvfb`,
  `convert`, `feh`, `xclip`, `sshd` (`/usr/sbin/sshd`).
- 3 unset throwaway credential environment variables: `VNC_PASSWORD`,
  `SSH_PASSWORD`, `SSH_KEY_PASSPHRASE` (values not printed).
- 1 privilege check: sudo requires interactive approval for fixture account
  setup/cleanup.

Zero FAIL checks: configuration checks (including loopback `ListenAddress`
after fix), fixture state absence, display/port availability, resources,
guards, Windows ADB resolution, target online/API 37, and reverse mapping
availability all passed. Missing dependencies are reported honestly as
BLOCKED, not disguised.

## 4. Operator approval decisions needed

1. **Package installation**: approve the exact `apt-get update` and
   `apt-get install -y` commands in `DV10_E1_DEPENDENCY_MATRIX.md` (global WSL
   distro change; eight packages).
2. **Privileged SSH fixture setup/cleanup**: approve interactive sudo,
   throwaway local accounts `dvncpw`/`dvnckey`, `/run/sshd`, and their verified
   removal after the run; or explicitly choose an isolated alternative
   (disposable distro/container/namespace) if no normal WSL accounts may be
   created.
3. **Throwaway credentials**: provide `VNC_PASSWORD`, `SSH_PASSWORD`, and
   `SSH_KEY_PASSPHRASE` only in the execution shell environment; confirm none
   are production credentials and none are committed/logged.
4. **Target device**: confirm `emulator-5554` is disposable, Windows
   `adb.exe` path is approved, and `ANDROID_SERIAL=emulator-5554` is the target.
   Confirm acceptance of temporary `adb reverse` mappings and the encrypted
   test key residue risk at `/data/local/tmp/dvnc_ed25519` (the existing guard
   blocks shell `rm`).
5. **Topology validation**: approve E2 per-port Windows→WSL loopback
   validation and the preferred loopback + `adb reverse` topology; if any port
   fails forwarding, approve stopping/reporting BLOCKED rather than opening
   firewall or binding non-loopback. Any fallback (e.g., mirrored networking)
   requires a separate explicit decision.
6. **E2 scope**: authorize DV-10-E2 implementation of cleanup/ownership,
   credential-argv hardening, guarded reverse/push helpers, external runner
   argument support, and honest skipped-test handling, followed by approved
   execution and evidence updates.

## 5. Recommended next stage

**DV-10-E2 — harden fixtures and implement external qualification runner**,
starting only after approvals in section 4. Then run the 14 external tests
with all preflight checks PASS, validate topology before tests, record honest
per-test evidence, and complete full teardown verification. Do not claim
external qualification or update acceptance statuses before that execution.
Manual checklist items and physical-device items remain separately tracked and
out of scope for this stage.
