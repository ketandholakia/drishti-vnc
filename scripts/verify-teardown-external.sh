#!/usr/bin/env bash
# Read-only teardown verification for DV-10 external qualification.
# Verifies fixture listeners/processes/displays/state, throwaway accounts,
# Windows listeners, guarded ADB reverse state, pushed-key absence, and (when
# secrets are supplied) that evidence artifacts contain no raw credentials.
# Never stops processes, removes accounts, or changes device/host state.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd -P)
# shellcheck source=scripts/lib/adb.sh
. "$ROOT/scripts/lib/adb.sh"
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"

PYTHON=${PYTHON:-python3}
EVIDENCE_DIR=""
REVERSE_BEFORE=""
RUN_SSHD_SHOULD_BE_ABSENT=${TEARDOWN_RUN_SSHD_SHOULD_BE_ABSENT:-0}
while [ "$#" -gt 0 ]; do
  case "$1" in
    --run-sshd-absent)
      RUN_SSHD_SHOULD_BE_ABSENT=1
      shift
      ;;
    --evidence-dir)
      [ "$#" -ge 2 ] || { echo "verify-teardown: --evidence-dir needs a path" >&2; exit 2; }
      EVIDENCE_DIR=$2
      shift 2
      ;;
    --reverse-before)
      [ "$#" -ge 2 ] || { echo "verify-teardown: --reverse-before needs a path" >&2; exit 2; }
      REVERSE_BEFORE=$2
      shift 2
      ;;
    *)
      echo "usage: verify-teardown-external.sh [--evidence-dir DIR] [--reverse-before FILE] [--run-sshd-absent]" >&2
      exit 2
      ;;
  esac
done

if [ "$RUN_SSHD_SHOULD_BE_ABSENT" != "0" ] && [ "$RUN_SSHD_SHOULD_BE_ABSENT" != "1" ]; then
  echo "verify-teardown: invalid TEARDOWN_RUN_SSHD_SHOULD_BE_ABSENT value" >&2
  exit 2
fi
PASS_COUNT=0
FAIL_COUNT=0
pass() { PASS_COUNT=$((PASS_COUNT + 1)); printf 'PASS    %-18s %s\n' "$1" "$2"; }
fail() { FAIL_COUNT=$((FAIL_COUNT + 1)); printf 'FAIL    %-18s %s\n' "$1" "$2"; }

# 1. WSL fixture ports closed.
listening=""
if fixture_require_ss; then
  for port in 5971 5972 5973 5974 5975 5976 5977 5978 2222 2223 5999; do
    if fixture_port_listening "$port"; then
      listening+=" $port"
    fi
  done
  if [ -n "$listening" ]; then
    fail ports "WSL fixture port(s) still listening:$listening"
  else
    pass ports "WSL fixture ports 5971-5978, 2222, 2223, 5999 are closed"
  fi
else
  fail ports "ss unavailable; cannot verify WSL fixture ports are closed"
fi

# 2. Dedicated X displays/locks absent.
x11_dir=${DRISHTI_X11_DIR:-/tmp/.X11-unix}
x11_lock_dir=${DRISHTI_X11_LOCK_DIR:-/tmp}
display_conflicts=""
for display in 71 72 73 74 75 76 77 78; do
  for path in "$x11_dir/X$display" "$x11_lock_dir/.X$display-lock"; do
    if [ -e "$path" ] || [ -L "$path" ]; then
      display_conflicts+=" $path"
    fi
  done
done
if [ -n "$display_conflicts" ]; then
  fail displays "fixture display socket/lock remains:$display_conflicts"
else
  pass displays "dedicated displays :71-:78 sockets and locks absent"
fi

# 3. Fixture state directories absent.
state_conflicts=""
for state in "$ROOT/build/vnc-servers" "$ROOT/build/ssh-servers"; do
  if [ -e "$state" ] || [ -L "$state" ]; then
    state_conflicts+=" $state"
  fi
done
if [ -n "$state_conflicts" ]; then
  fail state "fixture state directory remains:$state_conflicts"
else
  pass state "build/vnc-servers and build/ssh-servers absent"
fi

# 4. Known fixture process command lines absent (read-only ps inspection).
# The program is passed with -c: `python - <<EOF` would replace the ps pipe on
# stdin and the check would pass without reading any process.
process_scan=$(cat <<'PY'
import os
import re
import sys

patterns = [
    r"Xtigervnc\s+:7[1-8]\b",
    r"Xvfb\s+:72\b",
    r"x11vnc\s+-display\s+:72\b",
    r"xev\s+-root\s+-event\s+keyboard\b",
    r"feh\s+--no-fehbg\s+--fullscreen\s+--slideshow-delay",
    r"/usr/sbin/sshd\s+-f\s+\S*build/ssh-servers/sshd-",
    r"build/ssh-servers/sshd-",
    r"sshd:\s+dvncpw@",
    r"sshd:\s+dvnckey@",
    r"sshd:\s+dvncpw\b",
    r"sshd:\s+dvnckey\b",
    r"drishti-server-clip\b",
    r"drishti-phone-clip-",
]
own = {str(os.getpid()), str(os.getppid())}
found = []
for line in sys.stdin:
    parts = line.strip().split(None, 1)
    if len(parts) != 2:
        continue
    pid, args = parts
    if pid in own:
        continue
    for pat in patterns:
        if re.search(pat, args):
            found.append((pid, args))
            break
if found:
    for pid, args in found:
        print(f"fixture process still present: pid={pid} args={args}", file=sys.stderr)
    sys.exit(1)
PY
)
if ps -eo pid=,args= | "$PYTHON" -c "$process_scan"
then
  pass processes "no fixture VNC/X11/SSH command lines present"
else
  fail processes "fixture process command line still present"
fi

# 5. Throwaway fixture accounts absent.
accounts_present=""
for user in dvncpw dvnckey; do
  if id -u "$user" >/dev/null 2>&1; then
    accounts_present+=" $user"
  fi
done
if [ -n "$accounts_present" ]; then
  fail accounts "fixture account(s) still present:$accounts_present"
else
  pass accounts "fixture accounts dvncpw and dvnckey absent"
fi

# 6. /run/sshd was not created-and-left by this run.
run_sshd_dir=${DRISHTI_RUN_SSHD_DIR:-/run/sshd}
if [ "$RUN_SSHD_SHOULD_BE_ABSENT" = "1" ]; then
  if [ -e "$run_sshd_dir" ]; then
    fail run-sshd "$run_sshd_dir was absent before the run but exists now"
  else
    pass run-sshd "$run_sshd_dir absent (as before the run)"
  fi
else
  if [ -e "$run_sshd_dir" ]; then
    pass run-sshd "$run_sshd_dir exists (pre-existing or not known to be created by this run)"
  else
    pass run-sshd "$run_sshd_dir absent"
  fi
fi

# 7. Windows fixture ports closed (localhost forwarding listeners absent).
if command -v netstat.exe >/dev/null 2>&1; then
  if winout=$(netstat.exe -ano 2>/dev/null); then
    win_conflicts=""
    winlocals=$(printf '%s\n' "$winout" | tr -d '\r' |
      awk '$1=="TCP" && $4=="LISTENING" {print $2}')
    for port in 5971 5972 5973 5974 5975 5976 5977 5978 2222 2223 5999; do
      if grep -E "[:.]${port}$" <<< "$winlocals" >/dev/null; then
        win_conflicts+=" $port"
      fi
    done
    if [ -n "$win_conflicts" ]; then
      fail windows-ports "Windows listening fixture port(s):$win_conflicts"
    else
      pass windows-ports "Windows fixture ports closed (netstat.exe)"
    fi
  else
    fail windows-ports "netstat.exe failed"
  fi
else
  fail windows-ports "netstat.exe unavailable for Windows teardown verification"
fi

# 8. ADB reverse mappings restored / no fixture ports remain.
if [ -z "${ADB_BIN:-}" ] || [ -z "${ANDROID_SERIAL:-}" ]; then
  fail adb "ADB_BIN/ANDROID_SERIAL not set; cannot verify reverse mappings/key"
else
  if ! adb=$(drishti_adb_resolve_bin); then
    fail adb "cannot resolve ADB_BIN: $ADB_BIN"
  else
    reverse_rc=0
    reverse_now=$(drishti_adb_reverse_list "$adb" "$ANDROID_SERIAL" 2>/dev/null) || reverse_rc=$?
    mappings_rc=0
    mappings=$(drishti_adb_reverse_mappings "$adb" "$ANDROID_SERIAL" 2>/dev/null) || mappings_rc=$?
    if [ "$reverse_rc" -ne 0 ] || [ "$mappings_rc" -ne 0 ]; then
      fail adb "adb reverse --list failed"
    else
      reverse_conflicts=""
      while IFS=$'\t' read -r hp gp; do
        [ -n "${hp:-}" ] || continue
        for port in 5971 5972 5973 5974 5975 5976 5977 5978 2222 2223 5999; do
          if [ "$hp" = "tcp:$port" ] || [ "$gp" = "tcp:$port" ]; then
            reverse_conflicts+=" $port"
          fi
        done
      done <<< "$mappings"
      if [ -n "$reverse_conflicts" ]; then
        fail reverse "fixture device-port reverse mapping remains:$reverse_conflicts"
      elif [ -n "$REVERSE_BEFORE" ] && [ -f "$REVERSE_BEFORE" ]; then
        if diff -u \
          <(sed '/^[[:space:]]*$/d' "$REVERSE_BEFORE" | sort) \
          <(printf '%s\n' "$reverse_now" | sed '/^[[:space:]]*$/d' | sort) \
          >/dev/null 2>&1; then
          pass reverse "adb reverse --list matches pre-run state"
        else
          fail reverse "adb reverse --list differs from pre-run snapshot"
        fi
      else
        pass reverse "no fixture-port adb reverse mappings present"
      fi
    fi
    if drishti_adb_verify_test_key_absent "$adb" "$ANDROID_SERIAL"; then
      pass pushed-key "/data/local/tmp/dvnc_ed25519 absent on $ANDROID_SERIAL"
    else
      fail pushed-key "/data/local/tmp/dvnc_ed25519 still present on $ANDROID_SERIAL"
    fi
  fi
fi

# 9. Evidence secret scan (only when credentials are provided in env).
if [ -n "$EVIDENCE_DIR" ]; then
  if [ -z "${VNC_PASSWORD:-}" ] || [ -z "${SSH_PASSWORD:-}" ] ||
     [ -z "${SSH_KEY_PASSPHRASE:-}" ]; then
    fail secret-scan "credentials not set; cannot scan evidence directory for raw secrets"
  elif [ ! -d "$EVIDENCE_DIR" ]; then
    fail secret-scan "evidence directory missing: $EVIDENCE_DIR"
  else
    if VNC_PASSWORD="$VNC_PASSWORD" SSH_PASSWORD="$SSH_PASSWORD" \
      SSH_KEY_PASSPHRASE="$SSH_KEY_PASSPHRASE" \
      "$PYTHON" "$ROOT/scripts/secret-tools.py" scan-dir "$EVIDENCE_DIR" \
        VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE >/dev/null 2>&1; then
      pass secret-scan "no raw credential values found under evidence directory"
    else
      fail secret-scan "raw credential value found under evidence directory"
    fi
  fi
fi

printf '\nteardown checks: pass=%d fail=%d\n' "$PASS_COUNT" "$FAIL_COUNT"
if [ "$FAIL_COUNT" -ne 0 ]; then
  echo "TEARDOWN: FAIL"
  exit 1
fi
echo "TEARDOWN: PASS"
exit 0
