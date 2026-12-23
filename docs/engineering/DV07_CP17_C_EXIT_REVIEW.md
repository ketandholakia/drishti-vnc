# DV-07 CP-17C — Exit Review

Date: 2026-12-23 (UTC)
Baseline: `main` at `bb886361a6b0acf0500b6da9aba8e18de6b528c2` (CP-17 A/B R1)

## Decision

**CP-17C HOST QUALIFIED — EMULATOR RUNTIME QUALIFIED (49/49, FINAL-R1) — DEVICE ACCEPTANCE PENDING**

The profile editor modernization is implemented, independently re-reviewed,
remediated, host-verified (`VERIFY-HOST: PASS`, exit 0) and runtime-qualified
on `emulator-5554` (API 37, Android 17, x86_64). The final self-contained
emulator suite passed **49/49** across 9 classes, including
`ProfileEditorInstrumentedTest` 9/9. `LocalNetworkPermissionUiTest` passed
5/5 consecutive final runs after fixing a deterministic API 37 system-dialog
tap race without increasing any timeout. Physical-device acceptance,
protected-screen manual visual review and external-server instrumentation
remain pending and are not claimed by this decision.

## Code-review remediation

The CP-17C implementation was reviewed critically beyond passing tests. Fixes
applied before final qualification:

- **Rotation during save**: `saving` is held with `remember(key)`, not
  `rememberSaveable`, so a rotated composition cannot restore a stuck disabled
  state; back navigation is blocked while a save is in flight.
- **Snapshotting**: credential-save flags, key-removal intent and the trusted
  SSH host-key pin are snapshotted before background IO.
- **Key storage failures**: new-profile key-storage failure rolls back the
  inserted row. Existing-profile key replacement is now staged under a
  distinct secret reference and written in a single profile update; a failed
  save removes only the staged key and leaves the old profile and key intact.
  The old key and passphrase are removed only after the profile references the
  replacement. Secret cleanup is null-safe.
- **Accessibility and adaptive layout**: restored security/quality/SSH
  supporting copy, added expanded/collapsed state descriptions, and implemented
  the documented adaptive SSH host/port row.
- **Lint**: removed three unused CP-17C strings; lint returned from 12 to the
  pre-existing baseline of 9 warnings and 2 hints without suppression.
- **LocalNetwork test**: the original 5-run attempt was 4/5 with one
  post-deny `ComposeTimeoutException`. Root cause was the API 37 permission
  dialog exposing its accessibility node before the window accepted touch
  input; `UiAutomator` reported the click while `InputDispatcher` dropped it
  against `ActivityRecordInputSink`. The test now retries the Deny tap only
  while the dialog remains visible, with no timeout increase, and verifies the
  dialog closed.

## Evidence

| Gate | Result |
|---|---|
| Entry | CP-17 A/B R1 committed at baseline; V2.1-R2 baseline 225/225 unchanged |
| Host `verify-host.sh --fresh` | exit 0 (`VERIFY-HOST: PASS`): 400/400 JVM (vnc-core 98, session 148, data 22, app 132), 0 failures/errors/skipped; native PASS (16 tests); lint 0 errors / 9 warnings / 2 hints; both APKs signed, 16 KB aligned |
| Debug APK | 59,721,974 B, SHA-256 `ca4051b3ae080e5f3900977d97f3c4fdd9100b6bf3a10d229cfaa107301926ba` |
| androidTest APK | 1,479,706 B, SHA-256 `3461c47833a0721e9a9f02c11eeb275fc3f533f2f019aec4795ade1b38167018` |
| New JVM tests | `ProfileEditorPresentationTest` 15/15 passed (within app 132) |
| Emulator final full suite | **49/49 passed** (9 classes, 0 failed, 0 skipped), `ProfileEditorInstrumentedTest` 9/9, `LocalNetworkPermissionUiTest` 1/1; guarded `install -r`; on-device APK hashes match host |
| LocalNetwork repeatability | Original attempt: 4/5 (r2 failed at line 86, `ComposeTimeoutException` after 15000 ms). Final post-fix consecutive runs: **5/5 passed** (4.422, 4.147, 4.534, 4.366, 4.125 s), permission restored after each run |
| Data/security preservation | No `pm clear`, uninstall, wipe or profile deletion; DB/WAL sizes and mtimes unchanged; `ACCESS_LOCAL_NETWORK` restored to original `granted=true` flags; animation scales unchanged; FLAG_SECURE tests 6/6; no protected screenshots |

Lint baseline breakdown (independent of CP-17C): `InlinedApi` in
`SessionScreen.kt:510`, six version/dependency warnings,
`MissingApplicationIcon`, and two pre-existing `AutoboxingStateCreation`
hints in `MainActivity.kt`. No CP-17C lint warnings remain.

## Evidence locations

- Host log: `build/device-verification/cp17c-final-r1-20261223/verify-host-final-r2.log`
- Final emulator suite: `build/device-verification/cp17c-final-r1-20261223/final-full/`
  (`final-full.log`, `instrumentation/summary.json`, per-class raw logs)
- LocalNetwork repeat history: `.../local-network-repeats.log` (original 4/5
  attempt), `.../local-network-repeats-postfix.log` (5/5 after the retry fix),
  `.../final-local-repeats.log` (final 5/5 runs)
- Device/data/package snapshots: `.../device-package-before.txt`,
  `.../device-package-final.txt`, `.../app-data-before.txt`,
  `.../app-data-after-full.txt`, `.../app-data-after-final.txt`

## Boundary compliance

- Approved V2.1-R2 HTML design baseline untouched.
- Room schema unchanged.
- Native protocol behavior unchanged.
- No favorites or history features added.
- FLAG_SECURE on the editor preserved; no protected-screen screenshots taken.
- Emulator left running; no wipe, uninstall, `pm clear` or destructive
  instrumentation changes.
- Local checkpoint commit only; no push.

## Open items

1. Human visual checklist (`DV07_CP17_C_VISUAL_REVIEW.md`) on hardware.
2. Physical-device acceptance (DV-10 style) for the editor, including TalkBack,
   rotation during in-flight save and biometrics.
3. External-server instrumentation classes remain blocked per the DV-10
   external VNC/SSH qualification plan.
4. CP-17D has not been started.

## Recommended next checkpoint

CP-17D per `prompts/DV07_CP17_ANDROID_DESIGN_ADOPTION_PROMPT.md`.
