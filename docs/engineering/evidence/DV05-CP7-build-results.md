# DV-05 CP-7 — Build Results

Date: 2026-12-21 · Branch `main` · Baseline HEAD `14ab32ac4ff26554c871dd10112582f49bd40c02`

## Independent operator verification (pre-fix tree, 296 tests)

Outside ML.ai, the operator ran `bash scripts/verify-host.sh --fresh` on the CP-7
working tree (log `$HOME/dv05-cp7-final.log`). Result:

- `VERIFY-HOST: PASS`
- `VERIFY_HOST_EXIT_CODE=0`
- JVM: 296/296 (vnc-core 98, session 146, data 22, app 30)
- Native C: `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS`
- Lint: 0 errors, 9 warnings, 2 hints
- Debug APK: 59,721,974 bytes, sha256 `446e43b04c1943b64a2de965f7f37b040c888a503b28bb4e0c37f61d5fce56d7`
- Instrumentation APK: 1,433,822 bytes, sha256 `acc47651970d6dbaa6c4735c759cf2c0c0873c0d9be34457bf5416c7bcb20ed8`
- Signatures verified; 16 KB ELF alignment OK.

## Final review correction and fresh verification (final tree, 298 tests)

The focused teardown review found one ordering defect: thumbnail PNG compression ran
before `closeSession()`, so slow encoding could delay socket shutdown. The correction
splits thumbnail snapshot (before close, live frame) from PNG encoding (after socket and
tunnel close), adds two regression tests in `SessionArchiverTest`, and fixes a
pre-existing race in `SessionOrchestrationTest.cp6S17` (awaits `startCount == 1` after
`activeSession` is published). Executable source changed, so verification was rerun in
full.

Command on the final tree:

```
bash scripts/verify-host.sh --fresh
```

Result (log `/tmp/drishti-cp7-r1-verify2.log`, completed 2026-12-21 12:29 UTC):

- `VERIFY-HOST: PASS`
- `VERIFY_HOST_EXIT_CODE=0`
- Preflight passed; JVM tests, lint, native host tests, APK assembly and APK verification all executed.
- JVM: **298/298** (vnc-core 98, session 148, data 22, app 30)
- Native C: `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS`
- Lint: `LINT: errors=0 warnings=9 hints=2`
- Debug APK: 59,721,974 bytes, sha256 `77d47bca4a2599f224a58d9c606f1eb9b0382d220c7d60542b04c1aef05d073d`
- Instrumentation APK: 1,433,822 bytes, sha256 `acc47651970d6dbaa6c4735c759cf2c0c0873c0d9be34457bf5416c7bcb20ed8`
- Both APK signatures verified; 16 KB ELF alignment OK.

No overlapping Gradle build was run. Device/instrumented execution remains pending
(no Android target attached).
