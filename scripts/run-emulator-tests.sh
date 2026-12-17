#!/usr/bin/env bash
# Runs the instrumented tests on the already-booted emulator against the
# TigerVNC (5971) and x11vnc (5972) servers started by start-vnc-servers.sh,
# one after the other.  Meant to be run as the `script` of
# reactivecircus/android-emulator-runner, so adb already targets the emulator.
#
# The password comes from $VNC_PASSWORD and is only passed to the test as the
# vncPassword instrumentation argument; it is never compiled into the test.
# On any failure, logcat and native tombstones are copied to artifacts/ and
# the connected-test reports are already under artifacts/<server>/.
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
echo "emulator sdk: $(adb shell getprop ro.build.version.sdk | tr -d '\r'), abi: $(adb shell getprop ro.product.cpu.abi | tr -d '\r')"

for entry in tigervnc:5971 x11vnc:5972; do
  name=${entry%%:*}
  port=${entry##*:}
  extra=()
  if [ "$name" = "x11vnc" ]; then
    # Compose UI test runs once, against TigerVNC; x11vnc runs the session test.
    extra+=("-Pandroid.testInstrumentationRunnerArguments.class=com.vittix.drishtivnc.VncSessionInstrumentedTest")
  fi
  echo "::group::Instrumented tests against $name at $HOST:$port"
  echo "run-emulator-tests: starting $name pass"
  # Bound each pass so a stuck Gradle/device command cannot hang the whole job.
  timeout 420 ./gradlew --no-daemon --console=plain :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.vncHost="$HOST" \
    -Pandroid.testInstrumentationRunnerArguments.vncPort="$port" \
    -Pandroid.testInstrumentationRunnerArguments.vncPassword="$VNC_PASSWORD" \
    "${extra[@]}"
  rc=$?
  echo "run-emulator-tests: $name pass finished with status $rc"
  mkdir -p "$OUT/$name"
  cp -r app/build/outputs/androidTest-results "$OUT/$name/" 2>/dev/null || true
  cp -r app/build/reports/androidTests "$OUT/$name/" 2>/dev/null || true
  # Show the JUnit summary lines in the job log.
  find app/build/outputs/androidTest-results -name 'TEST-*.xml' -exec grep -H '<testsuite ' {} + 2>/dev/null || true
  if [ "$rc" -ne 0 ]; then
    echo "::error::Instrumented tests failed against $name (status $rc)"
    status=1
  fi
  echo "::endgroup::"
done
exit $status
