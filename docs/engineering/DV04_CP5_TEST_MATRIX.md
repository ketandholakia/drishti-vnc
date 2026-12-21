# DV-04 CP-5 — Test Matrix

Date: 2026-12-21

## New JVM tests (all deterministic, no Android runtime, no sleeps)

| Test class | Module | Cases | Behavior characterized |
|---|---|---:|---|
| `ConnectionErrorEnricherTest` | session | 10 | Raw error preserved as prefix; ENCRYPTION_REQUIRED and TRANSPORT_CONSENT_DENIED hints; TightVNC type-16 variants; strict vs general negotiation hints; unrelated errors unchanged; idempotent (no duplicate hint); case-insensitive detection |
| `ConnectionValidationTest` | session | 5 | Valid host/ports, boundary ports 1/65535, out-of-range 0/-1/65536, blank/whitespace host, stable error message |
| `TransportConsentPolicyTest` | session | 5 | SSH tunnel overrides policy → ALLOW; ALLOW_UNENCRYPTED → ALLOW; ENCRYPTED_ONLY → DENY; PREFER_ENCRYPTED → PROMPT |
| `CertificateDecisionPolicyTest` | session | 6 | Expired / not-yet-valid messages; changed certificate message names old + new fingerprints (including unknown old); untrusted rejection kind/message; changed rejection kind/message |
| `SessionPresentationTest` | app | 3 | All 13 mapped `VncErrorKind` titles, generic title for null/UNKNOWN/TRANSPORT_CONSENT_DENIED, clipboard blocked message for background pause vs policy off |

Total new: **29 JVM tests** (26 session, 3 app).

## Existing coverage preserved

No existing test was removed, skipped or weakened. Pre-existing CP-4
acceptance coverage (see `DV04_CP5_BASELINE_REVIEW.md`) remains intact:
`SecurityTest` (CP-4 validity/hostname), `ClipboardPolicyTest`,
`ClipboardSessionPolicyTest`, `SecretHygieneTest` (`cp3S20`/`cp3S21`),
`PromptCoordinator`/`PromptIdentity`, `SshPassphrasePolicyTest`,
`SessionPromptStateContractTest`, `SecureFlagOwnersTest`.

## Test pyramid split

- Pure JVM unit tests: 204 total (vnc-core 59, session 113, data 22, app 30)
  — the large majority of the pyramid.
- Source-contract JVM tests (app): `SessionPromptStateContractTest` guard
  Compose secret-state rules.
- Instrumentation (androidTest): compiled into the instrumentation APK, not
  executed (no device attached) — device acceptance pending.

## Repeated concurrency-sensitive runs

See `evidence/DV04-CP5-test-results.md` for the 10x repeated executions of
`SecretHygieneTest`, `PromptIdentityTest`, `PromptBrokerTest`,
`PasswordBrokerTest`, `ClipboardSessionPolicyTest`, `SecurityTest` and the
new helper suites.

## Flaky/quarantine policy

No flaky tests observed; nothing quarantined. Any future flake is
quarantined with an owner and root-caused rather than retried blindly.
