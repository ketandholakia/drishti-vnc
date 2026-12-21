# DV-04 CP-5 — Architecture Before and After

Date: 2026-12-21 · Scope: pure-helper extraction with behaviour preservation
(roadmap DV-04 CP-5: "Pure helper extraction and JVM tests"; DV-RISK-007, DV-RISK-011).

## Scope

CP-5 extracts self-contained pure policy/decision/presentation helpers out of
`SessionViewModel.kt` and `SessionScreen.kt` into small internal Kotlin files
with direct JVM tests. The public API of `SessionViewModel` and the rendered
UI contract of `SessionScreen` are unchanged. Large hub splitting
(`SessionViewModel` collaborators, `vnc_jni.c`, Room schema export) remains
CP-6 and is not started.

## Before

```mermaid
flowchart LR
    UI[SessionScreen.kt<br/>1241 LOC] -->|calls| VM[SessionViewModel.kt<br/>1185 LOC]
    VM --> SM[SessionStateMachine]
    VM --> PC[PromptCoordinator]
    VM --> PB[PasswordBroker]
    VM --> CP[ClipboardSessionPolicy]
    VM --> ST[SshTunnel]
    VM --> VS[VncSession]
    VM --> PR[ProfileRepository]
    VM --> SR[SecretsRepository]
    UI -.embedded.-> T1[errorTitle]
    UI -.embedded.-> T2[clipboard blocked message]
    VM -.embedded.-> P1[enrichError]
    VM -.embedded.-> P2[endpoint validation]
    VM -.embedded.-> P3[transport consent decision]
    VM -.embedded.-> P4[certificate rejection messages]
```

Pure policy embedded as private code inside the two large files could only
be exercised by reading source text (contract tests) or through full
ViewModel wiring.

## After

```mermaid
flowchart LR
    UI[SessionScreen.kt<br/>1220 LOC] -->|calls| VM[SessionViewModel.kt<br/>1120 LOC]
    UI --> SP[SessionPresentation.kt<br/>error titles + clipboard notice]
    VM --> CE[ConnectionErrorEnricher.kt<br/>raw error + policy hint]
    VM --> CV[ConnectionValidation.kt<br/>endpoint validation]
    VM --> TC[TransportConsentPolicy.kt<br/>ALLOW / DENY / PROMPT]
    VM --> CD[CertificateDecisionPolicy.kt<br/>rejection + fingerprint message]
    VM --> SM[SessionStateMachine]
    VM --> PC[PromptCoordinator]
    VM --> PB[PasswordBroker]
    VM --> CP[ClipboardSessionPolicy]
    VM --> ST[SshTunnel]
    VM --> VS[VncSession]
    VM --> PR[ProfileRepository]
    VM --> SR[SecretsRepository]
```

Dependency direction is strictly one-way: helpers depend only on
`vnc-core` model types (`VncErrorKind`, `SecurityPolicy`,
`ServerCertificate`, `CertificateAnswer`), never on Android, the ViewModel,
the UI, coroutines or repositories. No interfaces, DI frameworks or service
locators were introduced.

## Extracted helpers

| Helper | Responsibility | Source of behavior |
|---|---|---|
| `ConnectionErrorEnricher.kt` | Append plain-language hint to security-negotiation / consent errors without duplicating it | `SessionViewModel.enrichError` (verbatim) |
| `ConnectionValidation.kt` | Endpoint host/port validity and the stable invalid-input message | `SessionViewModel.connect` validation branches |
| `TransportConsentPolicy.kt` | Decide ALLOW / DENY / PROMPT for plaintext fallback from tunnel state + `SecurityPolicy` | inline `unencryptedTransportConsent` `when` |
| `CertificateDecisionPolicy.kt` | Certificate rejection answer (changed vs untrusted), changed-fingerprint message, invalid-certificate message | `SessionViewModel.verifyServerCertificate` / `decideCertificate` / `rejectCertificate` / `changedCertificateMessage` |
| `SessionPresentation.kt` | Error-kind title mapping and clipboard upload-blocked notice | `SessionScreen.errorTitle` and clipboard message branch |

The three certificate rejection branches previously duplicated the same
`CertificateAnswer.Reject` construction; they now share one function with
byte-identical strings.

## Metrics (measured)

| Component | Before LOC | After LOC | Responsibilities | Dependencies | Test coverage |
|---|---:|---:|---|---|---|
| `SessionViewModel.kt` | 1185 | 1120 | 1 hub (unchanged set, pure policies delegated) | repository, secrets, vnc-core, session collaborators | Existing 87 session tests + 4 new helper suites |
| `SessionScreen.kt` | 1241 | 1220 | 1 composable screen (presentation text delegated) | Compose, lifecycle, ViewModel | Existing 27 app tests + new presentation suite |
| `ConnectionErrorEnricher.kt` | n/a (embedded) | 47 | 1 pure function | `VncErrorKind`, `SecurityPolicy` | `ConnectionErrorEnricherTest` (10) |
| `ConnectionValidation.kt` | n/a (embedded) | 6 | constant + pure predicate | none | `ConnectionValidationTest` (5) |
| `TransportConsentPolicy.kt` | n/a (embedded) | 20 | enum + pure decision | `SecurityPolicy` | `TransportConsentPolicyTest` (5) |
| `CertificateDecisionPolicy.kt` | n/a (embedded) | 33 | 3 pure functions | `ServerCertificate`, `CertificateAnswer`, `VncErrorKind` | `CertificateDecisionPolicyTest` (6) |
| `SessionPresentation.kt` | n/a (embedded) | 27 | 2 pure mappings | `VncErrorKind` | `SessionPresentationTest` (3) |
| **Production total (touched files)** | **2426** | **2473** | — | — | — |

Net production LOC increased slightly because each helper now lives in its
own file with imports and package/visibility lines; the gain is isolation,
direct testability and removal of duplicated rejection logic — not line
count. No line-count target was manufactured.

## Responsibilities moved vs retained

Moved (pure only):
- Endpoint validation (`ConnectionValidation`).
- Security-negotiation error hint enrichment (`ConnectionErrorEnricher`).
- Raw transport-consent decision (`TransportConsentPolicy`); the ViewModel
  still owns the prompt interaction and tunnel flag.
- Certificate rejection construction/messages (`CertificateDecisionPolicy`);
  the ViewModel still owns trust evaluation, repository pin persistence and
  prompt waiting.
- Error titles and clipboard blocked notice text (`SessionPresentation`).

Retained (unchanged):
- `SessionViewModel`: StateFlows, attempt identity (`AtomicLong`), job and
  coroutine scope ownership, tunnel lifecycle, `PasswordBroker`, prompt
  coordination, saved-secret handling, clipboard session policy wiring,
  Android lifecycle (`onCleared`, background grace period), thumbnail
  persistence.
- `SessionScreen`: Compose state, non-saveable prompt-scoped secret input,
  `FLAG_SECURE` ownership, lifecycle observers, clipboard/platform I/O.

## State / resource ownership changes

None. Every `StateFlow`, `SharedFlow`, coroutine scope, job, mutex, tunnel,
broker and native session reference remains on its existing owner. Helpers
are stateless pure functions.

## Behavioral invariants

All strings, error kinds, boolean decisions and validation boundaries are
identical to the pre-refactor code; the new JVM tests assert them directly.
Security defaults, consent requirements, certificate checking, secret
buffers (`takePasswordBuffer`, `cp3S20`/`cp3S21`), `FLAG_SECURE`, SSH
passphrase cap and credential persistence are untouched.

## Deferred refactoring

- CP-6: split `SessionViewModel` into collaborators; split `vnc_jni.c`;
  Room schema export + migration test; roadmap R2 named collaborators
  (`AttemptTracker`, `PromptAnswerStore`, `SshConnectPolicy`,
  `CertificateTrustCoordinator`) where not already satisfied by
  `SessionStateMachine`, `PromptCoordinator`/`PromptBroker`, `SshKeyAuthFlow`
  and core `CertificateTrust`.
- `SessionScreen` composable split is explicitly excluded (DV-07).

## Rollback

Each helper is a standalone file plus a small call-site edit in
`SessionViewModel.kt`/`SessionScreen.kt`; reverting the checkpoint commit
restores the original inline code with no state or data migration.
