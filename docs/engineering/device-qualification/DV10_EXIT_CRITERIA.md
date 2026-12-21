# DV-10 — Exit Criteria

DV-10 is complete only when the evidence in
`docs/engineering/evidence/DV10-*.md` shows all of the following on an
authorised target. Host-only results do not satisfy any item below.

## Mandatory gates

1. **Automated pass**: `bash scripts/verify-device.sh --all --serial <serial>`
   with server fixtures running returns exit 0 and outcome PASS, and every
   class in the matrix executed at least one test with 0 failures.
   - smoke, security, database, session, rendering, input, performance.
2. **APK identity and install**: both APKs present, package identity matches
   `com.vittix.drishtivnc` / `com.vittix.drishtivnc.test`, install via
   `adb install -r` on an approved target (emulator or test device).
3. **Manual checklist**: M1–M41 executed with PASS, or any FAIL has a tracked
   defect with accepted disposition.
4. **Input matrix**: INP-01..14 passed/resolved, including external mouse
   relative movement (the CP-8 final review hover correction), all wheel
   directions, modifier combinations, focus-loss release, and immersive mode
   lifecycle (M30).
5. **Security**: SEC-01..09 passed, including FLAG_SECURE recents evidence and
   no secret in logcat.
6. **Database**: DB-01..08 passed, including v1→v3 and v2→v3 migration with
   existing rows and secret references preserved.
7. **Performance**: PERF-01..08 measured against the DV-05 thresholds; every
   value meets its threshold, or the exception is explicitly accepted with a
   risk-register entry. Name each value still below threshold as open.
8. **Risk register**:
   - DV-RISK-018 may move from host-mitigated only when INP-06..14 evidence
     exists; otherwise it stays host-mitigated/open.
   - DV-RISK-004, DV-RISK-009, DV-RISK-013 updated with the device evidence.
9. **Evidence record**: completed `DV10_EVIDENCE_TEMPLATE.md` copy under
   `docs/engineering/evidence/` naming device, API, ABI, APK SHA-256s, commit
   and exact exit codes.
10. **Clean teardown**: test servers stopped, wireless debugging disconnected,
    no new background processes left running.

## Not satisfied today

- No device or emulator was attached during DV-10 preparation (`adb devices -l`
  empty; `emulator` not on PATH). All automated items are NOT RUN and manual
  items PENDING.
- DV-10 remains **BLOCKED — device execution pending**. DV-07 CP-9 planning
  may proceed (it is host-testable), but device accessibility qualification
  (DV-10) must pass before CP-10 exit / release sign-off.

## Failure handling

- Any FAIL in a selected mandatory group makes `verify-device.sh` exit 1.
- BLOCKED (exit 2) means the target or prerequisites were unusable — resolve
  the environment, do not mark tests as passed.
- NOT RUN (exit 3) means nothing executed — no evidence may be recorded as a
  pass.
