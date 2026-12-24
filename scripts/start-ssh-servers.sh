#!/usr/bin/env bash
# Starts two throwaway OpenSSH daemons on the runner host for the instrumented
# SSH tunnel tests:
#   :2222 host key A (password user + Ed25519 key user, TCP forwarding allowed)
#   :2223 host key B (same users, different host key -> TOFU change test)
# Also generates an encrypted Ed25519 client key for the key user.
#
# All listeners are IPv4 loopback only (127.0.0.1). The passphrase is supplied
# through a forced askpass helper (environment/stdio), never ssh-keygen argv.
# Throwaway accounts are created only after approval; only accounts created by
# this run are removed by stop-ssh-servers.sh.
#
# Needs: openssh-server openssh-client sudo
set -euo pipefail
umask 077
: "${SSH_PASSWORD:?set SSH_PASSWORD to the throwaway SSH password}"
: "${SSH_KEY_PASSPHRASE:?set SSH_KEY_PASSPHRASE to the throwaway client key passphrase}"
SSH_PW_SECRET=$SSH_PASSWORD
SSH_KEY_SECRET=$SSH_KEY_PASSPHRASE
# Do not leak secrets into child environments (sshd, log collectors, etc.).
export -n SSH_PASSWORD SSH_KEY_PASSPHRASE 2>/dev/null || true
unset SSH_PASSWORD SSH_KEY_PASSPHRASE
for secret in "$SSH_PW_SECRET" "$SSH_KEY_SECRET"; do
  if [[ "$secret" == *$'\n'* || "$secret" == *$'\r'* ]]; then
    echo "start-ssh-servers: SSH credentials must be single-line values" >&2
    exit 1
  fi
done
if [[ "$SSH_PW_SECRET" == *:* ]]; then
  echo "start-ssh-servers: SSH_PASSWORD must not contain ':' (chpasswd separator)" >&2
  exit 1
fi
ROOT=$(cd "${DRISHTI_FIXTURE_ROOT:-$(dirname "$0")/..}" && pwd -P)
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"

fixture_require_ss || exit 1
STATE=$(fixture_state_path "$ROOT" ssh-servers) || exit 1
PW_USER=dvncpw
KEY_USER=dvnckey

fixture_require_absent_state "$STATE"
fixture_require_free_ports 2222 2223 5999

if [ ! -x /usr/sbin/sshd ]; then
  echo "start-ssh-servers: /usr/sbin/sshd is missing or not executable" >&2
  exit 1
fi
if [ ! -x "$ROOT/scripts/lib/ssh-keygen-encrypted.sh" ]; then
  echo "start-ssh-servers: scripts/lib/ssh-keygen-encrypted.sh is not executable" >&2
  exit 1
fi

for user in "$PW_USER" "$KEY_USER"; do
  if id -u "$user" >/dev/null 2>&1; then
    echo "start-ssh-servers: fixture account $user already exists; refusing to modify pre-existing state" >&2
    echo "start-ssh-servers: remove the stale account (userdel -r $user) before rerunning" >&2
    exit 1
  fi
done

if sshd_conflicts=$(fixture_system_sshd_conflicts); then
  echo "start-ssh-servers: refusing to start fixtures alongside a system sshd:" >&2
  printf '%s\n' "$sshd_conflicts" | sed 's/^/start-ssh-servers:   /' >&2
  exit 1
fi

cleanup_on_failure() {
  local rc=$?
  trap - EXIT INT TERM
  if [ "$rc" -ne 0 ]; then
    echo "start-ssh-servers: startup failed (rc=$rc); cleaning up" >&2
    DRISHTI_FIXTURE_ROOT="$ROOT" \
      bash "$ROOT/scripts/stop-ssh-servers.sh" --quiet >/dev/null 2>&1 || true
    exit "$rc"
  fi
}
trap cleanup_on_failure EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

fixture_create_state "$STATE"
printf '%s=absent\n%s=absent\n' "$PW_USER" "$KEY_USER" > "$STATE/accounts-pre"
chmod 600 "$STATE/accounts-pre"
run_sshd_dir=${DRISHTI_RUN_SSHD_DIR:-/run/sshd}
if [ -d "$run_sshd_dir" ]; then
  printf 'preexisting\n' > "$STATE/run-sshd-state"
else
  printf 'created\n' > "$STATE/run-sshd-state"
fi
chmod 600 "$STATE/run-sshd-state"

create_account() { # <user>
  local user=$1
  case "$user" in
    "$PW_USER"|"$KEY_USER") ;;
    *) echo "start-ssh-servers: refusing unexpected account '$user'" >&2; return 1 ;;
  esac
  # Record intent before useradd so a crash between useradd and bookkeeping
  # cannot leave an unlisted account; stop-ssh only removes accounts it lists
  # and verifies they were absent before this run.
  printf '%s\n' "$user" >> "$STATE/created-accounts"
  chmod 600 "$STATE/created-accounts"
  sudo useradd -m -s /bin/bash "$user"
}
create_account "$PW_USER"
create_account "$KEY_USER"

# Passwords are fed via stdin, never via argv. OpenSSH with UsePAM no rejects
# public-key logins for accounts whose shadow password is locked ("!"), so the
# key user gets the same throwaway password.
printf '%s:%s\n%s:%s\n' \
  "$PW_USER" "$SSH_PW_SECRET" "$KEY_USER" "$SSH_PW_SECRET" | sudo chpasswd

# Generate the encrypted client key via forced askpass, avoiding -N <secret>.
SSH_KEY_PASSPHRASE="$SSH_KEY_SECRET" \
  "$ROOT/scripts/lib/ssh-keygen-encrypted.sh" \
  "$STATE/client_ed25519" "drishti-vnc-test"
chmod 600 "$STATE/client_ed25519"
if ssh-keygen -y -f "$STATE/client_ed25519" -P '' >/dev/null 2>&1; then
  echo "start-ssh-servers: generated client key unexpectedly has no passphrase" >&2
  exit 1
fi
unset SSH_PW_SECRET SSH_KEY_SECRET

sudo install -d -m 700 -o "$KEY_USER" -g "$KEY_USER" "/home/$KEY_USER/.ssh"
sudo install -m 600 -o "$KEY_USER" -g "$KEY_USER" \
  "$STATE/client_ed25519.pub" "/home/$KEY_USER/.ssh/authorized_keys"

ssh-keygen -q -t ed25519 -f "$STATE/host_ed25519_a" -N "" -C "drishti-host-a"
ssh-keygen -q -t ed25519 -f "$STATE/host_ed25519_b" -N "" -C "drishti-host-b"
chmod 600 "$STATE/host_ed25519_a" "$STATE/host_ed25519_b" \
  "$STATE/host_ed25519_a.pub" "$STATE/host_ed25519_b.pub"

write_config() { # <name> <port> <hostkey>
  local name=$1 port=$2 hostkey=$3
  cat > "$STATE/sshd-$name.conf" <<EOF
Port $port
ListenAddress 127.0.0.1
HostKey $hostkey
PidFile $STATE/sshd-$name.pid
PasswordAuthentication yes
KbdInteractiveAuthentication no
PubkeyAuthentication yes
PermitRootLogin no
AllowTcpForwarding yes
AllowUsers $PW_USER $KEY_USER
UsePAM no
StrictModes no
LogLevel VERBOSE
EOF
  chmod 600 "$STATE/sshd-$name.conf"
}
write_config a 2222 "$STATE/host_ed25519_a"
write_config b 2223 "$STATE/host_ed25519_b"

# Pre-create logs as the invoking user with 0600 so sshd (root) appends to a
# private file that remains readable for evidence collection.
: > "$STATE/sshd-a.log"
: > "$STATE/sshd-b.log"
chmod 600 "$STATE/sshd-a.log" "$STATE/sshd-b.log"

sudo mkdir -p "$run_sshd_dir"
if [ "$(cat "$STATE/run-sshd-state")" = "created" ]; then
  sudo chmod 755 "$run_sshd_dir"
fi
sudo /usr/sbin/sshd -t -f "$STATE/sshd-a.conf"
sudo /usr/sbin/sshd -t -f "$STATE/sshd-b.conf"

record_sshd() { # <name>
  local name=$1 pidfile="$STATE/sshd-$1.pid" pid=""
  local i
  for i in $(seq 1 100); do
    if [ -e "$pidfile" ]; then
      pid=$(sudo cat "$pidfile" 2>/dev/null | tr -d '[:space:]' || true)
      if [ -n "$pid" ] && fixture_pid_starttime "$pid" >/dev/null 2>&1; then
        break
      fi
    fi
    sleep 0.05
  done
  if [ -z "$pid" ] || ! fixture_pid_starttime "$pid" >/dev/null 2>&1; then
    echo "start-ssh-servers: sshd-$name failed to start" >&2
    [ -f "$STATE/sshd-$name.log" ] && cat "$STATE/sshd-$name.log" >&2 || true
    return 1
  fi
  sudo chown "$(id -u):$(id -g)" "$pidfile" 2>/dev/null || true
  chmod 600 "$pidfile" 2>/dev/null || true
  fixture_record_pid "$STATE" "sshd-$name" "$pid"
}

# Start and record each daemon immediately so a failure starting the second
# daemon cannot leave the first unrecorded.
start_sshd() { # <name>
  local name=$1
  sudo /usr/sbin/sshd -f "$STATE/sshd-$name.conf" -E "$STATE/sshd-$name.log"
  record_sshd "$name"
}
start_sshd a
start_sshd b

# Keep logs readable by the invoking user but never wider than 0600.
for log in "$STATE/sshd-a.log" "$STATE/sshd-b.log"; do
  sudo chown "$(id -u):$(id -g)" "$log" 2>/dev/null || true
  chmod 600 "$log" 2>/dev/null || true
done

wait_ssh() { # <name> <port> [timeout-seconds]
  local name=$1 port=$2 timeout=${3:-20}
  local deadline=$((SECONDS + timeout)) banner=""
  while [ "$SECONDS" -lt "$deadline" ]; do
    banner=$(timeout 2 bash -c "exec 3<>/dev/tcp/127.0.0.1/$port; head -c 8 <&3" 2>/dev/null || true)
    if [[ "$banner" == SSH-2.0* ]]; then
      echo "sshd $name on 127.0.0.1:$port -> $banner"
      return 0
    fi
    sleep 0.2
  done
  echo "start-ssh-servers: sshd $name did not answer on 127.0.0.1:$port (last=${banner:-no answer})" >&2
  [ -f "$STATE/sshd-$name.log" ] && cat "$STATE/sshd-$name.log" >&2 || true
  return 1
}
wait_ssh a 2222
wait_ssh b 2223

# Assert the listeners are IPv4 loopback only and the refused-forward test port
# remains closed on the WSL host.
fixture_assert_loopback_port 2222
fixture_assert_loopback_port 2223
fixture_assert_port_closed 5999

trap - EXIT INT TERM
echo "start-ssh-servers: ready (state=$STATE)"
