# DV-05 CP-7 — APK Verification

Date: 2026-12-21 · Final tree, `bash scripts/verify-host.sh --fresh`, exit 0.

| Artifact | Size (bytes) | SHA-256 | Signature | 16 KB ELF alignment | ZIP alignment (`zipalign -c -P 16 -v 4`) |
|---|---|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 59,721,974 | `77d47bca4a2599f224a58d9c606f1eb9b0382d220c7d60542b04c1aef05d073d` | verified | OK | OK (exit 0) |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,433,822 | `acc47651970d6dbaa6c4735c759cf2c0c0873c0d9be34457bf5416c7bcb20ed8` | verified | OK | OK (exit 0) |

`scripts/verify-host.sh` covers APK checksums, signature verification and 16 KB ELF segment
alignment; ZIP alignment was checked separately with Android build-tools 36.0.0
`zipalign -c -P 16 -v 4` on both APKs.

## Reconciliation with independent verification

The operator's independent run on the pre-fix tree recorded debug APK sha256
`446e43b04c1943b64a2de965f7f37b040c888a503b28bb4e0c37f61d5fce56d7` (same size,
59,721,974 bytes). The final tree differs in production Kotlin (`VncSession`,
`SessionArchiver`, `SessionViewModel`) due to the deferred-encoding correction, so the
debug APK hash changed; the instrumentation APK hash is unchanged because no
instrumented source changed.

Device installation and instrumentation execution remain pending (no Android target
attached).
