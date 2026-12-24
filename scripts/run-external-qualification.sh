#!/usr/bin/env bash
# WSL-safe external qualification runner for the 8 classes / 14 methods.
#
# Requires fixtures already started by start-vnc-servers.sh and
# start-ssh-servers.sh, plus explicit ADB_BIN/ANDROID_SERIAL and throwaway
# credentials in the environment. It validates loopback/Windows/device
# topology, adds exact per-port adb reverse mappings, runs each class into a
# fresh private output directory, performs host-side clipboard/key-log/perf/
# secret checks, and always removes only its own reverse mappings/key/processes.
# It does not stop fixtures/accounts (teardown is separate).
set -euo pipefail
umask 077

: "${ADB_BIN:?set ADB_BIN to the approved Windows adb.exe path}"
: "${ANDROID_SERIAL:?set ANDROID_SERIAL to the explicit target serial}"
: "${VNC_PASSWORD:?set VNC_PASSWORD to the throwaway VNC password}"
: "${SSH_PASSWORD:?set SSH_PASSWORD to the throwaway SSH password}"
: "${SSH_KEY_PASSPHRASE:?set SSH_KEY_PASSPHRASE to the throwaway key passphrase}"

VNC_SECRET=$VNC_PASSWORD
SSH_PW_SECRET=$SSH_PASSWORD
SSH_KEY_SECRET=$SSH_KEY_PASSPHRASE
# Keep secrets out of unrelated child environments.
export -n VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE 2>/dev/null || true
unset VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE

ROOT=$(cd "$(dirname "$0")/.." && pwd -P)
# shellcheck source=scripts/lib/adb.sh
. "$ROOT/scripts/lib/adb.sh"
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"

if ! fixture_require_ss; then
  echo "run-external: ss is required to validate fixture listeners" >&2
  exit 2
fi
VNC_HOST=${VNC_HOST:-127.0.0.1}
SSH_HOST=${SSH_HOST:-127.0.0.1}
RUNNER=${ANDROID_TEST_RUNNER:-com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner}
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
OUT_DIR=${OUT_DIR:-"$ROOT/build/device-verification/dv10-external-$STAMP"}
if [ -e "$OUT_DIR" ] && [ -n "$(ls -A "$OUT_DIR" 2>/dev/null || true)" ]; then
  echo "run-external: OUT_DIR is not fresh: $OUT_DIR" >&2
  exit 2
fi
mkdir -p "$OUT_DIR"
chmod 700 "$OUT_DIR"
OUT_DIR=$(cd "$OUT_DIR" && pwd -P)

VNC_STATE=$(fixture_state_path "$ROOT" vnc-servers)
SSH_STATE=$(fixture_state_path "$ROOT" ssh-servers)
if [ ! -d "$VNC_STATE" ] || [ ! -f "$VNC_STATE/pids.tsv" ]; then
  echo "run-external: VNC fixtures are not running/recorded at $VNC_STATE" >&2
  exit 2
fi
if [ ! -d "$SSH_STATE" ] || [ ! -f "$SSH_STATE/pids.tsv" ] ||
   [ ! -f "$SSH_STATE/client_ed25519" ]; then
  echo "run-external: SSH fixtures are not running/recorded at $SSH_STATE" >&2
  exit 2
fi
if ! ADB=$(drishti_adb_resolve_bin); then
  echo "run-external: cannot resolve ADB_BIN: $ADB_BIN" >&2
  exit 2
fi
PYTHON=${PYTHON:-python3}
STATUS=0
KEY_PUSHED=0
REVERSE_RECORD="$OUT_DIR/reverse-created.txt"
REVERSE_BEFORE="$OUT_DIR/reverse-before.txt"
REVERSE_AFTER="$OUT_DIR/reverse-after.txt"
HOST_CHECKS="$OUT_DIR/host-checks.tsv"
: > "$HOST_CHECKS"
chmod 600 "$HOST_CHECKS"

ALL_PORTS=(5971 5972 5973 5974 5975 5976 5977 5978 2222 2223)
# All ten fixture ports are validated end-to-end (including the optional
# 5972/5973 auth variants) so the same per-port path is proven before tests.
REVERSE_PORTS=(5971 5972 5973 5974 5975 5976 5977 5978 2222 2223)
EXPECTED_CLASSES=(
  "com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest:1"
  "com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest:1"
  "com.vittix.drishtivnc.ConnectionFlowUiTest:1"
  "com.vittix.drishtivnc.SecretLeakInstrumentedTest:1"
  "com.vittix.drishtivnc.SecurityInstrumentedTest:3"
  "com.vittix.drishtivnc.SshTunnelInstrumentedTest:3"
  "com.vittix.drishtivnc.VncSessionInstrumentedTest:2"
  "com.vittix.drishtivnc.PerfInstrumentedTest:2"
)

record_host_check() { # <label> <PASS|FAIL> <detail>
  local label=$1 state=$2 detail=$3
  printf '%s\t%s\t%s\n' "$label" "$state" "$detail" >> "$HOST_CHECKS"
  chmod 600 "$HOST_CHECKS" 2>/dev/null || true
  if [ "$state" != "PASS" ]; then
    STATUS=1
    echo "run-external: HOST CHECK FAIL $label: $detail" >&2
  fi
}

adb_clear_logcat() {
  drishti_adb_checked "$ADB" "$ANDROID_SERIAL" logcat -c >/dev/null 2>&1 || true
}

check_logcat_secrets() { # <out-file>
  local out=$1 rc=0
  if ! drishti_adb_checked "$ADB" "$ANDROID_SERIAL" logcat -d 2>/dev/null | \
    VNC_PASSWORD="$VNC_SECRET" SSH_PASSWORD="$SSH_PW_SECRET" \
    SSH_KEY_PASSPHRASE="$SSH_KEY_SECRET" \
    "$PYTHON" "$ROOT/scripts/secret-tools.py" check-logcat --out "$out" \
      VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE
  then
    rc=1
  fi
  chmod 600 "$out" 2>/dev/null || true
  return "$rc"
}

scan_out_secrets() { # <out-file>
  local out=$1 rc=0
  if ! VNC_PASSWORD="$VNC_SECRET" SSH_PASSWORD="$SSH_PW_SECRET" \
    SSH_KEY_PASSPHRASE="$SSH_KEY_SECRET" \
    "$PYTHON" "$ROOT/scripts/secret-tools.py" scan-dir "$OUT_DIR" \
      VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE > "$out" 2>&1
  then
    rc=1
  fi
  chmod 600 "$out" 2>/dev/null || true
  return "$rc"
}

stop_runner_named() { # <name>
  local name=$1 found=0 n pid pgid starttime cmdline rc=0
  [ -f "$OUT_DIR/pids.tsv" ] || return 0
  while IFS=$'\t' read -r n pid pgid starttime cmdline; do
    if [ "$n" = "$name" ]; then
      found=1
      fixture_terminate_recorded "$pid" "$pgid" "$starttime" "$n" \
        "${cmdline:-}" || rc=1
    fi
  done < "$OUT_DIR/pids.tsv"
  [ "$found" -eq 1 ] || return 0
  return "$rc"
}

# ------------------------------------------------------------------- cleanup
CLEANUP_DONE=0
cleanup() {
  local orig_rc=$?
  trap - EXIT INT TERM
  if [ "$CLEANUP_DONE" -eq 1 ]; then
    exit "$orig_rc"
  fi
  CLEANUP_DONE=1
  set +e
  local cleanup_failed=0
  if [ -f "$OUT_DIR/pids.tsv" ]; then
    fixture_stop_recorded_pids "$OUT_DIR" || cleanup_failed=1
  fi
  if [ -f "$REVERSE_RECORD" ]; then
    drishti_adb_reverse_remove_recorded "$ADB" "$ANDROID_SERIAL" \
      "$REVERSE_RECORD" || cleanup_failed=1
  fi
  if ! drishti_adb_reverse_list "$ADB" "$ANDROID_SERIAL" > "$REVERSE_AFTER" 2>&1; then
    cleanup_failed=1
  fi
  chmod 600 "$REVERSE_AFTER" 2>/dev/null
  if [ -f "$REVERSE_BEFORE" ]; then
    if ! diff -u \
      <(sed '/^[[:space:]]*$/d' "$REVERSE_BEFORE" | sort) \
      <(sed '/^[[:space:]]*$/d' "$REVERSE_AFTER" | sort) \
      > "$OUT_DIR/reverse-restore.diff" 2>&1; then
      echo "run-external: reverse mappings did not return to pre-run state" >&2
      cleanup_failed=1
    fi
    chmod 600 "$OUT_DIR/reverse-restore.diff" 2>/dev/null
  fi
  if [ "$KEY_PUSHED" -eq 1 ]; then
    if ! drishti_adb_cleanup_pushed_test_key "$ADB" "$ANDROID_SERIAL"; then
      cleanup_failed=1
    fi
    if ! drishti_adb_verify_test_key_absent "$ADB" "$ANDROID_SERIAL"; then
      cleanup_failed=1
    fi
  fi
  if ! scan_out_secrets "$OUT_DIR/secret-scan.txt"; then
    echo "run-external: raw credential found in evidence artifacts (see secret-scan.txt)" >&2
    cleanup_failed=1
  fi
  if [ "$cleanup_failed" -eq 0 ]; then
    printf 'PASS\n' > "$OUT_DIR/cleanup-status.txt"
    echo "run-external: cleanup PASS (reverse mappings restored, runner processes stopped, key absent, no secrets)"
  else
    printf 'FAIL\n' > "$OUT_DIR/cleanup-status.txt"
    echo "run-external: cleanup FAIL (inspect $OUT_DIR)" >&2
    if [ "$orig_rc" -eq 0 ]; then
      orig_rc=1
    fi
  fi
  chmod 600 "$OUT_DIR/cleanup-status.txt" 2>/dev/null
  if [ "$orig_rc" -eq 0 ] && [ "$cleanup_failed" -ne 0 ]; then
    orig_rc=1
  fi
  exit "$orig_rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# --------------------------------------------------------- topology validation
validate_wsl_listeners() {
  local port rc=0
  {
    echo "port	wsl_listener	status"
    for port in "${ALL_PORTS[@]}"; do
      if fixture_assert_loopback_port "$port" 2>"$OUT_DIR/.wsl-port-$port.err"; then
        echo "$port	127.0.0.1:$port	PASS"
      else
        echo "$port	$(tr '\n' ' ' < "$OUT_DIR/.wsl-port-$port.err")	FAIL"
        rc=1
      fi
      rm -f "$OUT_DIR/.wsl-port-$port.err"
    done
  } > "$OUT_DIR/topology-wsl.txt"
  chmod 600 "$OUT_DIR/topology-wsl.txt"
  if ! fixture_assert_port_closed 5999; then
    echo "5999	unexpected-listener	FAIL" >> "$OUT_DIR/topology-wsl.txt"
    rc=1
  else
    echo "5999	closed	PASS" >> "$OUT_DIR/topology-wsl.txt"
  fi
  return "$rc"
}

validate_windows_forwarding() {
  local ps_exe=${WINDOWS_POWERSHELL_EXE:-}
  if [ -z "$ps_exe" ]; then
    if command -v powershell.exe >/dev/null 2>&1; then
      ps_exe=$(command -v powershell.exe)
    elif [ -x /mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe ]; then
      ps_exe=/mnt/c/Windows/System32/WindowsPowerShell/v1.0/powershell.exe
    fi
  fi
  if [ -z "$ps_exe" ] || [ ! -x "$ps_exe" ]; then
    echo "run-external: Windows powershell.exe is unavailable; cannot validate Windows->WSL forwarding" >&2
    return 2
  fi
  local ps_script b64 rc=0
  ps_script=$(cat <<'PS'
$ErrorActionPreference = 'Stop'
$ports = @(
  @{ Port = 5971; Expect = 'RFB'; Name = 'tigervnc' },
  @{ Port = 5972; Expect = 'RFB'; Name = 'x11vnc' },
  @{ Port = 5973; Expect = 'RFB'; Name = 'tigervnc-none' },
  @{ Port = 5974; Expect = 'RFB'; Name = 'tigervnc-perf' },
  @{ Port = 5975; Expect = 'RFB'; Name = 'tigervnc-x509' },
  @{ Port = 5976; Expect = 'RFB'; Name = 'tigervnc-tls' },
  @{ Port = 5977; Expect = 'RFB'; Name = 'tigervnc-x509-b' },
  @{ Port = 5978; Expect = 'RFB'; Name = 'tigervnc-clip' },
  @{ Port = 2222; Expect = 'SSH-2.0'; Name = 'sshd-a' },
  @{ Port = 2223; Expect = 'SSH-2.0'; Name = 'sshd-b' }
)
$ok = $true
foreach ($p in $ports) {
  $port = $p.Port
  $client = $null
  try {
    $client = New-Object System.Net.Sockets.TcpClient
    $iar = $client.BeginConnect('127.0.0.1', $port, $null, $null)
    if (-not $iar.AsyncWaitHandle.WaitOne(4000)) { throw 'connect timeout' }
    $client.EndConnect($iar)
    $stream = $client.GetStream()
    $stream.ReadTimeout = 2000
    $buf = New-Object byte[] 16
    $read = 0
    $need = $p.Expect.Length
    try {
      while ($read -lt $need) {
        $n = $stream.Read($buf, $read, $buf.Length - $read)
        if ($n -le 0) { break }
        $read += $n
      }
    } catch [System.IO.IOException] {
      # Timeout after a complete/partial banner is handled by the check below.
    }
    if ($read -le 0) { throw 'no banner bytes' }
    $banner = [System.Text.Encoding]::ASCII.GetString($buf, 0, $read).Trim()
    if (-not $banner.StartsWith($p.Expect)) { throw ('unexpected banner: ' + $banner) }
    Write-Output ("PASS`t{0}`t{1}" -f $port, $banner)
  } catch {
    Write-Output ("FAIL`t{0}`t{1}" -f $port, $_.Exception.Message)
    $ok = $false
  } finally {
    if ($client -ne $null) { $client.Close() }
  }
}
if (-not $ok) { exit 1 }
PS
)
  b64=$("$PYTHON" -c 'import base64,sys; print(base64.b64encode(sys.stdin.read().encode("utf-16le")).decode())' <<< "$ps_script")
  if ! "$ps_exe" -NoProfile -NonInteractive -EncodedCommand "$b64" \
    > "$OUT_DIR/topology-windows-raw.txt" 2>&1; then
    rc=1
  fi
  tr -d '\r' < "$OUT_DIR/topology-windows-raw.txt" > "$OUT_DIR/topology-windows.txt"
  rm -f "$OUT_DIR/topology-windows-raw.txt"
  chmod 600 "$OUT_DIR/topology-windows.txt"
  if [ "$rc" -ne 0 ]; then
    echo "run-external: Windows->WSL forwarding validation failed:" >&2
    cat "$OUT_DIR/topology-windows.txt" >&2
    return 2
  fi
  local port
  for port in "${ALL_PORTS[@]}"; do
    if ! grep -Eq "^PASS[[:space:]]+$port[[:space:]]" "$OUT_DIR/topology-windows.txt"; then
      echo "run-external: missing Windows forwarding PASS for port $port" >&2
      return 2
    fi
  done
  return 0
}

validate_device_reachability() {
  local port out expected banner rc=0
  : > "$OUT_DIR/topology-device.txt"
  chmod 600 "$OUT_DIR/topology-device.txt"
  for port in "${ALL_PORTS[@]}"; do
    case "$port" in
      2222|2223) expected="SSH-2.0" ;;
      *) expected="RFB" ;;
    esac
    # Keep stdin open: device nc quits on EOF before it reads the banner.
    out=$(drishti_adb_shell_text "$ADB" "$ANDROID_SERIAL" \
      timeout 3 nc 127.0.0.1 "$port" 2>/dev/null < <(sleep 4)) || true
    banner=$(printf '%s' "$out" | tr '\r\n' '  ' | sed 's/[[:space:]]*$//')
    if [[ "$out" == "$expected"* ]]; then
      printf '%s\t%s\tPASS\t%s\n' "$port" "$expected" "$banner" >> "$OUT_DIR/topology-device.txt"
    else
      printf '%s\t%s\tFAIL\t%s\n' "$port" "$expected" "${banner:-no banner}" >> "$OUT_DIR/topology-device.txt"
      rc=1
    fi
  done
  chmod 600 "$OUT_DIR/topology-device.txt"
  if [ "$rc" -ne 0 ]; then
    echo "run-external: device-side reachability failed:" >&2
    cat "$OUT_DIR/topology-device.txt" >&2
  fi
  return "$rc"
}

echo "run-external: validating topology (evidence: $OUT_DIR)" >&2
if ! validate_wsl_listeners; then
  echo "run-external: TOPOLOGY BLOCKED: WSL listeners are not IPv4 loopback only (see topology-wsl.txt)" >&2
  exit 2
fi
if ! validate_windows_forwarding; then
  echo "run-external: TOPOLOGY BLOCKED: Windows->WSL loopback forwarding failed" >&2
  exit 2
fi

drishti_adb_reverse_list "$ADB" "$ANDROID_SERIAL" > "$REVERSE_BEFORE"
chmod 600 "$REVERSE_BEFORE"
if ! drishti_adb_reverse_check_available "$ADB" "$ANDROID_SERIAL" "${REVERSE_PORTS[@]}"; then
  echo "run-external: TOPOLOGY BLOCKED: conflicting pre-existing adb reverse mapping" >&2
  exit 2
fi
: > "$REVERSE_RECORD"
chmod 600 "$REVERSE_RECORD"
for port in "${REVERSE_PORTS[@]}"; do
  if ! drishti_adb_reverse_add "$ADB" "$ANDROID_SERIAL" "$port" "$REVERSE_RECORD"; then
    echo "run-external: TOPOLOGY BLOCKED: failed to add reverse mapping tcp:$port" >&2
    exit 2
  fi
done
if ! drishti_adb_reverse_mappings "$ADB" "$ANDROID_SERIAL" > "$OUT_DIR/reverse-active.tsv"; then
  echo "run-external: TOPOLOGY BLOCKED: cannot read active reverse mappings" >&2
  exit 2
fi
chmod 600 "$OUT_DIR/reverse-active.tsv"
for port in "${REVERSE_PORTS[@]}"; do
  if ! awk -F'\t' -v hp="tcp:$port" -v gp="tcp:$port" \
    '$1==hp && $2==gp {found=1} END {exit found?0:1}' \
    "$OUT_DIR/reverse-active.tsv"; then
    echo "run-external: TOPOLOGY BLOCKED: reverse mapping tcp:$port missing after add" >&2
    exit 2
  fi
done
if ! validate_device_reachability; then
  echo "run-external: TOPOLOGY BLOCKED: device could not reach fixture port(s)" >&2
  exit 2
fi
echo "run-external: topology validation PASS for ports ${ALL_PORTS[*]}" >&2

# ------------------------------------------------------------- test execution
run_class_group() { # <label> <fqcn> <expected> [extra qualify args...]
  local label=$1 fqcn=$2 expected=$3
  shift 3
  local group_dir="$OUT_DIR/$label"
  if [ -e "$group_dir" ]; then
    echo "run-external: output directory already exists: $group_dir" >&2
    STATUS=1
    return 1
  fi
  echo "run-external: running $label ($fqcn, expected $expected tests)"
  local rc=0
  if ! VNC_PASSWORD="$VNC_SECRET" SSH_PASSWORD="$SSH_PW_SECRET" \
    SSH_KEY_PASSPHRASE="$SSH_KEY_SECRET" \
    "$PYTHON" "$ROOT/scripts/qualify-instrumentation.py" \
      --adb "$ADB" --serial "$ANDROID_SERIAL" --runner "$RUNNER" \
      --out-dir "$group_dir" --fresh-out-dir --preserve-local-network \
      --redact-env VNC_PASSWORD --redact-env SSH_PASSWORD \
      --redact-env SSH_KEY_PASSPHRASE \
      --class "$fqcn" --expect-class "$fqcn:$expected" \
      "$@" > "$OUT_DIR/.runner-$label.log" 2>&1
  then
    rc=1
  fi
  if [ -s "$OUT_DIR/.runner-$label.log" ]; then
    cat "$OUT_DIR/.runner-$label.log"
    chmod 600 "$OUT_DIR/.runner-$label.log" 2>/dev/null || true
  fi
  if [ "$rc" -ne 0 ]; then
    STATUS=1
  fi
  return "$rc"
}

# 1. Clipboard incoming (:78/5978) with xclip feed.
CLIP_PREFIX="drishti-server-clip"
clip_in_group="$OUT_DIR/clipboard-in"
run_clipboard_in() {
  if ! fixture_launch_recorded "$OUT_DIR" "clip-feed" \
    "$OUT_DIR/clip-feed.log" \
    bash -c 'prefix=$1; i=0; while true; do i=$((i+1)); printf "%s-%d" "$prefix" "$i" | DISPLAY=:78 timeout 5 xclip -selection clipboard -loops 1 -silent >/dev/null 2>&1 || true; sleep 0.2; done' \
    _ "$CLIP_PREFIX"; then
    record_host_check clipboard-feed FAIL "failed to launch xclip feed"
    return 1
  fi
  sleep 0.5
  local trc=0
  run_class_group clipboard-in \
    com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest 1 \
    --arg "com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest:vncPort=5978" \
    --arg "com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest:clipboardPrefix=$CLIP_PREFIX" || trc=$?
  if stop_runner_named "clip-feed"; then
    if [ "$trc" -eq 0 ]; then
      record_host_check clipboard-feed PASS "tracked xclip feed stopped after class"
    else
      record_host_check clipboard-feed FAIL "xclip feed stopped after failed class"
    fi
  else
    record_host_check clipboard-feed FAIL "failed to stop xclip feed process"
  fi
  return 0
}
run_clipboard_in || true

# 2. Clipboard outgoing (:78/5978) with xclip watcher.
CLIP_TOKEN="drishti-phone-clip-${STAMP}-$$"
CLIP_OBSERVED="$OUT_DIR/clipboard-out-host.txt"
run_clipboard_out() {
  : > "$CLIP_OBSERVED"
  chmod 600 "$CLIP_OBSERVED"
  if ! fixture_launch_recorded "$OUT_DIR" "clip-watch" \
    "$OUT_DIR/clip-watch.log" \
    bash -c 'token=$1; observed=$2; for _ in $(seq 1 160); do for selection in clipboard primary; do for target in UTF8_STRING STRING; do candidate=$(timeout 2 env DISPLAY=:78 xclip -o -selection "$selection" -target "$target" 2>/dev/null || true); case "$candidate" in *"$token"*) printf "%s" "$candidate" > "$observed"; exit 0;; esac; done; done; sleep 0.5; done; exit 1' \
    _ "$CLIP_TOKEN" "$CLIP_OBSERVED"; then
    record_host_check clipboard-watcher FAIL "failed to launch xclip watcher"
    return 1
  fi
  local trc=0
  run_class_group clipboard-out \
    com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest 1 \
    --arg "com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest:vncPort=5978" \
    --arg "com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest:clipboardToken=$CLIP_TOKEN" || trc=$?
  local i got=""
  for i in $(seq 1 24); do
    got=$(cat "$CLIP_OBSERVED" 2>/dev/null || true)
    case "$got" in *"$CLIP_TOKEN"*) break ;; esac
    sleep 0.25
  done
  if ! stop_runner_named "clip-watch"; then
    record_host_check clipboard-watcher FAIL "failed to stop xclip watcher process"
  fi
  got=$(cat "$CLIP_OBSERVED" 2>/dev/null || true)
  if [ "$trc" -eq 0 ] && [[ "$got" == *"$CLIP_TOKEN"* ]]; then
    record_host_check clipboard-out PASS "phone clipboard token observed on TigerVNC :78"
  else
    record_host_check clipboard-out FAIL "phone clipboard token not observed or class failed"
  fi
  chmod 600 "$CLIP_OBSERVED" 2>/dev/null || true
  return 0
}
run_clipboard_out || true

# 3. UI connection flow + xev key log + logcat secret check (:71/5971).
run_ui() {
  local ui_dir="$OUT_DIR/ui"
  local events="$VNC_STATE/tigervnc.events"
  local offset=0
  local events_ready=0
  if [ -f "$events" ]; then
    offset=$(stat -c '%s' "$events" 2>/dev/null || echo 0)
    events_ready=1
  else
    record_host_check keylog FAIL "missing xev event log at $events"
  fi
  adb_clear_logcat
  local trc=0
  run_class_group ui \
    com.vittix.drishtivnc.ConnectionFlowUiTest 1 \
    --arg "com.vittix.drishtivnc.ConnectionFlowUiTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.ConnectionFlowUiTest:vncPort=5971" \
    --arg-env "com.vittix.drishtivnc.ConnectionFlowUiTest:vncPassword=VNC_PASSWORD" || trc=$?
  if check_logcat_secrets "$ui_dir/logcat.txt"; then
    record_host_check secret-ui PASS "no raw credential in non-adbd logcat after UI class"
  else
    record_host_check secret-ui FAIL "raw credential appeared in non-adbd logcat after UI class"
  fi
  if [ "$events_ready" -eq 1 ]; then
    if "$PYTHON" - "$events" "$offset" "$ui_dir/xev-keys.txt" <<'PY'
import re
import sys
path, offset_s, out_path = sys.argv[1], sys.argv[2], sys.argv[3]
offset = int(offset_s)
with open(path, "rb") as fh:
    fh.seek(offset)
    data = fh.read()
text = data.decode("utf-8", errors="replace")
with open(out_path, "w", encoding="utf-8") as out:
    out.write(text)
missing = []
for key in "abc1":
    code = ord(key)
    pattern = (r'\(%02x\) "%s"' % (code, re.escape(key))) + \
              (r'|keysym 0x%02x, %s\b' % (code, re.escape(key)))
    if not re.search(pattern, text, flags=re.IGNORECASE):
        missing.append(key)
if missing:
    print("missing xev keysyms: " + " ".join(missing))
    sys.exit(1)
print("xev keylog confirmed a,b,c,1")
PY
    then
      record_host_check keylog PASS "xev key log contains a,b,c,1"
    else
      record_host_check keylog FAIL "xev key log missing one or more of a,b,c,1"
    fi
  fi
  chmod 600 "$ui_dir/xev-keys.txt" 2>/dev/null || true
  return 0
}
run_ui || true

# 4. Secret leak class (:71/5971).
run_secret() {
  adb_clear_logcat
  run_class_group secret \
    com.vittix.drishtivnc.SecretLeakInstrumentedTest 1 \
    --arg "com.vittix.drishtivnc.SecretLeakInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.SecretLeakInstrumentedTest:vncPort=5971" \
    --arg-env "com.vittix.drishtivnc.SecretLeakInstrumentedTest:vncPassword=VNC_PASSWORD" || true
  if check_logcat_secrets "$OUT_DIR/secret/logcat.txt"; then
    record_host_check secret-logcat PASS "no raw credential in non-adbd logcat after SecretLeak class"
  else
    record_host_check secret-logcat FAIL "raw credential appeared in non-adbd logcat after SecretLeak class"
  fi
  return 0
}
run_secret || true

# 5. TLS / VeNCrypt security class (5975/5977/5976/5971).
run_tls() {
  adb_clear_logcat
  run_class_group tls \
    com.vittix.drishtivnc.SecurityInstrumentedTest 3 \
    --arg "com.vittix.drishtivnc.SecurityInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.SecurityInstrumentedTest:vncPort=5975" \
    --arg "com.vittix.drishtivnc.SecurityInstrumentedTest:vncChangedCertPort=5977" \
    --arg "com.vittix.drishtivnc.SecurityInstrumentedTest:vncTlsVncPort=5976" \
    --arg "com.vittix.drishtivnc.SecurityInstrumentedTest:vncPlainPort=5971" \
    --arg-env "com.vittix.drishtivnc.SecurityInstrumentedTest:vncPassword=VNC_PASSWORD" || true
  if check_logcat_secrets "$OUT_DIR/tls/logcat.txt"; then
    record_host_check secret-tls PASS "no raw credential in non-adbd logcat after TLS class"
  else
    record_host_check secret-tls FAIL "raw credential appeared in non-adbd logcat after TLS class"
  fi
  return 0
}
run_tls || true

# 6. SSH tunnel class (2222/2223 + VNC 5971, pushed encrypted key).
run_ssh() {
  local ssh_dir="$OUT_DIR/ssh"
  if fixture_assert_port_closed 5999; then
    record_host_check port-5999-closed PASS "WSL port 5999 closed before SSH refused-forward test"
  else
    record_host_check port-5999-closed FAIL "WSL port 5999 open; SSH refused-forward test would be invalid"
    return 1
  fi
  KEY_PUSHED=1
  if ! drishti_adb_push "$ADB" "$ANDROID_SERIAL" \
    "$SSH_STATE/client_ed25519" /data/local/tmp/dvnc_ed25519; then
    record_host_check ssh-key-push FAIL "guarded adb push of encrypted fixture key failed"
    return 1
  fi
  record_host_check ssh-key-push PASS "pushed encrypted fixture key to /data/local/tmp/dvnc_ed25519"
  adb_clear_logcat
  run_class_group ssh \
    com.vittix.drishtivnc.SshTunnelInstrumentedTest 3 \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshHost=$SSH_HOST" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshPort=2222" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshChangedPort=2223" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshUserPassword=dvncpw" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshUserKey=dvnckey" \
    --arg-env "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshPassword=SSH_PASSWORD" \
    --arg-env "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshKeyPassphrase=SSH_KEY_PASSPHRASE" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:sshKeyPath=/data/local/tmp/dvnc_ed25519" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:vncHostTunnel=127.0.0.1" \
    --arg "com.vittix.drishtivnc.SshTunnelInstrumentedTest:vncPort=5971" \
    --arg-env "com.vittix.drishtivnc.SshTunnelInstrumentedTest:vncPassword=VNC_PASSWORD" || true
  if check_logcat_secrets "$ssh_dir/logcat.txt"; then
    record_host_check secret-ssh PASS "no raw credential in non-adbd logcat after SSH class"
  else
    record_host_check secret-ssh FAIL "raw credential appeared in non-adbd logcat after SSH class"
  fi
  if drishti_adb_cleanup_pushed_test_key "$ADB" "$ANDROID_SERIAL" &&
     drishti_adb_verify_test_key_absent "$ADB" "$ANDROID_SERIAL"; then
    KEY_PUSHED=0
    record_host_check ssh-key-delete PASS "/data/local/tmp/dvnc_ed25519 deleted and verified absent"
  else
    record_host_check ssh-key-delete FAIL "failed to delete/verify /data/local/tmp/dvnc_ed25519"
  fi
  return 0
}
run_ssh || true

# 5. Session class (5971).
run_session() {
  adb_clear_logcat
  run_class_group session \
    com.vittix.drishtivnc.VncSessionInstrumentedTest 2 \
    --arg "com.vittix.drishtivnc.VncSessionInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.VncSessionInstrumentedTest:vncPort=5971" \
    --arg-env "com.vittix.drishtivnc.VncSessionInstrumentedTest:vncPassword=VNC_PASSWORD" || true
  if check_logcat_secrets "$OUT_DIR/session/logcat.txt"; then
    record_host_check secret-session PASS "no raw credential in non-adbd logcat after session class"
  else
    record_host_check secret-session FAIL "raw credential appeared in non-adbd logcat after session class"
  fi
  return 0
}
run_session || true

# 6. Performance class (5974).
run_perf() {
  adb_clear_logcat
  run_class_group perf \
    com.vittix.drishtivnc.PerfInstrumentedTest 2 \
    --arg "com.vittix.drishtivnc.PerfInstrumentedTest:vncHost=$VNC_HOST" \
    --arg "com.vittix.drishtivnc.PerfInstrumentedTest:vncPort=5974" || true
  local perf_raw="$OUT_DIR/perf/perf-logcat.txt"
  local perf_summary="$OUT_DIR/perf/perf-summary.txt"
  if drishti_adb_checked "$ADB" "$ANDROID_SERIAL" logcat -d -v threadtime \
      -s DrishtiPerf:V 2>/dev/null | \
      VNC_PASSWORD="$VNC_SECRET" SSH_PASSWORD="$SSH_PW_SECRET" \
      SSH_KEY_PASSPHRASE="$SSH_KEY_SECRET" \
      "$PYTHON" "$ROOT/scripts/secret-tools.py" filter --out "$perf_raw" \
        VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE
  then
    chmod 600 "$perf_raw" 2>/dev/null || true
    record_host_check perf-logcat PASS "captured and redacted DrishtiPerf logcat"
  else
    record_host_check perf-logcat FAIL "failed to capture DrishtiPerf logcat"
  fi
  if "$PYTHON" "$ROOT/scripts/perf-summary.py" "$perf_raw" \
      > "$perf_summary" 2>&1; then
    chmod 600 "$perf_summary" 2>/dev/null || true
    cat "$perf_summary"
    record_host_check perf-summary PASS "DrishtiPerf summary contains tight and zrle windows"
  else
    chmod 600 "$perf_summary" 2>/dev/null || true
    cat "$perf_summary" || true
    record_host_check perf-summary FAIL "DrishtiPerf summary missing samples"
  fi
  return 0
}
run_perf || true

# --------------------------------------------------------- aggregate evidence
aggregate() {
  local agg_rc=0
  if ! "$PYTHON" - "$OUT_DIR" "${EXPECTED_CLASSES[@]}" <<'PY'
import json
import os
import sys

out_dir = sys.argv[1]
expected = {}
for spec in sys.argv[2:]:
    cls, count = spec.rsplit(":", 1)
    expected[cls] = int(count)

checks = []
checks_path = os.path.join(out_dir, "host-checks.tsv")
if os.path.exists(checks_path):
    with open(checks_path, encoding="utf-8") as fh:
        for line in fh:
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3:
                checks.append({"label": parts[0], "status": parts[1],
                               "detail": "\t".join(parts[2:])})

summaries = []
for root, dirs, files in os.walk(out_dir):
    dirs[:] = [d for d in dirs if d != "fixtures"]
    if "summary.json" in files:
        path = os.path.join(root, "summary.json")
        try:
            with open(path, encoding="utf-8") as fh:
                data = json.load(fh)
        except Exception as exc:
            summaries.append({"path": path, "error": str(exc)})
            continue
        summaries.append({"path": path, "data": data})

by_class = {}
problems = []
for item in summaries:
    if "error" in item:
        problems.append(f"unreadable summary {item['path']}: {item['error']}")
        continue
    for result in item["data"].get("results", []):
        cls = result.get("class")
        if cls in by_class:
            problems.append(f"duplicate class result: {cls}")
        by_class[cls] = result
        if not result.get("qualified"):
            problems.append(f"class not qualified: {cls}")
        if result.get("skipped_tests", 0):
            problems.append(f"class has skipped tests: {cls}")
        if result.get("failed") or result.get("crashed") or \
           result.get("blocked_reason") or result.get("incomplete"):
            problems.append(f"class failed/crashed/blocked/incomplete: {cls}")

all_tests = []
for cls, count in expected.items():
    result = by_class.get(cls)
    if result is None:
        problems.append(f"missing class summary: {cls}")
        continue
    if result.get("expected_tests") != count:
        problems.append(f"expected count mismatch for {cls}: "
                        f"{result.get('expected_tests')} != {count}")
    if result.get("executed_tests") != count:
        problems.append(f"executed count mismatch for {cls}: "
                        f"{result.get('executed_tests')} != {count}")
    for t in result.get("tests", []):
        all_tests.append({**t, "group": os.path.basename(
            os.path.dirname(result.get("raw_log", "")))})

for cls in by_class:
    if cls not in expected:
        problems.append(f"unexpected class result: {cls}")

executed = sum(1 for t in all_tests
               if t.get("status") in ("passed", "failed", "error"))
failed = sum(1 for t in all_tests
             if t.get("status") in ("failed", "error"))
skipped = sum(1 for t in all_tests if t.get("status") == "skipped")
passed = sum(1 for t in all_tests if t.get("status") == "passed")
if len(all_tests) != 14 or executed != 14:
    problems.append(f"total required methods mismatch: recorded={len(all_tests)} "
                    f"executed={executed} expected=14")
if passed != 14 or failed or skipped:
    problems.append(f"non-passing tests: passed={passed} failed={failed} "
                    f"skipped={skipped}")
required_checks = [
    "clipboard-feed", "clipboard-out", "secret-ui", "keylog",
    "secret-logcat", "secret-tls", "port-5999-closed", "ssh-key-push",
    "secret-ssh", "ssh-key-delete", "secret-session", "perf-logcat",
    "perf-summary",
]
seen_checks = {}
for check in checks:
    seen_checks.setdefault(check["label"], []).append(check["status"])
    if check["status"] != "PASS":
        problems.append(f"host check failed: {check['label']}")
for label in required_checks:
    if label not in seen_checks:
        problems.append(f"missing required host check: {label}")

summary = {
    "required_classes": len(expected),
    "required_tests": 14,
    "recorded_tests": len(all_tests),
    "executed_tests": executed,
    "passed": passed,
    "failed": failed,
    "skipped": skipped,
    "host_checks": checks,
    "problems": problems,
    "qualified": not problems,
    "tests": all_tests,
}
with open(os.path.join(out_dir, "external-summary.json"), "w",
          encoding="utf-8") as fh:
    json.dump(summary, fh, indent=2)
    fh.write("\n")
os.chmod(os.path.join(out_dir, "external-summary.json"), 0o600)
lines = ["class\tmethod\tstatus\tduration_s\tgroup\n"]
for t in all_tests:
    details = (t.get("details") or "").replace("\t", " ").replace("\n", " | ")
    lines.append(f"{t.get('class')}\t{t.get('test')}\t{t.get('status')}\t"
                 f"{t.get('duration_seconds')}\t{t.get('group')}\t{details}\n")
with open(os.path.join(out_dir, "external-results.tsv"), "w",
          encoding="utf-8") as fh:
    fh.writelines(lines)
os.chmod(os.path.join(out_dir, "external-results.tsv"), 0o600)

text = (f"external qualification: classes={len(expected)} "
        f"required=14 recorded={len(all_tests)} executed={executed} "
        f"passed={passed} failed={failed} skipped={skipped} "
        f"host_checks={len(checks)} qualified={not problems}\n")
if problems:
    text += "\n".join(f"PROBLEM: {p}" for p in problems) + "\n"
with open(os.path.join(out_dir, "external-summary.txt"), "w",
          encoding="utf-8") as fh:
    fh.write(text)
os.chmod(os.path.join(out_dir, "external-summary.txt"), 0o600)
print(text, end="")
sys.exit(1 if problems else 0)
PY
  then
    agg_rc=1
    STATUS=1
  fi
  return "$agg_rc"
}
aggregate || true

# Remove any leftover runner child processes before final status/cleanup.
if [ -f "$OUT_DIR/pids.tsv" ]; then
  fixture_stop_recorded_pids "$OUT_DIR" || STATUS=1
fi

echo "run-external: finished with status $STATUS (evidence: $OUT_DIR)" >&2
exit "$STATUS"
