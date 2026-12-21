# DV-04 CP-6-R1 Exit Review — Corrective Verification Pass

Date: 2026-12-21 · Final working tree after the last edit
Decision: **DV-04 CP-6-R1 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**

Predecessor: CP-6 local commit `bec789cdb71011762b3c3865ab745525e5b17ed7`
(not amended or rewritten; CP-6-R1 is a corrective commit on top).

## Evidence

| Check | Result |
|---|---|
| `bash scripts/verify-host.sh --fresh` | exit 0, `VERIFY-HOST: PASS` |
| JVM tests | 257/257 — vnc-core 67, session 138, data 22, app 30 |
| Host C unit tests | 8/8 (CP-6; native sources unchanged in CP-6-R1) |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,716,782 B, signed, 16 KB aligned, SHA-256 `7c48e29461ef66586ed1fca86a1a54ada2fdaf7b47ebafa0afc12fe1fee11025` |
| androidTest APK | 1,361,321 B, signed, SHA-256 `16ac59e72c1a4c7489e3eb86b830191e22729ba11956279208d970f4f91a4a35` |
| Device / instrumented execution | BLOCKED — no device attached |

## Corrections landed

1. **JNI contract scanner (Task 1).** `NativeSourceScanner` strips `//`
   and `/* */` comments while preserving literals (with escapes) and line
   boundaries; `DVNC_ERR_*`, `DVNC_SECURITY_*` and `DVNC_SEC_STATE_*`
   defines are anchored to directive lines; JNI exports and `GetMethodID`
   calls only count when active code. Existing `SessionContractsTest`
   assertions are unchanged; 8 fixtures (`cp6r1S01`–`cp6r1S08`) cover
   active/commented/block-commented definitions, literals, escaped quotes,
   commented callbacks, commented exports/missing definitions and duplicate
   conflicts.
2. **Real Room-open migration tests (Task 2).** `DrishtiDatabase` exposes
   `DEFAULT_NAME = "drishti.db"` and `build(context, databaseName)`;
   production `build(context)` delegates to it. `RoomMigrationInstrumentedTest`
   opens disposable historical v1/v2 databases through the real Room builder,
   asserts schema version 3 and columns, reads rows via `ProfileDao.all()`,
   and checks preserved rows, defaults, nullable fields, secret refs,
   certificate/SSH host-key pins and `clipboardPolicy` mapping. The SQL-level
   `DrishtiDatabaseMigrationTest` docstring now says it does not open Room.
3. **SessionViewModel orchestration tests (Task 3).** `VncSession` members
   are `open`; `SessionViewModel` takes an internal `VncSessionFactory`
   (production constructor and `DefaultVncSessionFactory` unchanged).
   `SessionOrchestrationTest` (9 tests, `cp6S17`–`cp6S23`) drives the real
   view model with a fake session subclass and in-memory stores: connect and
   first frame, stale-session isolation, auth-failure password/secret
   clearing, disconnect-event thumbnail archive and usage, no-frame
   no-archive, 30 s background grace close, foreground cancellation,
   transport-consent approve/deny, certificate first-use pin / changed-pin
   rejection / expired immediate rejection.
4. **Concurrent verification lock (Task 4).** `scripts/verify-host.sh` holds
   an exclusive `flock` on `build/verify-host.lock` and exits 75 immediately
   when another verification run is active. Expected JVM counts updated to
   67/138/22/30.
5. **Documentation (Task 5).** `DV04_CP6_IMPLEMENTATION_REPORT.md` (R1
   section and accuracy fixes), this review, evidence files, risk register,
   `inventory/risks.csv`, roadmap and README updated. The historical
   concurrent-build discrepancy remains explained as two Gradle builds
   sharing `app/build`; the lock now prevents it.
6. **DV-05 prompt (Task 8).** `prompts/DV05_IMPLEMENTATION_PROMPT.md` created
   from the roadmap (DV-05 / CP-7 / DV-RISK-005, 006, 017).

## Risk status

| Risk | Status after CP-6-R1 |
|---|---|
| DV-RISK-007 | Mitigated (host) — collaborators extracted, 9 orchestration tests, comment-aware contract scanner |
| DV-RISK-011 | Mitigated on host; device/instrumented execution pending |
| DV-RISK-023 | Mitigated (host) — schema export + SQL-level tests + real Room-open migration tests; execution pending |

## Open items

- Instrumented tests (`RoomMigrationInstrumentedTest`, `DrishtiDatabaseMigrationTest`,
  existing `androidTest` suites) are compiled but not executed — no device.
- CP-7 has not been started.
