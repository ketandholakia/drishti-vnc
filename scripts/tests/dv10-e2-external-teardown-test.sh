#!/usr/bin/env bash
# Mocked, non-privileged tests for scripts/verify-teardown-external.sh.
# Uses fake ss/ps/id/netstat.exe/adb commands and temporary directories; never
# inspects or mutates real host accounts, services, displays, or a device.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
TMP=$(mktemp -d "${TMPDIR:-/tmp}/dv10-e2-teardown-test.XXXXXX")
trap 'rm -rf "$TMP"' EXIT

FAILURES=0
LAST_RC=0
LAST_OUT=""

bad() {
  echo "FAIL: $1" >&2
  FAILURES=$((FAILURES + 1))
}
assert_eq() {
  [ "$1" = "$2" ] || bad "${3:-assertion} (expected '$2', got '$1')"
}
assert_contains() {
  [[ "$1" == *"$2"* ]] || bad "${3:-missing '$2'}"
}
assert_not_contains() {
  if [[ "$1" == *"$2"* ]]; then
    bad "${3:-unexpected '$2'}"
  fi
}

REPO="$TMP/repo"
mkdir -p "$REPO/build" "$TMP/bin" "$TMP/x11" "$TMP/x11lock" "$TMP/evidence"
cp -R "$ROOT/scripts" "$REPO/scripts"
chmod +x "$REPO/scripts/"*.sh "$REPO/scripts/lib/"*.sh
printf 'clean evidence file\n' > "$TMP/evidence/clean.txt"

VNC_SECRET="Thr0w-Vnc-$RANDOM$RANDOM"
SSH_SECRET="Thr0w-Ssh-$RANDOM$RANDOM"
KEY_SECRET="Thr0w-Key-$RANDOM$RANDOM"

cat > "$TMP/bin/ss" <<'MOCK_SS'
#!/usr/bin/env bash
echo "State Recv-Q Send-Q Local Address:Port Peer Address:Port Process"
if [ -n "${MOCK_SS_PORT:-}" ]; then
  echo "LISTEN 0 128 127.0.0.1:${MOCK_SS_PORT} 0.0.0.0:* users:((\"mock\",pid=1,fd=3))"
fi
MOCK_SS
chmod +x "$TMP/bin/ss"

cat > "$TMP/bin/ps" <<'MOCK_PS'
#!/usr/bin/env bash
if [ "${1:-}" = "-eo" ]; then
  [ -n "${MOCK_PS_LINE:-}" ] && printf '%s\n' "$MOCK_PS_LINE"
  exit 0
fi
exec /usr/bin/ps "$@"
MOCK_PS
chmod +x "$TMP/bin/ps"

cat > "$TMP/bin/id" <<'MOCK_ID'
#!/usr/bin/env bash
if [ "${1:-}" = "-u" ] && [ -n "${2:-}" ]; then
  if [ "${MOCK_ACCOUNT_PRESENT:-}" = "$2" ]; then
    echo 1001
    exit 0
  fi
  exit 1
fi
exec /usr/bin/id "$@"
MOCK_ID
chmod +x "$TMP/bin/id"

cat > "$TMP/bin/netstat.exe" <<'MOCK_NETSTAT'
#!/usr/bin/env bash
printf 'Active Connections\r\n\r\nProto  Local Address  Foreign Address  State  PID\r\n'
if [ -n "${MOCK_WIN_LISTEN_PORT:-}" ]; then
  printf 'TCP    127.0.0.1:%s    0.0.0.0:0    LISTENING    1234\r\n' \
    "$MOCK_WIN_LISTEN_PORT"
fi
MOCK_NETSTAT
chmod +x "$TMP/bin/netstat.exe"

cat > "$TMP/bin/fake-adb" <<'MOCK_ADB'
#!/usr/bin/env python3
import os
import sys

state = os.environ["MOCK_ADB_STATE"]
marker = os.environ["MOCK_ADB_KEY"]
args = sys.argv[1:]
if args and args[0] == "-s":
    args = args[2:]
if args[:1] == ["get-state"]:
    if os.environ.get("MOCK_ADB_OFFLINE", "0") == "1":
        sys.exit(1)
    print("device")
    sys.exit(0)
if args[:2] == ["reverse", "--list"]:
    if os.environ.get("MOCK_ADB_LIST_FAIL", "0") == "1":
        sys.exit(1)
    if os.path.exists(state):
        with open(state, encoding="utf-8") as fh:
            sys.stdout.write(fh.read())
    sys.exit(0)
if args[:1] == ["shell"] and args[1:4] == ["test", "-e", "/data/local/tmp/dvnc_ed25519"]:
    sys.exit(0 if os.path.exists(marker) else 1)
sys.exit(0)
MOCK_ADB
chmod +x "$TMP/bin/fake-adb"

CASE_SS_PORT=""
CASE_PS_LINE=""
CASE_ACCOUNT=""
CASE_WIN_PORT=""
CASE_ADB_LIST_FAIL=0
CASE_NO_CREDS=0

reset_case() {
  CASE_SS_PORT=""
  CASE_PS_LINE=""
  CASE_ACCOUNT=""
  CASE_WIN_PORT=""
  CASE_ADB_LIST_FAIL=0
  CASE_NO_CREDS=0
  printf 'host-9 tcp:5000 tcp:5000\n' > "$TMP/reverse.state"
  cp "$TMP/reverse.state" "$TMP/reverse-before.txt"
  rm -f "$TMP/key.present"
  rm -rf "$REPO/build/vnc-servers" "$REPO/build/ssh-servers" "$TMP/run-sshd"
  find "$TMP/x11" "$TMP/x11lock" -mindepth 1 -maxdepth 1 -exec rm -rf -- {} +
  rm -f "$TMP/evidence/leak.txt"
}

run_teardown() {
  local -a envs=(
    "PATH=$TMP/bin:$PATH"
    "ADB_BIN=$TMP/bin/fake-adb"
    "ANDROID_SERIAL=emulator-5554"
    "MOCK_SS_PORT=$CASE_SS_PORT"
    "MOCK_PS_LINE=$CASE_PS_LINE"
    "MOCK_ACCOUNT_PRESENT=$CASE_ACCOUNT"
    "MOCK_WIN_LISTEN_PORT=$CASE_WIN_PORT"
    "MOCK_ADB_LIST_FAIL=$CASE_ADB_LIST_FAIL"
    "MOCK_ADB_STATE=$TMP/reverse.state"
    "MOCK_ADB_KEY=$TMP/key.present"
    "DRISHTI_X11_DIR=$TMP/x11"
    "DRISHTI_X11_LOCK_DIR=$TMP/x11lock"
    "DRISHTI_RUN_SSHD_DIR=$TMP/run-sshd"
  )
  if [ "$CASE_NO_CREDS" != "1" ]; then
    envs+=(
      "VNC_PASSWORD=$VNC_SECRET"
      "SSH_PASSWORD=$SSH_SECRET"
      "SSH_KEY_PASSPHRASE=$KEY_SECRET"
    )
  fi
  LAST_OUT=$(env "${envs[@]}" bash "$REPO/scripts/verify-teardown-external.sh" \
    --evidence-dir "$TMP/evidence" \
    --reverse-before "$TMP/reverse-before.txt" "$@" 2>&1)
  LAST_RC=$?
}

# Full clean teardown verification.
reset_case
run_teardown --run-sshd-absent
assert_eq "$LAST_RC" 0 "clean teardown exit code"
assert_contains "$LAST_OUT" "pass=10 fail=0" "clean teardown check count"
assert_contains "$LAST_OUT" "TEARDOWN: PASS" "clean teardown summary"
assert_not_contains "$LAST_OUT" "$VNC_SECRET" "teardown output leaked VNC secret"
assert_not_contains "$LAST_OUT" "$SSH_SECRET" "teardown output leaked SSH secret"
assert_not_contains "$LAST_OUT" "$KEY_SECRET" "teardown output leaked key secret"

# WSL fixture listener remains.
reset_case
CASE_SS_PORT=5971
run_teardown
assert_eq "$LAST_RC" 1 "lingering WSL listener exit code"
assert_contains "$LAST_OUT" "FAIL    ports" "lingering WSL listener failure"

# Display socket remains.
reset_case
touch "$TMP/x11/X71"
run_teardown
assert_eq "$LAST_RC" 1 "lingering display socket exit code"
assert_contains "$LAST_OUT" "FAIL    displays" "lingering display socket failure"
rm -f "$TMP/x11/X71"

# Display lock remains.
reset_case
touch "$TMP/x11lock/.X78-lock"
run_teardown
assert_eq "$LAST_RC" 1 "lingering display lock exit code"
assert_contains "$LAST_OUT" "FAIL    displays" "lingering display lock failure"

# Fixture state directory remains (and teardown must not remove it).
reset_case
mkdir -p "$REPO/build/ssh-servers"
run_teardown
assert_eq "$LAST_RC" 1 "lingering state directory exit code"
assert_contains "$LAST_OUT" "FAIL    state" "lingering state directory failure"
[ -d "$REPO/build/ssh-servers" ] || bad "teardown removed fixture state directory"

# Fixture process remains.
reset_case
CASE_PS_LINE="424242 Xtigervnc :71 -geometry 1024x768 -localhost"
run_teardown
assert_eq "$LAST_RC" 1 "lingering fixture process exit code"
assert_contains "$LAST_OUT" "FAIL    processes" "lingering fixture process failure"

# Leftover clipboard-helper process remains.
reset_case
CASE_PS_LINE="424243 bash -c token=\$1 _ drishti-phone-clip-20261223T000000Z-123"
run_teardown
assert_eq "$LAST_RC" 1 "leftover clipboard watcher exit code"
assert_contains "$LAST_OUT" "FAIL    processes" "leftover clipboard watcher failure"

# Fixture account remains.
reset_case
CASE_ACCOUNT=dvncpw
run_teardown
assert_eq "$LAST_RC" 1 "lingering account exit code"
assert_contains "$LAST_OUT" "FAIL    accounts" "lingering account failure"

# /run/sshd was absent before run but exists now.
reset_case
mkdir -p "$TMP/run-sshd"
run_teardown --run-sshd-absent
assert_eq "$LAST_RC" 1 "created /run/sshd exit code"
assert_contains "$LAST_OUT" "FAIL    run-sshd" "created /run/sshd failure"

# Windows listener remains.
reset_case
CASE_WIN_PORT=5971
run_teardown
assert_eq "$LAST_RC" 1 "lingering Windows listener exit code"
assert_contains "$LAST_OUT" "FAIL    windows-ports" "lingering Windows listener failure"

# ADB reverse list failure still verifies pushed-key absence.
reset_case
CASE_ADB_LIST_FAIL=1
: > "$TMP/key.present"
run_teardown
assert_eq "$LAST_RC" 1 "adb reverse list failure exit code"
assert_contains "$LAST_OUT" "FAIL    adb" "adb reverse list failure reported"
assert_contains "$LAST_OUT" "FAIL    pushed-key" "pushed-key check still ran after adb list failure"

# Leftover fixture reverse mapping.
reset_case
printf 'host-9 tcp:5000 tcp:5000\nhost-7 tcp:5971 tcp:5971\n' > "$TMP/reverse.state"
run_teardown
assert_eq "$LAST_RC" 1 "leftover reverse mapping exit code"
assert_contains "$LAST_OUT" "FAIL    reverse" "leftover reverse mapping failure"
assert_contains "$LAST_OUT" "5971" "leftover reverse mapping port reported"

# Reverse list differs from pre-run snapshot without fixture ports.
reset_case
printf 'host-9 tcp:5000 tcp:5000\nhost-8 tcp:5001 tcp:5001\n' > "$TMP/reverse.state"
run_teardown
assert_eq "$LAST_RC" 1 "reverse snapshot mismatch exit code"
assert_contains "$LAST_OUT" "FAIL    reverse" "reverse snapshot mismatch failure"

# Pushed key remains.
reset_case
: > "$TMP/key.present"
run_teardown
assert_eq "$LAST_RC" 1 "lingering pushed key exit code"
assert_contains "$LAST_OUT" "FAIL    pushed-key" "lingering pushed key failure"

# Missing credentials blocks evidence scan.
reset_case
CASE_NO_CREDS=1
run_teardown
assert_eq "$LAST_RC" 1 "missing credential evidence scan exit code"
assert_contains "$LAST_OUT" "FAIL    secret-scan" "missing credential scan failure"

# Raw secret in evidence is detected without printing the secret.
reset_case
printf 'leaked=%s\n' "$VNC_SECRET" > "$TMP/evidence/leak.txt"
run_teardown
assert_eq "$LAST_RC" 1 "evidence secret scan exit code"
assert_contains "$LAST_OUT" "FAIL    secret-scan" "evidence secret detection"
assert_not_contains "$LAST_OUT" "$VNC_SECRET" "evidence scan failure leaked secret"

if [ "$FAILURES" -ne 0 ]; then
  echo "dv10-e2 external teardown tests: $FAILURES failure(s)" >&2
  exit 1
fi
echo "dv10-e2 external teardown tests: all checks passed"
exit 0
