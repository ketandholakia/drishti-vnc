#!/usr/bin/env bash
# Shared helpers for DV-10 external fixture lifecycle management.
# Source this file from fixture start/stop scripts. It only defines functions.

# Prints the canonical state directory under <root>/build/<basename> after
# rejecting traversal/symlink path tricks. Returns 1 on an unsafe path.
fixture_state_path() {
  local root=$1 basename=$2 canonical build_dir
  canonical=$(cd "$root" 2>/dev/null && pwd -P) || return 1
  case "$basename" in
    ''|.*|*/*) return 1 ;;
  esac
  case "$canonical" in
    /|'') return 1 ;;
  esac
  build_dir="$canonical/build"
  if [ -L "$build_dir" ]; then
    echo "fixture: refusing symlinked build directory: $build_dir" >&2
    return 1
  fi
  if [ -e "$build_dir" ] && [ ! -d "$build_dir" ]; then
    echo "fixture: build path is not a directory: $build_dir" >&2
    return 1
  fi
  printf '%s/build/%s\n' "$canonical" "$basename"
}

# Requires ss (iproute2) before any port precheck/verification. Without ss the
# port checks would silently look like "no listener", which is not acceptable.
fixture_require_ss() {
  if ! command -v ss >/dev/null 2>&1; then
    echo "fixture: ss (iproute2) is required for loopback port checks" >&2
    return 1
  fi
  return 0
}

# Returns success when a command's combined stdout/stderr contains a literal
# substring. Captures all output instead of piping into `grep -q`, which can
# close the pipe early (SIGPIPE) and falsely fail under `set -o pipefail`.
# Non-zero command exits (common for help output) are tolerated.
fixture_command_output_contains() { # <literal> <command...>
  local needle=$1 output
  shift
  output=$("$@" 2>&1 || true)
  [[ "$output" == *"$needle"* ]]
}

# Refuses to start when a previous fixture state directory still exists.
fixture_require_absent_state() {
  local state=$1
  if [ -e "$state" ] || [ -L "$state" ]; then
    echo "fixture: stale state directory exists: $state" >&2
    echo "fixture: stop previous fixtures/clean state before starting" >&2
    return 1
  fi
}

# Creates a 0700 private state directory under build/.
fixture_create_state() {
  local state=$1
  umask 077
  mkdir -p "$state" || return 1
  chmod 700 "$state" || return 1
  printf '%s\n' "owner-uid=$(id -u)" > "$state/owner"
  chmod 600 "$state/owner"
}

# Returns success when the given TCP port is already listening locally.
fixture_port_listening() {
  local port=$1 listeners
  command -v ss >/dev/null 2>&1 || return 1
  listeners=$(ss -ltn 2>/dev/null | awk 'NR>1 {print $4}') || return 1
  grep -E "[:.]${port}$" <<< "$listeners" >/dev/null
}

# Refuses when any of the passed TCP ports is already in use.
fixture_require_free_ports() {
  local port
  for port in "$@"; do
    if fixture_port_listening "$port"; then
      echo "fixture: port $port is already in use" >&2
      return 1
    fi
  done
  return 0
}

# Refuses when any of the passed X display numbers already has a socket/lock.
fixture_require_free_displays() {
  local display path
  local x11_dir=${DRISHTI_X11_DIR:-/tmp/.X11-unix}
  local x11_lock_dir=${DRISHTI_X11_LOCK_DIR:-/tmp}
  for display in "$@"; do
    for path in "$x11_dir/X$display" "$x11_lock_dir/.X${display}-lock"; do
      if [ -e "$path" ] || [ -L "$path" ]; then
        echo "fixture: display :$display conflict at $path" >&2
        return 1
      fi
    done
  done
  return 0
}

fixture_pid_starttime() {
  local pid=$1
  [ -n "$pid" ] && [ -r "/proc/$pid/stat" ] || return 1
  awk '{print $22}' "/proc/$pid/stat" 2>/dev/null
}

fixture_pid_pgid() {
  local pid=$1
  ps -o pgid= -p "$pid" 2>/dev/null | tr -d ' '
}

fixture_pid_cmdline() {
  local pid=$1
  [ -n "$pid" ] && [ -r "/proc/$pid/cmdline" ] || return 1
  tr '\0' ' ' < "/proc/$pid/cmdline" 2>/dev/null | sed 's/[[:space:]]*$//'
}

fixture_pid_matches() { # <pid> <starttime> [cmdline]
  local pid=$1 starttime=$2 cmdline=${3:-} actual current state
  [ -n "$pid" ] && [ -n "$starttime" ] && [ -r "/proc/$pid/stat" ] || return 1
  state=$(ps -o stat= -p "$pid" 2>/dev/null | tr -d ' ')
  case "$state" in Z*) return 1 ;; esac
  actual=$(fixture_pid_starttime "$pid") || return 1
  [ "$actual" = "$starttime" ] || return 1
  if [ -n "$cmdline" ]; then
    current=$(fixture_pid_cmdline "$pid" 2>/dev/null || true)
    [ "$current" = "$cmdline" ] || return 1
  fi
  return 0
}

# Records a process for later ownership-checked termination. Columns:
# name, pid, pgid, starttime, cmdline (normalized, no credentials are passed
# in fixture argv).
fixture_record_pid() { # <state> <name> <pid>
  local state=$1 name=$2 pid=$3 starttime pgid cmdline
  starttime=$(fixture_pid_starttime "$pid") || return 1
  pgid=$(fixture_pid_pgid "$pid") || pgid=$pid
  [ -n "$pgid" ] || pgid=$pid
  cmdline=$(fixture_pid_cmdline "$pid" 2>/dev/null || true)
  printf '%s\t%s\t%s\t%s\t%s\n' "$name" "$pid" "$pgid" "$starttime" \
    "$cmdline" >> "$state/pids.tsv"
  chmod 600 "$state/pids.tsv" 2>/dev/null || true
}

# Launches a detached command in its own session, waits for it to exec, and
# records its pid/pgid/start-time/cmdline. Log files are created 0600 because
# callers set umask 077 (also enforced explicitly).
fixture_launch_recorded() { # <state> <name> <log-file> <command...>
  local state=$1 name=$2 log=$3
  shift 3
  local pidfile="$state/.pid-$name" pid="" i cmdline
  rm -f "$pidfile"
  setsid bash -c 'printf "%s\n" "$$" > "$1"; shift; exec "$@"' \
    _ "$pidfile" "$@" > "$log" 2>&1 < /dev/null &
  for i in $(seq 1 100); do
    if [ -s "$pidfile" ]; then
      pid=$(cat "$pidfile")
      break
    fi
    sleep 0.05
  done
  rm -f "$pidfile"
  chmod 600 "$log" 2>/dev/null || true
  if [ -z "$pid" ] || ! fixture_pid_starttime "$pid" >/dev/null 2>&1; then
    echo "fixture: failed to launch $name" >&2
    [ -f "$log" ] && cat "$log" >&2 || true
    return 1
  fi
  # Wait until exec-chain wrappers (stdbuf/env/etc.) settle so the recorded
  # cmdline identifies the actual long-lived process, not an intermediate.
  local prev="" stable=0 proc_state=""
  for i in $(seq 1 200); do
    [ -r "/proc/$pid/stat" ] || break
    proc_state=$(ps -o stat= -p "$pid" 2>/dev/null | tr -d ' ')
    case "$proc_state" in Z*) break ;; esac
    cmdline=$(fixture_pid_cmdline "$pid" 2>/dev/null || true)
    case "$cmdline" in
      *"$pidfile"*|'') stable=0; prev=""; sleep 0.02; continue ;;
    esac
    if [ "$cmdline" = "$prev" ]; then
      stable=$((stable + 1))
      if [ "$stable" -ge 3 ]; then break; fi
    else
      prev=$cmdline
      stable=0
    fi
    sleep 0.02
  done
  proc_state=$(ps -o stat= -p "$pid" 2>/dev/null | tr -d ' ' || true)
  if [ ! -r "/proc/$pid/stat" ] || [[ "$proc_state" == Z* ]]; then
    echo "fixture: $name exited immediately after launch" >&2
    [ -f "$log" ] && cat "$log" >&2 || true
    return 1
  fi
  if ! fixture_record_pid "$state" "$name" "$pid"; then
    echo "fixture: failed to record $name (pid $pid); terminating it" >&2
    fixture_terminate_recorded "$pid" "$(fixture_pid_pgid "$pid")" \
      "$(fixture_pid_starttime "$pid")" "$name" "$(fixture_pid_cmdline "$pid" 2>/dev/null || true)" || true
    return 1
  fi
}

# Terminates only a still-matching recorded process (or its process group when
# it is the group leader and not our own group). Never uses broad pattern kills.
fixture_terminate_recorded() { # <pid> <pgid> <starttime> [label] [cmdline]
  local pid=$1 pgid=$2 starttime=$3 label=${4:-fixture-process}
  local cmdline=${5:-} own_pgid i
  fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
  own_pgid=$(fixture_pid_pgid "$$" 2>/dev/null || echo 0)
  if [ -n "$pgid" ] && [ "$pgid" = "$pid" ] && [ "$pgid" != "$own_pgid" ] &&
     [ "$pgid" -gt 1 ] 2>/dev/null; then
    kill -TERM -- "-$pgid" 2>/dev/null || true
  else
    kill -TERM "$pid" 2>/dev/null || true
  fi
  for i in $(seq 1 50); do
    fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
    sleep 0.1
  done
  if fixture_pid_matches "$pid" "$starttime" "$cmdline"; then
    if [ -n "$pgid" ] && [ "$pgid" = "$pid" ] && [ "$pgid" != "$own_pgid" ] &&
       [ "$pgid" -gt 1 ] 2>/dev/null; then
      kill -KILL -- "-$pgid" 2>/dev/null || true
    else
      kill -KILL "$pid" 2>/dev/null || true
    fi
  fi
  for i in $(seq 1 30); do
    fixture_pid_matches "$pid" "$starttime" "$cmdline" || return 0
    sleep 0.1
  done
  echo "fixture: failed to terminate $label (pid $pid)" >&2
  return 1
}

# Stops all processes recorded in <state>/pids.tsv. Safe to call when no state
# exists. Returns non-zero if any recorded process could not be terminated.
fixture_stop_recorded_pids() {
  local state=$1
  local pids="$state/pids.tsv" rc=0 name pid pgid starttime cmdline
  [ -f "$pids" ] || return 0
  # Snapshot first so cleanup cannot be affected by concurrent writes.
  local snapshot
  snapshot=$(mktemp "${TMPDIR:-/tmp}/fixture-pids.XXXXXX") || return 1
  cp "$pids" "$snapshot" || { rm -f "$snapshot"; return 1; }
  while IFS=$'\t' read -r name pid pgid starttime cmdline; do
    [ -n "${pid:-}" ] || continue
    fixture_terminate_recorded "$pid" "$pgid" "$starttime" "$name" \
      "${cmdline:-}" || rc=1
  done < "$snapshot"
  rm -f "$snapshot"
  return "$rc"
}

# Removes a verified fixture state directory only when it is under the expected
# <root>/build directory and is not a symlink.
fixture_remove_state() {
  local root=$1 basename=$2 state canonical_root resolved
  state=$(fixture_state_path "$root" "$basename") || return 1
  canonical_root=$(cd "$root" && pwd -P) || return 1
  if [ ! -e "$state" ] && [ ! -L "$state" ]; then
    return 0
  fi
  if [ -L "$state" ]; then
    echo "fixture: refusing to remove symlinked state: $state" >&2
    return 1
  fi
  resolved=$(cd "$state" 2>/dev/null && pwd -P) || {
    echo "fixture: cannot resolve state path: $state" >&2
    return 1
  }
  case "$resolved" in
    "$canonical_root"/build/"$basename") ;;
    *)
      echo "fixture: refusing to remove unexpected path: $resolved" >&2
      return 1
      ;;
  esac
  rm -rf -- "$resolved"
}


# Prints "127.0.0.1:<port>" listener addresses for a port.
fixture_port_addresses() {
  local port=$1
  ss -ltn 2>/dev/null | awk 'NR>1 {print $4}' | grep -E "[:.]${port}$" || true
}

# Asserts that the given port has at least one listener and every listener is
# IPv4 loopback only. Refuses wildcard, IPv6, or non-loopback bindings.
fixture_assert_loopback_port() {
  local port=$1 addresses addr
  addresses=$(fixture_port_addresses "$port")
  if [ -z "$addresses" ]; then
    echo "fixture: no listener found on port $port" >&2
    return 1
  fi
  while IFS= read -r addr; do
    [ -n "$addr" ] || continue
    if [ "$addr" != "127.0.0.1:$port" ]; then
      echo "fixture: refusing non-IPv4-loopback listener $addr on port $port" >&2
      return 1
    fi
  done <<< "$addresses"
  return 0
}

# Asserts that a port is closed (used for the SSH refused-forward check 5999).
fixture_assert_port_closed() {
  local port=$1
  if fixture_port_listening "$port"; then
    echo "fixture: required-closed port $port has a listener" >&2
    return 1
  fi
  return 0
}

# Generates a random ASCII token safe for instrumentation args/URLs.
fixture_random_token() {
  local prefix=${1:-token}
  printf '%s-%s-%s' "$prefix" "$(date -u +%s)" "$(od -An -N4 -tx1 /dev/urandom | tr -d ' \n')"
}

# Print one line per reason a system sshd conflicts with the throwaway SSH
# fixtures (running daemon, or an active/enabled unit). Returns 0 when there is
# a conflict, 1 when there is none. Read-only; shared by preflight and
# start-ssh-servers.sh so both apply the same rule.
fixture_system_sshd_conflicts() {
  local unit found=1
  if command -v pgrep >/dev/null 2>&1 && pgrep -x sshd >/dev/null 2>&1; then
    echo "an sshd process is already running"
    found=0
  fi
  if command -v systemctl >/dev/null 2>&1; then
    for unit in ssh.service ssh.socket sshd.service; do
      if systemctl is-active --quiet "$unit" 2>/dev/null; then
        echo "system unit $unit is active"
        found=0
      fi
      if systemctl is-enabled --quiet "$unit" 2>/dev/null; then
        echo "system unit $unit is enabled"
        found=0
      fi
    done
  fi
  return "$found"
}
