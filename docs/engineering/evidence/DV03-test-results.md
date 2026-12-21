# DV-03 CP-3 — Test Results

## Full JVM suite (final working tree, `verify-host.sh --fresh`)

| Module | Tests | Failures | Errors | Skipped |
|---|---|---|---|---|
| vnc-core | 57 | 0 | 0 | 0 |
| session | 77 | 0 | 0 | 0 |
| data | 19 | 0 | 0 | 0 |
| app | 27 | 0 | 0 | 0 |
| **Total** | **180** | **0** | **0** | **0** |

Baseline before CP-3: 144/144 (vnc-core 52, session 58, data 19, app 15).
All 144 pre-existing tests preserved; 36 new JVM tests added:

- `SecretHygieneTest` — 19 (session)
- `PasswordProviderHygieneTest` — 5 (vnc-core)
- `SecureFlagOwnersTest` — 8 (app)
- `SessionPromptStateContractTest` — 4 (app)

## Focused new tests

`:session:testDebugUnitTest --tests SecretHygieneTest`,
`:vnc-core:testDebugUnitTest --tests PasswordProviderHygieneTest`,
`:app:testDebugUnitTest --tests SecureFlagOwnersTest --tests SessionPromptStateContractTest`
→ exit 0, all pass.

## Repeated concurrency-sensitive runs

10 iterations of `SecretHygieneTest` + `SecureFlagOwnersTest` with
`--rerun-tasks`, 2 workers: **10/10 exit 0**, 0 failures.
(Each iteration: 19 + 8 = 27 test executions; 270 executions total.)

## Instrumentation tests

`app/src/androidTest/.../ScreenPrivacyInstrumentedTest.kt` — 6 cases compiled
into `app-debug-androidTest.apk`. **Not executed**: no Android device/emulator
attached (`adb devices -l` empty). See `DV03_CP3_DEVICE_ACCEPTANCE.md`.

## CP-4 (2026-12-21)

Full JVM suite (`verify-host.sh --fresh`): **195/195**, 0 failures/errors/skipped
- vnc-core: 59
- session: 87
- data: 22
- app: 27

New CP-4 tests: `SecurityTest.cp4T01` (validity before trust/pins), `cp4T02` (hostname edge cases), `ClipboardSessionPolicyTest` (8 cases), `ClipboardPolicyTest` (3 cases).

Repeated focused reruns: 10 iterations of
`:vnc-core:testDebugUnitTest --rerun --tests SecurityTest`,
`:session:testDebugUnitTest --rerun --tests ClipboardSessionPolicyTest`,
`:data:testDebugUnitTest --rerun --tests ClipboardPolicyTest`
(all 10 passed; see rerun logs in session output).
