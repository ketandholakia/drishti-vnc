# DV-10-E1 — Environment Inventory

Date: 2026-12-23 (UTC)
Status: **PREPARATION COMPLETE — EXTERNAL QUALIFICATION NOT EXECUTED**
Baseline commit: `c5ad5eeb859521c1ca61dcb25779d1871fb4074b` (`main`, prior DV-07 CP-17C final state; not pushed)
Stage scope: read-only inspection and repository-only preparation. No packages
were installed, no OS accounts were created, no fixture servers were started,
no firewall/network configuration was changed, and no credentials were written
to disk or Git.

## 1. Repository and working tree

- Branch/HEAD: `main` at `c5ad5eeb859521c1ca61dcb25779d1871fb4074b`.
- Pre-existing untracked noise before E1 work: three
  `docs/design/dv07-cp10/*:Zone.Identifier` files and `scripts/__pycache__/`.
- E1 changes are uncommitted and unpushed: new preflight/scripts tests/docs,
  plus the loopback-binding fix in `scripts/start-ssh-servers.sh` recorded in
  `DV10_E1_EXIT_REVIEW.md`.
- No Android application source, resources, tests, or build files were
  changed in this stage.
- Prior CP-17C evidence remains historical context only; CP-17D was not
  started.

## 2. Host, virtualisation, and resources

| Item | Observed value |
| --- | --- |
| Linux distribution | Ubuntu 24.04.5 LTS (Noble) |
| WSL kernel | `6.18.58.1-microsoft-standard-WSL2` |
| WSL version | 3.0.5.0 |
| Windows build | 10.0.26200.6584 |
| systemd | running (`systemd 255`), `/etc/wsl.conf` `systemd=true` |
| WSLg | present (`/mnt/wslg`, WSLg 1.0.79), `DISPLAY=:0`, `WAYLAND_DISPLAY=wayland-0`, `XDG_RUNTIME_DIR=/run/user/1000` |
| WSL distro | `DevWSL` |
| CPUs | 6 |
| Memory | 8,329,994,240 bytes total (~7.8 GiB), ~4.19 GB available at preflight time |
| Swap | 4,294,967,296 bytes (4 GiB), essentially unused |
| Repository filesystem free | ~1,000,509,972,480 bytes (~932 GiB) at inventory; preflight reported 977,060,296 KiB available |
| Windows `C:` free | ~245 GiB observed during inventory |
| Open-file limit | `ulimit -n` = 1,048,576 |

### WSL configuration (observed, not modified)

`/mnt/c/Users/ketan/.wslconfig`:

```ini
[wsl2]
memory=8GB
processors=6
swap=4GB
localhostForwarding=true
dnsTunneling=true
autoProxy=true

[experimental]
autoMemoryReclaim=gradual
sparseVhd=true
```

`/etc/wsl.conf`:

```ini
[boot]
systemd=true

[user]
default=ketan

[automount]
enabled=true
options="metadata,umask=22,fmask=11"

[interop]
enabled=true
appendWindowsPath=true
```

Networking mode is therefore WSL2 NAT (no `networkingMode=mirrored`).
`localhostForwarding=true` does not by itself prove per-port forwarding works
for every listener; validation is required in DV-10-E2 (see
`DV10_E1_NETWORK_TOPOLOGY.md`).

## 3. Installed and missing fixture dependencies

### Installed packages (read-only `dpkg-query`)

| Package | Status | Installed version | Candidate observed |
| --- | --- | --- | --- |
| `x11-utils` | install ok installed | `7.7+6build2` | `7.7+6build2` |
| `openssl` | install ok installed | `3.0.13-0ubuntu3.18` | `3.0.13-0ubuntu3.18` |
| `openssh-client` | install ok installed | `1:9.6p1-3ubuntu13.20` | `1:9.6p1-3ubuntu13.20` |

### Missing packages (read-only `dpkg-query` / `apt-cache policy`)

| Package | Status | Candidate observed |
| --- | --- | --- |
| `tigervnc-standalone-server` | not installed | `1.13.1+dfsg-2build2` |
| `tigervnc-tools` | not installed | `1.13.1+dfsg-2build2` |
| `x11vnc` | not installed | `0.9.16-10` |
| `xvfb` | not installed | `2:21.1.12-1ubuntu1.9` |
| `imagemagick` | not installed | `8:6.9.12.98+dfsg1-5.2build2` |
| `feh` | not installed | `3.10.1-1ubuntu0.1` |
| `xclip` | not installed | `0.13-3` |
| `openssh-server` | not installed (`unknown ok not-installed`) | `1:9.6p1-3ubuntu13.20` |

Candidates are from the local apt index at inspection time; `apt-get update`
or explicit operator selection could change them. No install command was run.

### Commands observed

Present: `xwininfo`, `xev`, `openssl`, `ssh`, `ssh-keygen`, `ss`,
`useradd`, `chpasswd`, `sudo`, `xdpyinfo`, `python3`, `id`, `df`, `awk`.

Missing fixture commands: `Xtigervnc`, `tigervncpasswd`, `x11vnc`, `Xvfb`,
`convert`/`magick`, `feh`, `xclip`, `sshd` (`/usr/sbin/sshd` absent).
`tigervncpasswd` is supplied by `tigervnc-tools`; `Xtigervnc` by
`tigervnc-standalone-server`; `xev`/`xwininfo` by `x11-utils`.

## 4. Accounts, privileges, and fixture state

- Current user: `ketan` (`uid=1000`), member of `sudo`.
- Non-interactive sudo check (`sudo -n true`) fails: sudo requires an
  interactive password/operator approval.
- Fixture accounts `dvncpw` and `dvnckey` do not exist.
- `/run/sshd` does not exist.
- No fixture state directories exist: `build/vnc-servers` and
  `build/ssh-servers` are absent.
- No Xvfb/x11vnc/TigerVNC/sshd fixture processes were found.
- Displays `:71`–`:78` and their `/tmp/.X11-unix`/lock files are free.

## 5. Ports and ADB/emulator state

### WSL2 listening sockets (observed via `ss -ltn`)

- `10.255.255.254:53` (WSL DNS/proxy)
- `127.0.0.53%lo:53`, `127.0.0.54:53`
- `127.0.0.1:5037` (Linux `adb` server, pid owned by `ketan`)
- `127.0.0.1:49374`, `127.0.0.1:46175` (`opencode.exe`)
- `127.0.0.1` / `[::ffff:127.0.0.1]` Java on `17048`, `37215`, `44999`

None of fixture ports `5971`–`5978`, `2222`, `2223` are occupied on WSL2.
Windows `netstat.exe` showed `127.0.0.1:5037`, `127.0.0.1:5554`,
`127.0.0.1:5555`, `[::1]:5554`, `[::1]:5555` and no fixture ports.

### ADB and Android target

| Item | Observed value |
| --- | --- |
| Windows ADB | `/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe` |
| Windows ADB version | `Android Debug Bridge version 1.0.41`, `Version 37.0.3-16887417` |
| Target serial | `emulator-5554` — `device` / online |
| Target model | `sdk_gphone64_x86_64` |
| Target API / Android | API 37 / Android 17, `x86_64` |
| Emulator identity | `ro.kernel.qemu=1`, `sys.boot_completed=1` |
| Installed app/test packages | `com.vittix.drishtivnc`, `com.vittix.drishtivnc.test` (versionName `0.1.0`, versionCode `1`) |
| Existing reverse mappings | none (`adb reverse --list` empty) |
| Linux ADB | 37.0.3; separate server, sees no devices |
| Debug APK sha256 | `ca4051b3ae080e5f3900977d97f3c4fdd9100b6bf3a10d229cfaa107301926ba` |
| Test APK sha256 | `3461c47833a0721e9a9f02c11eeb275fc3f533f2f019aec4795ade1b38167018` |

The Linux `adb` server and Windows `adb.exe` server are independent. The
Windows binary is the one attached to `emulator-5554`; any E2 device action
must use an explicit `ADB_BIN` and `ANDROID_SERIAL` through
`scripts/lib/adb.sh` guards.

## 6. Fixture scripts reviewed

Reviewed without execution:

- `scripts/start-vnc-servers.sh`
- `scripts/start-ssh-servers.sh`
- `scripts/lib/adb.sh`
- `scripts/qualify-instrumentation.py`
- `scripts/run-emulator-tests.sh`
- `scripts/verify-device.sh`, `scripts/qualify-emulator.sh`
- `.github/workflows/native.yml` (CI reference wiring only; not modified)

Detailed isolation findings and required E2 remediation are in
`DV10_E1_FIXTURE_ISOLATION_REVIEW.md`.

## 7. Preflight result summary

The real preflight was run with the Windows ADB path and explicit serial:

```bash
ADB_BIN="/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe" \
ANDROID_SERIAL=emulator-5554 \
bash scripts/preflight-external-vnc.sh
```

Result: `checks: pass=44 blocked=20 fail=0`, exit code **2 (BLOCKED)**.
The 20 BLOCKED checks are the eight missing packages, eight missing fixture
commands, three unset throwaway credential variables, and unavailable
non-interactive sudo. No check failed. See `DV10_E1_EXIT_REVIEW.md` for full
verification records.
