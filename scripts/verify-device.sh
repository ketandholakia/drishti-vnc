#!/usr/bin/env bash
# Device qualification runner for Drishti VNC.
#
# Selects one authorised Android target (emulator or physical device), checks
# the debug APK / instrumentation APK and installed package state, runs the
# selected instrumentation groups, collects sanitised diagnostics and writes a
# structured summary.
#
# Usage:
#   bash scripts/verify-device.sh [--preflight]
#        [--self-contained] [--smoke] [--security] [--database] [--session]
#        [--rendering] [--input] [--performance] [--all]
#        [--serial SERIAL] [--apk PATH] [--test-apk PATH] [--out DIR]
#        [--allow-replace] [--vnc-host HOST] [--vnc-port PORT]
#
# Environment: ADB_BIN selects a Linux adb or a Windows adb.exe under WSL2;
# ANDROID_SERIAL selects the target serial (or use --serial).
#
# Exit codes:
#   0  PASS       every selected group executed and passed
#   1  FAIL       at least one executed test failed or a check failed
#   2  BLOCKED    no usable target, unauthorised/offline target, unsafe
#                 install state, or missing server configuration
#   3  NOT RUN    device ready but nothing was selected or executed
#
# Safety:
#   * never uninstalls packages, never runs `pm clear`, never wipes data
#   * `adb install -r` is used (keeps app data); replacing an install on a
#     non-emulator target that already holds app data requires --allow-replace
#   * never prints test passwords; only passes disposable values from env or
#     --vnc-password through instrumentation arguments
set -uo pipefail

ROOT=$(cd "$(dirname "$0")/.." && pwd)
cd "$ROOT" || exit 2
# shellcheck source=scripts/lib/adb.sh
. "$ROOT/scripts/lib/adb.sh"

APP_PACKAGE="com.vittix.drishtivnc"
TEST_PACKAGE="com.vittix.drishtivnc.test"
RUNNER="${TEST_PACKAGE}/androidx.test.runner.AndroidJUnitRunner"
DEFAULT_APK="app/build/outputs/apk/debug/app-debug.apk"
DEFAULT_TEST_APK="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

ADB=""
APK="$DEFAULT_APK"
TEST_APK="$DEFAULT_TEST_APK"
SERIAL="${ANDROID_SERIAL:-}"
OUT=""
PREFLIGHT=0
ALLOW_REPLACE="${ALLOW_REPLACE:-0}"
VNC_HOST="${VNC_HOST:-}"
VNC_PORT="${VNC_PORT:-}"
VNC_PASSWORD="${VNC_PASSWORD:-}"
TEST_GROUPS=()
SELECTED=0

usage() {
  sed -n '2,31p' "$0" | sed 's/^# \{0,1\}//'
}

while [ $# -gt 0 ]; do
  case "$1" in
    --preflight) PREFLIGHT=1 ;;
    --self-contained|--smoke|--security|--database|--session|--rendering|--input|--performance)
      TEST_GROUPS+=("${1#--}")
      SELECTED=1
      ;;
    --all) TEST_GROUPS=(self-contained smoke security database session rendering input performance); SELECTED=1 ;;
    --serial) [ $# -ge 2 ] || { echo "verify-device: --serial needs a value" >&2; exit 2; }; SERIAL="$2"; shift ;;
    --apk) [ $# -ge 2 ] || { echo "verify-device: --apk needs a path" >&2; exit 2; }; APK="$2"; shift ;;
    --test-apk) [ $# -ge 2 ] || { echo "verify-device: --test-apk needs a path" >&2; exit 2; }; TEST_APK="$2"; shift ;;
    --out) [ $# -ge 2 ] || { echo "verify-device: --out needs a path" >&2; exit 2; }; OUT="$2"; shift ;;
    --allow-replace) ALLOW_REPLACE=1 ;;
    --vnc-host) [ $# -ge 2 ] || { echo "verify-device: --vnc-host needs a value" >&2; exit 2; }; VNC_HOST="$2"; shift ;;
    --vnc-port) [ $# -ge 2 ] || { echo "verify-device: --vnc-port needs a value" >&2; exit 2; }; VNC_PORT="$2"; shift ;;
    --vnc-password) [ $# -ge 2 ] || { echo "verify-device: --vnc-password needs a value" >&2; exit 2; }; VNC_PASSWORD="$2"; shift ;;
    -h|--help) usage; exit 0 ;;
    *) echo "verify-device: unknown option $1" >&2; exit 2 ;;
  esac
  shift
done
[ "$SELECTED" -eq 1 ] || TEST_GROUPS=(self-contained smoke security database session rendering input performance)

# Expected class list per group (existing androidTest classes only).
declare -A GROUP_CLASSES
GROUP_CLASSES[self-contained]="com.vittix.drishtivnc.ConnectionDashboardInstrumentedTest com.vittix.drishtivnc.GestureInstrumentedTest com.vittix.drishtivnc.InputInstrumentedTest com.vittix.drishtivnc.ScreenPrivacyInstrumentedTest com.vittix.drishtivnc.SessionAccessibilityInstrumentedTest com.vittix.drishtivnc.data.RoomMigrationInstrumentedTest com.vittix.drishtivnc.data.DrishtiDatabaseMigrationTest com.vittix.drishtivnc.LocalNetworkPermissionUiTest"
GROUP_CLASSES[smoke]="com.vittix.drishtivnc.ConnectionFlowUiTest com.vittix.drishtivnc.LocalNetworkPermissionUiTest"
GROUP_CLASSES[security]="com.vittix.drishtivnc.ScreenPrivacyInstrumentedTest com.vittix.drishtivnc.SecretLeakInstrumentedTest com.vittix.drishtivnc.SecurityInstrumentedTest com.vittix.drishtivnc.SshTunnelInstrumentedTest com.vittix.drishtivnc.ClipboardIncomingInstrumentedTest com.vittix.drishtivnc.ClipboardOutgoingInstrumentedTest"
GROUP_CLASSES[database]="com.vittix.drishtivnc.data.RoomMigrationInstrumentedTest com.vittix.drishtivnc.data.DrishtiDatabaseMigrationTest"
GROUP_CLASSES[session]="com.vittix.drishtivnc.VncSessionInstrumentedTest"
GROUP_CLASSES[rendering]="com.vittix.drishtivnc.GestureInstrumentedTest"
GROUP_CLASSES[input]="com.vittix.drishtivnc.InputInstrumentedTest"
GROUP_CLASSES[performance]="com.vittix.drishtivnc.PerfInstrumentedTest"

STAMP=$(date -u +%Y%m%dT%H%M%SZ)
OUT="${OUT:-build/device-verification/${STAMP}}"
mkdir -p "$OUT" || { echo "verify-device: cannot create $OUT" >&2; exit 2; }
SUMMARY="$OUT/summary.txt"
: > "$SUMMARY"

OVERALL=""
EXIT_CODE=0
DEVICE_DESC="none"
GROUP_LINES=()

say() { printf '%s\n' "$*"; }
record() { printf '%s\n' "$*" | tee -a "$SUMMARY"; }

finish() {
  local code=$1 reason=$2
  OVERALL="$3"
  EXIT_CODE="$code"
  record ""
  record "DEVICE_VERIFICATION_SUMMARY"
  record "timestamp: $STAMP"
  record "device: $DEVICE_DESC"
  record "serial: ${SERIAL:-none}"
  record "mode: $([ "$PREFLIGHT" -eq 1 ] && echo preflight || echo execute)"
  record "groups: ${TEST_GROUPS[*]}"
  for line in "${GROUP_LINES[@]:-}"; do [ -n "$line" ] && record "$line"; done
  record "outcome: $OVERALL"
  record "reason: $reason"
  record "exit_code: $code"
  exit "$code"
}

# ---------------------------------------------------------------- environment

if ! ADB=$(drishti_adb_resolve_bin); then
  record "adb: NOT FOUND"
  finish 2 "adb is not on PATH; install Android platform-tools, add it to PATH, or set ADB_BIN" BLOCKED
fi
if ! "$ADB" start-server >/dev/null 2>&1; then
  record "adb: server failed to start"
  finish 2 "adb server could not start" BLOCKED
fi
record "adb: $(drishti_adb_version "$ADB")"
if drishti_adb_is_windows "$ADB"; then
  record "adb_kind: windows"
else
  record "adb_kind: linux"
fi

DEVICE_TABLE=$("$ADB" devices -l 2>/dev/null | tr -d '\r' | sed '1d' | grep -v '^[[:space:]]*$' || true)
record "adb_devices:"
if [ -z "$DEVICE_TABLE" ]; then
  record "  (none)"
else
  while IFS= read -r line; do [ -n "$line" ] && record "  $line"; done <<< "$DEVICE_TABLE"
fi

resolve_server() {
  local serials=()
  local line s state
  while IFS= read -r line; do
    [ -n "$line" ] || continue
    s=$(printf '%s' "$line" | awk '{print $1}')
    state=$(printf '%s' "$line" | awk '{print $2}')
    serials+=("$state"$'\t'"$s")
  done <<< "$DEVICE_TABLE"

  if [ -n "$SERIAL" ]; then
    for entry in "${serials[@]:-}"; do
      [ -n "$entry" ] || continue
      state="${entry%%$'\t'*}"; s="${entry#*$'\t'}"
      if [ "$s" = "$SERIAL" ]; then
        case "$state" in
          device) return 0 ;;
          unauthorized) record "target: $SERIAL is UNAUTHORIZED (accept the RSA prompt on the device)"; return 2 ;;
          offline) record "target: $SERIAL is OFFLINE (restart adb or reconnect the device)"; return 2 ;;
          *) record "target: $SERIAL is in state '$state'"; return 2 ;;
        esac
      fi
    done
    record "target: serial $SERIAL is not attached"
    return 2
  fi

  local usable=()
  for entry in "${serials[@]:-}"; do
    [ -n "$entry" ] || continue
    state="${entry%%$'\t'*}"; s="${entry#*$'\t'}"
    if [ "$state" = "device" ]; then usable+=("$s"); fi
  done
  if [ "${#usable[@]}" -eq 0 ]; then
    if [ "${#serials[@]}" -gt 0 ]; then
      record "target: attached devices are not usable (unauthorized or offline)"
      record "hint: accept the USB debugging prompt, or restart adb with 'adb kill-server && adb start-server'"
    else
      record "target: no device attached"
    fi
    return 2
  fi
  if [ "${#usable[@]}" -gt 1 ]; then
    record "target: multiple usable devices (${usable[*]}); select one with --serial <serial>"
    return 2
  fi
  SERIAL="${usable[0]}"
  return 0
}

if ! resolve_server; then
  record "hint: emulator in WSL: run 'adb connect <WINDOWS_HOST_IP>:5555' or set ADB_BIN to Windows adb.exe; see docs/engineering/device-qualification/DV10_WINDOWS_AVD_INTEGRATION.md"
  finish 2 "no usable authorised Android target" BLOCKED
fi
DEVICE_DESC="$(drishti_adb_checked "$ADB" "$SERIAL" shell getprop ro.product.model 2>/dev/null | tr -d '\r') ($SERIAL)"
record "selected_serial: $SERIAL"
record "selected_model: ${DEVICE_DESC%" ($SERIAL")}"

# ------------------------------------------------------- non-mutating preflight

prop() { drishti_adb_checked "$ADB" "$SERIAL" shell getprop "$1" 2>/dev/null | tr -d '\r'; }
api=$(prop ro.build.version.sdk)
release=$(prop ro.build.version.release)
abi=$(prop ro.product.cpu.abi)
fingerprint=$(prop ro.build.fingerprint)
page_size=$(drishti_adb_checked "$ADB" "$SERIAL" shell getconf PAGESIZE 2>/dev/null | tr -d '\r')
is_emulator=$(prop ro.kernel.qemu)
mem_total=$(drishti_adb_checked "$ADB" "$SERIAL" shell cat /proc/meminfo 2>/dev/null | tr -d '\r' | awk '/^MemTotal:/ {print $2" kB"}')
display=$(drishti_adb_checked "$ADB" "$SERIAL" shell wm size 2>/dev/null | tr -d '\r' | tr '\n' ' ')
density=$(drishti_adb_checked "$ADB" "$SERIAL" shell wm density 2>/dev/null | tr -d '\r' | tr '\n' ' ')

record "device_api: ${api:-unknown}"
record "device_release: ${release:-unknown}"
record "device_abi: ${abi:-unknown}"
record "device_fingerprint: ${fingerprint:-unknown}"
record "page_size: ${page_size:-unknown}"
record "mem_total: ${mem_total:-unknown}"
record "display: ${display:-unknown} ${density:-}"
record "emulator: $([ "${is_emulator:-0}" = "1" ] && echo yes || echo no)"

# ----------------------------------------------------------- APK + identity

find_aapt2() {
  local candidate
  for candidate in \
    "${ANDROID_HOME:-}/build-tools/36.0.0/aapt2" \
    "${ANDROID_HOME:-}/build-tools/34.0.0/aapt2" \
    "$HOME/Android/Sdk/build-tools/36.0.0/aapt2" \
    "$HOME/Android/Sdk/build-tools/34.0.0/aapt2" \
    "${ANDROID_SDK_ROOT:-}/build-tools/36.0.0/aapt2"; do
    if [ -n "$candidate" ] && [ -x "$candidate" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  candidate=$(ls "${ANDROID_HOME:-$HOME/Android/Sdk}"/build-tools/*/aapt2 2>/dev/null | tail -1 || true)
  if [ -n "$candidate" ] && [ -x "$candidate" ]; then
    printf '%s\n' "$candidate"
    return 0
  fi
  return 1
}

apk_ok=1
if [ ! -f "$APK" ]; then
  record "apk: MISSING $APK"
  apk_ok=0
else
  record "apk: $APK ($(wc -c < "$APK" | tr -d ' ') bytes)"
fi
if [ ! -f "$TEST_APK" ]; then
  record "test_apk: MISSING $TEST_APK"
  apk_ok=0
else
  record "test_apk: $TEST_APK ($(wc -c < "$TEST_APK" | tr -d ' ') bytes)"
fi

AAPT2=$(find_aapt2 || true)
if [ -n "$AAPT2" ] && command -v python3 >/dev/null 2>&1; then
  for pair in "$APK:$APP_PACKAGE:app" "$TEST_APK:$TEST_PACKAGE:test"; do
    file="${pair%%:*}"; rest="${pair#*:}"; pkg="${rest%%:*}"; label="${rest#*:}"
    [ -f "$file" ] || continue
    badging=$("$AAPT2" dump badging "$file" 2>/dev/null | sed -n '1p' || true)
    name=$(printf '%s' "$badging" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")
    version=$(printf '%s' "$badging" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")
    if [ "$name" = "$pkg" ]; then
      record "${label}_apk_identity: $name $version (matches)"
    else
      record "${label}_apk_identity: got '${name:-unknown}', expected '$pkg' (MISMATCH)"
      apk_ok=0
    fi
  done
else
  record "apk_identity: NOT RUN (aapt2 not found; package identity not verified statically)"
fi

installed_app=$(drishti_adb_checked "$ADB" "$SERIAL" shell pm list packages "$APP_PACKAGE" 2>/dev/null | tr -d '\r' | grep -x "package:$APP_PACKAGE" || true)
installed_test=$(drishti_adb_checked "$ADB" "$SERIAL" shell pm list packages "$TEST_PACKAGE" 2>/dev/null | tr -d '\r' | grep -x "package:$TEST_PACKAGE" || true)
if [ -n "$installed_app" ]; then
  inst_version=$(drishti_adb_checked "$ADB" "$SERIAL" shell dumpsys package "$APP_PACKAGE" 2>/dev/null | tr -d '\r' | awk -F= '/versionName=/ {print $2; exit}')
  app_data=$(drishti_adb_checked "$ADB" "$SERIAL" shell run-as "$APP_PACKAGE" ls 2>/dev/null | tr -d '\r' | head -5 || true)
  record "installed_app: yes version=${inst_version:-unknown}"
  record "installed_app_has_data: $([ -n "$app_data" ] && echo yes || echo no)"
else
  record "installed_app: no"
fi
[ -n "$installed_test" ] && record "installed_test: yes" || record "installed_test: no"

if [ "$PREFLIGHT" -eq 1 ]; then
  say ""
  say "verify-device: preflight only (no install, no instrumentation, no device state changed)"
  if [ "$apk_ok" -ne 1 ]; then
    finish 2 "APK checks failed; build with './gradlew :app:assembleDebug :app:assembleDebugAndroidTest'" BLOCKED
  fi
  if [ -n "$installed_app" ] && [ "$is_emulator" != "1" ] && [ "$ALLOW_REPLACE" != "1" ]; then
    say "verify-device: note: app already installed on a physical target; install step will require --allow-replace"
  fi
  finish 0 "preflight passed (device attached, APKs present and identified)" PASS
fi

# -------------------------------------------------------------- safety gate

if [ "$apk_ok" -ne 1 ]; then
  finish 2 "APK missing or wrong package identity" BLOCKED
fi
if [ -n "$installed_app" ] && [ "$is_emulator" != "1" ] && [ "$ALLOW_REPLACE" != "1" ]; then
  finish 2 "app $APP_PACKAGE is already installed on physical device $SERIAL; refusing replacement without --allow-replace (personal data is never cleared)" BLOCKED
fi

# Live-server tests need VNC server details; passed only as instrumentation args.
if [ -z "$VNC_HOST" ] || [ -z "$VNC_PORT" ]; then
  case " ${TEST_GROUPS[*]} " in
    *" smoke "*|*" session "*|*" security "*|*" performance "*)
      record "vnc_server: NOT CONFIGURED (set --vnc-host/--vnc-port or VNC_HOST/VNC_PORT; reachable server required for network tests)"
      ;;
  esac
fi

# ------------------------------------------------------------------ install

say "verify-device: installing APKs with 'adb install -r' (keeps existing data)"
if ! APP_INSTALL_ARG=$(drishti_adb_install_path "$APK"); then
  record "install_app: FAILED (cannot convert APK path for adb)"
  finish 2 "could not convert $APK for the selected adb" BLOCKED
fi
if ! drishti_adb_checked "$ADB" "$SERIAL" install -r "$APP_INSTALL_ARG" > "$OUT/install-app.txt" 2>&1; then
  record "install_app: FAILED (see $OUT/install-app.txt)"
  finish 2 "could not install $APK" BLOCKED
fi
record "install_app: ok"
if ! TEST_INSTALL_ARG=$(drishti_adb_install_path "$TEST_APK"); then
  record "install_test: FAILED (cannot convert APK path for adb)"
  finish 2 "could not convert $TEST_APK for the selected adb" BLOCKED
fi
if ! drishti_adb_checked "$ADB" "$SERIAL" install -r "$TEST_INSTALL_ARG" > "$OUT/install-test.txt" 2>&1; then
  record "install_test: FAILED (see $OUT/install-test.txt)"
  finish 2 "could not install $TEST_APK" BLOCKED
fi
record "install_test: ok"

# ------------------------------------------------------------------- execute

overall_status="PASS"
any_executed=0

parse_instrument() { # <file> -> prints "total failures"
  python3 - "$1" <<'PY'
import re, sys
text = open(sys.argv[1], "r", encoding="utf-8", errors="replace").read()
total = failures = 0
m = re.search(r"OK \((\d+) tests?\)", text)
if m:
    total = int(m.group(1))
m = re.search(r"FAILURES!!!\s*\nTests run:\s*(\d+),\s*Failures:\s*(\d+)", text)
if m:
    total = int(m.group(1))
    failures = int(m.group(2))
print(f"{total} {failures}")
PY
}

run_class() { # <group> <fqcn>
  local group=$1 fqcn=$2
  local safe=${fqcn##*.}
  local outfile="$OUT/${group}-${safe}.txt"
  local cmd=(drishti_adb_checked "$ADB" "$SERIAL" shell am instrument -w -r -e class "$fqcn")
  if [ "$fqcn" = "com.vittix.drishtivnc.LocalNetworkPermissionUiTest" ]; then
    if [ "${api:-0}" -lt 37 ] 2>/dev/null; then
      GROUP_LINES+=("$group/$safe: NOT RUN (requires API 37+, device API=${api:-unknown})")
      return
    fi
    drishti_adb_checked "$ADB" "$SERIAL" shell pm revoke "$APP_PACKAGE" android.permission.ACCESS_LOCAL_NETWORK >/dev/null 2>&1 || true
    cmd+=(-e expectLocalNetworkDenied true)
  fi
  if [ -n "$VNC_HOST" ]; then cmd+=(-e vncHost "$VNC_HOST"); fi
  if [ -n "$VNC_PORT" ]; then cmd+=(-e vncPort "$VNC_PORT"); fi
  if [ -n "$VNC_PASSWORD" ]; then cmd+=(-e vncPassword "$VNC_PASSWORD"); fi
  cmd+=("$RUNNER")
  say "verify-device: running $group / $fqcn"
  timeout 600 "${cmd[@]}" > "$outfile" 2>&1
  local rc=$?
  local counts total failures
  counts=$(parse_instrument "$outfile" 2>/dev/null || true)
  if [[ "$counts" =~ ^[0-9]+[[:space:]]+[0-9]+$ ]]; then
    total=${counts%% *}; failures=${counts#* }
  else
    total=0; failures=1
  fi
  if [ "$total" -gt 0 ]; then any_executed=1; fi
  if [ "$rc" -ne 0 ] || [ "$failures" -gt 0 ] || grep -qE "FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed|shortMsg=" "$outfile"; then
    GROUP_LINES+=("$group/$safe: FAIL (tests=${total}, failures=${failures}, exit=${rc}, log=${outfile})")
    overall_status="FAIL"
  elif [ "$total" -eq 0 ]; then
    GROUP_LINES+=("$group/$safe: BLOCKED (0 tests executed, exit=${rc}, log=${outfile})")
    [ "$overall_status" = "PASS" ] && overall_status="BLOCKED"
  else
    GROUP_LINES+=("$group/$safe: PASS (tests=${total}, failures=0, exit=${rc})")
  fi
}

for group in "${TEST_GROUPS[@]}"; do
  classes="${GROUP_CLASSES[$group]:-}"
  if [ -z "$classes" ]; then
    GROUP_LINES+=("$group: NOT RUN (no test classes mapped)")
    continue
  fi
  for fqcn in $classes; do
    run_class "$group" "$fqcn"
  done
done

# --------------------------------------------------------- sanitised diagnostics

say "verify-device: collecting sanitised diagnostics"
{
  echo "captured: $STAMP"
  echo "serial: $SERIAL"
  drishti_adb_checked "$ADB" "$SERIAL" shell getprop 2>/dev/null | tr -d '\r'
} > "$OUT/getprop.txt" 2>&1 || true
drishti_adb_checked "$ADB" "$SERIAL" logcat -d -t 2000 2>/dev/null \
  | grep -v -i -E "password|passphrase|secret|token" \
  | tail -500 > "$OUT/logcat-tail.txt" 2>&1 || true
drishti_adb_checked "$ADB" "$SERIAL" logcat -d -b crash -t 300 2>/dev/null \
  | grep -v -i -E "password|passphrase|secret|token" \
  > "$OUT/logcat-crash.txt" 2>&1 || true

# Optional performance summary when the performance group ran.
if [ " ${TEST_GROUPS[*]} " = *" performance "* ] && [ -f "$OUT/performance-PerfInstrumentedTest.txt" ]; then
  drishti_adb_checked "$ADB" "$SERIAL" logcat -d -s DrishtiPerf:V PERF_START:I PERF_END:I 2>/dev/null \
    > "$OUT/perf-logcat.txt" || true
  if command -v python3 >/dev/null 2>&1; then
    python3 scripts/perf-summary.py "$OUT/perf-logcat.txt" > "$OUT/perf-summary.txt" 2>&1 || true
    GROUP_LINES+=("performance/summary: $(tail -1 "$OUT/perf-summary.txt" 2>/dev/null || echo 'not available')")
  fi
fi

if [ "$any_executed" -eq 0 ] && [ "$overall_status" = "PASS" ]; then
  overall_status="NOT RUN"
fi

case "$overall_status" in
  PASS) finish 0 "all selected instrumentation tests passed" PASS ;;
  FAIL) finish 1 "at least one mandatory instrumentation test failed" FAIL ;;
  BLOCKED) finish 2 "selected tests did not execute (see GROUP_LINES)" BLOCKED ;;
  *) finish 3 "nothing executed" NOT_RUN ;;
esac
