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
HOST=10.0.2.2
OUT=artifacts
mkdir -p "$OUT"
status=0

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

run_connected_tests() { # <label> <port> [extra gradle args...]
  local label=$1 port=$2
  shift 2
  echo "::group::Instrumented tests: $label at $HOST:$port"
  echo "run-emulator-tests: starting $label pass"
  # Bound each pass so a stuck Gradle/device command cannot hang the whole job.
  timeout 420 ./gradlew --no-daemon --console=plain :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.vncHost="$HOST" \
    -Pandroid.testInstrumentationRunnerArguments.vncPort="$port" \
    -Pandroid.testInstrumentationRunnerArguments.vncPassword="$VNC_PASSWORD" \
    "$@"
  local rc=$?
  echo "run-emulator-tests: $label pass finished with status $rc"
  mkdir -p "$OUT/$label"
  cp -r app/build/outputs/androidTest-results "$OUT/$label/" 2>/dev/null || true
  cp -r app/build/reports/androidTests "$OUT/$label/" 2>/dev/null || true
  # Show the JUnit summary lines in the job log.
  find app/build/outputs/androidTest-results -name 'TEST-*.xml' -exec grep -H '<testsuite ' {} + 2>/dev/null || true
  if [ "$rc" -ne 0 ]; then
    echo "::error::Instrumented tests failed: $label (status $rc)"
    status=1
  fi
  echo "::endgroup::"
}

SESSION_TEST=com.vittix.drishtivnc.VncSessionInstrumentedTest
PKG=com.vittix.drishtivnc

run_connected_tests tigervnc 5971 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.ConnectionFlowUiTest"

run_connected_tests tigervnc-session 5971 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

# The gesture test drives an embedded Raw RFB server on loopback; it only
# needs the emulator and does not use the external vncHost/vncPort arguments.
run_connected_tests gestures 5971 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$PKG.GestureInstrumentedTest"

run_connected_tests x11vnc 5972 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

# Third server: TigerVNC with SecurityTypes=None on its own port/display.
run_connected_tests tigervnc-none 5973 \
  "-Pandroid.testInstrumentationRunnerArguments.class=$SESSION_TEST"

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
  run_connected_tests permission-denied 5971 \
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
run_connected_tests perf 5974 \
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
