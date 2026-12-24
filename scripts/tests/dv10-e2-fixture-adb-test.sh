#!/usr/bin/env bash
# Mocked, non-privileged tests for DV-10-E2 fixture lifecycle, SSH start/stop
# refusal paths, and guarded ADB helpers. Uses only temporary directories and
# fake commands; never starts real fixtures, creates accounts, or touches a
# device/host network.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
TMP=$(mktemp -d "${TMPDIR:-/tmp}/dv10-e2-fixture-test.XXXXXX")
export TMP
trap 'rm -rf "$TMP"' EXIT

TESTS=0
FAILURES=0
LAST_RC=0
LAST_OUT=""

note() { TESTS=$((TESTS + 1)); }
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

run_capture() {
  LAST_OUT=$("$@" 2>&1)
  LAST_RC=$?
}

# ============================================================ ADB helpers

# shellcheck source=scripts/lib/adb.sh
. "$ROOT/scripts/lib/adb.sh"
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"

ADB_DIR="$TMP/adb"
mkdir -p "$ADB_DIR/bin"
ADB_LOG="$ADB_DIR/adb.log"
ADB_STATE="$ADB_DIR/reverse.state"
: > "$ADB_LOG"
: > "$ADB_STATE"

cat > "$ADB_DIR/bin/wslpath" <<'E2_WSLPATH'
#!/usr/bin/env bash
printf 'C:\\mock\\%s\n' "$(basename "$2")"
E2_WSLPATH
chmod +x "$ADB_DIR/bin/wslpath"

cat > "$ADB_DIR/fake-adb.exe" <<'E2_FAKEADB'
#!/usr/bin/env bash
# Windows adb.exe consumes inherited stdin.
if [ "${MOCK_ADB_DRAIN_STDIN:-0}" = "1" ]; then cat >/dev/null; fi
log=${MOCK_ADB_LOG:?}
state=${MOCK_ADB_STATE:?}
printf '%s\n' "$*" >> "$log"
if [ -n "${MOCK_ADB_ENVLEAK:-}" ]; then
  for name in VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE; do
    if [ -n "${!name:-}" ]; then
      printf 'ENV LEAK %s\n' "$name" >> "$MOCK_ADB_ENVLEAK"
    fi
  done
fi
if [ "${1:-}" = "version" ]; then
  echo "Android Debug Bridge version 1.0.41"
  exit 0
fi
if [ "${1:-}" = "devices" ]; then
  printf 'List of devices attached\nemulator-5554\tdevice\n'
  exit 0
fi
if [ "${1:-}" = "-s" ]; then
  shift 2
fi
if [ "${1:-}" = "get-state" ]; then
  if [ "${MOCK_ADB_OFFLINE:-0}" = "1" ]; then
    exit 1
  fi
  echo "device"
  exit 0
fi
case "${1:-}" in
  reverse)
    case "${2:-}" in
      --list)
        [ -f "$state" ] && cat "$state"
        exit 0
        ;;
      --remove-all)
        echo "REMOVE_ALL_CALLED" >&2
        exit 99
        ;;
      --remove)
        port=${3:-}
        if [ -f "$state" ]; then
          grep -vE "^[^ ]*[[:space:]]+${port}[[:space:]]+${port}$" "$state" > "$state.tmp" || true
          mv "$state.tmp" "$state"
        fi
        exit 0
        ;;
      tcp:*)
        if [ "${MOCK_ADB_ADD_DROP:-0}" = "1" ]; then
          exit 0
        fi
        printf 'host-1 %s %s\n' "$2" "${3:-$2}" >> "$state"
        exit 0
        ;;
    esac
    ;;
  push)
    exit 0
    ;;
  shell)
    shift
    if [ "${1:-}" = "test" ] && [ "${2:-}" = "-e" ] &&
       [ "${3:-}" = "/data/local/tmp/dvnc_ed25519" ]; then
      [ -e "${MOCK_KEY_MARKER:?}" ] && exit 0 || exit 1
    fi
    if [ "${1:-}" = "rm" ]; then
      if [ "${MOCK_RM_FAIL:-0}" = "1" ]; then
        exit 1
      fi
      rm -f -- "${MOCK_KEY_MARKER:?}"
      exit 0
    fi
    if [ "${1:-}" = "getprop" ]; then
      echo 37
      exit 0
    fi
    exit 0
    ;;
esac
exit 0
E2_FAKEADB
chmod +x "$ADB_DIR/fake-adb.exe"
FAKE_ADB="$ADB_DIR/fake-adb.exe"
export MOCK_ADB_LOG="$ADB_LOG" MOCK_ADB_STATE="$ADB_STATE"
export MOCK_KEY_MARKER="$ADB_DIR/key.present"

note
if drishti_adb_assert_non_destructive shell rm -f /data/local/tmp/x >/dev/null 2>&1; then
  bad "generic shell rm was not rejected"
fi
if drishti_adb_assert_non_destructive shell pm clear com.example >/dev/null 2>&1; then
  bad "shell pm clear was not rejected"
fi
if drishti_adb_assert_non_destructive uninstall com.example >/dev/null 2>&1; then
  bad "uninstall was not rejected"
fi
if drishti_adb_assert_non_destructive emu wipe-data >/dev/null 2>&1; then
  bad "emu wipe-data was not rejected"
fi
if drishti_adb_assert_non_destructive reverse --remove-all >/dev/null 2>&1; then
  bad "reverse --remove-all was not rejected"
fi
drishti_adb_assert_non_destructive install -r app.apk >/dev/null 2>&1 ||
  bad "guard refused install -r"

RECORD="$ADB_DIR/created.txt"
: > "$RECORD"
run_capture drishti_adb_reverse_add "$FAKE_ADB" emulator-5554 5971 "$RECORD"
assert_eq "$LAST_RC" 0 "reverse add 5971"
grep -qx 'tcp:5971' "$RECORD" || bad "reverse add did not record tcp:5971"
grep -q 'host-1 tcp:5971 tcp:5971' "$ADB_STATE" || bad "reverse add not in fake adb state"
assert_contains "$(cat "$ADB_LOG")" "reverse tcp:5971 tcp:5971" "reverse add command"

run_capture drishti_adb_reverse_check_available "$FAKE_ADB" emulator-5554 5971
assert_eq "$LAST_RC" 1 "existing reverse port conflict"
run_capture drishti_adb_reverse_add "$FAKE_ADB" emulator-5554 5971 "$RECORD"
[ "$LAST_RC" -ne 0 ] || bad "duplicate reverse add accepted"
[ "$(grep -cx 'tcp:5971' "$RECORD")" = "1" ] || bad "duplicate record entry written"

printf 'host-9 tcp:5972 tcp:6000\n' >> "$ADB_STATE"
run_capture drishti_adb_reverse_check_available "$FAKE_ADB" emulator-5554 5972
assert_eq "$LAST_RC" 1 "pre-existing host-port conflict"
run_capture drishti_adb_reverse_check_available "$FAKE_ADB" emulator-5554 6000
assert_eq "$LAST_RC" 1 "pre-existing guest-port conflict"

printf 'tcp:5974\n' > "$ADB_DIR/record2.txt"
printf 'host-1 tcp:5974 tcp:5974\n' >> "$ADB_STATE"
# Change the host port so the recorded mapping is no longer exact.
sed -i 's/host-1 tcp:5974 tcp:5974/host-1 tcp:5998 tcp:5974/' "$ADB_STATE"
before_removes=$(grep -c 'reverse --remove' "$ADB_LOG" || true)
run_capture drishti_adb_reverse_remove_recorded "$FAKE_ADB" emulator-5554 "$ADB_DIR/record2.txt"
assert_eq "$LAST_RC" 1 "changed mapping removal refused"
[ "$(grep -c 'reverse --remove' "$ADB_LOG" || true)" = "$before_removes" ] ||
  bad "changed mapping triggered an adb remove call"
grep -q 'host-1 tcp:5998 tcp:5974' "$ADB_STATE" || bad "changed mapping was removed"

run_capture drishti_adb_reverse_remove_recorded "$FAKE_ADB" emulator-5554 "$RECORD"
assert_eq "$LAST_RC" 0 "recorded reverse removal"
if grep -q 'tcp:5971 tcp:5971' "$ADB_STATE"; then
  bad "recorded mapping still present after removal"
fi
assert_contains "$(cat "$ADB_LOG")" "reverse --remove tcp:5971" "per-port remove command"
assert_not_contains "$(cat "$ADB_LOG")" "--remove-all" "blanket remove not called"

: > "$ADB_DIR/record3.txt"
sed -i '/tcp:5974/d' "$ADB_STATE"
# Every recorded mapping is removed even when adb consumes stdin.
DRAIN_RECORD="$ADB_DIR/record-drain.txt"
: > "$DRAIN_RECORD"
for port in 5976 5977 2223; do
  run_capture drishti_adb_reverse_add "$FAKE_ADB" emulator-5554 "$port" "$DRAIN_RECORD"
  [ "$LAST_RC" -eq 0 ] || bad "drain test: adding tcp:$port failed: $LAST_OUT"
done
export MOCK_ADB_DRAIN_STDIN=1
run_capture drishti_adb_reverse_remove_recorded "$FAKE_ADB" emulator-5554 "$DRAIN_RECORD" < /dev/null
unset MOCK_ADB_DRAIN_STDIN
[ "$LAST_RC" -eq 0 ] || bad "drain test: removal failed: $LAST_OUT"
for port in 5976 5977 2223; do
  if grep -q "tcp:$port tcp:$port" "$ADB_STATE"; then
    bad "drain test: tcp:$port left behind when adb consumes stdin"
  fi
done

MOCK_ADB_ADD_DROP=1 run_capture drishti_adb_reverse_add "$FAKE_ADB" emulator-5554 5980 "$ADB_DIR/record3.txt"
assert_eq "$LAST_RC" 1 "reverse add verification failure"
grep -qx 'tcp:5980' "$ADB_DIR/record3.txt" && bad "unverified mapping was recorded"
assert_contains "$(cat "$ADB_LOG")" "reverse --remove tcp:5980" "failed add rolled back"
run_capture drishti_adb_reverse_remove_recorded "$FAKE_ADB" emulator-5554 "$ADB_DIR/missing.txt"
assert_eq "$LAST_RC" 0 "missing reverse record is a no-op"

LOCAL_KEY="$ADB_DIR/client_ed25519"
printf 'dummy-key\n' > "$LOCAL_KEY"
chmod 600 "$LOCAL_KEY"
PATH="$ADB_DIR/bin:$PATH" run_capture drishti_adb_push "$FAKE_ADB" emulator-5554 "$LOCAL_KEY" /data/local/tmp/dvnc_ed25519
assert_eq "$LAST_RC" 0 "windows-path guarded push"
assert_contains "$(tail -1 "$ADB_LOG")" 'push C:\mock\client_ed25519 /data/local/tmp/dvnc_ed25519' "windows push path conversion"

for target in /sdcard/key /data/local/tmp/../key /data/local/tmp/sub/key /data/local/tmp/; do
  before_count=$(wc -l < "$ADB_LOG")
  run_capture drishti_adb_push "$FAKE_ADB" emulator-5554 "$LOCAL_KEY" "$target"
  [ "$LAST_RC" -ne 0 ] || bad "unsafe push target accepted: $target"
  [ "$(wc -l < "$ADB_LOG")" = "$before_count" ] || bad "unsafe push invoked adb: $target"
done

: > "$MOCK_KEY_MARKER"
run_capture drishti_adb_verify_test_key_absent "$FAKE_ADB" emulator-5554
assert_eq "$LAST_RC" 1 "present test key detected"
run_capture drishti_adb_cleanup_pushed_test_key "$FAKE_ADB" emulator-5554
assert_eq "$LAST_RC" 0 "exact pushed-key cleanup"
[ -e "$MOCK_KEY_MARKER" ] && bad "key marker still present after cleanup"
assert_contains "$(cat "$ADB_LOG")" "shell rm -f -- /data/local/tmp/dvnc_ed25519" "exact cleanup command"
run_capture drishti_adb_verify_test_key_absent "$FAKE_ADB" emulator-5554
assert_eq "$LAST_RC" 0 "absent test key verified"
export MOCK_ADB_OFFLINE=1
run_capture drishti_adb_verify_test_key_absent "$FAKE_ADB" emulator-5554
assert_eq "$LAST_RC" 2 "offline adb cannot verify key absence"
unset MOCK_ADB_OFFLINE
: > "$MOCK_KEY_MARKER"
before_count=$(wc -l < "$ADB_LOG")
run_capture drishti_adb_checked "$FAKE_ADB" emulator-5554 shell rm -f -- /data/local/tmp/dvnc_ed25519
assert_eq "$LAST_RC" 2 "generic guard still rejects exact-path shell rm"
[ "$(wc -l < "$ADB_LOG")" = "$before_count" ] || bad "generic rm guard invoked adb"

# ============================================================ fixture stop/start

REPO="$TMP/fixture-repo"
mkdir -p "$REPO"
cp -R "$ROOT/scripts" "$REPO/scripts"
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"
export DRISHTI_FIXTURE_ROOT="$REPO"

STATE="$REPO/build/vnc-servers"
mkdir -p "$REPO/build"
fixture_create_state "$STATE"
[ "$(stat -c '%a' "$STATE")" = "700" ] || bad "fixture state not 0700"
[ "$(stat -c '%a' "$STATE/owner")" = "600" ] || bad "fixture owner file not 0600"

sleep 60 &
sleep_pid=$!
fixture_record_pid "$STATE" demo "$sleep_pid" || bad "record pid"
[ "$(stat -c '%a' "$STATE/pids.tsv")" = "600" ] || bad "fixture pids.tsv not 0600"
fixture_pid_matches "$sleep_pid" "$(fixture_pid_starttime "$sleep_pid")" "$(fixture_pid_cmdline "$sleep_pid")" ||
  bad "recorded process metadata did not match"
fixture_pid_matches "$sleep_pid" "1" "sleep 60" && bad "mismatched starttime accepted"

if fixture_launch_recorded "$STATE" launched "$TMP/launch.log" sleep 60; then
  launched_pid=$(awk -F'\t' '$1=="launched" {print $2}' "$STATE/pids.tsv")
  [ -n "$launched_pid" ] || bad "fixture_launch_recorded did not record pid"
  [ -d "/proc/$launched_pid" ] || bad "fixture_launch_recorded process not running"
  [ "$(stat -c '%a' "$STATE/pids.tsv")" = "600" ] || bad "launch pids.tsv not 0600"
else
  bad "fixture_launch_recorded failed"
  launched_pid=""
fi

run_capture env DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 0 "stop-vnc clean shutdown"
if kill -0 "$sleep_pid" 2>/dev/null; then
  bad "recorded VNC process survived stop"
  kill "$sleep_pid" 2>/dev/null || true
fi
if [ -n "${launched_pid:-}" ] && kill -0 "$launched_pid" 2>/dev/null; then
  bad "launched fixture process survived stop"
  kill "$launched_pid" 2>/dev/null || true
fi
[ -e "$STATE" ] && bad "VNC state directory remains after stop"
run_capture env DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 0 "stop-vnc idempotent second run"

sleep 60 &
unrecorded_pid=$!
mkdir -p "$STATE"
printf 'owner-uid=%s\n' "$(id -u)" > "$STATE/owner"
printf 'demo\t%s\t%s\t1\tsleep 60\n' "$unrecorded_pid" "$unrecorded_pid" > "$STATE/pids.tsv"
run_capture env DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 0 "stop-vnc mismatched metadata skipped"
kill -0 "$unrecorded_pid" 2>/dev/null || bad "stop-vnc killed a process whose metadata did not match"
kill "$unrecorded_pid" 2>/dev/null || true
[ -e "$STATE" ] && bad "ignored stale process state not removed"

mkdir -p "$STATE"
printf 'owner-uid=999999\n' > "$STATE/owner"
run_capture env DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 1 "stop-vnc refuses foreign owner metadata"
[ -d "$STATE" ] || bad "stop-vnc removed foreign-owned state"
rm -rf "$STATE"

STATE_DIR="$REPO/build/vnc-symlink-target"
mkdir -p "$STATE_DIR"
ln -s "$STATE_DIR" "$STATE"
run_capture env DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 1 "stop-vnc refuses symlinked state"
[ -L "$STATE" ] || bad "stop-vnc removed symlink state"
rm -f "$STATE"

# Mock ss reports a lingering listener after stop -> cleanup must fail and keep state.
mkdir -p "$TMP/mockbin"
cat > "$TMP/mockbin/ss" <<'E2_SS'
#!/usr/bin/env bash
echo "State Recv-Q Send-Q Local Address:Port Peer Address:Port Process"
if [ -n "${MOCK_SS_PORT:-}" ]; then
  echo "LISTEN 0 128 127.0.0.1:${MOCK_SS_PORT} 0.0.0.0:* users:((\"fixture\",pid=1,fd=3))"
fi
E2_SS
chmod +x "$TMP/mockbin/ss"
fixture_create_state "$STATE"
sleep 60 &
spid=$!
fixture_record_pid "$STATE" demo "$spid"
run_capture env PATH="$TMP/mockbin:$PATH" DRISHTI_FIXTURE_ROOT="$REPO" MOCK_SS_PORT=5971 \
  bash "$REPO/scripts/stop-vnc-servers.sh"
assert_eq "$LAST_RC" 1 "stop-vnc fails when fixture port still listening"
[ -d "$STATE" ] || bad "stop-vnc discarded state after failed listener check"
rm -rf "$STATE"

# VNC start refusals (before any fixture process/state mutation).
run_capture env -u VNC_PASSWORD DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/start-vnc-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-vnc succeeded without VNC_PASSWORD"
assert_contains "$LAST_OUT" "VNC_PASSWORD" "start-vnc missing credential message"
[ -e "$REPO/build/vnc-servers" ] && bad "start-vnc created state without password"
rm -rf "$REPO/build/vnc-servers"
mkdir -p "$REPO/build/vnc-servers"
run_capture env VNC_PASSWORD=throwaway-vnc-value DRISHTI_FIXTURE_ROOT="$REPO" \
  bash "$REPO/scripts/start-vnc-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-vnc accepted stale state"
assert_not_contains "$LAST_OUT" "throwaway-vnc-value" "VNC secret leaked in refusal output"
rm -rf "$REPO/build/vnc-servers"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SS_PORT=5971 VNC_PASSWORD=throwaway-vnc-value \
  DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/start-vnc-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-vnc accepted occupied port"
assert_contains "$LAST_OUT" "port 5971" "start-vnc port conflict message"
[ -e "$REPO/build/vnc-servers" ] && bad "start-vnc created state on port conflict"

# SSH start refusals.
SSH_STATE="$REPO/build/ssh-servers"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SS_PORT=5999 SSH_PASSWORD=throwaway-ssh-value \
  SSH_KEY_PASSPHRASE=throwaway-pass-value DRISHTI_FIXTURE_ROOT="$REPO" \
  bash "$REPO/scripts/start-ssh-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-ssh accepted occupied refused-forward port 5999"
assert_not_contains "$LAST_OUT" "throwaway-ssh-value" "SSH password leaked in refusal"
assert_not_contains "$LAST_OUT" "throwaway-pass-value" "SSH passphrase leaked in refusal"
[ -e "$SSH_STATE" ] && bad "start-ssh created state on port conflict"

cat > "$TMP/mockbin/id" <<'E2_ID'
#!/usr/bin/env bash
if [ "${1:-}" = "-u" ] && [ "${2:-}" = "dvncpw" ] && [ "${MOCK_ACCOUNT_EXISTS:-0}" = "1" ]; then
  echo 1001
  exit 0
fi
exec /usr/bin/id "$@"
E2_ID
chmod +x "$TMP/mockbin/id"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_ACCOUNT_EXISTS=1 SSH_PASSWORD=throwaway-ssh-value \
  SSH_KEY_PASSPHRASE=throwaway-pass-value DRISHTI_FIXTURE_ROOT="$REPO" \
  bash "$REPO/scripts/start-ssh-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-ssh accepted pre-existing account"
assert_contains "$LAST_OUT" "already exists" "start-ssh pre-existing account message"
[ -e "$SSH_STATE" ] && bad "start-ssh created state with pre-existing account"

cat > "$TMP/mockbin/pgrep" <<'E2_PGREP'
#!/usr/bin/env bash
exit "${MOCK_PGREP_RC:-1}"
E2_PGREP
chmod +x "$TMP/mockbin/pgrep"
rm -f "$TMP/mockbin/id"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_PGREP_RC=0 SSH_PASSWORD=throwaway-ssh-value \
  SSH_KEY_PASSPHRASE=throwaway-pass-value DRISHTI_FIXTURE_ROOT="$REPO" \
  bash "$REPO/scripts/start-ssh-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-ssh accepted running system sshd"
assert_contains "$LAST_OUT" "already running" "start-ssh sshd-running message"
rm -f "$TMP/mockbin/pgrep"

cat > "$TMP/mockbin/systemctl" <<'E2_SYSTEMCTL'
#!/usr/bin/env bash
if [ "${MOCK_SYSTEMCTL_ACTIVE:-0}" = "1" ]; then exit 0; fi
exit 1
E2_SYSTEMCTL
chmod +x "$TMP/mockbin/systemctl"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SYSTEMCTL_ACTIVE=1 SSH_PASSWORD=throwaway-ssh-value \
  SSH_KEY_PASSPHRASE=throwaway-pass-value DRISHTI_FIXTURE_ROOT="$REPO" \
  bash "$REPO/scripts/start-ssh-servers.sh"
[ "$LAST_RC" -ne 0 ] || bad "start-ssh accepted active ssh systemd unit"
assert_contains "$LAST_OUT" "system unit" "start-ssh systemd-unit message"
rm -f "$TMP/mockbin/systemctl"

# SSH stop only stops recorded processes and removes recorded created accounts.
SSH_STATE="$REPO/build/ssh-servers"
mkdir -p "$REPO/build"
fixture_create_state "$SSH_STATE"
sleep 60 &
sshd_pid=$!
fixture_record_pid "$SSH_STATE" sshd-a "$sshd_pid"
printf 'dvncpw\n' > "$SSH_STATE/created-accounts"
chmod 600 "$SSH_STATE/created-accounts"
printf 'preexisting\n' > "$SSH_STATE/run-sshd-state"
: > "$TMP/account-dvncpw-exists"
cat > "$TMP/mockbin/id" <<'E2_ID2'
#!/usr/bin/env bash
if [ "${1:-}" = "-u" ] && [ "${2:-}" = "dvncpw" ]; then
  [ -e "$TMP/account-dvncpw-exists" ] && { echo 1001; exit 0; }
  exit 1
fi
exec /usr/bin/id "$@"
E2_ID2
chmod +x "$TMP/mockbin/id"
cat > "$TMP/mockbin/sudo" <<'E2_SUDO'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$MOCK_SUDO_LOG"
if [ "${1:-}" = "userdel" ] && [ "${MOCK_USERDEL_FAIL:-0}" = "1" ]; then
  exit 1
fi
exec "$@"
E2_SUDO
chmod +x "$TMP/mockbin/sudo"
cat > "$TMP/mockbin/userdel" <<'E2_USERDEL'
#!/usr/bin/env bash
printf '%s\n' "$*" >> "$MOCK_USERDEL_LOG"
rm -f "$TMP/account-dvncpw-exists"
E2_USERDEL
chmod +x "$TMP/mockbin/userdel"
SUDO_LOG="$TMP/sudo.log"
USERDEL_LOG="$TMP/userdel.log"
: > "$SUDO_LOG"
: > "$USERDEL_LOG"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SUDO_LOG="$SUDO_LOG" MOCK_USERDEL_LOG="$USERDEL_LOG" \
  DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-ssh-servers.sh"
assert_eq "$LAST_RC" 0 "stop-ssh clean shutdown"
kill -0 "$sshd_pid" 2>/dev/null && bad "recorded sshd process survived stop"
[ -e "$SSH_STATE" ] && bad "SSH state remains after clean stop"
grep -q -- '-r dvncpw' "$USERDEL_LOG" || bad "recorded created account not removed"
grep -q 'userdel -r dvncpw' "$SUDO_LOG" || bad "userdel not invoked with privilege helper"
grep -q 'kill -TERM' "$SUDO_LOG" || bad "recorded sshd not terminated via privileged helper"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SUDO_LOG="$SUDO_LOG" MOCK_USERDEL_LOG="$USERDEL_LOG" \
  DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-ssh-servers.sh"
assert_eq "$LAST_RC" 0 "stop-ssh idempotent second run"

# userdel failure keeps state metadata for retry; retry removes the account.
fixture_create_state "$SSH_STATE"
: > "$TMP/account-dvncpw-exists"
printf 'dvncpw\n' > "$SSH_STATE/created-accounts"
printf 'preexisting\n' > "$SSH_STATE/run-sshd-state"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SUDO_LOG="$SUDO_LOG" MOCK_USERDEL_LOG="$USERDEL_LOG" \
  MOCK_USERDEL_FAIL=1 DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-ssh-servers.sh"
assert_eq "$LAST_RC" 1 "stop-ssh reports userdel failure"
[ -d "$SSH_STATE" ] || bad "stop-ssh dropped state after userdel failure"
run_capture env PATH="$TMP/mockbin:$PATH" MOCK_SUDO_LOG="$SUDO_LOG" MOCK_USERDEL_LOG="$USERDEL_LOG" \
  DRISHTI_FIXTURE_ROOT="$REPO" bash "$REPO/scripts/stop-ssh-servers.sh"
assert_eq "$LAST_RC" 0 "stop-ssh retry succeeds"
[ -e "$TMP/account-dvncpw-exists" ] && bad "retry did not remove account marker"

# ============================================================ SSH key helper

note
KEY="$TMP/encrypted_ed25519"
SECRET="pass-$RANDOM-$RANDOM"
run_capture env SSH_KEY_PASSPHRASE="$SECRET" \
  "$ROOT/scripts/lib/ssh-keygen-encrypted.sh" "$KEY" "test-comment"
assert_eq "$LAST_RC" 0 "encrypted key generated via forced askpass"
[ "$(stat -c '%a' "$KEY")" = "600" ] || bad "client key not 0600"
ssh-keygen -y -P '' -f "$KEY" >/dev/null 2>&1 && bad "generated key has no passphrase"
run_capture env -u DV_ASKPASS_SECRET "$ROOT/scripts/lib/ssh-askpass.sh"
assert_eq "$LAST_RC" 1 "askpass fails without secret env"
run_capture env DV_ASKPASS_SECRET="$SECRET" "$ROOT/scripts/lib/ssh-askpass.sh"
assert_eq "$LAST_OUT" "$SECRET" "askpass prints env secret"
printf '%s' "$SECRET" > "$TMP/askpass.secret"
chmod 600 "$TMP/askpass.secret"
run_capture env -u DV_ASKPASS_SECRET DV_ASKPASS_SECRET_FILE="$TMP/askpass.secret" \
  "$ROOT/scripts/lib/ssh-askpass.sh"
assert_eq "$LAST_OUT" "$SECRET" "askpass prints file secret"
rm -f "$TMP/askpass.secret"
if [ -n "$(find "$TMP" -maxdepth 1 -name '.askpass.*' -print -quit)" ]; then
  bad "askpass secret file was not cleaned up"
fi

# ==================================================== pipefail-safe output check

note
run_capture fixture_command_output_contains '-passwdfile' \
  bash -c 'printf "x11vnc help -passwdfile\n"; for ((i=0; i<5000; i++)); do printf "padding %05d ................................................\n" "$i"; done; exit 7'
assert_eq "$LAST_RC" 0 "command output helper tolerates long/non-zero help"
run_capture fixture_command_output_contains '-passwdfile' \
  bash -c 'printf "x11vnc help without the flag\n"'
assert_eq "$LAST_RC" 1 "command output helper reports missing literal"

if [ "$FAILURES" -ne 0 ]; then
  echo "dv10-e2 fixture/adb tests: $FAILURES failure(s)" >&2
  exit 1
fi
echo "dv10-e2 fixture/adb tests: all checks passed"
exit 0
