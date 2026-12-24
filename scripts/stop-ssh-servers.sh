#!/usr/bin/env bash
# Stops only the SSH fixture daemons recorded by start-ssh-servers.sh, removes
# only accounts created by this run, removes /run/sshd only if this run created
# it, and cleans verified fixture state. Idempotent; never enables/starts a
# system sshd and never uses broad pattern kills.
set -uo pipefail
umask 077
QUIET=0
if [ "${1:-}" = "--quiet" ]; then
  QUIET=1
  shift
fi
if [ "$#" -gt 0 ]; then
  echo "usage: stop-ssh-servers.sh [--quiet]" >&2
  exit 2
fi
ROOT=$(cd "${DRISHTI_FIXTURE_ROOT:-$(dirname "$0")/..}" && pwd -P)
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"
STATE=$(fixture_state_path "$ROOT" ssh-servers) || exit 1
rc=0

# Called inside `while read` loops: stdin is closed off so sudo cannot consume
# the loop's input and skip entries (sudo prompts through the terminal).
privileged() {
  if [ "$(id -u)" -eq 0 ]; then
    "$@" < /dev/null
  else
    sudo "$@" < /dev/null
  fi
}

stop_owned_pid() { # <pid> <starttime> <cmdline> <label>
  local pid=$1 starttime=$2 cmdline=$3 label=$4 i
  fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
  privileged kill -TERM "$pid" 2>/dev/null || true
  for i in $(seq 1 50); do
    fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
    sleep 0.1
  done
  if fixture_pid_matches "$pid" "$starttime" "$cmdline"; then
    privileged kill -KILL "$pid" 2>/dev/null || true
  fi
  for i in $(seq 1 30); do
    fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
    sleep 0.1
  done
  echo "stop-ssh-servers: failed to terminate $label (pid $pid)" >&2
  return 1
}

# Prints descendants of a pid in post-order (children before parents) using
# only read-only ps inspection. Callers verify starttime/cmdline before kill.
collect_descendants() { # <pid>
  local parent=$1 child
  while IFS= read -r child; do
    [ -n "$child" ] || continue
    collect_descendants "$child"
    printf '%s\n' "$child"
  done < <(ps -eo pid=,ppid= 2>/dev/null |
    awk -v p="$parent" '$2==p {print $1}')
}

stop_owned_tree() { # <pid> <starttime> <cmdline> <label>
  local pid=$1 starttime=$2 cmdline=$3 label=$4
  local child ccmd cstart trc=0
  while IFS= read -r child; do
    [ -n "$child" ] || continue
    ccmd=$(fixture_pid_cmdline "$child" 2>/dev/null || true)
    cstart=$(fixture_pid_starttime "$child" 2>/dev/null || true)
    [ -n "$ccmd" ] && [ -n "$cstart" ] || continue
    stop_owned_pid "$child" "$cstart" "$ccmd" "$label-descendant" || trc=1
  done < <(collect_descendants "$pid")
  stop_owned_pid "$pid" "$starttime" "$cmdline" "$label" || trc=1
  return "$trc"
}

stop_sshd_from_pidfile() { # <name>
  local name=$1 pidfile="$STATE/sshd-$1.pid" pid="" starttime="" cmdline="" trc=0
  [ -f "$pidfile" ] || return 0
  if [ -r "$pidfile" ]; then
    pid=$(cat "$pidfile" 2>/dev/null | tr -d '[:space:]' || true)
  else
    pid=$(privileged cat "$pidfile" 2>/dev/null | tr -d '[:space:]' || true)
  fi
  [ -n "$pid" ] || return 0
  starttime=$(fixture_pid_starttime "$pid" 2>/dev/null || true)
  [ -n "$starttime" ] || return 0
  cmdline=$(fixture_pid_cmdline "$pid" 2>/dev/null || true)
  case "$cmdline" in
    *"/usr/sbin/sshd"*" -f $STATE/sshd-$name.conf"*) ;;
    *) return 0 ;;
  esac
  stop_owned_tree "$pid" "$starttime" "$cmdline" "sshd-$name-pidfile" || trc=1
  if fixture_pid_matches "$pid" "$starttime" "$cmdline"; then
    echo "stop-ssh-servers: pidfile-derived sshd-$name still alive (pid $pid)" >&2
    trc=1
  fi
  return "$trc"
}

if [ -L "$STATE" ]; then
  echo "stop-ssh-servers: refusing symlinked state directory: $STATE" >&2
  exit 1
fi
if [ -d "$STATE" ]; then
  state_uid=$(stat -c '%u' "$STATE" 2>/dev/null || echo "")
  if [ -n "$state_uid" ] && [ "$state_uid" != "$(id -u)" ]; then
    echo "stop-ssh-servers: state owned by uid $state_uid, refusing cleanup" >&2
    exit 1
  fi
  owner_uid=$(sed -n 's/^owner-uid=//p' "$STATE/owner" 2>/dev/null)
  if [ -n "$owner_uid" ] && [ "$owner_uid" != "$(id -u)" ]; then
    echo "stop-ssh-servers: state owned by uid $owner_uid, refusing cleanup" >&2
    exit 1
  fi

  if [ -f "$STATE/pids.tsv" ]; then
    snapshot=$(mktemp "${TMPDIR:-/tmp}/ssh-pids.XXXXXX") || snapshot=""
    if [ -n "$snapshot" ] && cp "$STATE/pids.tsv" "$snapshot"; then
      while IFS=$'\t' read -r name pid pgid starttime cmdline; do
        [ -n "${pid:-}" ] || continue
        if fixture_pid_matches "$pid" "$starttime" "${cmdline:-}"; then
          stop_owned_tree "$pid" "$starttime" "${cmdline:-}" "$name" || rc=1
        fi
      done < "$snapshot"
    else
      rc=1
    fi
    [ -n "$snapshot" ] && rm -f "$snapshot"
    # Re-check every recorded daemon after termination.
    while IFS=$'\t' read -r name pid pgid starttime cmdline; do
      [ -n "${pid:-}" ] || continue
      if fixture_pid_matches "$pid" "$starttime" "${cmdline:-}"; then
        echo "stop-ssh-servers: recorded process still alive: $name (pid $pid)" >&2
        rc=1
      fi
    done < "$STATE/pids.tsv"
  fi

  # Fallback for a daemon started before pids.tsv could be written (for
  # example, a startup failure between sshd launch and record_sshd).
  stop_sshd_from_pidfile a || rc=1
  stop_sshd_from_pidfile b || rc=1

  if [ -f "$STATE/created-accounts" ]; then
    while IFS= read -r user; do
      [ -n "$user" ] || continue
      case "$user" in
        dvncpw|dvnckey) ;;
        *)
          echo "stop-ssh-servers: refusing unexpected account entry '$user'" >&2
          rc=1
          continue
          ;;
      esac
      if id -u "$user" >/dev/null 2>&1; then
        if ! privileged userdel -r "$user"; then
          echo "stop-ssh-servers: userdel failed for $user" >&2
          rc=1
        fi
      fi
      if id -u "$user" >/dev/null 2>&1; then
        echo "stop-ssh-servers: fixture account still exists: $user" >&2
        rc=1
      fi
    done < "$STATE/created-accounts"
  fi

  fixture_require_ss || rc=1
  for port in 2222 2223; do
    if fixture_port_listening "$port"; then
      echo "stop-ssh-servers: fixture port $port is still listening" >&2
      rc=1
    fi
  done
  if fixture_port_listening 5999; then
    echo "stop-ssh-servers: required-closed port 5999 is listening" >&2
    rc=1
  fi

  run_sshd_dir=${DRISHTI_RUN_SSHD_DIR:-/run/sshd}
  if [ -f "$STATE/run-sshd-state" ] &&
     [ "$(cat "$STATE/run-sshd-state" 2>/dev/null || true)" = "created" ]; then
    if [ -e "$run_sshd_dir" ]; then
      if ! privileged rmdir "$run_sshd_dir" 2>/dev/null; then
        echo "stop-ssh-servers: $run_sshd_dir created by this run is non-empty or could not be removed" >&2
        rc=1
      fi
    fi
    if [ -e "$run_sshd_dir" ]; then
      echo "stop-ssh-servers: $run_sshd_dir created by this run still exists" >&2
      rc=1
    fi
  fi
fi

if [ "$rc" -eq 0 ]; then
  fixture_remove_state "$ROOT" ssh-servers || rc=1
else
  echo "stop-ssh-servers: cleanup incomplete; keeping state metadata" >&2
fi
if [ "$QUIET" -eq 0 ]; then
  if [ "$rc" -eq 0 ]; then
    echo "stop-ssh-servers: stopped, removed owned accounts, and cleaned state"
  else
    echo "stop-ssh-servers: cleanup incomplete" >&2
  fi
fi
exit "$rc"
