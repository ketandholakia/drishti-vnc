# DV-10 — Evidence Template

Copy this file to `docs/engineering/evidence/DV10-<date>-<target>.md` and
fill in from an actual run. Never pre-fill results or fabricate output.

## Run identity

- Date (UTC):
- Operator:
- Host: Windows 11 + Ubuntu WSL2 (version: ____) / other: ____
- Target mode: A / B / C / D / E (see `DV10_WINDOWS_WSL_SETUP.md`)
- Serial: ____
- Device model / API / ABI / fingerprint:
- Display / density / page size / RAM:
- Commit: ____ (`git rev-parse HEAD`)
- Working tree clean: yes / no (list changes)
- Debug APK SHA-256: ____
- Instrumentation APK SHA-256: ____

## Tooling and preflight

- `adb version`:
- `adb devices -l` (verbatim):
```
```
- `bash scripts/verify-device.sh --preflight --serial <serial>` exit code: ____
- Preflight summary (paste `summary.txt`):
```
```

## Server matrix

- VNC fixture ports started: ____
- SSH fixture ports started: ____
- Reachability topology: ____

## Automated groups

Command:
```
bash scripts/verify-device.sh --all --serial <serial> --vnc-host ... --vnc-port ...
```

| Group | Class | Tests executed | Failures | Exit | Log |
|---|---|---|---|---|---|
| smoke | | | | | |
| security | | | | | |
| database | | | | | |
| session | | | | | |
| rendering | | | | | |
| input | | | | | |
| performance | | | | | |

Overall outcome (PASS / FAIL / BLOCKED / NOT RUN): ____
Summary file path: `build/device-verification/<stamp>/summary.txt`

## Manual checklist results

| ID | Result (PASS / FAIL / NOT RUN) | Notes / observation |
|---|---|---|
| M1..M41 | | |

## Performance measurements

| Metric | Measured | Threshold | Result |
|---|---|---|---|
| Connection latency | | | |
| First-frame time | | | |
| Frame rate | | | |
| Frame processing p50/p95/p99 | | | |
| Disconnect latency | | | |
| PSS memory (idle / 1 min / after) | | | |
| Mean CPU % | | | |
| 30-minute stability | | | |

## Defects found

| # | Requirement ID | Description | Severity | Follow-up |
|---|---|---|---|---|
| | | | | |

## Risk status updates proposed

- DV-RISK-018 (input): host-mitigated → ____ (only with INP-06..14 evidence)
- DV-RISK-004 (screen privacy): ____
- DV-RISK-013 (performance): ____
- DV-RISK-009 (UI accessibility): ____

## Sign-off

- Result: ____
- Open items: ____
