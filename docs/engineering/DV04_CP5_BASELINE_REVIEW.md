# DV-04 CP-5 — Baseline Review

Date: 2026-12-21 · Repository: `/home/ketan/src/drishti-vnc` · Branch: `main`

## Git baseline

| Check | Result |
|---|---|
| `git rev-parse --show-toplevel` | `/home/ketan/src/drishti-vnc` |
| `git rev-parse HEAD` | `7a383e46e6fa63cebb7db7cc82964df0c2310959` (expected, unchanged) |
| `git log -5 --oneline` | `7a383e4`, `6e5b455`, `6d99b08`, `52171a6`, `f385def` |
| `git status --short` | clean |
| `git diff --check` | exit 0 |

## A1 — APK size increase (CP-3 → CP-4)

Detailed attribution in `DV04_CP5_APK_SIZE_ANALYSIS.md`.

- Premise correction: 49,255,376 B was the **DV-02** APK; CP-3 recorded
  49,262,178 B.
- CP-3 rebuilt in an isolated worktree at `6e5b455`: 49,073,085 B
  (48,865,567 B content + 106,472 B padding).
- CP-4 (`7a383e4`): 59,592,918 B (48,917,361 B content + 10,563,382 B
  padding).
- Real content growth: **+51,794 B** — `libvncclient.so` +33,756 B across
  three ABIs (consent hook) and DEX +18,038 B (clipboard policy). All
  legitimate security functionality.
- The ~10.46 MB delta is stale ZIP alignment padding from incremental
  repackaging (7.9 MB + 2.3 MB holes); a clean assemble removes it.

## A2 — CP-4 test coverage reconciliation

Baseline CP-4 test count: 195 (CP-3 182 + 13 new JVM tests):

| CP-4 acceptance behavior | Automated JVM coverage | Device/manual |
|---|---|---|
| Transport fallback confirmation | `TransportConsentPolicyTest` (new CP-5, 5 cases: tunnel ALLOW, ALLOW_UNENCRYPTED, ENCRYPTED_ONLY DENY, PREFER PROMPT) + `ConnectionErrorEnricherTest.transportConsentDeniedAppendsGuidance` | Prompt display/confirm/cancel: `ConnectionFlowUiTest` + manual |
| Certificate identity | `SecurityTest.cp4T01` (validity before trust/pins), `cp4T02` (hostname edge cases), `hostnameMatchingHandlesSanWildcardAndIp`, `trustPolicyPinsSystemCaAndDetectsChanges`; `CertificateDecisionPolicyTest` (new CP-5, 6 cases for rejection kinds/messages) | Certificate dialog flows: manual |
| Clipboard consent / policy | `ClipboardPolicyTest.cp4C01–C03` (3), `ClipboardSessionPolicyTest.cp4S01–S08` (8) | Android clipboard I/O: `ClipboardIncomingInstrumentedTest`, `ClipboardOutgoingInstrumentedTest` |
| Session isolation | `cp4S03_staleAttemptCannotChangeOrUsePolicy`, `cp4S08_newSessionReplacesPreviousAttemptState`, existing `PromptIdentityTest` | — |
| Consent cancellation | `TransportConsentPolicyTest.encryptedOnlyPolicyDeniesWithoutPrompt` (policy-level); ViewModel prompt-cancel maps PROMPT answer false via `untrustedCertificateRejection`-style default path | Manual: cancel unencrypted-consent prompt → connection aborts with `TRANSPORT_CONSENT_DENIED` |
| Stale callbacks | `cp4S03`, `cp4S08`, `SessionEventsTest`, `PromptIdentityTest` | Pending device |
| Security policy preservation | `TransportConsentPolicyTest`, existing `SecurityTest`, `SessionContractsTest` | — |
| Prompt timeout / SSH 3-attempt cap / cp3S20-S21 secret hygiene | Existing `PromptCoordinatorTest`/`PromptIdentityTest`, `SshPassphrasePolicyTest`, `SecretHygieneTest` | Pending device |

Identified coverage gap before refactoring: transport-consent decision
matrix, certificate rejection message/kind policy, endpoint validation,
error-hint enrichment and screen presentation text were embedded in large
files and untested directly. CP-5 adds direct characterization/unit tests
for all of them.

## A3 — Baseline verification (`bash scripts/verify-host.sh --fresh`)

Supported options: `--fresh` (forces test re-execution with `--rerun-tasks`).

Baseline run on clean HEAD `7a383e4`, exit 0, `VERIFY-HOST: PASS`:

| Module | Tests | Failures/errors/skipped |
|---|---:|---:|
| vnc-core | 59 | 0 |
| session | 87 | 0 |
| data | 22 | 0 |
| app | 27 | 0 |
| **Total** | **195** | **0** |

- Android lint: 0 errors, 9 warnings, 2 hints.
- Debug APK: 59,592,918 B (padded; see A1); instrumentation APK: 1,409,428 B
  (signature and 16 KB alignment verified by the script).
- No pre-existing failing tests.

## CP-5 scope confirmation

Repository-defined scope (`docs/engineering/DV00_DEVELOPMENT_ROADMAP.md`,
`docs/engineering/prompts/DV04_IMPLEMENTATION_PROMPT.md`):

- CP-5: **pure helper extraction and JVM tests** from `SessionViewModel` /
  `SessionScreen`; risks DV-RISK-007, DV-RISK-011.
- CP-6 (not started): `SessionViewModel` collaborator split, `vnc_jni.c`
  split, Room schema export and migration test.
