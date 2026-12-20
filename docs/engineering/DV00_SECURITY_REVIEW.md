# DV-00 Security Review (Task G)

Static review at `3b35f952`; no dynamic/penetration test was executed (**BLOCKED** for runtime verification).
Scope: credentials, transport security, certificate trust, SSH, clipboard, screen privacy, logging, input validation, IPC/backup.

## 1. Security model summary

- **Transport options:** plain VNC (`None`/`VncAuth`), VeNCrypt TLS (`X509None`, `X509Vnc`, patch-enabled client-certificate/security-preference flows, ARD type 30), optional SSH tunnel via sshj with loopback forwarding.
- **Policy per profile (`SecurityPolicy`, `Security.kt:10-25`):** Allow (0), Prefer encrypted (1, **default** — `ConnectionProfile.kt:53`), Encrypted only (2). `nativeValue` is passed to `LibVNCClient` via `create(...)`.
- **User-visible indicator:** `VncSecurityState` (`Security.kt:32-41`) — "Not encrypted", "Encrypted, server not verified", "Encrypted and verified"; shown as a badge in `SessionScreen` (ARD badge when `ardSession`).
- **Certificate trust (`CertificateTrust.evaluate`, `Security.kt:109-123`):**
  1. Stored SHA-256 pin present → equal = `VerifiedPinned`; different = `Changed` (never silent).
  2. No pin → Android system trust store chain validation **and** custom hostname match → `VerifiedSystemCa` (silent).
  3. Otherwise → `FirstUse(certificate)` → user prompt with subject/issuer/validity/SHA-256 fingerprint.
- **Hostname matching (`Security.kt:145-215`):** SAN dNSName/IPAddress preferred, RFC 6125 CN fallback only when no SANs, single-label wildcard `*.example.com`, IP literal normalization via `InetAddress` (IPv6 heuristics by `:`). Stored pins always win regardless of hostname.

## 2. Credential management

| Aspect | Implementation | Assessment |
|---|---|---|
| Tink configuration | `tink-android 1.24.0`; `AeadConfig.register()`; `AndroidKeysetManager` with Android Keystore master key; AES-256-GCM AEAD (`TinkSecretCipher` in `data/.../Secrets.kt`) | Solid; exceptions wrapped in `SecretCipherException` ("Encrypted secret storage is unavailable"/"Could not encrypt/decrypt secret") |
| Android Keystore integration | Keyset wrapped by a hardware-backed (where available) Keystore key; no key material in app storage | Good |
| Encrypted DataStore | Preferences DataStore holds Base64 ciphertext only; associated data = secret key name | Good |
| Secret references in Room | `ConnectionProfile` fields `vncPasswordRef`, `sshPasswordRef`, `sshKeyRef`, `sshKeyPassphraseRef` (opaque names) — values never in Room | Good |
| Credential deletion | `ProfileRepository.delete` removes referenced secrets and thumbnail; failed auth removes saved VNC password; toggling "save" off removes refs (`SessionViewModel.kt:388-390,651-...`) | Good (static) |
| Credential replacement | `SecretsRepository.put/remove` under distinct keys; old key removed when replaced in profile editor | Good (static) |
| Biometric gate | `requireBiometric` per profile; `BiometricPrompt` (BIOMETRIC_WEAK or device credential) in session flow before secrets are read; cancellation closes session with message | Implemented (static) |
| Error message redaction | `copy_sanitized` strips control chars in native error buffers; `enrichError` adds fixed hints; no password echo observed in error strings | Good; `SecretLeakInstrumentedTest` exists to scan logs/files (not run) |
| Memory hygiene | `submitPassword` creates a Kotlin `String` and does not zero the `CharArray` after `broker.supply`; SSH private key kept in a `String` in Compose state; profile secrets are Kotlin `String`s by API design | **DV-RISK-016** (P3) |

## 3. TLS / certificate validation policy

- System trust requires `X509TrustManager.checkServerTrusted(chain, authType)` with no explicit validity-date check on the pinned path. A pinned (or accepted-at-first-use) certificate that has expired would still be accepted while the pin matches. That matches common pinning semantics but should be a conscious decision (note, P3).
- First-use prompt blocks the native handshake thread (≤120 s); reject path fails the connection with `CERTIFICATE_REJECTED` and the rejection message.
- Changed pin: prompt shows old vs presented SHA-256 fingerprints (`SessionViewModel.kt:585-600`); accepting replaces the pin.
- Host/port change in the profile editor **clears** `certFingerprint` silently (`ProfileEditorScreen.kt` save logic) — new host gets TOFU prompt again, no stale pin. Reasonable; user is not warned the previous trust is discarded.
- `VncConfig.tlsHost` defaults to the original VNC host even when connecting through an SSH tunnel (`VncSession.kt:34`) — correct for certificate identity.
- Policy "Prefer encrypted" permits a plain fallback when the server offers no TLS; the user only sees the badge → **DV-RISK-020** (P2). Recommend a confirmation prompt or making `ENCRYPTED_ONLY` the default for new profiles.
- Custom matcher edge cases (IDN `xn--` forms, uppercase, trailing dots handled; IP-in-CN fallback; partial wildcards rejected) are only partly covered by 5 unit tests → **DV-RISK-021** (P3).

## 4. Certificate fingerprint presentation & trust persistence

- `ServerCertificate.parse(leafDer, chainDer)` builds subject, issuer, notBefore/notAfter and `sha256Fingerprint` formatted as colon-separated uppercase hex (`Security.kt:81-84`).
- Stored per profile as `certFingerprint`; presented in `Prompt` and profile editor; trust persists in Room (non-secret).
- Fingerprint comparison is case-insensitive; malformed stored value simply fails to match → changed prompt (safe).

## 5. Screen privacy, clipboard and app-level hygiene

| Item | Observation | Risk |
|---|---|---|
| Screen capture / recents | No `FLAG_SECURE` anywhere; task snapshot captures session UI; screenshots allowed | **DV-RISK-004** (P2) |
| Server→phone clipboard | Set as primary clip via `ClipboardManager` while in foreground (`LaunchedEffect(profile.clipboardEnabled)` + event collector) | Normal for VNC clients |
| Phone→server clipboard | `pushClipboardFromPhone` on first Running frame and `ON_RESUME`; sends plain-text clip through `ClipboardText.toLatin1` (non-Latin-1 → `?`) — no user confirmation per transfer; default `clipboardEnabled = false` | **DV-RISK-003** (P2) |
| Prompt secret persistence | `PasswordPrompt` / `SecretPrompt` variables created with `rememberSaveable` (`SessionScreen.kt:879,926`) → written into saved instance state and preserved across rotation/process recreation; also `imeText` etc. | **DV-RISK-002** (P1) |
| Backup | `allowBackup="false"`; `backup_rules.xml` + `data_extraction_rules.xml` exclude DataStore/databases/files | Good |
| Exported components | Only `MainActivity` (launcher intent filter) is exported; no providers/services/receivers declared | Good |
| Permissions | `INTERNET`, `ACCESS_NETWORK_STATE`? (see manifest), `ACCESS_LOCAL_NETWORK` for API 37+ handled with rationale and Open settings flow | Good |
| Logging | Main source logs only `DrishtiPerf` timing (`RemoteSurfaceView.kt:365,371`); native logs error text via `LOGE` with sanitized buffer; no secret logging found | Good (static); `SecretLeakInstrumentedTest` unrun |
| Cleartext network | Raw TCP sockets to VNC/SSH (not HTTP); no `usesCleartextTraffic` reliance | N/A |
| SQL | Room with parameter binding; no raw string SQL found | Good |

## 6. SSH tunnel security

- sshj `0.50.0`; private keys Ed25519/ECDSA/RSA with optional passphrase; BouncyCastle `bcprov-jdk18on 1.87` for older APIs.
- Host-key verification: TOFU — first connect records fingerprint (`sshHostKeyFingerprint`), mismatch raises `SSH_HOST_KEY_CHANGED` and refuses (`SshTunnel.kt:118-142`). Blank `sshHost` reuses the VNC host (`SessionViewModel.kt:291`).
- Loopback-only `ServerSocket` on an ephemeral port; local clients forward to the VNC host/port as seen by the SSH server.
- Errors are mapped to distinct kinds (`SSH_AUTH_FAILED`, `SSH_HOST_KEY_CHANGED`, `SSH_FORWARD_REFUSED`, `SSH_CONNECTION_FAILED`) so they never masquerade as VNC errors.
- Passphrase retry loop is unbounded (`session/.../SessionViewModel.kt:270-290`) → **DV-RISK-022** (P3).
- Tunnel close is deferred into `cleanupScope` after release → brief socket lifetime after UI close (folded into DV-RISK-017).

## 7. Input validation

- Profile validation (`ProfileRepository.validate`) checks host non-blank, port range, SSH fields consistency, key-file size limit (`readLimited`, "The selected key file is too large").
- Native: host/port strings copied with bounds checks; `copy_sanitized` truncates error text; framebuffer arithmetic checked for overflow (no upper bound → DV-RISK-005).
- Clipboard `toLatin1` truncates non-Latin-1 code points to `'?'` (data-loss, not security).

## 8. Security findings

| ID | Severity | Finding | Evidence class |
|---|---|---|---|
| DV-RISK-002 | P1 | Prompt secrets stored in saveable state (rotation / saved instance state) | CONFIRMED |
| DV-RISK-003 | P2 | Clipboard auto-push to remote without per-transfer consent when sync is enabled | CONFIRMED |
| DV-RISK-004 | P2 | No `FLAG_SECURE` | CONFIRMED |
| DV-RISK-020 | P2 | Default policy silently falls back to plain VNC | CONFIRMED |
| DV-RISK-016 | P3 | Secret strings/chars not zeroed; SSH key text in memory | CONFIRMED |
| DV-RISK-021 | P3 | Trust/hostname matcher edge cases lack dedicated tests | CONFIRMED (gap) |
| DV-RISK-022 | P3 | Unbounded SSH passphrase prompt loop | CONFIRMED |
| DV-RISK-005 | P2 | Unbounded server framebuffer size → memory pressure (availability) | CONFIRMED |

**Positive controls confirmed:** AES-256-GCM with Keystore-wrapped keys, encrypted DataStore + Room refs, backup disabled, only one exported component, no secret logging, certificate pinning with change detection, hostname matching, TOFU SSH host keys, distinct SSH error classification.

## 9. Verification status

- **Static:** all items above.
- **Runtime:** camera/clipboard/Keystore/biometric/TLS flows **UNVERIFIED** (tests exist as instrumented tests; not run in DV-00).
