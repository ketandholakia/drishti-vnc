# DV-01-R1 Exit Review

**Date:** 2026-12-20
**Repository:** `D:\github\drishti-vnc` (`main`, HEAD `c479caa`)
**Decision:** **BLOCKED — ANDROID BUILD BASELINE INCOMPLETE**

## 1. Exit Criteria Checklist

- [ ] Original CP-0 requirements satisfied *(PARTIAL: README and SHA-pinning done; `scripts/android-preflight.sh` verified; `lint` job YAML valid; Gradle verification run, synthetic lint failure test, and `verification-metadata.xml` are blocked)*
- [ ] Original CP-1 requirements satisfied *(code and supplemental standalone JVM tests pass; Gradle `:vnc-core:testDebugUnitTest` run is blocked)*
- [x] Event delivery contract documented (`DV01_R1_EVENT_DELIVERY_REPORT.md`)
- [x] Critical events protected from frame eviction (`SessionEvents` single-lock bounded mailbox; `DV01-E05`..`E11`)
- [x] Frame coalescing concurrency reviewed (`DV01_R1_EVENT_DELIVERY_REPORT.md`)
- [x] Queue growth behavior justified (max 23 pending events; `DV01-E14`, `E22`, `E10`)
- [x] Shutdown behavior verified (notification contract: `DV01-E15`..`E18`, `E24`; native thread join unchanged)
- [x] JNI contract consistency verified (static/reflection checks: `DV01-J01`..`J07`; native link blocked)
- [x] Focused regression tests passing *(supplemental standalone JVM only: 46/46 `vnc-core` tests, 20/20 repeated runs)*
- [ ] Existing JVM tests passing *(only `vnc-core` ran standalone; `:session`, `:data`, `:app` and Gradle test tasks are blocked)*
- [ ] Android lint passing or documented approved baseline *(BLOCKED)*
- [ ] Required native compilation successful *(BLOCKED — Windows host, no WSL2, no NDK/CMake)*
- [ ] Debug APK assembled successfully *(BLOCKED)*
- [x] DV-RISK-024 resolved or explicitly retained as blocked *(explicitly retained as **BLOCKED**)*
- [x] No unrelated source modifications
- [x] No dependency changes
- [x] `git diff --check` passing *(exit `0`)*
- [x] Documentation complete (`DV01_R1_*.md` and `evidence/DV01-R1-*.md`)
- [x] No DV-02 implementation

## 2. Historical Evidence Preservation

`docs/engineering/evidence/DV01-build-results.md` and all DV-00 reports remain unmodified. `DV00_RISK_REGISTER.md` was left unchanged because none of the Gradle-gated risks (`DV-RISK-001`, `008`, `010`, `011`, `014`, `024`) can be closed without a green provisioned Gradle/CI run.

## 3. Rollback Strategy

All changes are uncommitted in the working tree:
- Modified: `.github/workflows/native.yml`, `README.md`, `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt`
- New code/scripts/tests: `scripts/android-preflight.sh`, `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt`, `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionEventsTest.kt`
- New docs: `docs/engineering/DV01_R1_*.md`, `docs/engineering/evidence/DV01-R1-*.md` (plus prior `evidence/DV01-build-results.md`)

Because `VncEvent`, `NativeVnc`, `NativeCallbacks`, `VncErrorKind`, and `SecurityPolicy` public shapes are unchanged, reverting `VncSession.kt` restores the prior event path cleanly without caller changes.

## 4. Recommended Next Action

1. Provision the Android SDK on Linux/WSL2 (or run the `native` GitHub Actions workflow on a feature branch), removing the incomplete `ndk/29.0.14206865` directory first.
2. Execute the exact commands in `evidence/DV01-R1-environment.md` / `evidence/DV01-R1-build-results.md`.
3. Once Gradle tests, `:app:lintDebug`, native build, and `:app:assembleDebug` pass (and `DV-RISK-024` closes), proceed to **DV-02 CP-2** (`DV-RISK-025`, `DV-RISK-022`).
