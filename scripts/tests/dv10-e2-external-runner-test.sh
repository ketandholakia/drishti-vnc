#!/usr/bin/env bash
# Mocked, non-privileged tests for scripts/run-external-qualification.sh.
# Uses fake adb/ss/powershell/xclip/wslpath commands and temporary fixture
# state; never runs real fixtures, touches a device, or changes host state.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
TMP=$(mktemp -d "${TMPDIR:-/tmp}/dv10-e2-runner-test.XXXXXX")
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
mkdir -p "$REPO/build" "$TMP/bin" "$TMP/x11" "$TMP/x11lock"
cp -R "$ROOT/scripts" "$REPO/scripts"
chmod +x "$REPO/scripts/"*.sh "$REPO/scripts/lib/"*.sh

VNC_STATE="$REPO/build/vnc-servers"
SSH_STATE="$REPO/build/ssh-servers"
mkdir -p "$VNC_STATE" "$SSH_STATE"
chmod 700 "$VNC_STATE" "$SSH_STATE"
: > "$VNC_STATE/pids.tsv"
: > "$SSH_STATE/pids.tsv"
printf 'dummy-key\n' > "$SSH_STATE/client_ed25519"
chmod 600 "$SSH_STATE/client_ed25519"
EVENTS="$VNC_STATE/tigervnc.events"
: > "$EVENTS"

VNC_SECRET="Thr0w-Vnc-$RANDOM$RANDOM"
SSH_SECRET="Thr0w-Ssh-$RANDOM$RANDOM"
KEY_SECRET="Thr0w-Key-$RANDOM$RANDOM"
export VNC_SECRET SSH_SECRET KEY_SECRET

# ---------------------------------------------------------------- mock commands

cat > "$TMP/bin/wslpath" <<'MOCK_WSLPATH'
#!/usr/bin/env bash
printf 'C:\\mock\\%s\n' "$(basename "${2:-file}")"
MOCK_WSLPATH
chmod +x "$TMP/bin/wslpath"

cat > "$TMP/bin/ss" <<'MOCK_SS'
#!/usr/bin/env bash
echo "State Recv-Q Send-Q Local Address:Port Peer Address:Port Process"
ports=${MOCK_SS_PORTS:-"5971 5972 5973 5974 5975 5976 5977 5978 2222 2223"}
for port in $ports; do
  addr="127.0.0.1"
  if [ -n "${MOCK_SS_BAD_PORT:-}" ] && [ "$port" = "$MOCK_SS_BAD_PORT" ]; then
    addr="0.0.0.0"
  fi
  echo "LISTEN 0 128 ${addr}:${port} 0.0.0.0:* users:((\"mock\",pid=1,fd=3))"
done
if [ "${MOCK_SS_5999:-0}" = "1" ]; then
  echo "LISTEN 0 128 127.0.0.1:5999 0.0.0.0:* users:((\"mock\",pid=1,fd=3))"
fi
MOCK_SS
chmod +x "$TMP/bin/ss"

cat > "$TMP/bin/powershell.exe" <<'MOCK_PS'
#!/usr/bin/env bash
if [ "${MOCK_PS_FAIL:-0}" = "1" ]; then
  echo "FAIL	5971	forced failure"
  exit 1
fi
for port in 5971 5972 5973 5974 5975 5976 5977 5978; do
  printf 'PASS\t%s\tRFB 003.008\r\n' "$port"
done
for port in 2222 2223; do
  printf 'PASS\t%s\tSSH-2.0-OpenSSH_9.6\r\n' "$port"
done
MOCK_PS
chmod +x "$TMP/bin/powershell.exe"

cat > "$TMP/bin/xclip" <<'MOCK_XCLIP'
#!/usr/bin/env bash
if [ "${1:-}" = "-o" ]; then
  [ -e "${MOCK_CLIP_TOKEN_FILE:-/nonexistent}" ] || exit 1
  p=$PPID
  for _ in $(seq 1 20); do
    [ -r "/proc/$p/cmdline" ] || break
    cmd=$(tr '\0' ' ' < "/proc/$p/cmdline" 2>/dev/null || true)
    tok=""
    if [[ "$cmd" =~ drishti-phone-clip-[0-9TZ-]+ ]]; then
      tok=${BASH_REMATCH[0]}
    fi
    if [ -n "$tok" ]; then
      printf '%s' "$tok"
      exit 0
    fi
    p=$(ps -o ppid= -p "$p" 2>/dev/null | tr -d ' ')
    [ -n "$p" ] && [ "$p" -gt 1 ] || break
  done
  exit 1
fi
sleep 0.05
exit 0
MOCK_XCLIP
chmod +x "$TMP/bin/xclip"

cat > "$TMP/bin/fake-adb.exe" <<'MOCK_ADB'
#!/usr/bin/env python3
import os
import sys

state = os.environ["MOCK_ADB_STATE"]
marker = os.environ["MOCK_ADB_KEY"]
log = os.environ["MOCK_ADB_LOG"]
events = os.environ.get("MOCK_EVENTS_FILE", "")

args = sys.argv[1:]
def logline(text):
    with open(log, "a", encoding="utf-8") as fh:
        fh.write(text + "\n")

if args and args[0] == "-s":
    serial = args[1] if len(args) > 1 else ""
    args = args[2:]
else:
    serial = ""

def state_lines():
    if not os.path.exists(state):
        return []
    with open(state, encoding="utf-8") as fh:
        return [line.rstrip("\n") for line in fh if line.strip()]

def write_state(lines):
    with open(state, "w", encoding="utf-8") as fh:
        for line in lines:
            fh.write(line + "\n")

def read_marker():
    return os.path.exists(marker)

def set_marker(value):
    if value:
        with open(marker, "w", encoding="utf-8") as fh:
            fh.write("present\n")
    else:
        try:
            os.remove(marker)
        except FileNotFoundError:
            pass

if not args:
    sys.exit(0)

if args[0] == "version":
    print("Android Debug Bridge version 1.0.41")
    sys.exit(0)

if args[0] == "get-state":
    print("device")
    sys.exit(0)

if args[0] == "reverse":
    sub = args[1] if len(args) > 1 else ""
    if sub == "--list":
        if os.environ.get("MOCK_ADB_LIST_FAIL", "0") == "1":
            sys.exit(1)
        for line in state_lines():
            print(line)
        sys.exit(0)
    if sub == "--remove-all":
        logline("reverse --remove-all")
        sys.exit(99)
    if sub == "--remove":
        port = args[2] if len(args) > 2 else ""
        logline("reverse --remove " + port)
        if os.environ.get("MOCK_ADB_REMOVE_FAIL", "0") == "1":
            sys.exit(1)
        keep = []
        for line in state_lines():
            parts = line.split()
            if len(parts) >= 3 and parts[2] == port:
                continue
            keep.append(line)
        write_state(keep)
        sys.exit(0)
    if sub.startswith("tcp:"):
        guest = args[2] if len(args) > 2 else sub
        logline("reverse " + sub + " " + guest)
        if os.environ.get("MOCK_ADB_ADD_DROP_PORT", "") == sub.split(":", 1)[1]:
            sys.exit(0)
        with open(state, "a", encoding="utf-8") as fh:
            fh.write(f"host-1 {sub} {guest}\n")
        sys.exit(0)
    sys.exit(0)

if args[0] == "push":
    logline("push " + (args[1] if len(args) > 1 else "") + " " +
            (args[2] if len(args) > 2 else ""))
    set_marker(True)
    sys.exit(0)

if args[0] == "logcat":
    if "-c" in args:
        sys.exit(0)
    if "-s" in args and any("DrishtiPerf" in a for a in args):
        for enc in ("tight", "zrle"):
            print(f"01-01 00:00:00.000 1 1 I DrishtiPerf: PERF_START encoding={enc}")
            print(f"01-01 00:00:01.000 1 1 I DrishtiPerf: frame=1 update_to_screen=12.0ms fps=10.0")
            print(f"01-01 00:00:02.000 1 1 I DrishtiPerf: frame=2 update_to_screen=14.0ms fps=10.0")
            print(f"01-01 00:00:03.000 1 1 I DrishtiPerf: PERF_END encoding={enc}")
        sys.exit(0)
    print("01-01 00:00:00.000 1 1 I Drishti: clean logcat line")
    sys.exit(0)

if args[0] == "shell":
    cmd = args[1:]
    if cmd[:2] == ["getprop", "ro.build.version.sdk"]:
        print("37")
        sys.exit(0)
    if cmd[:2] == ["dumpsys", "package"]:
        print("android.permission.ACCESS_LOCAL_NETWORK: granted=true, flags=[ USER_SET ]")
        sys.exit(0)
    if cmd[:1] == ["pm"]:
        sys.exit(0)
    if cmd[:3] == ["test", "-e", "/data/local/tmp/dvnc_ed25519"]:
        sys.exit(0 if read_marker() else 1)
    if cmd[:1] == ["rm"]:
        set_marker(False)
        logline("shell rm " + " ".join(cmd[1:]))
        sys.exit(0)
    if cmd[:1] == ["timeout"] and "nc" in cmd:
        port = cmd[-1]
        if os.environ.get("MOCK_BAD_BANNER_PORT", "") == port:
            print("BROKEN")
            sys.exit(0)
        if port in ("2222", "2223"):
            print("SSH-2.0-OpenSSH_9.6")
        else:
            print("RFB 003.008")
        sys.exit(0)
    if cmd[:2] == ["am", "instrument"]:
        cls = ""
        argmap = {}
        i = 0
        while i < len(cmd):
            if cmd[i] == "-e" and i + 2 < len(cmd):
                key, val = cmd[i + 1], cmd[i + 2]
                if key == "class":
                    cls = val
                argmap[key] = val
                i += 3
            else:
                i += 1
        logline("instrument " + cls)
        if events and cls.endswith("ConnectionFlowUiTest"):
            with open(events, "a", encoding="utf-8") as fh:
                fh.write('keysym 0x61, a\nkeysym 0x62, b\nkeysym 0x63, c\nkeysym 0x31, 1\n')
        token_file = os.environ.get("MOCK_CLIP_TOKEN_FILE", "")
        if token_file and cls.endswith("ClipboardOutgoingInstrumentedTest"):
            with open(token_file, "w", encoding="utf-8") as fh:
                fh.write("ready\n")
        counts = {
            "ClipboardIncomingInstrumentedTest": 1,
            "ClipboardOutgoingInstrumentedTest": 1,
            "ConnectionFlowUiTest": 1,
            "SecretLeakInstrumentedTest": 1,
            "SecurityInstrumentedTest": 3,
            "SshTunnelInstrumentedTest": 3,
            "VncSessionInstrumentedTest": 2,
            "PerfInstrumentedTest": 2,
        }
        short = cls.rsplit(".", 1)[-1]
        count = counts.get(short, 0)
        secret = argmap.get("vncPassword", "")
        if secret:
            print("raw log line vncPassword=" + secret)
        mode = os.environ.get("MOCK_CLASS_MODE", "success")
        for n in range(count):
            print(f"INSTRUMENTATION_STATUS: class={cls}")
            print(f"INSTRUMENTATION_STATUS: test=test{n}")
            print("INSTRUMENTATION_STATUS_CODE: 1")
            if mode == "skip" and n == 0:
                print("INSTRUMENTATION_STATUS_CODE: -3")
            else:
                print("INSTRUMENTATION_STATUS_CODE: 0")
        print(f"OK ({count} test{'s' if count != 1 else ''})")
        print("INSTRUMENTATION_CODE: -1")
        sys.exit(0)
    sys.exit(0)

sys.exit(0)
MOCK_ADB
chmod +x "$TMP/bin/fake-adb.exe"

# ---------------------------------------------------------------- test cases

write_state_default() {
  printf 'host-9 tcp:5000 tcp:5000\n' > "$TMP/reverse.state"
  : > "$TMP/adb.log"
  rm -f "$TMP/key.present" "$TMP/clip.token.ready"
}

run_external() { # <out-dir> [env assignments...]
  local out=$1
  shift
  LAST_OUT=$(env \
    PATH="$TMP/bin:$PATH" \
    ADB_BIN="$TMP/bin/fake-adb.exe" \
    ANDROID_SERIAL=emulator-5554 \
    VNC_PASSWORD="$VNC_SECRET" \
    SSH_PASSWORD="$SSH_SECRET" \
    SSH_KEY_PASSPHRASE="$KEY_SECRET" \
    OUT_DIR="$out" \
    WINDOWS_POWERSHELL_EXE="$TMP/bin/powershell.exe" \
    MOCK_ADB_STATE="$TMP/reverse.state" \
    MOCK_ADB_KEY="$TMP/key.present" \
    MOCK_ADB_LOG="$TMP/adb.log" \
    MOCK_EVENTS_FILE="$EVENTS" \
    MOCK_CLIP_TOKEN_FILE="$TMP/clip.token.ready" \
    DRISHTI_X11_DIR="$TMP/x11" \
    DRISHTI_X11_LOCK_DIR="$TMP/x11lock" \
    TMPDIR="$TMP" \
    "$@" bash "$REPO/scripts/run-external-qualification.sh" 2>&1)
  LAST_RC=$?
}

# Success: all 8 classes / 14 methods, topology pass, cleanup pass.
write_state_default
OUT_OK="$TMP/out-ok"
run_external "$OUT_OK"
assert_eq "$LAST_RC" 0 "successful external run exit code"
assert_contains "$LAST_OUT" "topology validation PASS for ports 5971" "topology pass message"
assert_contains "$LAST_OUT" "cleanup PASS" "cleanup pass message"
[ -f "$OUT_OK/external-summary.json" ] || bad "external summary missing"
if [ -f "$OUT_OK/external-summary.json" ]; then
  python3 - "$OUT_OK/external-summary.json" <<'PY' || bad "external summary not qualified"
import json, sys
data = json.load(open(sys.argv[1]))
assert data["qualified"] is True, data["problems"]
assert data["required_classes"] == 8 and data["required_tests"] == 14
assert data["executed_tests"] == 14 and data["passed"] == 14
assert data["failed"] == 0 and data["skipped"] == 0
PY
fi
[ "$(wc -l < "$OUT_OK/external-results.tsv")" = "15" ] || bad "external results TSV row count"
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse mappings not restored after success"
[ -e "$TMP/key.present" ] && bad "pushed test key marker remains after success"
[ "$(cat "$OUT_OK/cleanup-status.txt" 2>/dev/null)" = "PASS" ] ||
  bad "cleanup status file not PASS"
if grep -R -Fq -- "$VNC_SECRET" "$OUT_OK"; then bad "VNC secret leaked into evidence"; fi
if grep -R -Fq -- "$SSH_SECRET" "$OUT_OK"; then bad "SSH secret leaked into evidence"; fi
if grep -R -Fq -- "$KEY_SECRET" "$OUT_OK"; then bad "key passphrase leaked into evidence"; fi
assert_not_contains "$LAST_OUT" "$VNC_SECRET" "runner output leaked VNC secret"
assert_not_contains "$LAST_OUT" "$SSH_SECRET" "runner output leaked SSH secret"
assert_not_contains "$LAST_OUT" "$KEY_SECRET" "runner output leaked key secret"
if grep -q -- '--remove-all' "$TMP/adb.log"; then bad "blanket reverse removal invoked"; fi
for port in 5971 5972 5973 5974 5975 5976 5977 5978 2222 2223; do
  grep -q "reverse --remove tcp:$port" "$TMP/adb.log" ||
    bad "reverse mapping tcp:$port not removed exactly"
done
grep -q 'shell rm -f -- /data/local/tmp/dvnc_ed25519' "$TMP/adb.log" ||
  bad "pushed key deletion command not observed"
grep -q 'PERF_START encoding=tight' "$OUT_OK/perf/perf-logcat.txt" ||
  bad "perf logcat evidence missing"

# WSL listener topology failure: exit 2 and no host/device mutation.
write_state_default
OUT_BAD_WSL="$TMP/out-bad-wsl"
run_external "$OUT_BAD_WSL" MOCK_SS_BAD_PORT=5971
assert_eq "$LAST_RC" 2 "non-loopback WSL listener exit code"
assert_contains "$(cat "$OUT_BAD_WSL/topology-wsl.txt" 2>/dev/null)" "FAIL" "topology WSL failure recorded"
assert_contains "$LAST_OUT" "TOPOLOGY BLOCKED" "topology blocked message"
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse state changed after WSL topology failure"
[ -e "$TMP/key.present" ] && bad "key marker created on WSL topology failure"
assert_not_contains "$LAST_OUT" "$VNC_SECRET" "WSL failure output leaked secret"

# Windows forwarding failure: exit 2.
write_state_default
OUT_BAD_WIN="$TMP/out-bad-win"
run_external "$OUT_BAD_WIN" MOCK_PS_FAIL=1
assert_eq "$LAST_RC" 2 "Windows forwarding failure exit code"
assert_contains "$(cat "$OUT_BAD_WIN/topology-windows.txt" 2>/dev/null)" "FAIL" "topology Windows failure recorded"
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse state changed after Windows topology failure"

# Conflicting pre-existing reverse mapping: exit 2, no changes.
write_state_default
printf 'host-7 tcp:5971 tcp:5971\n' >> "$TMP/reverse.state"
OUT_CONFLICT="$TMP/out-conflict"
run_external "$OUT_CONFLICT"
assert_eq "$LAST_RC" 2 "pre-existing reverse conflict exit code"
assert_contains "$LAST_OUT" "conflicting pre-existing adb reverse mapping" "reverse conflict message"
grep -qx 'host-7 tcp:5971 tcp:5971' "$TMP/reverse.state" ||
  bad "pre-existing conflicting mapping was removed"
[ "$(grep -c 'tcp:5971' "$TMP/reverse.state")" = "1" ] ||
  bad "conflicting pre-existing mapping altered"

# Device reachability failure after mappings added: cleanup removes only created.
write_state_default
OUT_BAD_DEV="$TMP/out-bad-device"
run_external "$OUT_BAD_DEV" MOCK_BAD_BANNER_PORT=5976
assert_eq "$LAST_RC" 2 "device reachability failure exit code"
assert_contains "$(cat "$OUT_BAD_DEV/topology-device.txt" 2>/dev/null)" "FAIL" "device reachability failure recorded"
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse mappings not restored after device topology failure"
[ "$(cat "$OUT_BAD_DEV/cleanup-status.txt" 2>/dev/null)" = "PASS" ] ||
  bad "cleanup status not PASS after device topology failure"

# Partial reverse-add verification failure: rollback and restore pre-state.
write_state_default
OUT_ADD_FAIL="$TMP/out-add-fail"
run_external "$OUT_ADD_FAIL" MOCK_ADB_ADD_DROP_PORT=5975
assert_eq "$LAST_RC" 2 "reverse add verification failure exit code"
assert_contains "$LAST_OUT" "failed to add reverse mapping tcp:5975" "reverse add failure message"
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse mappings not restored after partial add failure"
if grep -qx 'tcp:5975' "$OUT_ADD_FAIL/reverse-created.txt"; then
  bad "unverified mapping was recorded in reverse-created.txt"
fi

# Skipped test is never a pass: external run exits 1.
write_state_default
OUT_SKIP="$TMP/out-skip"
run_external "$OUT_SKIP" MOCK_CLASS_MODE=skip
assert_eq "$LAST_RC" 1 "skipped required test makes run fail"
if python3 - "$OUT_SKIP/external-summary.json" <<'PY'
import json, sys
data = json.load(open(sys.argv[1]))
assert data["qualified"] is False
assert data["skipped"] > 0
PY
then :; else bad "skipped run summary not marked unqualified"; fi
[ "$(cat "$TMP/reverse.state")" = "host-9 tcp:5000 tcp:5000" ] ||
  bad "reverse mappings not restored after skipped-test run"
[ -e "$TMP/key.present" ] && bad "key marker remains after skipped-test run"

# Cleanup failure is detected and makes the exit non-zero even if tests passed.
write_state_default
OUT_CLEAN_FAIL="$TMP/out-cleanup-fail"
run_external "$OUT_CLEAN_FAIL" MOCK_ADB_REMOVE_FAIL=1
assert_eq "$LAST_RC" 1 "cleanup failure forces non-zero exit"
assert_contains "$LAST_OUT" "cleanup FAIL" "cleanup failure message"
[ "$(cat "$OUT_CLEAN_FAIL/cleanup-status.txt" 2>/dev/null)" = "FAIL" ] ||
  bad "cleanup status file not FAIL"

if [ "$FAILURES" -ne 0 ]; then
  echo "dv10-e2 external runner tests: $FAILURES failure(s)" >&2
  exit 1
fi
echo "dv10-e2 external runner tests: all checks passed"
exit 0
