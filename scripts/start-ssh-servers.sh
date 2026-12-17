#!/usr/bin/env bash
# Starts two throwaway OpenSSH daemons on the runner host for the instrumented
# SSH tunnel tests:
#   :2222 host key A (password user + Ed25519 key user, TCP forwarding allowed)
#   :2223 host key B (same users, different host key -> TOFU change test)
# Also generates an encrypted Ed25519 client key for the key user.
#
# Needs: openssh-server openssh-client sudo
set -euo pipefail
: "${SSH_PASSWORD:?set SSH_PASSWORD to the throwaway SSH password}"
: "${SSH_KEY_PASSPHRASE:?set SSH_KEY_PASSPHRASE to the throwaway client key passphrase}"
ROOT=$(cd "$(dirname "$0")/.." && pwd)
STATE=$ROOT/build/ssh-servers
rm -rf "$STATE"
mkdir -p "$STATE"
chmod 700 "$STATE"

PW_USER=dvncpw
KEY_USER=dvnckey
for user in "$PW_USER" "$KEY_USER"; do
  if ! id -u "$user" >/dev/null 2>&1; then
    sudo useradd -m -s /bin/bash "$user"
  fi
done
echo "$PW_USER:$SSH_PASSWORD" | sudo chpasswd
# OpenSSH with UsePAM no rejects public-key logins for accounts whose shadow
# password is locked ("!"), so give the key user a throwaway password too.
echo "$KEY_USER:$SSH_PASSWORD" | sudo chpasswd

ssh-keygen -q -t ed25519 -f "$STATE/client_ed25519" -N "$SSH_KEY_PASSPHRASE" -C "drishti-vnc-test"
chmod 600 "$STATE/client_ed25519"

sudo mkdir -p "/home/$KEY_USER/.ssh"
sudo cp "$STATE/client_ed25519.pub" "/home/$KEY_USER/.ssh/authorized_keys"
sudo chown -R "$KEY_USER:$KEY_USER" "/home/$KEY_USER/.ssh"
sudo chmod 700 "/home/$KEY_USER/.ssh"
sudo chmod 600 "/home/$KEY_USER/.ssh/authorized_keys"

ssh-keygen -q -t ed25519 -f "$STATE/host_ed25519_a" -N "" -C "drishti-host-a"
ssh-keygen -q -t ed25519 -f "$STATE/host_ed25519_b" -N "" -C "drishti-host-b"

write_config() { # <name> <port> <hostkey>
  local name=$1 port=$2 hostkey=$3
  cat > "$STATE/sshd-$name.conf" <<EOF
Port $port
ListenAddress 0.0.0.0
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
}
write_config a 2222 "$STATE/host_ed25519_a"
write_config b 2223 "$STATE/host_ed25519_b"

sudo mkdir -p /run/sshd
sudo /usr/sbin/sshd -t -f "$STATE/sshd-a.conf"
sudo /usr/sbin/sshd -t -f "$STATE/sshd-b.conf"
sudo /usr/sbin/sshd -f "$STATE/sshd-a.conf" -E "$STATE/sshd-a.log"
sudo /usr/sbin/sshd -f "$STATE/sshd-b.conf" -E "$STATE/sshd-b.log"
sudo chmod 644 "$STATE/sshd-a.log" "$STATE/sshd-b.log" 2>/dev/null || true
sleep 1

check_ssh() { # <name> <port>
  local banner=""
  banner=$(timeout 5 bash -c "exec 3<>/dev/tcp/127.0.0.1/$2; head -c 8 <&3" 2>/dev/null || true)
  echo "sshd $1 on 127.0.0.1:$2 -> ${banner:-no answer}"
  if [[ "$banner" != SSH-2.0* ]]; then
    cat "$STATE/sshd-$1.log" >&2 || true
    exit 1
  fi
}
check_ssh a 2222
check_ssh b 2223
