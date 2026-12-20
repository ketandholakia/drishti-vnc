# DV-00 Test Coverage (Task M)

Full inventory: `inventory/tests.csv`; execution evidence: `evidence/test-results.md`.

## 1. Inventory summary

| Category | Files | Cases | Executed in DV-00 |
|---|---:|---:|---|
| JVM unit tests (`src/test`) | 9 | 75 | 0 (**BLOCKED**) |
| Android instrumented tests (`src/androidTest`) | 10 | 16 | 0 (**NOT RUN**) |
| Native host smoke (`native/smoke/vnc_smoke.c`) | 1 | 1 program | 0 (**NOT RUN**) |

Case counts were obtained by counting `@Test` annotations statically at `3b35f952` (per file: 15, 13, 6, 15, 4, 2, 5, 6, 9 = 75; instrumented 1,1,1,1,1,2,1,3,3,2 = 16).

## 2. Test inventory by file

### JVM unit tests (pure logic, Android-free or light)

| Module | File | Cases | Area |
|---|---|---:|---|
| app | `input/TouchpadControllerTest.kt` | 15 | Gesture math: drag vs viewport scale, two-finger scroll, pinch zoom, cancel, drag lock |
| data | `ProfileRepositoryTest.kt` | 13 | Profile CRUD/validation/search/recent/delete/thumbnail cleanup |
| data | `SecretsRepositoryTest.kt` | 6 | Encrypt/decrypt round trip, unavailable cipher, delete |
| session | `SessionStateMachineTest.kt` | 15 | CAS state transitions, terminal stickiness, duplicate transitions |
| session | `PasswordBrokerTest.kt` | 4 | Supply/timeout/cancel |
| session | `PromptBrokerTest.kt` | 2 | Answer/timeout |
| vnc-core | `SecurityTest.kt` | 5 | Fingerprint format, trust decision basics |
| vnc-core | `KeySymsTest.kt` | 6 | Keysym mapping |
| vnc-core | `FrameProgressTest.kt` | 9 | First-frame progress accounting |

### Instrumented tests (device/emulator against local fixtures)

| File | Cases | What it exercises |
|---|---:|---|
| `ConnectionFlowUiTest.kt` | 1 | Create-profile Compose flow and connect attempt |
| `GestureInstrumentedTest.kt` | 1 | Real `RemoteSurfaceView` gestures |
| `LocalNetworkPermissionUiTest.kt` | 1 | API 37+ permission denied UI (UIAutomator) |
| `PerfInstrumentedTest.kt` | 2 | Tight / ZRLE perf render (≥1 frame, `DrishtiPerf`) |
| `SecretLeakInstrumentedTest.kt` | 1 | Log/file secret-leak scan |
| `SecurityInstrumentedTest.kt` | 3 | TLS trust/pinning/rejection against local fixtures |
| `SshTunnelInstrumentedTest.kt` | 3 | Wrong SSH password vs refused forward distinct errors, tunnel |
| `VncSessionInstrumentedTest.kt` | 2 | Native session events/framebuffer |
| `ClipboardIncomingInstrumentedTest.kt` | 1 | Server cut text → Android clipboard |
| `ClipboardOutgoingInstrumentedTest.kt` | 1 | Phone clipboard → server |

### Host native test

`native/smoke/vnc_smoke.c` — C smoke executable built by CMake, run by `scripts/smoke-test.sh` and CI `host-smoke` against throwaway TigerVNC/x11vnc servers.

## 3. Coverage map vs features

| Area | Unit | Instrumented | Native smoke | Gap |
|---|---|---|---|---|
| State machine | Good (15) | — | — | None significant |
| Brokers / prompts | Good (6) | — | — | Stale-answer race (DV-RISK-025) not tested |
| Touchpad logic | Good (15) | 1 real-view test | — | Runtime gesture verification unrun |
| Keysyms / text | Good (6) | — | — | IME end-to-end unrun |
| Frame progress | Good (9) | 2 perf | — | — |
| Certificate trust | Basic (5) | 3 | — | Hostname/chain edge vectors missing (DV-RISK-021) |
| Profile repository | Good (13) | 1 flow test | — | Migration 1→2 untested (DV-RISK-023) |
| Secrets repository | Good (6) | 1 leak scan | — | Runtime Keystore/biometric flow unrun |
| **SessionViewModel orchestration** | **None** | Indirect (session/SSH tests) | — | **DV-RISK-011** — attempt identity, cancellation, prompt timeouts, cleanup, background grace |
| **VncSession event flow** | **None** | 2 | — | DROP_OLDEST behaviour (DV-RISK-001) untested |
| **SshTunnel** | None | 3 | — | Unit-level host-key verifier/error classification missing |
| **Native classifier / command pump** | — | — | Smoke (not run) | No C unit tests; no sanitizer run |

## 4. Test infrastructure and CI

- **JUnit4** for unit tests; `kotlinx-coroutines-test`; Compose UI test + Espresso + UIAutomator for instrumented; instrumentation runner `androidx.test:runner`.
- `testOptions { unitTests.isReturnDefaultValues = true }` in library modules (Android stub calls return defaults on JVM).
- CI (`.github/workflows/native.yml`):
  - `android` job: JVM unit tests, debug + androidTest APK builds (three ABIs), 16 KB page-alignment check, ABI packaging verification.
  - `host-smoke` job: native host build + smoke.
  - `emulator` job: matrix `api26`, `api37-16k` (KVM, ubuntu-24.04), starts TigerVNC/x11vnc + OpenSSH fixtures, runs instrumented tests, verifies keys reached TigerVNC via xev log, uploads failure diagnostics.
- No coverage tooling (JaCoCo) configured; no lint/detekt.

## 5. Verification status in DV-00

- **Executed:** nothing. All three Gradle test invocations were **BLOCKED** at configuration (`Failed to find Platform SDK with path: platforms;android-37.1`).
- **Static:** inventory and coverage map above.
- **Open:** run the full suite on a provisioned Linux/WSL2 host or via GitHub Actions and attach JUnit XML before treating the baseline as verified (DV-RISK-024).
