# DV-00 test results

## Headline

- **Executed in DV-00: 0.**
- **Discovered by static inventory: 91 Android/JVM test cases + 1 host C smoke program.**
- **Status: BLOCKED** — Gradle configuration fails on this host before any test task runs (missing `platforms;android-37.1`, NDK 29.0.14206865, CMake 3.22.1; no emulator on Windows here).

The CI claims in `README.md` (API 26 and API 37 16 KB emulator passes, host smoke test) are **not re-verified by this audit**.

## 1. Test inventory (static count of `@Test` annotations and test files)

### JVM unit tests (`src/test`) — 75 cases, 9 files

| Module | File | Cases |
|---|---|---|
| app | `app/src/test/java/com/vittix/drishtivnc/input/TouchpadControllerTest.kt` | 15 |
| data | `data/src/test/java/com/vittix/drishtivnc/data/ProfileRepositoryTest.kt` | 13 |
| data | `data/src/test/java/com/vittix/drishtivnc/data/SecretsRepositoryTest.kt` | 6 |
| session | `session/src/test/java/com/vittix/drishtivnc/session/SessionStateMachineTest.kt` | 15 |
| session | `session/src/test/java/com/vittix/drishtivnc/session/PasswordBrokerTest.kt` | 4 |
| session | `session/src/test/java/com/vittix/drishtivnc/session/PromptBrokerTest.kt` | 2 |
| vnc-core | `vnc-core/src/test/java/com/vittix/drishtivnc/core/SecurityTest.kt` | 5 |
| vnc-core | `vnc-core/src/test/java/com/vittix/drishtivnc/core/KeySymsTest.kt` | 6 |
| vnc-core | `vnc-core/src/test/java/com/vittix/drishtivnc/core/FrameProgressTest.kt` | 9 |

### Android instrumented tests (`src/androidTest`) — 16 cases, 10 files

| File | Cases | Area |
|---|---|---|
| `ClipboardIncomingInstrumentedTest.kt` | 1 | Clipboard |
| `ClipboardOutgoingInstrumentedTest.kt` | 1 | Clipboard |
| `ConnectionFlowUiTest.kt` | 1 | Compose UI / profile flow |
| `GestureInstrumentedTest.kt` | 1 | Touch surface |
| `LocalNetworkPermissionUiTest.kt` | 1 | API 37 permission denied |
| `PerfInstrumentedTest.kt` | 2 | Tight / ZRLE first-frame perf |
| `SecretLeakInstrumentedTest.kt` | 1 | Secret leak scan |
| `SecurityInstrumentedTest.kt` | 3 | Certificate trust / pinning |
| `SshTunnelInstrumentedTest.kt` | 3 | SSH tunnel + error classification |
| `VncSessionInstrumentedTest.kt` | 2 | Native session / framebuffer |

### Host native smoke

| File | Type | Purpose |
|---|---|---|
| `native/smoke/vnc_smoke.c` (76 lines) | C executable built by CMake, run by `scripts/smoke-test.sh` / CI `host-smoke` job | LibVNCClient smoke against throwaway TigerVNC + x11vnc |

## 2. Coverage observations (static analysis, no execution)

- **Well covered by pure-JVM tests**: state machine transitions, password/prompt brokers (including timeout), keysym mapping, frame-progress accounting, profile repository, touchpad gesture math, five certificate-decision cases.
- **Not covered by any JVM unit test**: `SessionViewModel` (976 lines — connect flow, attempt identity, prompt orchestration, certificate flow, clipboard, lifecycle grace period, thumbnail release), `SshTunnel` (only instrumented), `VncSession` (only instrumented), `SshTunnelManager`, `MainActivity` navigation.
- **Native C layer**: no unit tests in repo; only the host smoke program and instrumented session tests.
- **Migration test**: none for Room `MIGRATION_1_2` (`exportSchema=false`).
- **Lint/static analysis**: none configured or run.

## 3. Exact command attempts

```
: vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest   -> BLOCKED
   (configuration: Failed to find Platform SDK with path: platforms;android-37.1; dl.google.com unreachable)
: session:testDebugUnitTest --configure-on-demand                                                      -> BLOCKED (same)
: app:testDebugUnitTest --configure-on-demand                                                          -> BLOCKED (same)
```

No JUnit result XML was produced under any `*/build/test-results/` directory during this audit.

## 4. What this does and does not prove

- **Proven by static inspection**: the files and case counts above exist at HEAD `3b35f952`.
- **Not proven in DV-00**: that any of these tests pass on this tree, or that the CI workflow is currently green.
- **Open action (DV-RISK-011 / DV-RISK-024)**: run the recorded command set on a provisioned Linux/WSL2 host or let the GitHub Actions workflow run and attach the results before treating the baseline as verified.
