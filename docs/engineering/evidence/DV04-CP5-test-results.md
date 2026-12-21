# DV-04 CP-5 — Test Results

Date: 2026-12-21 · Final working tree, `bash scripts/verify-host.sh --fresh`
(`--rerun-tasks`, 2 Gradle workers, `CMAKE_BUILD_PARALLEL_LEVEL=2`), after
clean app outputs. Exit 0.

## Full JVM suite (JUnit XML parsed by `verify-host.sh`)

| Module | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| vnc-core | 59 | 0 | 0 | 0 |
| session | 113 | 0 | 0 | 0 |
| data | 22 | 0 | 0 | 0 |
| app | 30 | 0 | 0 | 0 |
| **Total** | **224** | **0** | **0** | **0** |

Baseline was 195 (vnc-core 59, session 87, data 22, app 27). The +29 tests
are the new pure-helper suites (session +26, app +3); no existing test was
removed or skipped.

## New tests (29)

| Test class | Module | Cases | Result |
|---|---|---:|---|
| `ConnectionErrorEnricherTest` | session | 10 | pass |
| `ConnectionValidationTest` | session | 5 | pass |
| `TransportConsentPolicyTest` | session | 5 | pass |
| `CertificateDecisionPolicyTest` | session | 6 | pass |
| `SessionPresentationTest` | app | 3 | pass |

## Repeated concurrency/security-sensitive runs

10 iterations with `--rerun-tasks` (real execution each time, not cached),
filtering:
`SecretHygieneTest`, `PromptIdentityTest`, `PromptBrokerTest`,
`PasswordBrokerTest`, `ClipboardSessionPolicyTest`, `PromptCoordinatorTest`,
`SshPassphrasePolicyTest`, `SecurityTest`, `ClipboardPolicyTest`, plus the
four new session helper suites across `session`, `vnc-core` and `data`.

Result: **10/10 exit 0**, 0 failures. No flaky behavior observed; nothing
quarantined.

## Device/instrumented tests

`adb devices -l` returned no attached devices. Instrumented execution was
not run; device qualification remains pending. The complete instrumentation
APK compiles (1,343,031 B, signed, 16 KB aligned).
