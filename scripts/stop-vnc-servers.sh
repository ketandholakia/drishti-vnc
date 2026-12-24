#!/usr/bin/env bash
# Stops only the fixture processes recorded by start-vnc-servers.sh and removes
# its verified state directory. Idempotent; never uses broad pattern kills.
set -uo pipefail
QUIET=0
if [ "${1:-}" = "--quiet" ]; then
  QUIET=1
  shift
fi
if [ "$#" -gt 0 ]; then
  echo "usage: stop-vnc-servers.sh [--quiet]" >&2
  exit 2
fi
ROOT=$(cd "${DRISHTI_FIXTURE_ROOT:-$(dirname "$0")/..}" && pwd -P)
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"
STATE=$(fixture_state_path "$ROOT" vnc-servers) || exit 1

rc=0
if [ -L "$STATE" ]; then
  echo "stop-vnc-servers: refusing symlinked state directory: $STATE" >&2
  exit 1
fi
if [ -d "$STATE" ]; then
  state_uid=$(stat -c '%u' "$STATE" 2>/dev/null || echo "")
  if [ -n "$state_uid" ] && [ "$state_uid" != "$(id -u)" ]; then
    echo "stop-vnc-servers: state owned by uid $state_uid, refusing cleanup" >&2
    exit 1
  fi
  if [ -f "$STATE/owner" ]; then
    owner_uid=$(sed -n 's/^owner-uid=//p' "$STATE/owner")
    if [ -n "$owner_uid" ] && [ "$owner_uid" != "$(id -u)" ]; then
      echo "stop-vnc-servers: state owned by uid $owner_uid, refusing cleanup" >&2
      exit 1
    fi
  fi
  fixture_stop_recorded_pids "$STATE" || rc=1
  fixture_require_ss || rc=1
  if [ "$rc" -eq 0 ]; then
    for port in 5971 5972 5973 5974 5975 5976 5977 5978; do
      if fixture_port_listening "$port"; then
        echo "stop-vnc-servers: fixture port $port is still listening" >&2
        rc=1
      fi
    done
    x11_dir=${DRISHTI_X11_DIR:-/tmp/.X11-unix}
    x11_lock_dir=${DRISHTI_X11_LOCK_DIR:-/tmp}
    for display in 71 72 73 74 75 76 77 78; do
      for path in "$x11_dir/X$display" "$x11_lock_dir/.X$display-lock"; do
        if [ -e "$path" ] || [ -L "$path" ]; then
          echo "stop-vnc-servers: fixture display resource remains: $path" >&2
          rc=1
        fi
      done
    done
  fi
fi
if [ "$rc" -eq 0 ]; then
  fixture_remove_state "$ROOT" vnc-servers || rc=1
else
  echo "stop-vnc-servers: recorded-process termination or post-stop fixture check failed; keeping state metadata" >&2
fi
if [ "$QUIET" -eq 0 ]; then
  if [ "$rc" -eq 0 ]; then
    echo "stop-vnc-servers: stopped and cleaned state"
  else
    echo "stop-vnc-servers: cleanup incomplete" >&2
  fi
fi
exit "$rc"
