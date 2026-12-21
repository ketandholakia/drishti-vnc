# DV-06 CP-8 — Host Verification Build Results

Date: 2026-12-21 · Command: `set -o pipefail; bash scripts/verify-host.sh --fresh`

| Stage | Result |
|---|---|
| android-preflight | PASS |
| jvm-tests (`:vnc-core:test`, `:session:test`, `:data:test`, `:app:test`) | 321/321 PASS |
| lint | 0 errors, 9 warnings, 2 hints |
| native-host-tests | `vnc_unit_tests` PASS, `vnc_framebuffer_tests` PASS |
| assemble-apks (`:app:assembleDebug :app:assembleDebugAndroidTest`) | PASS |
| apk-verification | both APKs signed, 16 KB ELF alignment OK |
| Final marker | `VERIFY-HOST: PASS` |
| Exit code | 0 |

Exclusive build lock (`build/verify-host.lock`) respected; no overlapping
Gradle builds; `--max-workers=2` used for focused runs.
