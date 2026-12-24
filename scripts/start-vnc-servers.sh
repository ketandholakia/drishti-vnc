#!/usr/bin/env bash
# Starts the throwaway VNC servers used by the external qualification.
# All listeners are IPv4 loopback only (127.0.0.1); secrets are passed via
# 0600 files (never argv). Dedicated state is under build/vnc-servers with
# tracked PID/PGID/start-time/cmdline metadata and failure-path trap cleanup.
# On WSL2 the Android emulator reaches these fixtures via device 127.0.0.1 +
# guarded per-port `adb reverse` (see DV10_E1_NETWORK_TOPOLOGY.md). The
# 10.0.2.2 host-loopback shortcut applies only to same-host CI Linux.
#
#   :71 / 5971  TigerVNC, VncAuth, 1024x768 (UI + session tests, key log)
#   :72 / 5972  x11vnc on Xvfb, VncAuth, 1024x768 (session tests)
#   :73 / 5973  TigerVNC, None auth, 1024x768 (session test for None)
#   :74 / 5974  TigerVNC, None auth, 1920x1080 busy JPEG slideshow (perf)
#   :75 / 5975  TigerVNC, X509Vnc (self-signed cert A), VncAuth
#   :76 / 5976  TigerVNC, TLSVnc (anonymous TLS), VncAuth
#   :77 / 5977  TigerVNC, X509Vnc (self-signed cert B), VncAuth
#   :78 / 5978  TigerVNC, None auth (clipboard round trip with xclip)
#
# Needs: tigervnc-standalone-server tigervnc-tools x11vnc xvfb x11-utils
# imagemagick feh openssl
set -euo pipefail
umask 077
: "${VNC_PASSWORD:?set VNC_PASSWORD to the throwaway test password}"
VNC_SECRET=$VNC_PASSWORD
# Keep the throwaway secret out of child environments and argv.
export -n VNC_PASSWORD 2>/dev/null || true
unset VNC_PASSWORD
if [[ "$VNC_SECRET" == *$'\n'* || "$VNC_SECRET" == *$'\r'* ]]; then
  echo "start-vnc-servers: VNC_PASSWORD must be a single line" >&2
  exit 1
fi
ROOT=$(cd "${DRISHTI_FIXTURE_ROOT:-$(dirname "$0")/..}" && pwd -P)
# shellcheck source=scripts/lib/fixture-common.sh
. "$ROOT/scripts/lib/fixture-common.sh"

fixture_require_ss || exit 1
STATE=$(fixture_state_path "$ROOT" vnc-servers) || exit 1
fixture_require_absent_state "$STATE"
fixture_require_free_ports 5971 5972 5973 5974 5975 5976 5977 5978
fixture_require_free_displays 71 72 73 74 75 76 77 78
# x11vnc -help writes a large page and may exit non-zero; capture it instead
# of piping into `grep -q` so pipefail/SIGPIPE cannot cause a false stop.
if ! fixture_command_output_contains '-passwdfile' x11vnc -help; then
  echo "start-vnc-servers: installed x11vnc lacks -passwdfile support" >&2
  exit 1
fi

cleanup_on_failure() {
  local rc=$?
  trap - EXIT INT TERM
  if [ "$rc" -ne 0 ]; then
    echo "start-vnc-servers: startup failed (rc=$rc); cleaning up" >&2
    DRISHTI_FIXTURE_ROOT="$ROOT" \
      bash "$ROOT/scripts/stop-vnc-servers.sh" --quiet >/dev/null 2>&1 || true
    exit "$rc"
  fi
}
trap cleanup_on_failure EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

fixture_create_state "$STATE"

printf '%s\n' "$VNC_SECRET" | env -u VNC_SECRET tigervncpasswd -f > "$STATE/passwd"
chmod 600 "$STATE/passwd"
printf '%s\n' "$VNC_SECRET" > "$STATE/x11vnc.pass"
chmod 600 "$STATE/x11vnc.pass"
unset VNC_SECRET

convert -size 1024x768 plasma:fractal "$STATE/photo.png"
for i in 1 2 3 4 5 6; do
  convert -seed "$i" -size 1920x1080 plasma:fractal \
    -roll +$((i * 313 % 1920))+$((i * 211 % 1080)) \
    -modulate $((100 + i * 6)),100,100 -quality 85 "$STATE/perf-$i.jpg"
done
openssl req -x509 -newkey rsa:2048 -nodes -days 30 \
  -keyout "$STATE/x509-a.key" -out "$STATE/x509-a.crt" \
  -subj "/CN=drishti-vnc-test-a/O=Drishti VNC Test" >/dev/null 2>&1
openssl req -x509 -newkey rsa:2048 -nodes -days 30 \
  -keyout "$STATE/x509-b.key" -out "$STATE/x509-b.crt" \
  -subj "/CN=drishti-vnc-test-b/O=Drishti VNC Test" >/dev/null 2>&1
chmod 600 "$STATE/x509-a.key" "$STATE/x509-b.key"
chmod 600 "$STATE/photo.png" "$STATE"/perf-*.jpg "$STATE"/x509-*.crt 2>/dev/null || true

launch_fixture() { # <name> <log-file> <command...>
  fixture_launch_recorded "$STATE" "$1" "$2" "${@:3}"
}

wait_display() { # <display> [timeout-seconds]
  local display=$1 timeout=${2:-20}
  local deadline=$((SECONDS + timeout))
  while [ "$SECONDS" -lt "$deadline" ]; do
    if xwininfo -display ":$display" -root >/dev/null 2>&1; then
      return 0
    fi
    sleep 0.2
  done
  echo "start-vnc-servers: display :$display did not become ready" >&2
  return 1
}

wait_rfb() { # <name> <port> [timeout-seconds]
  local name=$1 port=$2 timeout=${3:-20}
  local deadline=$((SECONDS + timeout)) banner="" rc=1
  while [ "$SECONDS" -lt "$deadline" ]; do
    banner=$(timeout 2 bash -c "exec 3<>/dev/tcp/127.0.0.1/$port; head -c 12 <&3" 2>/dev/null || true)
    if [[ "$banner" == RFB* ]]; then
      echo "$name on 127.0.0.1:$port -> $banner"
      return 0
    fi
    sleep 0.2
  done
  echo "start-vnc-servers: $name did not answer RFB on 127.0.0.1:$port (last=${banner:-no answer})" >&2
  cat "$STATE/$name.log" >&2 || true
  return "$rc"
}

# -UseIPv6=0: -localhost otherwise adds a [::1] listener despite -interface.
# -UseBlacklist=0: the banner probes from readiness and topology checks count
# as failed logins and would lock 127.0.0.1 out before the tests connect.
launch_fixture tigervnc "$STATE/tigervnc.log" \
  Xtigervnc :71 -geometry 1024x768 -depth 24 -rfbport 5971 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes VncAuth -PasswordFile "$STATE/passwd"
launch_fixture xvfb "$STATE/xvfb.log" \
  Xvfb :72 -screen 0 1024x768x24 -nolisten tcp
launch_fixture tigervnc-none "$STATE/tigervnc-none.log" \
  Xtigervnc :73 -geometry 1024x768 -depth 24 -rfbport 5973 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes None
launch_fixture tigervnc-perf "$STATE/tigervnc-perf.log" \
  Xtigervnc :74 -geometry 1920x1080 -depth 24 -rfbport 5974 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes None
launch_fixture tigervnc-x509 "$STATE/tigervnc-x509.log" \
  Xtigervnc :75 -geometry 1024x768 -depth 24 -rfbport 5975 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes X509Vnc -X509Cert "$STATE/x509-a.crt" \
  -X509Key "$STATE/x509-a.key" -PasswordFile "$STATE/passwd"
launch_fixture tigervnc-tlsvnc "$STATE/tigervnc-tlsvnc.log" \
  Xtigervnc :76 -geometry 1024x768 -depth 24 -rfbport 5976 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes TLSVnc -PasswordFile "$STATE/passwd"
launch_fixture tigervnc-x509-b "$STATE/tigervnc-x509-b.log" \
  Xtigervnc :77 -geometry 1024x768 -depth 24 -rfbport 5977 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes X509Vnc -X509Cert "$STATE/x509-b.crt" \
  -X509Key "$STATE/x509-b.key" -PasswordFile "$STATE/passwd"
launch_fixture tigervnc-clip "$STATE/tigervnc-clip.log" \
  Xtigervnc :78 -geometry 1024x768 -depth 24 -rfbport 5978 -interface 127.0.0.1 -localhost -UseIPv6=0 -UseBlacklist=0 \
  -SecurityTypes None -SendCutText -AcceptCutText

for display in 71 72 73 74 75 76 77 78; do
  wait_display "$display"
done

# Record keyboard events on the TigerVNC display so the runner can verify keys.
# stdbuf keeps the event stream line-buffered when redirected to a file.
DISPLAY=:71 launch_fixture xev "$STATE/tigervnc.events" \
  stdbuf -oL -eL xev -root -event keyboard

# Use a 0600 password file so the VNC password never appears in argv.
# WSLg exports WAYLAND_DISPLAY, which makes x11vnc exit silently even with an
# explicit X11 -display. -no6 stops its extra [::1] listener (IPv4 only).
launch_fixture x11vnc "$STATE/x11vnc.log" \
  env -u WAYLAND_DISPLAY -u XDG_SESSION_TYPE \
  x11vnc -display :72 -rfbport 5972 -no6 -localhost -listen 127.0.0.1 \
  -passwdfile "$STATE/x11vnc.pass" -forever -shared -quiet

wait_rfb x11vnc 5972

for display in 71 72 73 75 76 77 78; do
  DISPLAY=":$display" feh --no-fehbg --bg-tile "$STATE/photo.png"
done
DISPLAY=:74 launch_fixture perf-feh "$STATE/perf-feh.log" \
  feh --no-fehbg --fullscreen --slideshow-delay 0.1 \
  "$STATE/perf-1.jpg" "$STATE/perf-2.jpg" "$STATE/perf-3.jpg" \
  "$STATE/perf-4.jpg" "$STATE/perf-5.jpg" "$STATE/perf-6.jpg"
sleep 1
perf_pid=$(awk -F'\t' '$1=="perf-feh" {p=$2} END {print p}' "$STATE/pids.tsv")
if [ -z "$perf_pid" ] || [ ! -d "/proc/$perf_pid" ]; then
  echo "start-vnc-servers: perf slideshow (feh on :74) did not stay running" >&2
  cat "$STATE/perf-feh.log" >&2 || true
  exit 1
fi
DISPLAY=:74 xwininfo -root -tree > "$STATE/perf-window.txt" 2>&1 || true
chmod 600 "$STATE/perf-window.txt" 2>/dev/null || true

wait_rfb tigervnc 5971
wait_rfb tigervnc-none 5973
wait_rfb tigervnc-perf 5974
wait_rfb tigervnc-x509 5975
wait_rfb tigervnc-tlsvnc 5976
wait_rfb tigervnc-x509-b 5977
wait_rfb tigervnc-clip 5978

# Assert every fixture listener is IPv4 loopback only and the SSH
# refused-forward test port remains closed on the WSL host.
for port in 5971 5972 5973 5974 5975 5976 5977 5978; do
  fixture_assert_loopback_port "$port"
done
fixture_assert_port_closed 5999

trap - EXIT INT TERM
echo "start-vnc-servers: ready (state=$STATE)"
