#!/usr/bin/env bash
# Generates an encrypted Ed25519 private key without putting the passphrase in
# ssh-keygen argv. Usage: ssh-keygen-encrypted.sh <key-file> <comment>
set -euo pipefail
: "${SSH_KEY_PASSPHRASE:?set SSH_KEY_PASSPHRASE to the throwaway client key passphrase}"
if [ "$#" -ne 2 ]; then
  echo "usage: ssh-keygen-encrypted.sh <key-file> <comment>" >&2
  exit 2
fi
key_file=$1
comment=$2
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
askpass="$ROOT/scripts/lib/ssh-askpass.sh"
if [ ! -x "$askpass" ]; then
  echo "ssh-keygen-encrypted: askpass helper missing/not executable: $askpass" >&2
  exit 1
fi
umask 077
key_secret=$SSH_KEY_PASSPHRASE
export -n SSH_KEY_PASSPHRASE 2>/dev/null || true
unset SSH_KEY_PASSPHRASE
if [[ "$key_secret" == *$'\n'* || "$key_secret" == *$'\r'* ]]; then
  echo "ssh-keygen-encrypted: passphrase must be a single line" >&2
  exit 1
fi
secret_dir=$(dirname -- "$key_file")
secret_file=$(mktemp "$secret_dir/.askpass.XXXXXX") || {
  echo "ssh-keygen-encrypted: cannot create private askpass file" >&2
  exit 1
}
chmod 600 "$secret_file"
cleanup_askpass() { rm -f -- "$secret_file"; }
trap cleanup_askpass EXIT INT TERM
printf '%s' "$key_secret" > "$secret_file"
unset key_secret
# No -N argument: ssh-keygen prompts through SSH_ASKPASS (forced), so the
# passphrase is not visible in argv or ssh-keygen's environment; askpass reads
# the 0600 secret file, which is removed on every exit path.
SSH_ASKPASS="$askpass" \
SSH_ASKPASS_REQUIRE=force \
DISPLAY="${DISPLAY:-:0}" \
DV_ASKPASS_SECRET_FILE="$secret_file" \
ssh-keygen -q -t ed25519 -f "$key_file" -C "$comment"
rm -f -- "$secret_file"
trap - EXIT INT TERM
chmod 600 "$key_file"
