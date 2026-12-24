#!/usr/bin/env bash
# Non-interactive askpass helper for the throwaway SSH client key generation.
# The secret is read from a private 0600 file created by the helper (preferred)
# or, for compatibility/tests, from an environment variable; it is never placed
# on a command line.
set -euo pipefail
secret=""
if [ -n "${DV_ASKPASS_SECRET_FILE:-}" ]; then
  file=$DV_ASKPASS_SECRET_FILE
  if [ -L "$file" ] || [ ! -f "$file" ] || [ ! -r "$file" ]; then
    echo "ssh-askpass: secret file is missing or unsafe: $file" >&2
    exit 1
  fi
  secret=$(cat -- "$file")
elif [ -n "${DV_ASKPASS_SECRET:-}" ]; then
  secret=$DV_ASKPASS_SECRET
fi
if [ -z "$secret" ]; then
  echo "ssh-askpass: no secret supplied (file/env missing or empty)" >&2
  exit 1
fi
printf '%s\n' "$secret"
