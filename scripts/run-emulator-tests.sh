#!/usr/bin/env bash
# Runs the instrumented tests on the already-booted emulator against the
# servers started by start-vnc-servers.sh, one pass at a time:
#   tigervnc        (5971, VncAuth)    ConnectionFlowUiTest
#   tigervnc-session(5971, VncAuth)    VncSessionInstrumentedTest
#   gestures        (embedded server)  GestureInstrumentedTest
#   x11vnc          (5972, VncAuth)    VncSessionInstrumentedTest
#   tigervnc-none   (5973, None auth)  VncSessionInstrumentedTest
#   permission      (API 37+ only)     LocalNetworkPermissionUiTest with the
#                                      permission revoked via adb beforehand
#   perf            (5974, None auth)  PerfInstrumentedTest (Tight then ZRLE,
#                                      30 s each) + DrishtiPerf summary in the log
#
# AndroidJUnitRunner's `class` filter may only run one class reliably, so each
# class gets its own Gradle pass rather than a comma-separated list.
#
# Meant to be run as the `script` of reactivecircus/android-emulator-runner,
# so adb already targets the emulator.  The password comes from $VNC_PASSWORD
# and is only passed to the test as the vncPassword instrumentation argument;
# it is never compiled into the test.  On any failure, logcat and native
# tombstones are copied to artifacts/ and the connected-test reports are
# already under artifacts/<pass>/.
set -uo pipefail
: "${VNC_PASSWORD:?set VNC_PASSWORD to the throwaway test password}"
: "${SSH_PASSWORD:?set SSH_PASSWORD to the throwaway SSH password}"
: "${SSH_KEY_PASSPHRASE:?set SSH_KEY_PASSPHRASE to the throwaway key passphrase}"
HOST=10.0.2.2
OUT=artifacts
mkdir -p "$OUT"
status=0
CLIP_FEED_PID=""
CLIP_WATCH_PID=""

collect_diagnostics() {
  timeout 30 adb logcat -d > "$OUT/logcat.txt" 2>&1 || true
  timeout 30 adb logcat -d -b crash > "$OUT/logcat-crash.txt" 2>&1 || true
  timeout 15 adb root >/dev/null 2>&1 || true
  timeout 20 adb wait-for-device >/dev/null 2>&1 || true
  timeout 30 adb pull /data/tombstones "$OUT/tombstones" >/dev/null 2>&1 || true
  timeout 15 adb shell getprop > "$OUT/getprop.txt" 2>&1 || true
}
stop_emulator() {
  # Stop the emulator here instead of leaving it to the action's shutdown:
  # the emulator's crashpad_handler can outlive it and keep the step's stdio
  # pipes open, which hangs the action's Node process after the tests passed.
  timeout 15 adb emu kill >/dev/null 2>&1 || true
  for _ in $(seq 1 45); do
    pgrep -f qemu-system >/dev/null 2>&1 || break
    sleep 1
  done
  pkill -9 -f crashpad_handler >/dev/null 2>&1 || true
  pkill -9 -f qemu-system >/dev/null 2>&1 || true
}
finish() {
  local rc=$?
  if [ -n "${CLIP_FEED_PID:-}" ]; then
    kill "$CLIP_FEED_PID" >/dev/null 2>&1 || true
  fi
  if [ -n "${CLIP_WATCH_PID:-}" ]; then
    kill "$CLIP_WATCH_PID" >/dev/null 2>&1 || true
  fi
  pkill -f "xclip -selection clipboard" >/dev/null 2>&1 || true
  echo "run-emulator-tests: exiting with status $rc"
  if [ "$rc" -ne 0 ]; then
    collect_diagnostics
  fi
  stop_emulator
}
trap finish EXIT

if [ -n "${EXPECT_PAGE_SIZE:-}" ]; then
  page_size=$(adb shell getconf PAGESIZE 2>/dev/null | tr -d '\r')
  echo "emulator page size: ${page_size:-unknown} (expected $EXPECT_PAGE_SIZE)"
  if [ "$page_size" != "$EXPECT_PAGE_SIZE" ]; then
    echo "::error::emulator reports page size '${page_size}', expected $EXPECT_PAGE_SIZE"
    exit 1
  fi
fi
sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')
echo "emulator sdk: ${sdk:-unknown}, abi: $(adb shell getprop ro.product.cpu.abi 2>/dev/null | tr -d '\r')"

run_connected_tests() { # <label> <port> <expected-tests> [extra gradle args...]
  local label=$1 port=$2 expected=$3
  shift 3
  echo "::group::Instrumented tests: $label at $HOST:$port (expected >= $expected tests)"
  echo "run-emulator-tests: starting $label pass"
  # Bound each pass so a stuck Gradle/device command cannot hang the whole job.
  timeout 420 bash scripts/run-gradle.sh --no-daemon --console=plain :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.vncHost="$HOST" \
    -Pandroid.testInstrumentationRunnerArguments.vncPort="$port" \
    -Pandroid.testInstrumentationRunnerArguments.vncPassword="$VNC_PASSWORD" \
    "$@"
  local rc=$?
  echo "run-emulator-tests: $label pass finished with status $rc"
  mkdir -p "$OUT/$label"
  cp -r app/build/outputs/androidTest-results "$OUT/$label/" 2>/dev/null || true
  cp -r app/build/reports/androidTests "$OUT/$label/" 2>/dev/null || true
  timeout 30 adb logcat -d > "$OUT/$label/logcat.txt" 2>&1 || true
  # Show the JUnit summary lines in the job log.
  find app/build/outputs/androidTest-results -name 'TEST-*.xml' -exec grep -H '<testsuite ' {} + 2>/dev/null || true
  if [ "$rc" -ne 0 ]; then
    echo "::error::Instrumented tests failed: $label (status $rc)"
    status=1
  else
    local counts
    counts=$(python3 - "$OUT/$label" <<'PY'
import glob, os, sys, xml.etree.ElementTree as ET
total = skipped = failures = errors = 0
for path in glob.glob(os.path.join(sys.argv[1], "**", "TEST-*.xml"), recursive=True):
    try:
        root = ET.parse(path).getroot()
    except Exception:
        continue
    suites = [root] if root.tag == "testsuite" else root.findall(".//testsuite")
    for suite in suites:
        total += int(suite.attrib.get("tests", 0))
        skipped += int(suite.attrib.get("skipped", 0))
        failures += int(suite.attrib.get("failures", 0))
        errors += int(suite.attrib.get("errors", 0))
print(f"{total} {skipped} {failures} {errors}")
PY
)
    local total skipped failures errors executed
    read -r total skipped failures errors <<< "$counts"
    executed=$((total - skipped))
    echo "run-emulator-tests: $label test count: tests=$total skipped=$skipped executed=$executed failures=$failures errors=$errors"
    if [ "$executed" -lt "$expected" ] || [ "$failures" -ne 0 ] || [ "$errors" -ne 0 ]; then
      echo "::error::Test count check failed for $label: expected >= $expected executed tests, got $executed (tests=$total skipped=$skipped failures=$failures errors=$errors)"
      status=1
    fi
  fi
  echo "::endgroup::"
}

assert_no_secret_in_logcat() { # <label> <secret>...
  local label=$1
  shift
  local log="$OUT/logcat-secrets-$label.txt"
  # Clear first so we only inspect the current pass. The next pass clears again
  # before connecting; this captures logs from this pass's connect.
  timeout 30 adb logcat -d > "$log" 2>&1 || true
  local secret
  for secret in "$@"; do
    if [ -n "$secret" ]; then
      # The adbd daemon logs the literal `am instrument -e vncPassword ...`
      # shell command line from the test harness. Filter those harness lines;
      # any occurrence in app/system/user logs still fails the check.
      if grep -F -- "$secret" "$log" | grep -v ' adbd ' | grep -v 'adbd service requested' | grep . >/dev/null; then
        echo "::error::Test secret appeared in app/system logcat after $label (redacted)"
        status=1
      fi
    fi
  done
}

SESSION_TEST=com.vittix.drishtivnc.VncSessionInstrumentedTest
PKG=com.vittix.drishtivnc

# Secret-leak pass: clears logcat inside the test, connects, and greps for the password.
timeout 30 adb logcat -c >/dev/null 2>&1 || true
run_connected_tests secret-logcat 5971 1 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.SecretLeakInstrumentedTest"

run_connected_tests tigervnc 5971 1 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.ConnectionFlowUiTest"
assert_no_secret_in_logcat tigervnc "$VNC_PASSWORD"

run_connected_tests tigervnc-session 5971 2 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

# The gesture test drives an embedded Raw RFB server on loopback; it only
# needs the emulator and does not use the external vncHost/vncPort arguments.
run_connected_tests gestures 5971 1 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.GestureInstrumentedTest"

run_connected_tests x11vnc 5972 2 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

# Third server: TigerVNC with SecurityTypes=None on its own port/display.
run_connected_tests tigervnc-none 5973 2 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

# TLS/VeNCrypt: X509Vnc cert A (:75/5975), TLSVnc anonymous (:76/5976),
# X509Vnc cert B (:77/5977) for the changed-fingerprint block/trust-new flow.
timeout 30 adb logcat -c >/dev/null 2>&1 || true
run_connected_tests tls-x509 5975 3 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.SecurityInstrumentedTest" \
  "-Pandroid.testInstrumentationRunnerArguments.vncChangedCertPort=5977" \
  "-Pandroid.testInstrumentationRunnerArguments.vncTlsVncPort=5976" \
  "-Pandroid.testInstrumentationRunnerArguments.vncPlainPort=5971"
assert_no_secret_in_logcat tls-x509 "$VNC_PASSWORD"

# Clipboard round trip against TigerVNC :78/5978 with xclip on the runner.
CLIP_PREFIX=drishti-server-clip
timeout 30 adb logcat -c >/dev/null 2>&1 || true
(
  i=0
  while true; do
    i=$((i + 1))
    printf '%s-%d' "$CLIP_PREFIX" "$i" \
      | DISPLAY=:78 timeout 5 xclip -selection clipboard -loops 1 -silent >/dev/null 2>&1 || true
    sleep 0.2
  done
) &
CLIP_FEED_PID=$!
run_connected_tests clipboard-in 5978 1 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.ClipboardIncomingInstrumentedTest" \
  "-Pandroid.testInstrumentationRunnerArguments.clipboardPrefix=$CLIP_PREFIX"
kill "$CLIP_FEED_PID" >/dev/null 2>&1 || true
wait "$CLIP_FEED_PID" 2>/dev/null || true
CLIP_FEED_PID=""
pkill -f "xclip -selection clipboard" >/dev/null 2>&1 || true

CLIP_TOKEN="drishti-phone-clip-${sdk:-0}-$(date +%s)"
CLIP_OBSERVED="$OUT/clipboard-out-host.txt"
: > "$CLIP_OBSERVED"
(
  for _ in $(seq 1 160); do
    for selection in clipboard primary; do
      for target in UTF8_STRING STRING; do
        candidate=$(timeout 2 env DISPLAY=:78 xclip -o -selection "$selection" -target "$target" 2>/dev/null || true)
        if [[ "$candidate" == *"$CLIP_TOKEN"* ]]; then
          printf '%s' "$candidate" > "$CLIP_OBSERVED"
          exit 0
        fi
      done
    done
    sleep 0.5
  done
) &
CLIP_WATCH_PID=$!
run_connected_tests clipboard-out 5978 1 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.ClipboardOutgoingInstrumentedTest" \
  "-Pandroid.testInstrumentationRunnerArguments.clipboardToken=$CLIP_TOKEN"
kill "$CLIP_WATCH_PID" >/dev/null 2>&1 || true
wait "$CLIP_WATCH_PID" 2>/dev/null || true
CLIP_GOT=$(cat "$CLIP_OBSERVED" 2>/dev/null || true)
if [[ "$CLIP_GOT" != *"$CLIP_TOKEN"* ]]; then
  echo "::error::Phone clipboard token did not reach TigerVNC clipboard (got: ${CLIP_GOT:-empty})"
  status=1
else
  echo "run-emulator-tests: TigerVNC clipboard received phone token"
fi

# SSH tunnel tests: OpenSSH on 2222 (host key A) and 2223 (host key B) in front
# of the localhost-only TigerVNC :71/5971 server. The client key file is pushed
# only for the test to read; the app stores it encrypted in DataStore.
if [ -f build/ssh-servers/client_ed25519 ]; then
  timeout 30 adb push build/ssh-servers/client_ed25519 /data/local/tmp/dvnc_ed25519 >/dev/null || true
fi
timeout 30 adb logcat -c >/dev/null 2>&1 || true
run_connected_tests ssh-tunnel 5971 3 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.SshTunnelInstrumentedTest" \
  "-Pandroid.testInstrumentationRunnerArguments.sshHost=$HOST" \
  "-Pandroid.testInstrumentationRunnerArguments.sshPort=2222" \
  "-Pandroid.testInstrumentationRunnerArguments.sshChangedPort=2223" \
  "-Pandroid.testInstrumentationRunnerArguments.sshUserPassword=dvncpw" \
  "-Pandroid.testInstrumentationRunnerArguments.sshUserKey=dvnckey" \
  "-Pandroid.testInstrumentationRunnerArguments.sshPassword=$SSH_PASSWORD" \
  "-Pandroid.testInstrumentationRunnerArguments.sshKeyPassphrase=$SSH_KEY_PASSPHRASE" \
  "-Pandroid.testInstrumentationRunnerArguments.sshKeyPath=/data/local/tmp/dvnc_ed25519"
assert_no_secret_in_logcat ssh-tunnel "$VNC_PASSWORD" "$SSH_PASSWORD" "$SSH_KEY_PASSPHRASE"

# API 37+ local-network permission denial flow. The target app cannot revoke
# its own permission from inside the instrumentation process without being
# killed, so the runner adb revokes it before Gradle installs and starts this
# filtered pass. UiAutomator presses "Don't allow" in the system dialog.
sdk_num=${sdk:-0}
if [ "$sdk_num" -ge 37 ] 2>/dev/null; then
  echo "run-emulator-tests: revoking ACCESS_LOCAL_NETWORK for the permission-denied pass"
  timeout 30 adb shell pm revoke com.vittix.drishtivnc android.permission.ACCESS_LOCAL_NETWORK || true
  timeout 30 adb shell dumpsys package com.vittix.drishtivnc 2>/dev/null \
    | grep -i 'ACCESS_LOCAL_NETWORK' || true
  run_connected_tests permission-denied 5971 1 \
    "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.LocalNetworkPermissionUiTest" \
    "-Pandroid.testInstrumentationRunnerArguments.expectLocalNetworkDenied=true"
else
  echo "run-emulator-tests: skipping permission-denied pass on sdk ${sdk:-unknown} (< 37)"
fi

# Real-encoding performance baseline: Tight then ZRLE, 30 s each, against the
# busy 1920x1080 TigerVNC slideshow. Capture DrishtiPerf logcat and print a
# median / p95 / fps summary per encoding in the job log.
echo "run-emulator-tests: clearing logcat before the perf pass"
timeout 30 adb logcat -c >/dev/null 2>&1 || true
run_connected_tests perf 5974 2 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.PerfInstrumentedTest"
PERF_LOG="$OUT/perf-drishti-${sdk:-unknown}.txt"
timeout 30 adb logcat -d -v threadtime -s DrishtiPerf:V > "$PERF_LOG" 2>&1 || true
echo "::group::DrishtiPerf summary (emulator sdk ${sdk:-unknown}; x86_64 software GPU regression baseline)"
if ! python3 scripts/perf-summary.py "$PERF_LOG"; then
  echo "::error::DrishtiPerf summary missing samples"
  status=1
fi
echo "::endgroup::"

exit "$status"
