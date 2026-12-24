#!/usr/bin/env bash
# One-command DV-10-E2 live run: preflight, fixtures, the 14 external tests,
# then teardown and teardown verification (always, via trap).
# Needs an interactive terminal: sudo prompts for the throwaway SSH accounts.
# Exit codes: 0 all passed, 2 BLOCKED before or during topology checks, else failed.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."

export ADB_BIN="${ADB_BIN:-/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe}"
export ANDROID_SERIAL="${ANDROID_SERIAL:-emulator-5554}"
# Fresh random throwaway values unless supplied; never printed or stored here.
# Classic VNC authentication only uses the first 8 characters.
: "${VNC_PASSWORD:=$(openssl rand -hex 4)}"
: "${SSH_PASSWORD:=$(openssl rand -hex 12)}"
: "${SSH_KEY_PASSPHRASE:=$(openssl rand -hex 12)}"
export VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE

export OUT_DIR="$PWD/build/device-verification/dv10-external-$(date -u +%Y%m%dT%H%M%SZ)"
mkdir -p "$PWD/build"
PREFLIGHT_LOG="$PWD/build/preflight-dv10-e2-$(date -u +%Y%m%dT%H%M%SZ).txt"
RUN_SSHD_WAS_ABSENT=0
[ -d /run/sshd ] || RUN_SSHD_WAS_ABSENT=1
ATTEMPTED=0
STARTED_VNC=0
STARTED_SSH=0

cleanup() {
  local rc=$?
  trap - EXIT INT TERM
  set +e
  if [ "$STARTED_VNC" = 1 ]; then
    bash scripts/stop-vnc-servers.sh || rc=1
  fi
  if [ "$STARTED_SSH" = 1 ]; then
    bash scripts/stop-ssh-servers.sh || rc=1
  fi
  if [ "$ATTEMPTED" = 1 ]; then
    local -a verify_args=()
    [ "$RUN_SSHD_WAS_ABSENT" = 1 ] && verify_args+=(--run-sshd-absent)
    [ -d "$OUT_DIR" ] && verify_args+=(--evidence-dir "$OUT_DIR")
    [ -f "$OUT_DIR/reverse-before.txt" ] &&
      verify_args+=(--reverse-before "$OUT_DIR/reverse-before.txt")
    if ! bash scripts/verify-teardown-external.sh "${verify_args[@]}"; then
      echo "DV-10-E2 teardown verification FAILED" >&2
      [ "$rc" -eq 0 ] && rc=1
    fi
  fi
  exit "$rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# Cache interactive sudo for account setup/cleanup; preflight rechecks it.
# If sudo prompts or refuses, stop here and inspect the message before any
# fixture/account mutation.
sudo -v

if ! bash scripts/preflight-external-vnc.sh | tee "$PREFLIGHT_LOG"; then
  echo "DV-10-E2 preflight did not PASS; stopping before fixtures/tests" >&2
  exit 2
fi

ATTEMPTED=1
STARTED_VNC=1
bash scripts/start-vnc-servers.sh
STARTED_SSH=1
bash scripts/start-ssh-servers.sh

set +e
bash scripts/run-external-qualification.sh
QUAL_RC=$?
set -e
echo "external qualification exit code: $QUAL_RC"

if ! bash scripts/stop-vnc-servers.sh; then QUAL_RC=1; fi
STARTED_VNC=0
if ! bash scripts/stop-ssh-servers.sh; then QUAL_RC=1; fi
STARTED_SSH=0
exit "$QUAL_RC"
