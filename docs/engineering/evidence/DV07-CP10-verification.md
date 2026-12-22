# DV-07 CP-10 — Host Verification Evidence

Date: 2026-12-22 · Branch: `main` · Baseline HEAD: `4469d88`

Command: `bash scripts/verify-host.sh --fresh` (CMAKE_BUILD_PARALLEL_LEVEL=2)

| Gate | Result |
|---|---|
| Overall | `VERIFY-HOST: PASS` (exit 0) |
| vnc-core JVM | 98 tests, 0 failures |
| session JVM | 148 tests, 0 failures |
| data JVM | 22 tests, 0 failures |
| app JVM | 87 tests, 0 failures (+13 CP-10: `DrishtiTokensTest` 4, `AdaptiveLayoutTest` 9) |
| JVM total | 355 tests, 0 failures |
| Native C | `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS` (16) |
| Android lint | 0 errors, 9 warnings, 2 hints |
| Debug APK | 59,721,974 bytes, signed, 16 KB ELF aligned, SHA-256 `1d75e0df957410ba5eb222223fa70d7aea61ca21131eb7f414af327c03fd29fa` |
| Instrumentation APK | 1,442,958 bytes, signed, SHA-256 `4d0d8464a82610a71920879375e6a2876c410b243e050154c08cdc044c5e4e88` |
| APK ABIs | arm64-v8a, armeabi-v7a, x86, x86_64 (libvncclient in arm64-v8a, armeabi-v7a, x86_64) |

Final run: `VERIFY-HOST: PASS`, `EXIT=0` (log `/tmp/drishti-cp10-final-verify.log`,
on the final tree including the four boundary tests in `AdaptiveLayoutTest`).

Device preflight: `bash scripts/verify-device.sh --preflight` → BLOCKED, exit 2,
no authorised target.

Re-run on the final CP-10 tree (2026-12-22, R3 closure): `VERIFY-HOST: PASS`,
exit 0 — 355/355 JVM (vnc-core 98, session 148, data 22, app 87), native
`vnc_unit_tests: PASS` / `vnc_framebuffer_tests: PASS`, lint 0 errors /
9 warnings / 2 hints, debug APK SHA-256
`1d75e0df957410ba5eb222223fa70d7aea61ca21131eb7f414af327c03fd29fa`,
instrumentation APK SHA-256
`4d0d8464a82610a71920879375e6a2876c410b243e050154c08cdc044c5e4e88`
(hashes identical to the prior CP-10 run).

## Mockup static validation (`docs/design/dv07-cp10/mockups.html`)

STATIC HTML VALIDATION PASSED — VISUAL ACCEPTANCE PENDING.

- HTML parses cleanly (`html.parser`, 244 tags); no external resources or
  asset references.
- Both certificate fingerprints are complete 32-byte (95-character) values.
- `.mono` allows arbitrary wrapping (`overflow-wrap: anywhere`,
  `word-break: break-all`, `white-space: normal`), `min-width: 0`,
  `max-width: 100%`; `* { box-sizing: border-box; }`; grid children in
  `.content` and `.profile` have `min-width: 0`; no fixed-height overflow
  container around the certificate sheet; no `white-space: nowrap` on
  fingerprint or certificate text.
- No browser renderer is available in this environment; rendered layout at
  360/390/1280 px remains to be reviewed by the operator.
