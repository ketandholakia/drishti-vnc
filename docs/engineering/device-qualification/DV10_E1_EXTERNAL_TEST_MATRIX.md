# DV-10-E1 — External Test Matrix (8 Classes / 14 Tests)

Date: 2026-12-23 (UTC)
Status: **INVENTORY CORRECTED — NOT EXECUTED**

## 1. Count reconciliation

`DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md` originally said "Eight instrumentation
classes (15 tests)" but also said "All 15 blocked tests". The actual Android
test source and the plan's own class table both contain **14 test methods**:

`1 ClipboardIncoming + 1 ClipboardOutgoing + 1 ConnectionFlow + 2 Perf +
1 SecretLeak + 3 Security + 3 SshTunnel + 2 VncSession = 14`.

No application source was changed; the planning/documentation count is
corrected to 8 classes / **14 tests** in this matrix and the exit review.

All classes use the test runner
`com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner`. Every
class is gated by `assumeTrue(...)` when its required `-e` arguments are
missing; a missing argument produces a **skipped** test, not a pass. DV-10-E2
must treat skipped required tests as not qualified and must fail/block the
qualification rather than counting skips as success.

## 2. Class-by-class matrix

| # | Class / method | Tests | Fixture / ports / auth | Instrumentation arguments (`-e`) | Host-side setup / checks | Expected outcome / evidence |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | `ClipboardIncomingInstrumentedTest.serverCutTextUpdatesAndroidClipboard` | 1 | TigerVNC `:78` / `5978`, `SecurityTypes None`, `-SendCutText -AcceptCutText` | `vncHost`, `vncPort` (default `5978`), `clipboardPrefix` | Runner feeds changing text containing `clipboardPrefix` into `xclip -selection clipboard` on `DISPLAY=:78`; test probes Android clipboard API then waits for server cut text | Android clipboard receives text starting with prefix; raw runner output and logcat show clipboard update |
| 2 | `ClipboardOutgoingInstrumentedTest.sendClipboardButtonSendsLatin1CutTextToServer` | 1 | TigerVNC `:78` / `5978`, `SecurityTypes None` | `vncHost`, `vncPort` (default `5978`), `clipboardToken` | Runner generates unique Latin-1-safe token, watches `xclip -o` on `DISPLAY=:78` (`clipboard`/`primary`, `UTF8_STRING`/`STRING`) and records observed content; test sets Android clipboard, clicks `sendClipboardButton`, and also calls `viewModel.sendClipboard(token)` | Token reaches X server clipboard; runner-side observed token file is non-empty and matches token (test itself does not assert host content) |
| 3 | `ConnectionFlowUiTest.addProfileConnectTypeKeysAndDisconnect` | 1 | TigerVNC `:71` / `5971`, `VncAuth` | `vncHost`, `vncPort` (default `5900`; pass `5971`), `vncPassword` | `xev -root -event keyboard` running on `DISPLAY=:71` writing `build/vnc-servers/tigervnc.events`; test creates profile in UI, connects, types `abc1`, disconnects | Session reaches VNC and key events for `a`, `b`, `c`, `1` appear in TigerVNC X key log; UI disconnect succeeds |
| 4 | `PerfInstrumentedTest.tight` | 1 | TigerVNC `:74` / `5974`, `SecurityTypes None`, 1920×1080 busy slideshow | `vncHost`, `vncPort` (default `5900`; pass `5974`) | `feh --fullscreen --slideshow-delay 0.1` cycling six high-frequency 1920×1080 JPEG frames on `:74`; clear logcat before; collect `DrishtiPerf` log after | 30-second Tight window renders >0 frames; `DrishtiPerf` `PERF_START`/`PERF_END`/`PERF_TEST` samples and `scripts/perf-summary.py` summary recorded |
| 5 | `PerfInstrumentedTest.zrle` | 1 | Same as #4 | Same as #4 | Same as #4; separate test window | 30-second ZRLE window renders >0 frames; separate ZRLE perf summary |
| 6 | `SecretLeakInstrumentedTest.passwordNeverAppearsInLogcatDuringConnect` | 1 | TigerVNC `:71` / `5971`, `VncAuth` | `vncHost`, `vncPort` (default `5971`), `vncPassword` | Clear logcat before connect; test scans logcat during connect; runner also checks captured logcat for secret | Password does not appear in app/system/user logcat; only expected adbd harness lines may be filtered by the runner |
| 7 | `SecurityInstrumentedTest.x509FirstUseTrustStoredFingerprintAndTlsVnc` | 1 | TigerVNC `:75`/`5975` X509Vnc cert A; `:76`/`5976` TLSVnc; both VncAuth | `vncHost`, `vncPassword`; optional `vncPort` (`5975`), `vncTlsVncPort` (`5976`) | Fixtures generate two distinct self-signed certs; test drives first-use certificate prompt, stores pin, reconnects without prompt, rejects anonymous TLS verification prompt | First-use fingerprint stored; stored pin reconnects silently; TLSVnc reports `ENCRYPTED_NOT_VERIFIED` and does not invoke certificate verification |
| 8 | `SecurityInstrumentedTest.changedFingerprintBlocksAndExplicitTrustNewUpdatesPin` | 1 | TigerVNC `:75`/`5975` cert A then `:77`/`5977` cert B, X509Vnc, VncAuth | `vncHost`, `vncPassword`; optional `vncPort` (`5975`), `vncChangedCertPort` (`5977`) | Cert A and cert B fixtures running; test rejects changed cert prompt, checks `CERTIFICATE_CHANGED`, then explicitly trusts new cert | Pin remains unchanged after rejection; explicit trust updates pin to new fingerprint; security state `ENCRYPTED_VERIFIED` |
| 9 | `SecurityInstrumentedTest.encryptedOnlyRejectsPlainServerWithActionableHint` | 1 | Plain/legacy VncAuth `:71`/`5971` | `vncHost`, `vncPassword`; optional `vncPlainPort` (`5971`) | Plain server available; test uses `ENCRYPTED_ONLY` policy | Connection rejected with `ENCRYPTION_REQUIRED` or `PROTOCOL` and actionable message mentioning `Prefer on` and `legacy`/`RealVNC` |
| 10 | `SshTunnelInstrumentedTest.passwordTunnelSavesTokensToFingerprintBlocksHostKeyChange` | 1 | OpenSSH `:2222` host key A, `:2223` host key B; VNC target `:71`/`5971` VncAuth; users `dvncpw` (password) / `dvnckey` (key) | `sshHost`, `sshPassword`, `sshKeyPassphrase`; optional `sshPort` (`2222`), `sshChangedPort` (`2223`), `sshUserPassword` (`dvncpw`), `sshUserKey` (`dvnckey`), `vncHostTunnel` (`127.0.0.1`), `vncPort` (`5971`), `vncPassword` | Both sshd configs running with distinct host keys on loopback; VNC fixture on `5971`; test saves SSH password + host key, reconnects silently, then connects to changed host key on `2223` | Password tunnel connects and saves encrypted tokens; `SHA256:` host-key fingerprint recorded; reconnect has no SSH password prompt; changed host key blocks with `SSH_HOST_KEY_CHANGED` and unchanged stored fingerprint |
| 11 | `SshTunnelInstrumentedTest.ed25519KeyWithPassphraseIsStoredEncryptedAndOpensTunnel` | 1 | OpenSSH `:2222`; VNC target `:71`/`5971`; key user `dvnckey` | Required same as #10 plus `sshKeyPath` (default `/data/local/tmp/dvnc_ed25519`); passphrase required | Encrypted Ed25519 client key generated by fixture script and pushed to device path; test reads key text, checks no plaintext key under app files, stores encrypted key/passphrase, opens tunnel | Key contains private key text, is stored encrypted (no `OPENSSH PRIVATE KEY` under app files), passphrase stored/saved, tunnel reaches VNC and records host key |
| 12 | `SshTunnelInstrumentedTest.wrongSshPasswordAndRefusedForwardHaveDistinctErrors` | 1 | OpenSSH `:2222`; VNC target `5971`; SSH host must have port `5999` closed | Same required args as #10; optional ports/users as #10 | Ensure `5999` is closed on WSL host; test first uses wrong SSH password, then a profile with VNC port `5999` so SSH forward is refused | Wrong password yields `SSH_AUTH_FAILED` without VNC start; refused forward yields distinct `SSH_FORWARD_REFUSED` error mentioning `5999` |
| 13 | `VncSessionInstrumentedTest.connectReceivesFirstFrameClicksAndDisconnects` | 1 | TigerVNC `:71`/`5971`, `VncAuth` | `vncHost`, `vncPort` (default `5900`; pass `5971`), `vncPassword` | VNC fixture on `5971`; test connects, waits for first frame, sends mouse clicks, disconnects | First frame arrives, clicks handled, session disconnects cleanly |
| 14 | `VncSessionInstrumentedTest.twentyReconnectsDoNotLeakThreadsOrNativeMemory` | 1 | TigerVNC `:71`/`5971`, `VncAuth` | Same as #13 | VNC fixture on `5971`; test performs 20 connect/disconnect cycles and checks thread/native memory bounds | 20 reconnect cycles complete without leak/assertion failure |

Optional auth variants: the CI runner also repeats `VncSessionInstrumentedTest`
against `x11vnc` `:72`/`5972` (VncAuth) and TigerVNC `:73`/`5973`
(`SecurityTypes None`). These are repeated executions of the same two test
methods, not additional unique tests in the 14-method inventory; they may be
run in E2 if desired for auth coverage, using the same arguments with the
corresponding host/port.

## 3. Runner gaps to close in DV-10-E2

1. `scripts/qualify-instrumentation.py` currently supports only
   self-contained classes (plus a special case for `LocalNetworkPermissionUiTest`)
   and provides no `-e` argument support for the eight external classes. It
   also reports success when all required tests are skipped, because skipped is
   not treated as a qualification failure. E2 must add external argument
   support and explicit expected-executed-count checks so skipped required
   tests fail or block.
2. `scripts/run-emulator-tests.sh` contains the CI reference orchestration
   (clipboard `xclip` feed/watcher, key log verification, SSH key push,
   perf logcat summary) but assumes Linux `adb` on `PATH` and
   `HOST=10.0.2.2`, and uses broad emulator-shutdown `pkill` patterns. It must
   not be run unmodified in the local WSL2 + Windows `adb.exe` topology.
3. E2 must use `ADB_BIN` + explicit `ANDROID_SERIAL` through
   `scripts/lib/adb.sh`, target `127.0.0.1` with guarded `adb reverse`
   mappings validated per `DV10_E1_NETWORK_TOPOLOGY.md`, and clean up fixture
   processes, reverse mappings, temporary X clipboard watchers, pushed client
   key (subject to the non-destructive guard), and state directories.
4. Evidence must record per-test status, raw runner output, process exit
   code, expected/recorded test counts, skipped count, fixture server logs,
   key-log check, clipboard host observation, perf summary, and teardown
   verification. Any skipped, incomplete, crashed, failed, or blocked test
   is non-passing evidence.

## 4. Proposed execution grouping (after approval)

Suggested fresh `--out-dir` groups to limit cross-test state and device
fixture lifetime:

- `clipboard` — #1, #2 (`5978`, `:78`; xclip feed/watcher)
- `ui-secret` — #3, #6 (`5971`, `:71`; xev key log, logcat secret check)
- `tls` — #7, #8, #9 (`5975`, `5977`, `5976`, `5971`, `:75`–`:77`, `:71`)
- `ssh` — #10, #11, #12 (`2222`, `2223`, `5971`, `:71`; push key; `5999` closed)
- `session` — #13, #14 (`5971`, `:71`; optional repeats on `5972`/`5973`)
- `perf` — #4, #5 (`5974`, `:74`; 30 s each, capture `DrishtiPerf` log)

Each group must use fresh evidence output, and E2 must verify the total
executed required methods equals 14 with zero failures, errors, and skips.
