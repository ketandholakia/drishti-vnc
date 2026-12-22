#!/usr/bin/env bash
# One-command emulator qualification for Drishti VNC.
#
# Example (Windows AVD reachable through Windows adb.exe from WSL2):
#   ADB_BIN="/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe" \
#   ANDROID_SERIAL="emulator-5554" \
#   bash scripts/qualify-emulator.sh
#
# Steps: device preflight, build debug + androidTest APKs, install both with
# `install -r`, launch the app, capture sanitised launch logcat, run all
# self-contained instrumentation classes and write structured results.
#
# Options:
#   --skip-build       reuse existing APKs
#   --out DIR          output directory (default build/device-verification/dv10-<stamp>)
#   --serial SERIAL    target serial (overrides ANDROID_SERIAL)
#   --classes A,B      comma-separated instrumentation classes (default: self-contained set)
#   --preflight-only   stop after verify-device.sh --preflight
#
# Exit codes: 0 PASS, 1 FAIL, 2 BLOCKED.
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 2
# shellcheck source=scripts/lib/adb.sh
. "$ROOT/scripts/lib/adb.sh"

APP_PACKAGE="com.vittix.drishtivnc"
RUNNER="com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner"
APP_APK="app/build/outputs/apk/debug/app-debug.apk"
TEST_APK="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

SERIAL="${ANDROID_SERIAL:-}"
OUT=""
SKIP_BUILD=0
PREFLIGHT_ONLY=0
CLASSES=""

while [ $# -gt 0 ]; do
  case "$1" in
    --skip-build) SKIP_BUILD=1 ;;
    --preflight-only) PREFLIGHT_ONLY=1 ;;
    --out) [ $# -ge 2 ] || { echo "qualify-emulator: --out needs a path" >&2; exit 2; }; OUT="$2"; shift ;;
    --serial) [ $# -ge 2 ] || { echo "qualify-emulator: --serial needs a value" >&2; exit 2; }; SERIAL="$2"; shift ;;
    --classes) [ $# -ge 2 ] || { echo "qualify-emulator: --classes needs a value" >&2; exit 2; }; CLASSES="$2"; shift ;;
    -h|--help) sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "qualify-emulator: unknown option $1" >&2; exit 2 ;;
  esac
  shift
done

if [ -z "$SERIAL" ]; then
  echo "qualify-emulator: set ANDROID_SERIAL or pass --serial (explicit serial required)" >&2
  exit 2
fi
if ! ADB=$(drishti_adb_resolve_bin); then
  echo "qualify-emulator: adb not found; set ADB_BIN or add adb to PATH" >&2
  exit 2
fi
if drishti_adb_is_windows "$ADB"; then
  ADB_KIND="windows"
else
  ADB_KIND="linux"
fi

STAMP=$(date -u +%Y%m%dT%H%M%SZ)
OUT="${OUT:-build/device-verification/dv10-${STAMP}}"
mkdir -p "$OUT" || { echo "qualify-emulator: cannot create $OUT" >&2; exit 2; }
echo "qualify-emulator: adb=$ADB ($ADB_KIND) serial=$SERIAL out=$OUT"

# Every device command goes through the non-destructive ADB guard.
adb_run() {
  drishti_adb_checked "$ADB" "$SERIAL" "$@"
}

run_preflight() {
  ADB_BIN="$ADB" bash scripts/verify-device.sh --preflight \
    --serial "$SERIAL" --apk "$APP_APK" --test-apk "$TEST_APK" \
    --out "$OUT/preflight" > "$OUT/preflight.log" 2>&1
}

# 1. Device preflight (if APKs are missing, build first and retry preflight).
if ! run_preflight; then
  if [ "$SKIP_BUILD" -eq 0 ] && { [ ! -f "$APP_APK" ] || [ ! -f "$TEST_APK" ]; }; then
    echo "qualify-emulator: APKs missing; building before preflight"
    bash scripts/run-gradle.sh :app:assembleDebug :app:assembleDebugAndroidTest \
      --max-workers=2 > "$OUT/build.log" 2>&1 || {
        echo "qualify-emulator: build failed (see $OUT/build.log)" >&2; exit 2; }
    run_preflight || {
      echo "qualify-emulator: preflight failed (see $OUT/preflight.log)" >&2; exit 2; }
  else
    echo "qualify-emulator: preflight failed (see $OUT/preflight.log)" >&2
    exit 2
  fi
fi
echo "qualify-emulator: preflight PASS"
if [ "$PREFLIGHT_ONLY" -eq 1 ]; then exit 0; fi

# 2. Build (no concurrent Gradle invocations).
if [ "$SKIP_BUILD" -eq 0 ]; then
  echo "qualify-emulator: building debug and androidTest APKs"
  bash scripts/run-gradle.sh :app:assembleDebug :app:assembleDebugAndroidTest \
    --max-workers=2 > "$OUT/build.log" 2>&1 || {
      echo "qualify-emulator: build failed (see $OUT/build.log)" >&2; exit 2; }
fi

# 3. Install both APKs with install -r and Windows path conversion when needed.
if ! APP_ARG=$(drishti_adb_install_path "$APP_APK"); then exit 2; fi
if ! TEST_ARG=$(drishti_adb_install_path "$TEST_APK"); then exit 2; fi
if ! adb_run install -r "$APP_ARG" > "$OUT/install-app.txt" 2>&1; then
  echo "qualify-emulator: app install failed (see $OUT/install-app.txt)" >&2
  exit 2
fi
if ! adb_run install -r "$TEST_ARG" > "$OUT/install-test.txt" 2>&1; then
  echo "qualify-emulator: test APK install failed (see $OUT/install-test.txt)" >&2
  exit 2
fi
echo "qualify-emulator: installed app and instrumentation APKs (install -r)"

# 4. Launch the app and inspect startup logcat for crashes/JNI/native failures.
adb_run logcat -c >/dev/null 2>&1 || true
adb_run shell am force-stop "$APP_PACKAGE" >/dev/null 2>&1 || true
LAUNCH=$(adb_run shell am start -W -n \
  "$APP_PACKAGE/.MainActivity" 2>&1 | tr -d '\r')
printf '%s\n' "$LAUNCH" > "$OUT/launch.txt"
sleep 2
PID=$(adb_run shell pidof "$APP_PACKAGE" 2>/dev/null | tr -d '\r')
printf '%s\n' "${PID:-}" > "$OUT/launch-pid.txt"
if [ -n "$PID" ]; then
  adb_run logcat -d --pid="$PID" 2>/dev/null | tr -d '\r' \
    | grep -v -i -E "password|passphrase|secret|token" \
    > "$OUT/launch-logcat.txt" || true
else
  adb_run logcat -d -t 500 2>/dev/null | tr -d '\r' \
    | grep -v -i -E "password|passphrase|secret|token" \
    > "$OUT/launch-logcat.txt" || true
fi
adb_run logcat -d -b crash -t 300 2>/dev/null | tr -d '\r' \
  | grep -v -i -E "password|passphrase|secret|token" \
  > "$OUT/launch-crash.txt" || true

startup_ok=1
if [ -z "$PID" ]; then
  echo "qualify-emulator: launch FAILED (process not running)"
  startup_ok=0
fi
if grep -qE "FATAL EXCEPTION|UnsatisfiedLinkError|JNI DETECTED ERROR|Fatal signal|dlopen failed|has died|Process crashed" \
    "$OUT/launch-logcat.txt" "$OUT/launch-crash.txt"; then
  echo "qualify-emulator: startup logcat has fatal/JNI/native markers (see $OUT/launch-logcat.txt)"
  startup_ok=0
fi
[ "$startup_ok" -eq 1 ] && echo "qualify-emulator: app launched (pid=$PID, no fatal/JNI markers)"

# 5. Self-contained instrumentation qualification.
INSTR_ARGS=(--adb "$ADB" --serial "$SERIAL" --runner "$RUNNER"
            --out-dir "$OUT/instrumentation")
if [ -n "$CLASSES" ]; then
  IFS=',' read -r -a class_list <<< "$CLASSES"
  for c in "${class_list[@]}"; do
    [ -n "$c" ] && INSTR_ARGS+=(--class "$c")
  done
fi
python3 scripts/qualify-instrumentation.py "${INSTR_ARGS[@]}"
instr_rc=$?

if [ "$startup_ok" -ne 1 ] || [ "$instr_rc" -ne 0 ]; then
  echo "qualify-emulator: FAIL (startup_ok=$startup_ok instrumentation_rc=$instr_rc)"
  exit 1
fi
echo "qualify-emulator: PASS (preflight, install, launch, self-contained tests)"
