#!/usr/bin/env bash
# Non-mutating preflight for DV-10-E1 external VNC/SSH qualification.
#
# Inspects the repository fixture configuration, host dependencies, loopback
# ports/displays, local resources, fixture state/accounts, credentials
# presence (never their values), and guarded ADB/device availability.
#
# It never installs packages, starts/stops servers, creates/removes accounts,
# changes firewall/network configuration, writes files, or runs destructive
# device commands. Nothing is changed on the host or target.
#
# Environment:
#   ADB_BIN, ANDROID_SERIAL   explicit ADB executable and target serial
#   VNC_PASSWORD, SSH_PASSWORD, SSH_KEY_PASSPHRASE
#                             throwaway credentials; values are never printed
#
# Exit codes: 0 PASS, 1 FAIL, 2 BLOCKED (matching scripts/verify-device.sh).
set -uo pipefail

ROOT="${DRISHTI_PREFLIGHT_ROOT:-$(cd "$(dirname "$0")/.." && pwd)}"
if ! ROOT=$(cd "$ROOT" 2>/dev/null && pwd); then
  printf 'FAIL    config       repository root not found\n\nPREFLIGHT: FAIL (exit 1)\n'
  exit 1
fi

# Shared pipefail-safe helpers (used to probe x11vnc help output).
if [ -r "$ROOT/scripts/lib/fixture-common.sh" ]; then
  # shellcheck source=scripts/lib/fixture-common.sh
  . "$ROOT/scripts/lib/fixture-common.sh"
else
  fixture_command_output_contains() { return 1; }
  fixture_system_sshd_conflicts() { echo "scripts/lib/fixture-common.sh missing"; }
fi

PASS_COUNT=0
BLOCKED_COUNT=0
FAIL_COUNT=0

pass() {
  PASS_COUNT=$((PASS_COUNT + 1))
  printf '%-7s %-12s %s\n' PASS "$1" "$2"
}
blocked() {
  BLOCKED_COUNT=$((BLOCKED_COUNT + 1))
  printf '%-7s %-12s %s\n' BLOCKED "$1" "$2"
}
fail() {
  FAIL_COUNT=$((FAIL_COUNT + 1))
  printf '%-7s %-12s %s\n' FAIL "$1" "$2"
}

REQUIRED_PORTS=(5971 5972 5973 5974 5975 5976 5977 5978 2222 2223)
FIXTURE_PACKAGES=(
  tigervnc-standalone-server
  tigervnc-tools
  x11vnc
  xvfb
  x11-utils
  imagemagick
  feh
  openssl
  xclip
  openssh-server
  openssh-client
)

# --------------------------------------------------------------- configuration

check_repository_config() {
  local script
  local scripts=(
    "$ROOT/scripts/start-vnc-servers.sh"
    "$ROOT/scripts/stop-vnc-servers.sh"
    "$ROOT/scripts/start-ssh-servers.sh"
    "$ROOT/scripts/stop-ssh-servers.sh"
    "$ROOT/scripts/lib/adb.sh"
    "$ROOT/scripts/lib/fixture-common.sh"
    "$ROOT/scripts/lib/ssh-askpass.sh"
    "$ROOT/scripts/lib/ssh-keygen-encrypted.sh"
    "$ROOT/scripts/qualify-instrumentation.py"
    "$ROOT/scripts/run-external-qualification.sh"
    "$ROOT/scripts/verify-teardown-external.sh"
    "$ROOT/scripts/secret-tools.py"
  )
  for script in "${scripts[@]}"; do
    if [ -f "$script" ] && [ -r "$script" ]; then
      pass config "found $script"
    else
      fail config "missing or unreadable fixture/tooling file: $script"
    fi
  done

  local bash_script
  for bash_script in \
    "$ROOT/scripts/start-vnc-servers.sh" \
    "$ROOT/scripts/stop-vnc-servers.sh" \
    "$ROOT/scripts/start-ssh-servers.sh" \
    "$ROOT/scripts/stop-ssh-servers.sh" \
    "$ROOT/scripts/lib/adb.sh" \
    "$ROOT/scripts/lib/fixture-common.sh" \
    "$ROOT/scripts/lib/ssh-askpass.sh" \
    "$ROOT/scripts/lib/ssh-keygen-encrypted.sh" \
    "$ROOT/scripts/run-external-qualification.sh" \
    "$ROOT/scripts/verify-teardown-external.sh"; do
    if [ -f "$bash_script" ]; then
      if bash -n "$bash_script" 2>/dev/null; then
        pass config "$(basename "$bash_script") syntax OK"
      else
        fail config "$(basename "$bash_script") has a Bash syntax error"
      fi
    fi
  done

  local vnc_start="$ROOT/scripts/start-vnc-servers.sh"
  local ssh_start="$ROOT/scripts/start-ssh-servers.sh"
  if [ -f "$vnc_start" ]; then
    local vnc_cmd_lines
    vnc_cmd_lines=$(grep -E '^[[:space:]]*Xtigervnc[[:space:]]' "$vnc_start" || true)
    if [ -z "$vnc_cmd_lines" ]; then
      fail config "start-vnc-servers.sh has no Xtigervnc fixture commands"
    elif grep -vF -- '-localhost' <<< "$vnc_cmd_lines" >/dev/null; then
      fail config "TigerVNC fixture line without -localhost in start-vnc-servers.sh"
    elif grep -vF -- '-interface 127.0.0.1' <<< "$vnc_cmd_lines" >/dev/null; then
      fail config "TigerVNC fixture line without explicit -interface 127.0.0.1 in start-vnc-servers.sh"
    else
      pass config "TigerVNC fixture commands request -localhost and -interface 127.0.0.1"
    fi
    local x11_cmd_lines
    x11_cmd_lines=$(grep -E '^[[:space:]]*x11vnc[[:space:]]' "$vnc_start" || true)
    if [ -z "$x11_cmd_lines" ]; then
      fail config "start-vnc-servers.sh has no x11vnc fixture command"
    elif grep -vF -- '-localhost' <<< "$x11_cmd_lines" >/dev/null; then
      fail config "x11vnc fixture line without -localhost in start-vnc-servers.sh"
    elif grep -vF -- '-listen 127.0.0.1' <<< "$x11_cmd_lines" >/dev/null; then
      fail config "x11vnc fixture line without explicit -listen 127.0.0.1 in start-vnc-servers.sh"
    else
      pass config "x11vnc fixture command requests -localhost and -listen 127.0.0.1"
    fi
    if grep -E '(-listen[[:space:]]+)?(0\.0\.0\.0|::)' \
      <<< "$vnc_cmd_lines"$'\n'"$x11_cmd_lines" >/dev/null; then
      fail config "start-vnc-servers.sh binds a non-loopback VNC listener"
    else
      pass config "VNC fixture commands do not request wildcard/IPv6 binds"
    fi
    if grep -Eq 'Xvfb.*-nolisten[[:space:]]+tcp' "$vnc_start"; then
      pass config "Xvfb fixture disables TCP listening (-nolisten tcp)"
    else
      fail config "start-vnc-servers.sh Xvfb fixture lacks -nolisten tcp"
    fi
    if grep -Eq -- '(^|[[:space:]])-passwd([[:space:]]|$)' "$vnc_start"; then
      fail config "start-vnc-servers.sh passes a VNC password in argv (-passwd)"
    elif grep -Fq -- '-passwdfile' "$vnc_start"; then
      pass config "x11vnc fixture uses -passwdfile (no password argv)"
    else
      fail config "start-vnc-servers.sh has no x11vnc -passwdfile usage"
    fi
    if grep -Eq 'fixture_require_free_ports[[:space:]]+5971[[:space:]]+5972[[:space:]]+5973[[:space:]]+5974[[:space:]]+5975[[:space:]]+5976[[:space:]]+5977[[:space:]]+5978' "$vnc_start"; then
      pass config "start-vnc-servers.sh prechecks ports 5971-5978"
    else
      fail config "start-vnc-servers.sh is missing VNC port collision prechecks"
    fi
    if grep -Eq 'fixture_require_free_displays[[:space:]]+71[[:space:]]+72[[:space:]]+73[[:space:]]+74[[:space:]]+75[[:space:]]+76[[:space:]]+77[[:space:]]+78' "$vnc_start"; then
      pass config "start-vnc-servers.sh prechecks displays :71-:78"
    else
      fail config "start-vnc-servers.sh is missing display collision prechecks"
    fi
    local port missing_ports=""
    for port in 5971 5972 5973 5974 5975 5976 5977 5978; do
      if ! grep -Eq -- "-rfbport $port([[:space:]]|$)" "$vnc_start"; then
        missing_ports+=" $port"
      fi
    done
    if [ -n "$missing_ports" ]; then
      fail config "start-vnc-servers.sh missing expected -rfbport(s):$missing_ports"
    else
      pass config "start-vnc-servers.sh configures ports 5971-5978"
    fi
    if grep -Fq 'umask 077' "$vnc_start" &&
       grep -Eq 'chmod 600 .*passwd|x11vnc\.pass' "$vnc_start"; then
      pass config "start-vnc-servers.sh uses restrictive umask and 0600 password files"
    else
      fail config "start-vnc-servers.sh lacks restrictive umask/0600 password files"
    fi
  fi

  if [ -f "$ssh_start" ]; then
    if grep -Eq 'ListenAddress[[:space:]]+(0\.0\.0\.0|::|\*)' "$ssh_start"; then
      fail config "start-ssh-servers.sh binds a non-loopback ListenAddress"
    elif grep -Eq 'ListenAddress[[:space:]]+127\.0\.0\.1' "$ssh_start"; then
      pass config "start-ssh-servers.sh requests IPv4 loopback ListenAddress"
    else
      fail config "start-ssh-servers.sh has no explicit 127.0.0.1 ListenAddress"
    fi
    local ssh_ports_ok=1
    for port in 2222 2223; do
      if ! grep -Eq "(^|[[:space:]])(Port|write_config[[:space:]]+[^[:space:]]+)[[:space:]]+$port([[:space:]]|$)" "$ssh_start"; then
        ssh_ports_ok=0
      fi
    done
    if [ "$ssh_ports_ok" -eq 1 ]; then
      pass config "start-ssh-servers.sh configures ports 2222 and 2223"
    else
      fail config "start-ssh-servers.sh is missing expected ports 2222/2223"
    fi
    if grep -Eq 'fixture_require_free_ports[[:space:]]+2222[[:space:]]+2223[[:space:]]+5999' "$ssh_start"; then
      pass config "start-ssh-servers.sh prechecks ports 2222, 2223, and closed 5999"
    else
      fail config "start-ssh-servers.sh is missing SSH/5999 port prechecks"
    fi
    if grep -Eq 'fixture_assert_loopback_port[[:space:]]+2222' "$ssh_start" &&
       grep -Eq 'fixture_assert_loopback_port[[:space:]]+2223' "$ssh_start"; then
      pass config "start-ssh-servers.sh asserts loopback-only SSH listeners"
    else
      fail config "start-ssh-servers.sh lacks loopback listener assertions"
    fi
    if grep -Eq 'fixture_assert_port_closed[[:space:]]+5999' "$ssh_start"; then
      pass config "start-ssh-servers.sh asserts port 5999 remains closed"
    else
      fail config "start-ssh-servers.sh lacks port 5999 closed assertion"
    fi
    if grep -Eq 'ssh-keygen[^\n]*-N[[:space:]]+"?\$\{?SSH_KEY_PASSPHRASE' "$ssh_start"; then
      fail config "start-ssh-servers.sh passes SSH_KEY_PASSPHRASE via ssh-keygen -N argv"
    elif grep -Fq 'ssh-keygen-encrypted.sh' "$ssh_start" &&
         grep -Fq 'SSH_ASKPASS_REQUIRE=force' "$ROOT/scripts/lib/ssh-keygen-encrypted.sh" 2>/dev/null; then
      pass config "SSH client key passphrase uses forced askpass (not ssh-keygen argv)"
    else
      fail config "start-ssh-servers.sh lacks non-argv encrypted client key generation"
    fi
    if grep -Eq 'systemctl[[:space:]]+(start|enable|restart)' "$ssh_start"; then
      fail config "start-ssh-servers.sh attempts to enable/start a system sshd service"
    else
      pass config "start-ssh-servers.sh never enables/starts a system sshd service"
    fi
    if grep -Fq 'umask 077' "$ssh_start" &&
       grep -Eq 'chmod 600 .*sshd-.*\.log|chmod 600 .*client_ed25519' "$ssh_start"; then
      pass config "start-ssh-servers.sh keeps keys/logs at 0600"
    else
      fail config "start-ssh-servers.sh lacks 0600 key/log permissions"
    fi
  fi

  local state
  for state in "$ROOT/build/vnc-servers" "$ROOT/build/ssh-servers"; do
    if [ -e "$state" ] || [ -L "$state" ]; then
      fail config "stale fixture state exists: $state (clean up before starting)"
    else
      pass config "fixture state directory absent: $state"
    fi
  done

  local x11_dir="${DRISHTI_PREFLIGHT_X11_DIR:-${DRISHTI_X11_DIR:-/tmp/.X11-unix}}"
  local x11_lock_dir="${DRISHTI_PREFLIGHT_X11_LOCK_DIR:-${DRISHTI_X11_LOCK_DIR:-/tmp}}"
  local display conflicts="" path
  for display in 71 72 73 74 75 76 77 78; do
    for path in "$x11_dir/X$display" "$x11_lock_dir/.X$display-lock"; do
      if [ -e "$path" ] || [ -L "$path" ]; then
        conflicts+=" $path"
      fi
    done
  done
  if [ -n "$conflicts" ]; then
    fail config "dedicated display :71-:78 conflict(s):$conflicts"
  else
    pass config "dedicated displays :71-:78 are free"
  fi
}

# --------------------------------------------------------------- dependencies

check_dependencies() {
  local pkg status
  if ! command -v dpkg-query >/dev/null 2>&1; then
    for pkg in "${FIXTURE_PACKAGES[@]}"; do
      blocked dependency "cannot verify package $pkg (dpkg-query not found)"
    done
  else
    for pkg in "${FIXTURE_PACKAGES[@]}"; do
      status=$(dpkg-query -W -f='${Status}' "$pkg" 2>/dev/null | tr -d '\r' || true)
      if [[ "$status" == *"install ok installed"* ]]; then
        pass dependency "package installed: $pkg"
      else
        blocked dependency "package missing: $pkg"
      fi
    done
  fi

  local cmd
  for cmd in Xtigervnc tigervncpasswd x11vnc Xvfb xev xwininfo convert feh \
             openssl xclip ssh ssh-keygen python3 useradd chpasswd userdel \
             stdbuf timeout ss pgrep; do
    if command -v "$cmd" >/dev/null 2>&1; then
      pass dependency "command available: $cmd"
    else
      blocked dependency "command missing: $cmd"
    fi
  done
  if command -v sshd >/dev/null 2>&1 || [ -x /usr/sbin/sshd ]; then
    pass dependency "command available: sshd"
  else
    blocked dependency "command missing: sshd (/usr/sbin/sshd)"
  fi
  if command -v x11vnc >/dev/null 2>&1; then
    if fixture_command_output_contains '-passwdfile' x11vnc -help; then
      pass dependency "installed x11vnc advertises -passwdfile"
    else
      fail dependency "installed x11vnc does not advertise -passwdfile"
    fi
  fi
}

# ------------------------------------------------------------------ resources

check_resources() {
  if [ -d "$ROOT" ] && [ -w "$ROOT" ]; then
    pass resource "repository root writable: $ROOT"
  else
    fail resource "repository root not writable: $ROOT"
  fi

  local avail_kb
  avail_kb=$(df -Pk "$ROOT" 2>/dev/null | awk 'NR==2 {print $4}')
  if [[ "$avail_kb" =~ ^[0-9]+$ ]]; then
    if [ "$avail_kb" -ge 524288 ]; then
      pass resource "disk free at repository root: ${avail_kb} KiB (>= 524288 KiB)"
    else
      fail resource "insufficient free disk at repository root: ${avail_kb} KiB (< 524288 KiB)"
    fi
  else
    fail resource "cannot determine free disk space at $ROOT"
  fi

  local meminfo="${DRISHTI_PREFLIGHT_MEMINFO:-/proc/meminfo}"
  local mem_avail_kb
  mem_avail_kb=$(awk '/^MemAvailable:/ {print $2; exit}' "$meminfo" 2>/dev/null || true)
  if [[ "$mem_avail_kb" =~ ^[0-9]+$ ]]; then
    if [ "$mem_avail_kb" -ge 262144 ]; then
      pass resource "available memory: ${mem_avail_kb} KiB (>= 262144 KiB)"
    else
      fail resource "insufficient available memory: ${mem_avail_kb} KiB (< 262144 KiB)"
    fi
  else
    fail resource "cannot read MemAvailable from $meminfo"
  fi

  local apk
  for apk in \
    "$ROOT/app/build/outputs/apk/debug/app-debug.apk" \
    "$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"; do
    if [ -f "$apk" ] && [ -s "$apk" ]; then
      pass resource "APK present: $apk"
    else
      blocked resource "APK missing or empty: $apk"
    fi
  done
}

# ------------------------------------------------------------- ports/displays

check_port_conflicts() {
  local port conflicts="" out locals
  if command -v ss >/dev/null 2>&1; then
    if ! out=$(ss -ltn 2>/dev/null); then
      fail resource "cannot list WSL listening sockets (ss failed)"
    else
      locals=$(printf '%s\n' "$out" | awk 'NR>1 {print $4}')
      for port in "${REQUIRED_PORTS[@]}"; do
        if grep -E "[:.]${port}$" <<< "$locals" >/dev/null; then
          conflicts+=" wsl:$port"
        fi
      done
      if [ -n "$conflicts" ]; then
        fail resource "fixture port conflict on WSL host:$conflicts"
      else
        pass resource "WSL fixture ports free (5971-5978, 2222, 2223)"
      fi
    fi
  else
    fail resource "cannot check WSL fixture ports (ss not found)"
  fi

  if command -v netstat.exe >/dev/null 2>&1; then
    local winout winlocals winconflicts=""
    if ! winout=$(netstat.exe -ano 2>/dev/null); then
      fail resource "cannot list Windows listening sockets (netstat.exe failed)"
    else
      winout=$(printf '%s' "$winout" | tr -d '\r')
      winlocals=$(printf '%s\n' "$winout" |
        awk '$1=="TCP" && $4=="LISTENING" {print $2}')
      for port in "${REQUIRED_PORTS[@]}"; do
        if grep -E "[:.]${port}$" <<< "$winlocals" >/dev/null; then
          winconflicts+=" windows:$port"
        fi
      done
      if [ -n "$winconflicts" ]; then
        fail resource "fixture port conflict on Windows host:$winconflicts"
      else
        pass resource "Windows fixture ports free (5971-5978, 2222, 2223)"
      fi
    fi
  else
    pass resource "Windows fixture port check not applicable (netstat.exe unavailable)"
  fi
}

# ------------------------------------------------------ credentials/privileges

check_credentials_and_privileges() {
  local var
  for var in VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE; do
    if [ -n "${!var:-}" ]; then
      pass credential "$var is set (value not displayed)"
    else
      blocked credential "$var is not set"
    fi
  done

  local user
  for user in dvncpw dvnckey; do
    if id -u "$user" >/dev/null 2>&1; then
      fail privilege "fixture account already exists: $user (start-ssh will refuse; remove stale account first)"
    else
      pass privilege "fixture account absent: $user (not created by preflight)"
    fi
  done

  # start-ssh-servers.sh refuses to run beside a system sshd; report it here,
  # before any fixture or account is created.
  local conflicts conflict
  if conflicts=$(fixture_system_sshd_conflicts); then
    while IFS= read -r conflict; do
      blocked privilege "$conflict (start-ssh will refuse; operator must stop/disable it first)"
    done <<< "$conflicts"
  else
    pass privilege "no system sshd running, active or enabled"
  fi

  if [ "$(id -u)" -eq 0 ]; then
    pass privilege "running as root; SSH fixture account setup can proceed after approval"
  elif sudo -n true >/dev/null 2>&1; then
    pass privilege "non-interactive sudo available for SSH fixture setup/cleanup"
  else
    blocked privilege "sudo requires interactive approval (needed to create/remove SSH fixture accounts)"
  fi
}

# ----------------------------------------------------------------------- ADB

check_adb() {
  if [ ! -f "$ROOT/scripts/lib/adb.sh" ]; then
    blocked adb "scripts/lib/adb.sh missing; guarded ADB cannot be checked"
    return
  fi
  # shellcheck source=scripts/lib/adb.sh
  if ! . "$ROOT/scripts/lib/adb.sh" 2>/dev/null; then
    fail adb "failed to source scripts/lib/adb.sh"
    return
  fi

  if drishti_adb_assert_non_destructive shell pm clear com.example >/dev/null 2>&1; then
    fail guard "adb guard did not reject 'shell pm clear'"
  else
    pass guard "adb guard rejects 'shell pm clear'"
  fi
  if drishti_adb_assert_non_destructive uninstall com.example >/dev/null 2>&1; then
    fail guard "adb guard did not reject 'uninstall'"
  else
    pass guard "adb guard rejects 'uninstall'"
  fi
  if drishti_adb_assert_non_destructive emu wipe-data >/dev/null 2>&1; then
    fail guard "adb guard did not reject 'emu wipe-data'"
  else
    pass guard "adb guard rejects 'emu wipe-data'"
  fi
  if drishti_adb_assert_non_destructive shell rm -rf /data/local/tmp/x >/dev/null 2>&1; then
    fail guard "adb guard did not reject 'shell rm'"
  else
    pass guard "adb guard rejects 'shell rm'"
  fi
  if drishti_adb_assert_non_destructive install -r app-debug.apk >/dev/null 2>&1; then
    pass guard "adb guard allows 'install -r'"
  else
    fail guard "adb guard refused valid 'install -r'"
  fi

  if [ -z "${ADB_BIN:-}" ]; then
    blocked adb "ADB_BIN is not set (set explicit Windows adb.exe path under WSL2)"
    return
  fi
  local adb
  if ! adb=$(drishti_adb_resolve_bin); then
    blocked adb "ADB_BIN is not an executable file: $ADB_BIN"
    return
  fi

  local version_raw version kind
  if ! version_raw=$("$adb" version 2>/dev/null); then
    blocked adb "adb version failed: $adb"
    return
  fi
  version=${version_raw%%$'\n'*}
  version=${version//$'\r'/}
  if drishti_adb_is_windows "$adb"; then
    kind=windows
  else
    kind=linux
  fi
  pass adb "resolved $adb ($kind): ${version:-unknown version}"

  if [ -z "${ANDROID_SERIAL:-}" ]; then
    blocked adb "ANDROID_SERIAL is not set (explicit target serial required)"
    return
  fi
  local devices state
  if ! devices=$("$adb" devices -l 2>/dev/null); then
    blocked adb "adb devices -l failed"
    return
  fi
  devices=$(printf '%s' "$devices" | tr -d '\r')
  state=$(printf '%s\n' "$devices" | awk -v serial="$ANDROID_SERIAL" '$1==serial {print $2; exit}')
  if [ "$state" != "device" ]; then
    blocked adb "target $ANDROID_SERIAL is not online (state: ${state:-not attached})"
    return
  fi
  pass adb "target $ANDROID_SERIAL is online"

  local sdk_raw sdk model_raw model
  if ! sdk_raw=$(drishti_adb_checked "$adb" "$ANDROID_SERIAL" shell getprop ro.build.version.sdk 2>/dev/null); then
    blocked adb "cannot read target API level"
    return
  fi
  sdk=$(printf '%s' "$sdk_raw" | tr -d '\r\n')
  if [[ ! "$sdk" =~ ^[0-9]+$ ]] || [ "$sdk" -lt 26 ]; then
    blocked adb "target API level '${sdk:-unknown}' is below app minSdk 26"
    return
  fi
  if model_raw=$(drishti_adb_checked "$adb" "$ANDROID_SERIAL" shell getprop ro.product.model 2>/dev/null); then
    model=$(printf '%s' "$model_raw" | tr -d '\r\n')
  else
    model="unknown"
  fi
  pass adb "target identity: model=${model:-unknown}, API=$sdk"

  local reverse_raw reverse_ports conflicts="" port
  if ! reverse_raw=$(drishti_adb_checked "$adb" "$ANDROID_SERIAL" reverse --list 2>/dev/null); then
    blocked adb "adb reverse is unavailable; cannot establish guarded loopback forwarding"
    return
  fi
  reverse_raw=$(printf '%s' "$reverse_raw" | tr -d '\r')
  # `adb reverse --list` may prefix mappings with a transport/host id, so
  # treat every tcp:<port> token (host or guest side) as a possible conflict.
  reverse_ports=$(printf '%s\n' "$reverse_raw" | tr -s '[:space:]' '\n' |
    sed -n 's/^tcp:\([0-9][0-9]*\)$/\1/p')
  for port in 5971 5972 5973 5974 5975 5976 5977 5978 2222 2223; do
    if grep -x "$port" <<< "$reverse_ports" >/dev/null; then
      conflicts+=" $port"
    fi
  done
  if [ -n "$conflicts" ]; then
    fail adb "existing ADB reverse mapping conflicts on device port(s):$conflicts"
  else
    pass adb "adb reverse available and no fixture device-port mappings present"
  fi
}

check_repository_config
check_dependencies
check_resources
check_port_conflicts
check_credentials_and_privileges
check_adb

printf '\nchecks: pass=%d blocked=%d fail=%d\n' \
  "$PASS_COUNT" "$BLOCKED_COUNT" "$FAIL_COUNT"
if [ "$FAIL_COUNT" -gt 0 ]; then
  printf 'PREFLIGHT: FAIL (exit 1)\n'
  exit 1
elif [ "$BLOCKED_COUNT" -gt 0 ]; then
  printf 'PREFLIGHT: BLOCKED (exit 2)\n'
  exit 2
fi
printf 'PREFLIGHT: PASS (exit 0)\n'
exit 0
