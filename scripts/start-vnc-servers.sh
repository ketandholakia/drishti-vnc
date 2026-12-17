#!/usr/bin/env bash
# Starts the throwaway VNC servers used by the emulator job and leaves them
# running for later steps.  All listen on loopback only; the Android emulator
# reaches the runner's loopback through 10.0.2.2.  Each X display shows a
# generated photo so the framebuffer is never just black.
#
#   :71 / 5971  TigerVNC, VncAuth, 1024x768 (UI + session tests, key log)
#   :72 / 5972  x11vnc on Xvfb, VncAuth, 1024x768 (session tests)
#   :73 / 5973  TigerVNC, None auth, 1024x768 (session test for None)
#   :74 / 5974  TigerVNC, None auth, 1920x1080 showing a busy JPEG slideshow
#               (Tight/ZRLE performance baseline)
#   :75 / 5975  TigerVNC, X509Vnc (self-signed cert A), VncAuth (first-use trust)
#   :76 / 5976  TigerVNC, TLSVnc (anonymous TLS), VncAuth (encrypted, unverified)
#   :77 / 5977  TigerVNC, X509Vnc (self-signed cert B), VncAuth (cert-swap test)
#   :78 / 5978  TigerVNC, None auth (clipboard round trip with xclip)
#
# Needs: tigervnc-standalone-server tigervnc-tools x11vnc xvfb x11-utils
# imagemagick feh openssl xclip
set -euo pipefail
: "${VNC_PASSWORD:?set VNC_PASSWORD to the throwaway test password}"
ROOT=$(cd "$(dirname "$0")/.." && pwd)
STATE=$ROOT/build/vnc-servers
rm -rf "$STATE"
mkdir -p "$STATE"

echo "$VNC_PASSWORD" | tigervncpasswd -f > "$STATE/passwd"
convert -size 1024x768 plasma:fractal "$STATE/photo.png"   # photographic, so Tight picks JPEG
# Busy full-screen frames for the perf slideshow: high-frequency plasma
# fractal images change every 0.1 s so Tight/ZRLE have real 1920x1080 work.
# The per-frame roll/modulate guarantees the six frames differ even if a
# particular ImageMagick build ignores -seed for plasma.
for i in 1 2 3 4 5 6; do
  convert -seed "$i" -size 1920x1080 plasma:fractal \
    -roll +$((i * 313 % 1920))+$((i * 211 % 1080)) \
    -modulate $((100 + i * 6)),100,100 -quality 85 "$STATE/perf-$i.jpg"
done
# Two distinct self-signed certificates for the X509Vnc trust/swap tests.
openssl req -x509 -newkey rsa:2048 -nodes -days 30 \
  -keyout "$STATE/x509-a.key" -out "$STATE/x509-a.crt" \
  -subj "/CN=drishti-vnc-test-a/O=Drishti VNC Test" >/dev/null 2>&1
openssl req -x509 -newkey rsa:2048 -nodes -days 30 \
  -keyout "$STATE/x509-b.key" -out "$STATE/x509-b.crt" \
  -subj "/CN=drishti-vnc-test-b/O=Drishti VNC Test" >/dev/null 2>&1
chmod 600 "$STATE/x509-a.key" "$STATE/x509-b.key"

# setsid and redirected stdio keep the servers alive after this step exits.
setsid Xtigervnc :71 -geometry 1024x768 -depth 24 -rfbport 5971 -localhost \
  -SecurityTypes VncAuth -PasswordFile "$STATE/passwd" > "$STATE/tigervnc.log" 2>&1 < /dev/null &
setsid Xvfb :72 -screen 0 1024x768x24 -nolisten tcp > "$STATE/xvfb.log" 2>&1 < /dev/null &
setsid Xtigervnc :73 -geometry 1024x768 -depth 24 -rfbport 5973 -localhost \
  -SecurityTypes None > "$STATE/tigervnc-none.log" 2>&1 < /dev/null &
setsid Xtigervnc :74 -geometry 1920x1080 -depth 24 -rfbport 5974 -localhost \
  -SecurityTypes None > "$STATE/tigervnc-perf.log" 2>&1 < /dev/null &
setsid Xtigervnc :75 -geometry 1024x768 -depth 24 -rfbport 5975 -localhost \
  -SecurityTypes X509Vnc -X509Cert "$STATE/x509-a.crt" -X509Key "$STATE/x509-a.key" \
  -PasswordFile "$STATE/passwd" > "$STATE/tigervnc-x509.log" 2>&1 < /dev/null &
setsid Xtigervnc :76 -geometry 1024x768 -depth 24 -rfbport 5976 -localhost \
  -SecurityTypes TLSVnc -PasswordFile "$STATE/passwd" > "$STATE/tigervnc-tlsvnc.log" 2>&1 < /dev/null &
setsid Xtigervnc :77 -geometry 1024x768 -depth 24 -rfbport 5977 -localhost \
  -SecurityTypes X509Vnc -X509Cert "$STATE/x509-b.crt" -X509Key "$STATE/x509-b.key" \
  -PasswordFile "$STATE/passwd" > "$STATE/tigervnc-x509-b.log" 2>&1 < /dev/null &
setsid Xtigervnc :78 -geometry 1024x768 -depth 24 -rfbport 5978 -localhost \
  -SecurityTypes None -SendCutText -AcceptCutText > "$STATE/tigervnc-clip.log" 2>&1 < /dev/null &
sleep 2
# Record keyboard events on the TigerVNC display so CI can verify that keys
# typed by the Compose UI test reached the server.
setsid env DISPLAY=:71 xev -root -event keyboard > "$STATE/tigervnc.events" 2>&1 < /dev/null &
setsid x11vnc -display :72 -rfbport 5972 -localhost -passwd "$VNC_PASSWORD" -forever -shared -quiet \
  > "$STATE/x11vnc.log" 2>&1 < /dev/null &
sleep 2
DISPLAY=:71 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:72 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:73 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:75 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:76 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:77 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:78 setsid feh --no-fehbg --bg-tile "$STATE/photo.png"
DISPLAY=:74 setsid feh --no-fehbg --fullscreen --slideshow-delay 0.1 \
  "$STATE/perf-1.jpg" "$STATE/perf-2.jpg" "$STATE/perf-3.jpg" \
  "$STATE/perf-4.jpg" "$STATE/perf-5.jpg" "$STATE/perf-6.jpg" \
  > "$STATE/perf-feh.log" 2>&1 < /dev/null &
sleep 2
DISPLAY=:74 xwininfo -root -tree > "$STATE/perf-window.txt" 2>&1 || true
if ! pgrep -f "feh .*perf-1.jpg" >/dev/null 2>&1; then
  echo "perf slideshow (feh on :74) did not stay running" >&2
  cat "$STATE/perf-feh.log" >&2 || true
  exit 1
fi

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
check tigervnc-none 5973
check tigervnc-perf 5974
check tigervnc-x509 5975
check tigervnc-tlsvnc 5976
check tigervnc-x509-b 5977
check tigervnc-clip 5978
