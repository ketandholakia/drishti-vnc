#!/usr/bin/env bash
# Mocked tests for scripts/preflight-external-vnc.sh.
# Uses only temporary directories and command mocks; never installs packages,
# starts servers, creates accounts, or changes the host network.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd)
PREFLIGHT="$ROOT/scripts/preflight-external-vnc.sh"
TMP=$(mktemp -d "${TMPDIR:-/tmp}/dv10-preflight-test.XXXXXX")
trap 'rm -rf "$TMP"' EXIT

TESTS=0
FAILURES=0
LAST_RC=0
LAST_OUT=""

assertEquals() {
  local actual=$1 expected=$2 message=$3
  if [ "$actual" != "$expected" ]; then
    echo "FAIL: $message (expected '$expected', got '$actual')" >&2
    FAILURES=$((FAILURES + 1))
  fi
}

assertContains() {
  local haystack=$1 needle=$2 message=$3
  if [[ "$haystack" != *"$needle"* ]]; then
    echo "FAIL: $message (missing '$needle')" >&2
    printf '%s\n' "$haystack" | sed 's/^/  | /' >&2
    FAILURES=$((FAILURES + 1))
  fi
}

assertNotContains() {
  local haystack=$1 needle=$2 message=$3
  if [[ "$haystack" == *"$needle"* ]]; then
    echo "FAIL: $message (unexpected '$needle')" >&2
    FAILURES=$((FAILURES + 1))
  fi
}

setup_case() {
  local dir=$1
  mkdir -p "$dir/repo/scripts/lib" \
    "$dir/repo/app/build/outputs/apk/debug" \
    "$dir/repo/app/build/outputs/apk/androidTest/debug" \
    "$dir/bin" "$dir/x11" "$dir/x11lock" "$dir/home"
  cp -R "$ROOT/scripts/." "$dir/repo/scripts/"
  printf 'apk' > "$dir/repo/app/build/outputs/apk/debug/app-debug.apk"
  printf 'apk' > "$dir/repo/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
  printf 'MemTotal: 4000000 kB\nMemAvailable: 4000000 kB\n' > "$dir/meminfo"

  # Expose only the mock directory on PATH so missing-command cases remain
  # meaningful even when fixture packages are installed on the build host.
  local util util_path
  for util in bash dirname basename grep awk sed tr head id stat cat; do
    util_path=$(command -v "$util") || continue
    ln -s "$util_path" "$dir/bin/$util"
  done

  local cmd
  for cmd in Xtigervnc tigervncpasswd Xvfb xev xwininfo convert feh \
             openssl xclip ssh ssh-keygen sshd python3 useradd chpasswd userdel \
             stdbuf timeout ss; do
    printf '#!/usr/bin/env bash\nexit 0\n' > "$dir/bin/$cmd"
    chmod +x "$dir/bin/$cmd"
  done

  # x11vnc -help emits a large page (and may exit non-zero). This mock emits
  # >256 KiB after -passwdfile to reproduce the SIGPIPE/pipefail regression.
  cat > "$dir/bin/x11vnc" <<'EOF'
#!/usr/bin/env bash
if [ "${MOCK_X11VNC_NO_PASSWDFILE:-0}" != "1" ]; then
  printf '%s\n' 'x11vnc help: -passwdfile filename'
fi
for ((i = 0; i < 5000; i++)); do
  printf 'help padding line %05d ................................................\n' "$i"
done
exit "${MOCK_X11VNC_HELP_EXIT:-0}"
EOF
  chmod +x "$dir/bin/x11vnc"

  cat > "$dir/bin/dpkg-query" <<'EOF'
#!/usr/bin/env bash
pkg="${@: -1}"
for missing in ${MOCK_MISSING_PACKAGES:-}; do
  if [ "$missing" = "$pkg" ]; then
    echo "unknown ok not-installed"
    exit 1
  fi
done
echo "install ok installed"
EOF
  chmod +x "$dir/bin/dpkg-query"

  cat > "$dir/bin/sudo" <<'EOF'
#!/usr/bin/env bash
if [ "${MOCK_SUDO_FAIL:-0}" = "1" ]; then exit 1; fi
exit 0
EOF
  chmod +x "$dir/bin/sudo"

  cat > "$dir/bin/pgrep" <<'EOF'
#!/usr/bin/env bash
exit "${MOCK_PGREP_RC:-1}"
EOF
  chmod +x "$dir/bin/pgrep"

  # systemctl <is-active|is-enabled> --quiet <unit>
  cat > "$dir/bin/systemctl" <<'EOF'
#!/usr/bin/env bash
for entry in ${MOCK_SYSTEMCTL_UNITS:-}; do
  if [ "$entry" = "$1:$3" ]; then exit 0; fi
done
exit 1
EOF
  chmod +x "$dir/bin/systemctl"

  cat > "$dir/bin/ss" <<'EOF'
#!/usr/bin/env bash
if [ "${MOCK_SS_FAIL:-0}" = "1" ]; then exit 1; fi
echo "State Recv-Q Send-Q Local Address:Port Peer Address:Port Process"
for port in ${MOCK_WSL_CONFLICT_PORTS:-}; do
  echo "LISTEN 0 128 127.0.0.1:$port 0.0.0.0:* users:((\"other\",pid=1,fd=3))"
done
EOF
  chmod +x "$dir/bin/ss"

  cat > "$dir/bin/netstat.exe" <<'EOF'
#!/usr/bin/env bash
if [ "${MOCK_NETSTAT_FAIL:-0}" = "1" ]; then exit 1; fi
echo ""
echo "Active Connections"
echo "  Proto  Local Address          Foreign Address        State           PID"
for port in ${MOCK_WIN_CONFLICT_PORTS:-}; do
  echo "  TCP    127.0.0.1:$port        0.0.0.0:0              LISTENING       1234"
done
EOF
  chmod +x "$dir/bin/netstat.exe"

  cat > "$dir/bin/df" <<'EOF'
#!/usr/bin/env bash
echo "Filesystem 1024-blocks Used Available Capacity Mounted on"
if [ "${MOCK_DF_LOW:-0}" = "1" ]; then
  echo "/dev/sdd 1000000 999000 1000 99% /"
else
  echo "/dev/sdd 1000000000 100000 999900000 10% /"
fi
EOF
  chmod +x "$dir/bin/df"

  cat > "$dir/bin/adb" <<'EOF'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "${MOCK_ADB_LOG:?}"
if [ "${1:-}" = "version" ]; then
  echo "Android Debug Bridge version 1.0.41"
  echo "Version 37.0.3-mock"
  exit 0
fi
if [ "${1:-}" = "devices" ]; then
  echo "List of devices attached"
  if [ "${MOCK_ADB_NO_DEVICE:-0}" != "1" ]; then
    if [ "${MOCK_ADB_OFFLINE:-0}" = "1" ]; then
      printf 'emulator-5554\toffline\n'
    else
      printf 'emulator-5554\tdevice product:sdk_gphone64_x86_64 model:sdk_gphone64_x86_64\n'
    fi
  fi
  exit 0
fi
if [ "${1:-}" = "-s" ]; then
  shift 2
  if [ "${1:-}" = "shell" ]; then
    shift
    if [ "${1:-}" = "getprop" ]; then
      case "${2:-}" in
        ro.build.version.sdk) echo "37" ;;
        ro.product.model) echo "sdk_gphone64_x86_64" ;;
        *) echo "" ;;
      esac
      exit 0
    fi
  fi
  if [ "${1:-}" = "reverse" ] && [ "${2:-}" = "--list" ]; then
    printf '%s' "${MOCK_ADB_REVERSE:-}"
    exit 0
  fi
  exit 0
fi
exit 0
EOF
  chmod +x "$dir/bin/adb"
}

run_preflight() {
  local dir=$1
  shift
  local log="$dir/output.txt"
  : > "$log"
  env -i PATH="$dir/bin" HOME="$dir/home" \
    DRISHTI_PREFLIGHT_ROOT="$dir/repo" \
    ADB_BIN="$dir/bin/adb" ANDROID_SERIAL=emulator-5554 \
    VNC_PASSWORD=throwaway-vnc SSH_PASSWORD=throwaway-ssh \
    SSH_KEY_PASSPHRASE=throwaway-key \
    DRISHTI_PREFLIGHT_MEMINFO="$dir/meminfo" \
    DRISHTI_PREFLIGHT_X11_DIR="$dir/x11" \
    DRISHTI_PREFLIGHT_X11_LOCK_DIR="$dir/x11lock" \
    MOCK_ADB_LOG="$dir/adb.log" \
    "$@" bash "$PREFLIGHT" > "$log" 2>&1
  LAST_RC=$?
  LAST_OUT=$(cat "$log")
}

new_case() {
  TESTS=$((TESTS + 1))
  CASE_DIR="$TMP/case-$TESTS"
  setup_case "$CASE_DIR"
}

# 1. Success path.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir"
assertEquals "$LAST_RC" 0 "success path exit code"
assertContains "$LAST_OUT" "PREFLIGHT: PASS (exit 0)" "success summary"
assertNotContains "$LAST_OUT" "throwaway-vnc" "VNC password not printed"
assertNotContains "$LAST_OUT" "throwaway-ssh" "SSH password not printed"
assertNotContains "$LAST_OUT" "throwaway-key" "SSH key passphrase not printed"
assertContains "$(cat "$case_dir/adb.log")" "version" "ADB version probed"
assertNotContains "$(cat "$case_dir/adb.log")" "pm clear" "ADB guard not bypassed"
assertNotContains "$(cat "$case_dir/adb.log")" "uninstall" "ADB uninstall not called"
if [ -e "$case_dir/repo/build/vnc-servers" ] || [ -e "$case_dir/repo/build/ssh-servers" ]; then
  echo "FAIL: preflight created fixture state" >&2
  FAILURES=$((FAILURES + 1))
fi

# 2. Missing dependency (package + command).
new_case
case_dir=$CASE_DIR
rm -f "$case_dir/bin/xclip"
run_preflight "$case_dir" MOCK_MISSING_PACKAGES=xclip
assertEquals "$LAST_RC" 2 "missing dependency exit code"
assertContains "$LAST_OUT" "PREFLIGHT: BLOCKED (exit 2)" "missing dependency summary"
assertContains "$LAST_OUT" "package missing: xclip" "missing package reported"
assertContains "$LAST_OUT" "command missing: xclip" "missing command reported"

# 3. Invalid fixture configuration (SSH bound to all interfaces).
new_case
case_dir=$CASE_DIR
sed -i 's/ListenAddress 127\.0\.0\.1/ListenAddress 0.0.0.0/' \
  "$case_dir/repo/scripts/start-ssh-servers.sh"
run_preflight "$case_dir"
assertEquals "$LAST_RC" 1 "invalid configuration exit code"
assertContains "$LAST_OUT" "PREFLIGHT: FAIL (exit 1)" "invalid configuration summary"
assertContains "$LAST_OUT" "non-loopback ListenAddress" "unsafe SSH bind reported"

# 4. Port conflict on the WSL host.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_WSL_CONFLICT_PORTS=5971
assertEquals "$LAST_RC" 1 "WSL port conflict exit code"
assertContains "$LAST_OUT" "PREFLIGHT: FAIL (exit 1)" "WSL port conflict summary"
assertContains "$LAST_OUT" "port conflict on WSL host: wsl:5971" "WSL port conflict reported"

# 5. Port conflict on the Windows host (ADB reverse/localhost target).
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_WIN_CONFLICT_PORTS=2222
assertEquals "$LAST_RC" 1 "Windows port conflict exit code"
assertContains "$LAST_OUT" "port conflict on Windows host: windows:2222" "Windows port conflict reported"

# 6. Dedicated display conflict.
new_case
case_dir=$CASE_DIR
: > "$case_dir/x11/X71"
run_preflight "$case_dir"
assertEquals "$LAST_RC" 1 "display conflict exit code"
assertContains "$LAST_OUT" "dedicated display" "display conflict reported"

# 7. Resource failure (insufficient free disk).
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_DF_LOW=1
assertEquals "$LAST_RC" 1 "low disk exit code"
assertContains "$LAST_OUT" "insufficient free disk" "low disk reported"

# 8. ADB target offline.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_ADB_OFFLINE=1
assertEquals "$LAST_RC" 2 "ADB offline exit code"
assertContains "$LAST_OUT" "PREFLIGHT: BLOCKED (exit 2)" "ADB offline summary"
assertContains "$LAST_OUT" "emulator-5554 is not online" "ADB offline reported"

# 9. Pre-existing ADB reverse mapping conflict (plain and transport-prefixed).
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_ADB_REVERSE="tcp:5971 tcp:5971"$'\n'
assertEquals "$LAST_RC" 1 "existing reverse exit code"
assertContains "$LAST_OUT" "existing ADB reverse mapping conflicts" "existing reverse reported"

new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_ADB_REVERSE="host-9 tcp:5971 tcp:5971"$'\n'
assertEquals "$LAST_RC" 1 "existing prefixed reverse exit code"
assertContains "$LAST_OUT" "existing ADB reverse mapping conflicts" "prefixed existing reverse reported"

# 10. Invalid fixture configuration: TigerVNC missing explicit loopback bind.
new_case
case_dir=$CASE_DIR
sed -i 's/-interface 127\.0\.0\.1 //' "$case_dir/repo/scripts/start-vnc-servers.sh"
run_preflight "$case_dir"
assertEquals "$LAST_RC" 1 "missing TigerVNC interface exit code"
assertContains "$LAST_OUT" "PREFLIGHT: FAIL (exit 1)" "missing TigerVNC interface summary"
assertContains "$LAST_OUT" "explicit -interface 127.0.0.1" "missing TigerVNC interface reported"

# 11. x11vnc help check handles large, non-zero exiting help output.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_X11VNC_HELP_EXIT=1
assertEquals "$LAST_RC" 0 "x11vnc large/non-zero help exit code"
assertContains "$LAST_OUT" "installed x11vnc advertises -passwdfile" "large/non-zero x11vnc help accepted"

# 12. Installed x11vnc lacks -passwdfile support.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_X11VNC_NO_PASSWDFILE=1
assertEquals "$LAST_RC" 1 "x11vnc missing passwdfile exit code"
assertContains "$LAST_OUT" "PREFLIGHT: FAIL (exit 1)" "x11vnc missing passwdfile summary"
assertContains "$LAST_OUT" "installed x11vnc does not advertise -passwdfile" "x11vnc missing passwdfile reported"

# 13. Privilege prerequisite missing (non-interactive sudo unavailable).
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_SUDO_FAIL=1
assertEquals "$LAST_RC" 2 "sudo unavailable exit code"
assertContains "$LAST_OUT" "sudo requires interactive approval" "sudo prerequisite reported"

# 14. Socket-activated system sshd: no process, but start-ssh would refuse.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" \
  MOCK_SYSTEMCTL_UNITS="is-active:ssh.socket is-enabled:ssh.socket"
assertEquals "$LAST_RC" 2 "system ssh.socket exit code"
assertContains "$LAST_OUT" "system unit ssh.socket is active" "active ssh.socket reported"
assertContains "$LAST_OUT" "system unit ssh.socket is enabled" "enabled ssh.socket reported"
assertNotContains "$LAST_OUT" "no system sshd running" "ssh.socket not reported as pass"

# 15. Running system sshd process.
new_case
case_dir=$CASE_DIR
run_preflight "$case_dir" MOCK_PGREP_RC=0
assertEquals "$LAST_RC" 2 "running sshd exit code"
assertContains "$LAST_OUT" "an sshd process is already running" "running sshd reported"

if [ "$FAILURES" -ne 0 ]; then
  echo "preflight tests: $TESTS cases, $FAILURES failure(s)" >&2
  exit 1
fi
echo "preflight tests: $TESTS cases passed"
exit 0
