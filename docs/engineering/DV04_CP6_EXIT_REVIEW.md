# DV-04 CP-6 Exit Review

Date: 2026-12-21 · Final working tree after the last edit
Decision: **DV-04 CP-6 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**

## Evidence

| Check | Result |
|---|---|
| `git diff --check` | clean (exit 0) |
| `bash scripts/verify-host.sh` | exit 0 — `VERIFY-HOST: PASS` |
| JVM tests | 240/240 pass (vnc-core 59, session 129, data 22, app 30) |
| Host C unit tests | `vnc_unit_tests: PASS` (8 cases, `-Wall -Wextra -Werror`) |
| Android lint | 0 errors, 9 warnings, 2 hints (unchanged) |
| Debug APK | 59,716,782 B, SHA-256 `3dd45295bb29a36a890d24aef546acd5bc60d2b3565da7213605ae73c3c8accb`, signed |
| Instrumentation APK | 1,349,980 B, SHA-256 `6c0ac0912211f6c6d55339ac9b98f11bd0c76e7e68e39f24dc4b8a23ed579db6`, signed, 16 KB aligned |

## Acceptance criteria

- `SessionViewModel` split into `ClipboardBridge`, `LifecycleGuard`,
  `SessionArchiver`; public API unchanged; 16 new JVM tests.
- `native/src/vnc_jni.c` split along responsibilities (callbacks, session
  thread, command pump, queue, error classification, errors); JNI exports and
  `DVNC_ERR_*` ordinals unchanged; host C unit tests cover queue and
  classification; contract test still checks every `NativeVnc` export and the
  error ordinals across all `native/src` sources.
- Room schema exported to `data/schemas/.../3.json`; migration SQL exposed as
  `MIGRATION_1_2_SQL`/`MIGRATION_2_3_SQL` and exercised by 3 instrumented
  tests compiled into the androidTest APK.

## Open

- Instrumented execution (including `DrishtiDatabaseMigrationTest`) is
  BLOCKED: no Android device attached.
- Direct `SessionViewModel` orchestration tests with a fake `VncSession`
  remain open (DV-RISK-011).
- News: `SessionContractsTest.nativeSource()` now reads all `native/src`
  `.c`/`.h` files instead of only `vnc_jni.c`; its assertions are unchanged.

## Next checkpoint

CP-7 was not started.
