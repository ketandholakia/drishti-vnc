#!/usr/bin/env bash
# Reusable host verification for Drishti VNC:
# preflight, JVM test suites, lint, APK assembly, JUnit totals, APK checksums.
# Usage: bash scripts/verify-host.sh [--fresh]
set -uo pipefail

repo_root=$(git rev-parse --show-toplevel 2>/dev/null) || {
  echo "verify-host: not inside a git repository" >&2
  exit 1
}
cd "$repo_root" || exit 1

fresh=0
for arg in "$@"; do
  case "$arg" in
    --fresh) fresh=1 ;;
    -h|--help)
      echo "Usage: bash scripts/verify-host.sh [--fresh]"
      echo "  --fresh  force fresh test execution with --rerun-tasks"
      exit 0
      ;;
    *)
      echo "verify-host: unknown option: $arg" >&2
      exit 2
      ;;
  esac
done

# Gradle builds and APK outputs share module build directories; two
# concurrent verifications corrupt each other. Take an exclusive lock and
# fail fast instead of waiting.
mkdir -p "$repo_root/build"
lock_file="$repo_root/build/verify-host.lock"
exec 9>"$lock_file"
if ! flock -n 9; then
  echo "verify-host: another verify-host.sh run is already active (lock: $lock_file)" >&2
  exit 75
fi

log=$(mktemp)
trap 'rm -f "$log"' EXIT

failures=()
step() {
  local name="$1"
  shift
  echo "==> $name"
  "$@"
  local rc=$?
  if (( rc != 0 )); then
    echo "FAIL: $name (exit $rc)" >&2
    failures+=("$name")
  fi
  return 0
}

gradle() {
  bash scripts/run-gradle.sh "$@" --no-daemon --max-workers=2 --console=plain 2>&1 | tee "$log"
  return "${PIPESTATUS[0]}"
}

# 1. Toolchain preflight
step "android-preflight" bash scripts/android-preflight.sh

# 2. JVM test suites (fresh when requested)
xml_dirs=(
  vnc-core/build/test-results/testDebugUnitTest
  session/build/test-results/testDebugUnitTest
  data/build/test-results/testDebugUnitTest
  app/build/test-results/testDebugUnitTest
)
if (( fresh )); then
  for d in "${xml_dirs[@]}"; do
    rm -rf -- "$d"
  done
fi

test_args=()
if (( fresh )); then
  test_args+=(--rerun-tasks)
fi
step "jvm-tests" gradle \
  :vnc-core:testDebugUnitTest :session:testDebugUnitTest \
  :data:testDebugUnitTest :app:testDebugUnitTest \
  "${test_args[@]}"

# 3. Android lint (all modules)
step "lint" gradle \
  :app:lintDebug :vnc-core:lintDebug :data:lintDebug :session:lintDebug

# 3b. Host unit tests for the pure C modules (CP-6 split)
step "native-host-tests" bash -c '
  mkdir -p build/native-host &&
  gcc -Wall -Wextra -Werror -I native/src \
    native/tests/vnc_unit_tests.c native/src/vnc_queue.c native/src/vnc_classify.c \
    -o build/native-host/vnc_unit_tests -lpthread &&
  ./build/native-host/vnc_unit_tests &&
  gcc -Wall -Wextra -Werror -I native/src \
    native/tests/vnc_framebuffer_tests.c native/src/vnc_framebuffer.c \
    -o build/native-host/vnc_framebuffer_tests &&
  ./build/native-host/vnc_framebuffer_tests
'

# 4. Assemble debug and instrumentation APKs
step "assemble-apks" gradle :app:assembleDebug :app:assembleDebugAndroidTest

# 5. JUnit XML totals
junit_rc=0
JUNIT_REPO_ROOT="$repo_root" python3 - <<'PY' || junit_rc=$?
import glob, os, sys, xml.etree.ElementTree as ET

root = os.environ["JUNIT_REPO_ROOT"]
modules = ["vnc-core", "session", "data", "app"]
expected = {"vnc-core": 98, "session": 148, "data": 22, "app": 108}
total = failed = errors = skipped = 0
for module in modules:
    pattern = os.path.join(root, module, "build", "test-results",
                           "testDebugUnitTest", "TEST-*.xml")
    files = glob.glob(pattern)
    if not files:
        print(f"{module}: NO JUNIT XML FOUND ({pattern})", file=sys.stderr)
        sys.exit(1)
    t = f = e = s = 0
    for path in files:
        r = ET.parse(path).getroot()
        t += int(r.attrib.get("tests", 0))
        f += int(r.attrib.get("failures", 0))
        e += int(r.attrib.get("errors", 0))
        s += int(r.attrib.get("skipped", 0))
    print(f"{module}: tests={t} failures={f} errors={e} skipped={s}")
    if module in expected and t != expected[module]:
        print(f"WARNING: {module} test count {t} differs from baseline {expected[module]}",
              file=sys.stderr)
    total += t
    failed += f
    errors += e
    skipped += s
print(f"TOTAL: tests={total} failures={failed} errors={errors} skipped={skipped}")
if failed or errors:
    sys.exit(1)
PY
if (( junit_rc != 0 )); then
  echo "FAIL: junit-xml (exit $junit_rc)" >&2
  failures+=("junit-xml")
fi

# 6. Lint XML summary
lint_rc=0
LINT_REPO_ROOT="$repo_root" python3 - <<'PY' || lint_rc=$?
import glob, os, sys, xml.etree.ElementTree as ET

root = os.environ["LINT_REPO_ROOT"]
paths = [
    os.path.join(root, "app", "build", "reports", "lint-results-debug.xml"),
    os.path.join(root, "vnc-core", "build", "reports", "lint-results-debug.xml"),
    os.path.join(root, "data", "build", "reports", "lint-results-debug.xml"),
    os.path.join(root, "session", "build", "reports", "lint-results-debug.xml"),
]
errors = warnings = hints = 0
for path in paths:
    if not os.path.exists(path):
        print(f"missing lint report: {path}", file=sys.stderr)
        continue
    r = ET.parse(path).getroot()
    for issue in r.findall(".//issue"):
        sev = issue.attrib.get("severity", "")
        if sev == "Error" or sev == "Fatal":
            errors += 1
        elif sev == "Warning":
            warnings += 1
        else:
            hints += 1
print(f"LINT: errors={errors} warnings={warnings} hints={hints}")
if errors:
    sys.exit(1)
PY
if (( lint_rc != 0 )); then
  echo "FAIL: lint-report (exit $lint_rc)" >&2
  failures+=("lint-report")
fi

# 7. APK checksums and optional signature / 16 KB checks
check_apk() {
  local label="$1" path="$2"
  if [[ ! -f "$path" ]]; then
    echo "FAIL: missing $label APK: $path" >&2
    failures+=("$label-apk-missing")
    return 0
  fi
  local size hash
  size=$(stat -c '%s' "$path")
  hash=$(sha256sum "$path" | awk '{print $1}')
  echo "$label APK: $path"
  echo "  size=$size sha256=$hash"
  local bt="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}/build-tools/36.0.0"
  if [[ -x "$bt/apksigner" ]]; then
    if "$bt/apksigner" verify "$path" >/dev/null 2>&1; then
      echo "  signature: verified"
    else
      echo "FAIL: $label APK signature verification failed" >&2
      failures+=("$label-apk-signature")
    fi
  fi
}
echo "==> apk-verification"
check_apk "debug" "app/build/outputs/apk/debug/app-debug.apk"
check_apk "androidTest" "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"

if [[ -f app/build/outputs/apk/debug/app-debug.apk && -x scripts/check-16kb.sh ]]; then
  if bash scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk >/dev/null 2>&1; then
    echo "  16KB ELF alignment: OK"
  else
    echo "FAIL: 16KB ELF alignment check failed" >&2
    failures+=("apk-16kb-alignment")
  fi
fi

# Final verdict
if (( ${#failures[@]} == 0 )); then
  echo "VERIFY-HOST: PASS"
  exit 0
fi
echo "VERIFY-HOST: FAIL (${failures[*]})" >&2
exit 1
