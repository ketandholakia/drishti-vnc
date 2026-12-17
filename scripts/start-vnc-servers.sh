#!/usr/bin/env bash
# Starts the throwaway VNC servers used by the emulator job and leaves them
# running for later steps.  TigerVNC listens on :71 / port 5971 and x11vnc on
# :72 / port 5972, both on loopback only; the Android emulator reaches the
# runner's loopback through 10.0.2.2.  Each X display shows a generated photo
# so the framebuffer is never just black.
#
# Needs: tigervnc-standalone-server tigervnc-tools x11vnc xvfb x11-utils
# imagemagick feh
set -euo pipefail
: "${VNC_PASSWORD:?set VNC_PASSWORD to the throwaway test password}"
ROOT=$(cd "$(dirname "$0")/.." && pwd)
STATE=$ROOT/build/vnc-servers
rm -rf "$STATE"
mkdir -p "$STATE"

echo "$VNC_PASSWORD" | tigervncpasswd -f > "$STATE/passwd"
convert -size 1024x768 plasma:fractal "$STATE/photo.png"   # photographic, so Tight picks JPEG

# setsid and redirected stdio keep the servers alive after this step exits.
setsid Xtigervnc :71 -geometry 1024x768 -depth 24 -rfbport 5971 -localhost \
  -SecurityTypes VncAuth -PasswordFile "$STATE/passwd" > "$STATE/tigervnc.log" 2>&1 < /dev/null &
setsid Xvfb :72 -screen 0 1024x768x24 -nolisten tcp > "$STATE/xvfb.log" 2>&1 < /dev/null &
sleep 2
# Record keyboard events on the TigerVNC display so CI can verify that keys
# typed by the Compose UI test reached the server.
setsid env DISPLAY=:71 xev -root -event keyboard > "$STATE/tigervnc.events" 2>&1 < /dev/null &
setsid x11vnc -display :72 -rfbport 5972 -localhost -passwd "$VNC_PASSWORD" -forever -shared -quiet \
  > "$STATE/x11vnc.log" 2>&1 < /dev/null &
sleep 2
DISPLAY=:71 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:72 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
sleep 1

check() { # <name> <port>
  local banner=""
  banner=$(timeout 5 bash -c "exec 3<>/dev/tcp/127.0.0.1/$2; head -c 12 <&3" 2>/dev/null || true)
  echo "$1 on 127.0.0.1:$2 -> ${banner:-no answer}"
  if [[ "$banner" != RFB* ]]; then
    cat "$STATE/$1.log" >&2 || true
    exit 1
  fi
}
check tigervnc 5971
check x11vnc 5972
