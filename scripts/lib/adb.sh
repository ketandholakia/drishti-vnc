#!/usr/bin/env bash
# Shared ADB selection and host-path handling for Linux adb and Windows
# adb.exe invoked from WSL2. Source this file; it does not change shell state
# beyond defining functions.

# Returns the selected executable: ADB_BIN, then ADB, then adb on PATH.
drishti_adb_resolve_bin() {
  local candidate="${ADB_BIN:-${ADB:-adb}}"
  if [[ "$candidate" == */* ]]; then
    [ -x "$candidate" ] || return 1
  else
    command -v "$candidate" >/dev/null 2>&1 || return 1
  fi
  printf '%s\n' "$candidate"
}

drishti_adb_is_windows() {
  local candidate="${1:-${ADB_BIN:-}}"
  case "${candidate,,}" in
    *.exe|/mnt/[a-z]/*) return 0 ;;
    *) return 1 ;;
  esac
}

# Converts a local path to a path the selected adb binary can read. Linux adb
# receives the path unchanged; Windows adb.exe receives a Windows path. An
# optional second argument selects the adb executable (defaults to ADB_BIN/ADB).
drishti_adb_install_path() {
  local path=$1 candidate=${2:-${ADB_BIN:-${ADB:-}}}
  if ! drishti_adb_is_windows "$candidate"; then
    printf '%s\n' "$path"
    return 0
  fi
  if [[ "$path" =~ ^[A-Za-z]:[\\/] || "$path" == \\\\* ]]; then
    printf '%s\n' "$path"
    return 0
  fi
  if ! command -v wslpath >/dev/null 2>&1; then
    echo "adb: wslpath not found; cannot convert '$path' for Windows adb" >&2
    return 1
  fi
  wslpath -w "$path" | tr -d '\r'
}

# Prints the selected adb version's first line without a trailing CR.
drishti_adb_version() {
  local adb=$1
  "$adb" version 2>/dev/null | sed -n '1p' | tr -d '\r'
}

# Refuses adb command lines that would destroy data on the target device:
# package removal, `pm clear`, emulator wipe-data, or shell `rm`.
drishti_adb_assert_non_destructive() {
  local prev="" arg has_shell=0
  for arg in "$@"; do
    if [ "$arg" = "shell" ]; then
      has_shell=1
      break
    fi
  done
  for arg in "$@"; do
    case "$arg" in
      uninstall|wipe-data|-wipe-data)
        echo "adb: refused destructive command argument '$arg'" >&2
        return 1
        ;;
      clear)
        if [ "$prev" = "pm" ]; then
          echo "adb: refused destructive 'pm clear'" >&2
          return 1
        fi
        ;;
      --remove-all)
        echo "adb: refused blanket 'reverse --remove-all'" >&2
        return 1
        ;;
      rm|rm\ *)
        if [ "$has_shell" -eq 1 ]; then
          echo "adb: refused destructive shell rm" >&2
          return 1
        fi
        ;;
    esac
    prev=$arg
  done
  return 0
}

# Runs adb with an explicit serial after rejecting destructive subcommands.
drishti_adb_checked() {
  local adb=$1 serial=$2
  shift 2
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  drishti_adb_assert_non_destructive "$@" || return 2
  "$adb" -s "$serial" "$@"
}

# Runs a shell command through the selected adb with an explicit serial and
# returns its real exit status.
drishti_adb_shell() {
  local adb=$1 serial=$2
  shift 2
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  drishti_adb_assert_non_destructive shell "$@" || return 2
  "$adb" -s "$serial" shell "$@"
}

# Runs a shell command and strips CR from text output while preserving the
# command's exit status.
drishti_adb_shell_text() {
  local adb=$1 serial=$2
  shift 2
  local out rc=0
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  drishti_adb_assert_non_destructive shell "$@" || return 2
  out=$("$adb" -s "$serial" shell "$@") || rc=$?
  printf '%s' "$out" | tr -d '\r'
  return "$rc"
}

# Captures a PNG screenshot without text conversion. Writes the binary to
# <out>; fails if adb fails or the output is not a PNG.
drishti_adb_screenshot() {
  local adb=$1 serial=$2 out=$3
  local rc=0 magic
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  "$adb" -s "$serial" exec-out screencap -p > "$out" || rc=$?
  if [ "$rc" -ne 0 ]; then
    return "$rc"
  fi
  magic=$(head -c 8 "$out" | od -An -tx1 | tr -d ' \n')
  if [ "$magic" != "89504e470d0a1a0a" ]; then
    echo "adb: screenshot output for $out is not a PNG" >&2
    return 1
  fi
  return 0
}

# --- Guarded adb reverse mappings -------------------------------------------------

# Lists reverse mappings for the explicit serial, stripping CR.
drishti_adb_reverse_list() {
  local adb=$1 serial=$2 out rc=0
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  out=$("$adb" -s "$serial" reverse --list 2>/dev/null) || rc=$?
  [ "$rc" -eq 0 ] || return "$rc"
  printf '%s\n' "$out" | tr -d '\r'
}

# Prints normalized "tcp:<host>\ttcp:<guest>" mapping rows for a serial.
drishti_adb_reverse_mappings() {
  local adb=$1 serial=$2 out rc=0
  out=$(drishti_adb_reverse_list "$adb" "$serial") || rc=$?
  [ "$rc" -eq 0 ] || return "$rc"
  printf '%s\n' "$out" | awk '
    {
      hp = ""; gp = "";
      for (i = 1; i <= NF; i++) {
        if ($i ~ /^tcp:[0-9]+$/) {
          if (hp == "") hp = $i;
          else if (gp == "") gp = $i;
        }
      }
      if (hp != "" && gp != "") print hp "\t" gp;
    }'
}

drishti_adb_validate_port() {
  local port=$1
  if ! [[ "$port" =~ ^[0-9]+$ ]] || [ "$port" -lt 1 ] || [ "$port" -gt 65535 ]; then
    echo "adb: invalid TCP port '$port'" >&2
    return 2
  fi
  return 0
}

# Refuses when any requested port already appears as a host or guest port in an
# existing reverse mapping for this serial.
drishti_adb_reverse_check_available() {
  local adb=$1 serial=$2
  shift 2
  local port mappings hp gp existing_port conflict
  if [ "$#" -eq 0 ]; then
    echo "adb: at least one port is required" >&2
    return 2
  fi
  for port in "$@"; do
    drishti_adb_validate_port "$port" || return 2
  done
  mappings=$(drishti_adb_reverse_mappings "$adb" "$serial") || return 2
  while IFS=$'\t' read -r hp gp; do
    [ -n "${hp:-}" ] || continue
    existing_port=${hp#tcp:}
    for port in "$@"; do
      if [ "$port" = "$existing_port" ] || [ "tcp:$port" = "$gp" ]; then
        conflict=$port
        echo "adb: existing reverse mapping conflicts on port $conflict" >&2
        return 1
      fi
    done
  done <<< "$mappings"
  return 0
}

# Adds one explicit serial-scoped same-port reverse mapping, refusing existing
# conflicts, verifies it, and records it in <record-file> for exact cleanup.
drishti_adb_reverse_add() {
  local adb=$1 serial=$2 port=$3 record=$4
  local mappings hp gp found=0
  if [ -z "$record" ]; then
    echo "adb: a record file is required for reverse mappings" >&2
    return 2
  fi
  drishti_adb_validate_port "$port" || return 2
  if [ -f "$record" ] && grep -qx "tcp:$port" "$record" 2>/dev/null; then
    echo "adb: reverse mapping for port $port already recorded" >&2
    return 1
  fi
  drishti_adb_reverse_check_available "$adb" "$serial" "$port" || return $?
  if ! drishti_adb_checked "$adb" "$serial" reverse "tcp:$port" "tcp:$port"; then
    echo "adb: failed to add reverse mapping tcp:$port" >&2
    return 1
  fi
  mappings=$(drishti_adb_reverse_mappings "$adb" "$serial") || mappings=""
  while IFS=$'\t' read -r hp gp; do
    if [ "$hp" = "tcp:$port" ] && [ "$gp" = "tcp:$port" ]; then
      found=1
      break
    fi
  done <<< "$mappings"
  if [ "$found" -ne 1 ]; then
    drishti_adb_checked "$adb" "$serial" reverse --remove "tcp:$port" >/dev/null 2>&1 || true
    echo "adb: reverse mapping tcp:$port did not appear after add; rolled back" >&2
    return 1
  fi
  chmod 600 "$record" 2>/dev/null || true
  printf 'tcp:%s\n' "$port" >> "$record"
  chmod 600 "$record" 2>/dev/null || true
  return 0
}

# Removes only exact ports listed in <record-file>. Never uses --remove-all and
# refuses to remove a port whose current mapping is not the exact recorded one.
drishti_adb_reverse_remove_recorded() {
  local adb=$1 serial=$2 record=$3 rc=0 line port hp gp exact guest_present mappings
  if [ -z "$record" ] || [ ! -f "$record" ]; then
    return 0
  fi
  # Read the record on fd 3: Windows adb.exe drains inherited stdin, which would
  # end this loop after the first mapping.
  while IFS= read -r line <&3; do
    [ -n "$line" ] || continue
    if ! [[ "$line" =~ ^tcp:([0-9]+)$ ]]; then
      echo "adb: invalid reverse record entry '$line'" >&2
      rc=1
      continue
    fi
    port=${BASH_REMATCH[1]}
    drishti_adb_validate_port "$port" || { rc=1; continue; }
    mappings=$(drishti_adb_reverse_mappings "$adb" "$serial") || { rc=1; continue; }
    exact=0
    guest_present=0
    while IFS=$'\t' read -r hp gp; do
      [ -n "${hp:-}" ] || continue
      if [ "$gp" = "tcp:$port" ]; then
        guest_present=1
        if [ "$hp" = "tcp:$port" ]; then
          exact=1
        fi
      fi
    done <<< "$mappings"
    if [ "$exact" -eq 1 ]; then
      if ! drishti_adb_checked "$adb" "$serial" reverse --remove "tcp:$port"; then
        echo "adb: failed to remove reverse mapping tcp:$port" >&2
        rc=1
        continue
      fi
    elif [ "$guest_present" -eq 1 ]; then
      echo "adb: refusing to remove changed/unexpected mapping for device port $port" >&2
      rc=1
      continue
    fi
    mappings=$(drishti_adb_reverse_mappings "$adb" "$serial") || { rc=1; continue; }
    guest_present=0
    while IFS=$'\t' read -r hp gp; do
      [ -n "${hp:-}" ] || continue
      if [ "$gp" = "tcp:$port" ]; then
        guest_present=1
      fi
    done <<< "$mappings"
    if [ "$guest_present" -eq 1 ]; then
      echo "adb: reverse mapping tcp:$port still present after removal" >&2
      rc=1
    fi
  done 3< "$record"
  return "$rc"
}

# --- Guarded adb push helpers ----------------------------------------------------

# Pushes a local file to an explicit serial's /data/local/tmp scratch area with
# Windows host-path conversion. Device target paths are restricted to a simple
# /data/local/tmp/<name> file; directory or traversal targets are refused.
drishti_adb_push() {
  local adb=$1 serial=$2 local=$3 device=$4 host_path
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  if [ ! -f "$local" ] || [ ! -r "$local" ]; then
    echo "adb: local push source is missing or unreadable: $local" >&2
    return 2
  fi
  if ! [[ "$device" =~ ^/data/local/tmp/[A-Za-z0-9._-]+$ ]] ||
     [[ "$device" == *..* ]]; then
    echo "adb: refused unsafe push target '$device' (must be /data/local/tmp/<file>)" >&2
    return 2
  fi
  host_path=$(drishti_adb_install_path "$local" "$adb") || return $?
  drishti_adb_checked "$adb" "$serial" push "$host_path" "$device"
}

# Removes ONLY the pushed throwaway SSH test key /data/local/tmp/dvnc_ed25519.
# This is the operator-approved narrow exception to the generic shell rm guard
# (DV-10-E2); it takes no path argument, is serial-scoped, and verifies absence.
drishti_adb_require_online() { # <adb> <serial>
  local adb=$1 serial=$2 state=""
  if state=$("$adb" -s "$serial" get-state 2>/dev/null | tr -d '\r\n'); then
    [ "$state" = "device" ] && return 0
  fi
  echo "adb: target $serial is not online (state: ${state:-unknown})" >&2
  return 2
}

drishti_adb_cleanup_pushed_test_key() {
  local adb=$1 serial=$2 rc=0
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  drishti_adb_require_online "$adb" "$serial" || return $?
  "$adb" -s "$serial" shell rm -f -- /data/local/tmp/dvnc_ed25519 >/dev/null 2>&1 || rc=$?
  if "$adb" -s "$serial" shell test -e /data/local/tmp/dvnc_ed25519 >/dev/null 2>&1; then
    echo "adb: pushed test key still exists at /data/local/tmp/dvnc_ed25519" >&2
    return 1
  fi
  return "$rc"
}

# Returns success when the pushed test key is absent from the target device.
drishti_adb_verify_test_key_absent() {
  local adb=$1 serial=$2
  if [ -z "$serial" ]; then
    echo "adb: explicit device serial is required" >&2
    return 2
  fi
  drishti_adb_require_online "$adb" "$serial" || return $?
  if "$adb" -s "$serial" shell test -e /data/local/tmp/dvnc_ed25519 >/dev/null 2>&1; then
    echo "adb: /data/local/tmp/dvnc_ed25519 is present" >&2
    return 1
  fi
  return 0
}
