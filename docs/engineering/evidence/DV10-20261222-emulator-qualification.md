# DV-10 Evidence — Emulator Qualification (2026-12-22)

Target: Windows AVD `Medium_Phone_API_37.0`, serial `emulator-5554`, Android API 37, x86_64.
Run directory: `build/device-verification/dv10-final3/`.

## Checks executed

- `scripts/qualify-emulator.sh --skip-build --out build/device-verification/dv10-final3`
  (Windows ADB via `ADB_BIN`, explicit `ANDROID_SERIAL`): exit 0,
  `qualify-emulator: PASS (preflight, install, launch, self-contained tests)`.
- Instrumentation: 8 classes, 33 tests, 33 passed, 0 failed, 0 skipped.
  Summary SHA-256 `964d74a3e1fb79507f082defdcc3d8fd6d248a6af84f6d7c5c7efe2943650716`;
  per-test table SHA-256 `cea847f3a7554ec2f92db532408aaa4fdba04cfe737cb149d940c5c0010f8f5e`.
- Preflight: `build/device-verification/dv10-final3/preflight/summary.txt`,
  SHA-256 `655340e911e33a578867ab89cc8321fc70ec46f3da698584ace4f929b204c3d0`.
- Screenshots: 7 PNGs under `docs/engineering/evidence/dv10-screenshots/`
  (launch/empty, 1 profile, 3 profiles light/dark portrait, light/dark
  landscape, font scale 1.30).
- Final host verification: recorded below after `scripts/verify-host.sh --fresh`.

## Not executed / pending

- 8 instrumentation classes requiring external VNC/SSH servers, credentials or
  instrumentation arguments (**14 tests**; corrected from an earlier 15-test
  wording): BLOCKED, listed in
  `device-qualification/DV10_INSTRUMENTATION_RESULTS.md`; execution procedure
  in `device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`.
- Manual checklist M1–M41, performance thresholds, physical-device run: PENDING.
- Protected-session screenshots: not captured (FLAG_SECURE respected); manual
  visual review pending.

## Reports

- `docs/engineering/device-qualification/DV10_WINDOWS_AVD_INTEGRATION.md`
- `docs/engineering/device-qualification/DV10_EMULATOR_ENVIRONMENT.md`
- `docs/engineering/device-qualification/DV10_INSTRUMENTATION_RESULTS.md`
- `docs/engineering/device-qualification/DV10_VISUAL_REVIEW.md`
- `docs/engineering/device-qualification/DV10_FAILURE_ANALYSIS.md`
- `docs/engineering/device-qualification/DV10_EXIT_REVIEW.md`

## Host verification on final source

`bash scripts/verify-host.sh --fresh`: exit 0, `VERIFY-HOST: PASS`.

- JVM tests: 376 total, 0 failed, 0 skipped (vnc-core 98, session 148, data 22,
  app 108).
- Native host tests: `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS`.
- Android lint: errors=0, warnings=9, hints=2.
- Both APKs built and signatures verified: debug APK SHA-256
  `e30abdb6eeb54e7e4fd7e54e7a6e8889083769d3ec1d115821f7d413d65b3746`;
  androidTest APK SHA-256
  `0d604993cd7560f2cdedd058b62ff3fdb718c056e742ad963d253f0de4a96f33`.
- 16 KB ELF alignment: OK.
- This run covered the final source and scripts after the data-preservation
  remediation in `scripts/lib/adb.sh`, `scripts/verify-device.sh`,
  `scripts/qualify-emulator.sh` and `scripts/qualify-instrumentation.py`.

## DV-10-E2 tooling update (2026-12-23)

DV-10-E2 added hardened VNC/SSH fixture start/stop scripts, forced-askpass
encrypted key generation, guarded ADB reverse/push/exact-key-cleanup helpers,
the WSL-safe `scripts/run-external-qualification.sh`, the read-only
`scripts/verify-teardown-external.sh`, secret-safe artifact tooling, and
mocked regression tests. The assistant executed only non-privileged
verification: syntax checks exit 0; mocked suites passed (preflight 14 cases,
fixture/ADB all checks, Python tools 60 checks, external runner all checks,
external teardown all checks); `git diff --check` exit 0. Real preflight
without throwaway credentials or cached sudo was exit 2 BLOCKED
(`pass=93 blocked=4 fail=0`).

External qualification then passed 14/14 on `emulator-5554` on 2026-12-24
(00:36 UTC operator run). See `device-qualification/DV10_E2_EXIT_REVIEW.md`
section 12 for evidence, hashes and open items.
