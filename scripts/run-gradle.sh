#!/usr/bin/env bash
# Runs ./gradlew with a short retry loop for transient repository/network
# failures (Maven Central 429s and reset connections). Real build/test errors
# are returned immediately. Temporary output logs are removed on exit.
set -uo pipefail
max_attempts=${GRADLE_RETRY_ATTEMPTS:-4}
log=$(mktemp)
trap 'rm -f "$log"' EXIT
for attempt in $(seq 1 "$max_attempts"); do
  set +e
  ./gradlew "$@" 2>&1 | tee "$log"
  rc=${PIPESTATUS[0]}
  set -e
  if [ "$rc" -eq 0 ]; then
    exit 0
  fi
  if [ "$attempt" -lt "$max_attempts" ] &&
    grep -Eq 'Could not (GET|resolve)|status code 429|Too Many Requests|Connection reset|Read timed out|Could not download' "$log"; then
    echo "run-gradle: transient network/repository failure (attempt $attempt/$max_attempts); retrying..." >&2
    sleep $((attempt * 10))
    continue
  fi
  exit "$rc"
done
exit 1
