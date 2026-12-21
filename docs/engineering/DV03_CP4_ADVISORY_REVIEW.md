# DV-03 Advisory Review and Native Patch Provenance

Review date: 2026-12-21
Next scheduled review: 2027-01-21 (monthly, or within 7 days of a libvncserver security advisory)

## Pinned native dependency

- libvncserver pin and commit hash: `native/versions.cmake` (single source of truth; no floating branch or tag).
- Build verifies the pin via CMake FetchContent/ExternalProject and applies `native/patches/libvncserver/series` in order.

## Patch provenance

| Patch | Purpose | Origin |
|---|---|---|
| `0001_CVE-2026-32853.patch` | Upstream backport for CVE-2026-32853 | libvncserver upstream |
| `0002_CVE-2026-32854.patch` | Upstream backport for CVE-2026-32854 | libvncserver upstream |
| `1001_CMake-4.patch` | Build compatibility with CMake 4 | Project |
| `CVE-2026-44988.patch` | Upstream backport for CVE-2026-44988 | libvncserver upstream |
| `CVE-2026-50538.patch` | Upstream backport for CVE-2026-50538 | libvncserver upstream |
| `2001_client_certificate_and_security_preference.patch` | Client certificate capture and security preference | Project |
| `2002_unencrypted_transport_consent.patch` | Pre-auth `ConfirmUnencryptedAuth` callback for explicit downgrade consent (DV-RISK-020) | Project |

## Scheduled review procedure

1. Check libvncserver releases/advisories since the pinned commit (NVD/GitHub Security Advisories and upstream mailing list).
2. For each new CVE, confirm the pin is unaffected or add a minimal upstream-backport patch numbered `000N_*`, then record it above.
3. Re-run `bash scripts/verify-host.sh --fresh` and update this file with the review date and outcome.
4. Keep patches in `series` order; verify a clean native build applies all patches without fuzz.

## Review outcome (2026-12-21)

- Pin, patch series and provenance verified against `native/versions.cmake` and `native/patches/libvncserver/series`.
- All four CVE backports are present in the series and build cleanly on all three ABIs.
- Patch `2002` path prefix corrected to `src/libvncclient/` and verified by clean native compile.
- No new unpatched advisory is tracked for the pinned revision at this date.
