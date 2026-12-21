# DV-04 CP-6 — Implementation Report

Date: 2026-12-21 · Baseline: `75f3d9cb610649a7a06a20d2d1bb22ef84f02647`
Decision: **DV-04 CP-6 HOST QUALIFIED — DEVICE ACCEPTANCE PENDING**
Updated by CP-6-R1 corrections (section 2.4; decision in `DV04_CP6_R1_EXIT_REVIEW.md`).

## 1. Scope implemented

Repository-defined CP-6 (`DV04_IMPLEMENTATION_PROMPT.md`,
`DV00_DEVELOPMENT_ROADMAP.md`): collaborator split of `SessionViewModel`,
split of `native/src/vnc_jni.c`, Room schema export and migration test
(DV-RISK-007, DV-RISK-011, DV-RISK-023). Public contracts, JNI symbol names,
error ordinals (`DVNC_ERR_*`), `VncErrorKind`, credential encryption,
prompt identity/timeout rules, clipboard consent, `FLAG_SECURE` and all
CP-3/CP-4/CP-5 behavior are unchanged.

## 2. Production changes

### 2.1 Session collaborators (Kotlin)

| File | Responsibility |
|---|---|
| `session/.../ClipboardBridge.kt` | Owns clipboard mode/consent policy per attempt and the shared `events` flow; `revoke` now returns whether it matched |
| `session/.../LifecycleGuard.kt` | Background-grace and lifecycle bookkeeping extracted verbatim from the ViewModel |
| `session/.../SessionArchiver.kt` | Best-effort teardown/tunnel-close/thumbnail archive helpers |

`SessionViewModel.kt` (1120 → 1071 LOC) delegates to these helpers; its
public API is unchanged. `revokeClipboardConsent()` ignores the new
`Boolean` return.

New JVM tests (16): `ClipboardBridgeTest` (5), `LifecycleGuardTest` (6),
`SessionArchiverTest` (5).

### 2.2 Native JNI split (C)

`native/src/vnc_jni.c` (1108 LOC) was split along responsibilities:

| File | Lines | Responsibility |
|---|---|---|
| `vnc_jni.c` | 266 | JNI entry points (`Java_com_vittix_drishtivnc_core_NativeVnc_*`), `JNI_OnLoad`, method lookup |
| `vnc_callbacks.c` | 332 | LibVNCClient callbacks and Kotlin notifications (password, certificate, transport consent, cursor, clipboard, framebuffer) |
| `vnc_session.c` | 142 | Session thread: connect, command pump loop, error classification, cleanup |
| `vnc_commands.c` | 60 | Command queue pump (`dvnc_pump_commands`, `dvnc_enqueue_*`) |
| `vnc_queue.c/.h` | 113/70 | Thread-safe pointer/key/cut-text queue with coalescing and bounded depths |
| `vnc_classify.c/.h` | 54/23 | Error-text classification and sanitisation (pure) |
| `vnc_errors.c/.h` | 116/37 | Error ordinals, logging install, `dvnc_remember_error`, connect-failure probe |
| `vnc_internal.h` | 101 | Shared session struct and cross-file declarations |

`native/CMakeLists.txt` compiles all split files into the Android `vncclient`
target and adds a host `vnc_unit_tests` executable (queue + classify).
New host C tests: `native/tests/vnc_unit_tests.c` (8 test cases).
`scripts/verify-host.sh` compiles and runs them with `-Wall -Wextra -Werror`.

`SessionContractsTest.nativeSource()` now reads every `.c`/`.h` under
`native/src` (the `DVNC_ERR_*` defines moved to `vnc_errors.h`); the
assertions themselves are unchanged. (CP-6-R1 corrected the scanner to be
comment-aware; see section 2.4.)

### 2.3 Room schema export and migration test (data)

- `DrishtiDatabase`: `exportSchema = true`; `room.schemaLocation` set to
  `data/schemas`, which now holds the committed v3 schema JSON.
- `app/.../androidTest/.../data/DrishtiDatabaseMigrationTest.kt` (3 tests):
  applies `MIGRATION_1_2` then `MIGRATION_2_3` to a real framework SQLite
  database built at v1, compares `PRAGMA table_info` with the exported v3
  schema, and checks that 2→3 maps `clipboardEnabled` rows to
  `clipboardPolicy` (`both`/`disabled`). Its docstring now states it is a
  SQL-level check only. No Room testing helper artifact was added.

### 2.4 CP-6-R1 corrective changes

**JNI contract scanner.** `SessionContractsTest` used a raw text scan, so a
commented-out `DVNC_ERR_*` define, JNI export or `GetMethodID` call could
satisfy the contract. `NativeSourceScanner` (test source) now strips `//`
and `/* */` comments while preserving string/character literals (including
escaped quotes and comment markers inside literals) and line boundaries;
defines are matched with a line-anchored multiline pattern. The existing
contract assertions are unchanged, and 8 fixture tests
(`NativeSourceScannerTest`, `cp6r1S01`–`cp6r1S08`) cover active definitions,
line/block-commented definitions, literals, callbacks, exports and
duplicate conflicting definitions.

**Real Room-open migration tests.** `DrishtiDatabase` gains
`DEFAULT_NAME = "drishti.db"` and a `build(context, databaseName)` overload
(production `build(context)` delegates to it), so instrumented tests can use
a disposable database file. `RoomMigrationInstrumentedTest` (3 tests)
creates historical v1/v2 databases with raw SQLite, opens them through the
real Room builder, checks schema version 3 and columns, reads rows through
`ProfileDao.all()`, and asserts preserved rows, defaults, nullable fields,
secret references, certificate/SSH host-key pins and `clipboardPolicy`
mapping. Production `drishti.db` is never opened. `app/build.gradle.kts`
adds `androidTestImplementation(libs.androidx.room.runtime)` so the test
can reference `RoomDatabase` (artifact already in the catalog and cache).

**SessionViewModel orchestration tests.** `VncSession` is now `open` with
`open` start/close/event/input/thumbnail members, and `SessionViewModel`
has an internal constructor taking `VncSessionFactory` (production
secondary constructor unchanged, using `DefaultVncSessionFactory` that
builds a real `VncSession`). `SessionOrchestrationTest` (9 tests,
`cp6S17`–`cp6S23`) drives the real view model with a fake session subclass,
in-memory profile/thumbnail/secret stores and a test `Main` dispatcher:
connect/first-frame, stale-session event isolation, auth-failure password
clearing and secret removal, disconnect event thumbnail archiving and usage
recording, no-frame no-archive, 30 s background grace close, foreground
cancellation, transport-consent approve/deny prompts, and certificate
first-use pin / changed-pin rejection / expired immediate rejection.

**Verification lock.** `scripts/verify-host.sh` takes an exclusive `flock`
on `build/verify-host.lock` and exits 75 immediately if another verification
is already running, preventing concurrent Gradle builds from corrupting
shared output. Expected JVM counts updated to vnc-core 67, session 138,
data 22, app 30 (257 total).

## 3. Verification (host)

See `DV04_CP6_R1_EXIT_REVIEW.md` and `evidence/DV04-CP6-R1-*.md`.

## 4. Exclusions

CP-7 and later checkpoints were not started. No push, no rewrite of earlier
commits. Device/instrumented execution remains pending (no device attached).
