#!/usr/bin/env bash
# Runs the host smoke test against throwaway TigerVNC and x11vnc servers.
# Needs: tigervnc-standalone-server tigervnc-tools x11vnc xvfb x11-utils imagemagick feh
set -euo pipefail
BIN=${1:-build/host/vnc_smoke}
export VNC_PASSWORD=drishti1
tmp=$(mktemp -d); pids=()
trap 'kill "${pids[@]}" 2>/dev/null || true; rm -rf "$tmp"' EXIT
echo "$VNC_PASSWORD" | tigervncpasswd -f > "$tmp/passwd"
convert -size 1024x768 plasma:fractal "$tmp/photo.png"   # photographic, so Tight picks JPEG

run() { # <name> <display> <port>
  DISPLAY=$2 feh --no-fehbg --bg-tile "$tmp/photo.png"
  DISPLAY=$2 stdbuf -oL xev -root -event button > "$tmp/$1.events" & pids+=($!)
  sleep 1
  echo "== $1"
  "$BIN" 127.0.0.1 "$3" 20 > "$tmp/$1.log" 2>&1 || { tail -20 "$tmp/$1.log"; return 1; }
  tail -1 "$tmp/$1.log"
  sleep 1
  echo "button presses seen by the X server: $(grep -c ButtonPress "$tmp/$1.events")"
  if VNC_PASSWORD=wrong "$BIN" 127.0.0.1 "$3" 1 > "$tmp/$1.bad" 2>&1; then
    echo "wrong password was accepted"; return 1
  fi
  echo "wrong password rejected"
}

Xtigervnc :71 -geometry 1024x768 -depth 24 -rfbport 5971 -localhost \
  -SecurityTypes VncAuth -PasswordFile "$tmp/passwd" > "$tmp/tiger.srv" 2>&1 & pids+=($!)
Xvfb :72 -screen 0 1024x768x24 -nolisten tcp > "$tmp/xvfb.srv" 2>&1 & pids+=($!)
sleep 2
x11vnc -display :72 -rfbport 5972 -localhost -passwd "$VNC_PASSWORD" -forever -shared -quiet \
  > "$tmp/x11vnc.srv" 2>&1 & pids+=($!)
sleep 2
run TigerVNC :71 5971
run x11vnc :72 5972
