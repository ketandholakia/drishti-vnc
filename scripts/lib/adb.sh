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
# receives the path unchanged; Windows adb.exe receives a Windows path.
drishti_adb_install_path() {
  local path=$1
  if ! drishti_adb_is_windows "${ADB_BIN:-$ADB}"; then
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
  wslpath -w "$path"
}

# Prints the selected adb version's first line without a trailing CR.
drishti_adb_version() {
  local adb=$1
  "$adb" version 2>/dev/null | head -1 | tr -d '\r'
}

# Refuses adb command lines that would destroy data on the target device:
# package removal, `pm clear`, emulator wipe-data, or shell `rm`.
drishti_adb_assert_non_destructive() {
  local prev="" arg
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
      rm|rm\ *)
        if printf '%s\n' "$@" | grep -qx 'shell'; then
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
