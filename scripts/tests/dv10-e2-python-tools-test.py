#!/usr/bin/env python3
"""Mocked, non-privileged tests for qualify-instrumentation.py and
secret-tools.py. Uses only temporary directories and a fake adb executable;
never touches a device, host services, or real credentials."""
import json
import os
import stat
import subprocess
import sys
import tempfile
import shutil

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
QUALIFY = os.path.join(ROOT, "scripts", "qualify-instrumentation.py")
SECRET_TOOLS = os.path.join(ROOT, "scripts", "secret-tools.py")
FAILURES = 0
CHECKS = 0


def check(cond, message):
    global FAILURES, CHECKS
    CHECKS += 1
    if not cond:
        print(f"FAIL: {message}", file=sys.stderr)
        FAILURES += 1


def mode(path):
    return stat.S_IMODE(os.stat(path).st_mode)


def write_fake_adb(tmp):
    path = os.path.join(tmp, "fake-adb")
    script = r'''#!/usr/bin/env bash
log=${MOCK_Q_LOG:?}
printf '%s\n' "$*" >> "$log"
if [ -n "${MOCK_Q_ENVLEAK:-}" ]; then
  for name in VNC_PASSWORD SSH_PASSWORD SSH_KEY_PASSPHRASE; do
    if [ -n "${!name:-}" ]; then
      printf '%s\n' "$name" >> "$MOCK_Q_ENVLEAK"
    fi
  done
fi
if [ "${1:-}" = "-s" ]; then
  shift 2
fi
if [ "${1:-}" = "shell" ]; then
  shift
fi
if [ "${1:-}" = "getprop" ]; then
  echo 37
  exit 0
fi
if [ "${1:-}" = "dumpsys" ]; then
  echo "android.permission.ACCESS_LOCAL_NETWORK: granted=true, flags=[ USER_SET ]"
  exit 0
fi
if [ "${1:-}" = "pm" ]; then
  exit 0
fi
if [ "${1:-}" = "am" ] && [ "${2:-}" = "instrument" ]; then
  shift 2
  cls=""
  secret=""
  while [ "$#" -gt 0 ]; do
    case "$1" in
      -e)
        key=${2:-}
        val=${3:-}
        [ "$key" = "class" ] && cls=$val
        [ "$key" = "vncPassword" ] && secret=$val
        shift 3
        ;;
      *)
        shift
        ;;
    esac
  done
  mode=$(cat "${MOCK_Q_MODE_FILE:-/nonexistent}" 2>/dev/null || echo success)
  echo "INSTRUMENTATION_STATUS: class=$cls"
  echo "INSTRUMENTATION_STATUS: test=testOne"
  echo "INSTRUMENTATION_STATUS_CODE: 1"
  echo "raw log line secret=$secret"
  case "$mode" in
    success)
      echo "INSTRUMENTATION_STATUS: class=$cls"
      echo "INSTRUMENTATION_STATUS: test=testOne"
      echo "INSTRUMENTATION_STATUS_CODE: 0"
      echo "INSTRUMENTATION_RESULT: stream=observed=$secret"
      echo "OK (1 test)"
      echo "INSTRUMENTATION_CODE: -1"
      ;;
    skip)
      echo "INSTRUMENTATION_STATUS: class=$cls"
      echo "INSTRUMENTATION_STATUS: test=testOne"
      echo "INSTRUMENTATION_STATUS_CODE: -3"
      echo "OK (1 test)"
      echo "INSTRUMENTATION_CODE: -1"
      ;;
    fail)
      echo "INSTRUMENTATION_STATUS: class=$cls"
      echo "INSTRUMENTATION_STATUS: test=testOne"
      echo "INSTRUMENTATION_STATUS: stack=java.lang.AssertionError: secret=$secret"
      echo "INSTRUMENTATION_STATUS_CODE: -2"
      printf 'FAILURES!!!\nTests run: 1,  Failures: 1\n'
      echo "INSTRUMENTATION_CODE: -1"
      ;;
    incomplete)
      echo "partial output without completion"
      ;;
    crash)
      echo "INSTRUMENTATION_FAILED: crashed"
      echo "shortMsg=Process crashed."
      ;;
    zero)
      echo "OK (0 tests)"
      echo "INSTRUMENTATION_CODE: -1"
      ;;
  esac
  exit 0
fi
exit 0
'''
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(script)
    os.chmod(path, 0o700)
    return path


def run_qualify(tmp, adb, out_name, mode_name, extra_args=None,
                secret_values=None, expect=1, env_extra=None, fresh=False,
                use_arg_env=True, arg_secret=None):
    out_dir = os.path.join(tmp, out_name)
    if fresh and not os.path.isdir(out_dir):
        os.makedirs(out_dir)
        with open(os.path.join(out_dir, "existing.txt"), "w") as fh:
            fh.write("keep")
    mode_file = os.path.join(tmp, "mode-" + out_name + ".txt")
    with open(mode_file, "w", encoding="utf-8") as fh:
        fh.write(mode_name)
    log = os.path.join(tmp, "adb-" + out_name + ".log")
    leak = os.path.join(tmp, "leak-" + out_name + ".txt")
    env = {
        "PATH": os.environ.get("PATH", "/usr/bin:/bin"),
        "HOME": tmp,
        "TMPDIR": tmp,
        "MOCK_Q_LOG": log,
        "MOCK_Q_MODE_FILE": mode_file,
        "MOCK_Q_ENVLEAK": leak,
    }
    if secret_values:
        env.update(secret_values)
    if env_extra:
        env.update(env_extra)
    cls = "com.vittix.drishtivnc.FakeExternalTest"
    cmd = [
        sys.executable, QUALIFY,
        "--adb", adb, "--serial", "emulator-5554",
        "--out-dir", out_dir,
    ]
    if fresh:
        cmd.append("--fresh-out-dir")
    cmd += ["--class", cls]
    if expect is not None:
        cmd += ["--expect-class", f"{cls}:{expect}"]
    if secret_values:
        for name in secret_values:
            cmd += ["--redact-env", name]
    if use_arg_env:
        cmd += ["--arg-env", f"{cls}:vncPassword=VNC_PASSWORD"]
        cmd += ["--arg-env", f"{cls}:sshPassword=SSH_PASSWORD"]
        cmd += ["--arg-env", f"{cls}:sshKeyPassphrase=SSH_KEY_PASSPHRASE"]
    cmd.append("--preserve-local-network")
    if arg_secret is not None:
        cmd += ["--arg", f"{cls}:vncPassword={arg_secret}"]
    if extra_args:
        cmd += extra_args
    proc = subprocess.run(cmd, env=env, capture_output=True, text=True)
    return proc, out_dir, log, leak


def read_all_text(root):
    chunks = []
    for dirpath, _, files in os.walk(root):
        for name in files:
            path = os.path.join(dirpath, name)
            try:
                with open(path, "r", encoding="utf-8", errors="replace") as fh:
                    chunks.append(fh.read())
            except OSError:
                pass
    return "\n".join(chunks)


def test_secret_tools(tmp):
    secret = "test-secret-value-9f3a"
    env = {"PATH": os.environ.get("PATH", "/usr/bin:/bin"),
           "VNC_PASSWORD": secret}
    filt_out = os.path.join(tmp, "filtered.txt")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "filter", "--out", filt_out,
         "VNC_PASSWORD"],
        input="line one\nsecret=" + secret + "\n", env=env,
        capture_output=True, text=True)
    check(proc.returncode == 0, "secret-tools filter exit 0")
    text = open(filt_out, encoding="utf-8").read()
    check(secret not in text, "filter output contains no raw secret")
    check("<redacted:VNC_PASSWORD>" in text, "filter redacts with marker")
    check(mode(filt_out) == 0o600, "filter output is 0600")

    log_ok = os.path.join(tmp, "logcat-ok.txt")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "check-logcat", "--out", log_ok,
         "VNC_PASSWORD"],
        input="01-01 00:00:00.000 1 1 I adbd : am instrument -e vncPassword "
              + secret + "\nnormal line\n",
        env=env, capture_output=True, text=True)
    check(proc.returncode == 0, "adbd line secret does not fail logcat check")
    check(secret not in open(log_ok, encoding="utf-8").read(),
          "adbd log output redacted")
    log_bad = os.path.join(tmp, "logcat-bad.txt")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "check-logcat", "--out", log_bad,
         "VNC_PASSWORD"],
        input="01-01 00:00:00.000 1 1 E Drishti : leaked " + secret + "\n",
        env=env, capture_output=True, text=True)
    check(proc.returncode == 1, "app logcat secret fails check")
    check(secret not in proc.stdout and secret not in proc.stderr,
          "failing logcat check does not print secret")
    check(secret not in open(log_bad, encoding="utf-8").read(),
          "failing logcat output redacted")

    scan_dir = os.path.join(tmp, "scan")
    os.makedirs(scan_dir)
    with open(os.path.join(scan_dir, "clean.txt"), "w") as fh:
        fh.write("nothing here")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "scan-dir", scan_dir, "VNC_PASSWORD"],
        env=env, capture_output=True, text=True)
    check(proc.returncode == 0, "clean scan-dir passes")
    with open(os.path.join(scan_dir, "dirty.txt"), "w") as fh:
        fh.write("prefix " + secret + " suffix")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "scan-dir", scan_dir, "VNC_PASSWORD"],
        env=env, capture_output=True, text=True)
    check(proc.returncode == 1, "dirty scan-dir fails")
    check(secret not in proc.stdout and secret not in proc.stderr,
          "scan-dir failure does not print secret")
    proc = subprocess.run(
        [sys.executable, SECRET_TOOLS, "scan-dir", scan_dir, "VNC_PASSWORD"],
        env={"PATH": env["PATH"]}, capture_output=True, text=True)
    check(proc.returncode == 2, "scan-dir without secret env blocks")


def test_qualify(tmp):
    adb = write_fake_adb(tmp)
    secret = "Thr0waway-Vnc-91b2"
    ssh_pw = "Thr0waway-Ssh-77a1"
    key_pp = "Thr0waway-Key-55c9"
    secrets = {
        "VNC_PASSWORD": secret,
        "SSH_PASSWORD": ssh_pw,
        "SSH_KEY_PASSPHRASE": key_pp,
    }

    proc, out, log, leak = run_qualify(
        tmp, adb, "success", "success", secret_values=secrets)
    check(proc.returncode == 0, "qualify success exits 0")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check(res["qualified"] is True, "success result qualified")
    check(res["expected_tests"] == 1 and res["executed_tests"] == 1,
          "success expected/executed counts")
    check(res["skipped_tests"] == 0, "success no skipped tests")
    check(res["permission_state_restored"] is True,
          "local-network permission state restored")
    check(mode(os.path.join(out, "summary.json")) == 0o600,
          "summary.json is 0600")
    check(mode(res["raw_log"]) == 0o600, "raw log is 0600")
    check(mode(os.path.join(out, "results.tsv")) == 0o600,
          "results.tsv is 0600")
    all_text = read_all_text(out)
    for value in secrets.values():
        check(value not in all_text, "qualify artifacts contain no raw secret")
    raw = open(res["raw_log"], encoding="utf-8").read()
    check("<redacted:VNC_PASSWORD>" in raw, "raw log has redaction marker")
    check("<redacted:VNC_PASSWORD>" in res["arguments"]["vncPassword"],
          "recorded arguments redacted")
    adb_log = open(log, encoding="utf-8").read()
    check("shell am instrument" in adb_log, "adb instrument command invoked")
    check("shell pm grant com.vittix.drishtivnc "
          "android.permission.ACCESS_LOCAL_NETWORK" in adb_log,
          "local-network grant restored")
    check("shell pm set-permission-flags" in adb_log,
          "local-network flags restored")
    check(not os.path.exists(leak) or os.path.getsize(leak) == 0,
          "secret environment variables not inherited by adb child")

    arg_secret = "Arg-Secret-3d5e"
    proc, out, log, leak = run_qualify(
        tmp, adb, "arg-secret", "success", secret_values={},
        use_arg_env=False, arg_secret=arg_secret)
    check(proc.returncode == 0, "qualify --arg secret success exits 0")
    all_text = read_all_text(out)
    check(arg_secret not in all_text, "--arg secret redacted from artifacts")
    check("<redacted:" in all_text, "--arg secret marker present")
    summary = json.load(open(os.path.join(out, "summary.json")))
    check(summary["results"][0]["qualified"] is True,
          "--arg secret run qualified")

    proc, out, log, leak = run_qualify(
        tmp, adb, "skip", "skip", secret_values=secrets)
    check(proc.returncode == 1, "skipped test exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check(res["skipped_tests"] == 1 and res["executed_tests"] == 0,
          "skipped test counted explicitly")
    check(res["qualified"] is False and summary["totals"]["qualified"] is False,
          "skipped test not qualified")

    proc, out, log, leak = run_qualify(
        tmp, adb, "fail", "fail", secret_values=secrets)
    check(proc.returncode == 1, "failed test exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check(res["failed"] is True and res["qualified"] is False,
          "failed test result not qualified")
    check(secret not in read_all_text(out),
          "failed test details/artifacts contain no raw secret")

    proc, out, log, leak = run_qualify(
        tmp, adb, "incomplete", "incomplete", secret_values=secrets)
    check(proc.returncode == 1, "incomplete run exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    check(summary["results"][0]["incomplete"] is True,
          "incomplete run marked incomplete")

    proc, out, log, leak = run_qualify(
        tmp, adb, "crash", "crash", secret_values=secrets)
    check(proc.returncode == 1, "crashed run exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    check(summary["results"][0]["crashed"] is True,
          "crashed run marked crashed")

    proc, out, log, leak = run_qualify(
        tmp, adb, "countmismatch", "success", secret_values=secrets,
        expect=2)
    check(proc.returncode == 1, "expected count mismatch exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    check(summary["results"][0]["count_mismatch"] is True,
          "count mismatch recorded")

    proc, out, log, leak = run_qualify(
        tmp, adb, "zero", "zero", secret_values=secrets, expect=None)
    check(proc.returncode == 1, "zero-test run exits 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check(res["qualified"] is False and res["count_mismatch"] is True,
          "zero-test run is not qualified")

    proc, out, log, leak = run_qualify(
        tmp, adb, "guard", "success", secret_values=secrets,
        extra_args=["--arg",
                    "com.vittix.drishtivnc.FakeExternalTest:jacket=uninstall"])
    check(proc.returncode == 1, "destructive argument refused with exit 1")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check("refused destructive" in res["blocked_reason"],
          "destructive refusal recorded in summary")
    adb_log = open(log, encoding="utf-8").read()
    check("am instrument" not in adb_log,
          "destructive instrumentation command never invoked adb")

    refuse_secret = "Refuse-Secret-91ac"
    proc, out, log, leak = run_qualify(
        tmp, adb, "guard-secret", "success", secret_values={},
        use_arg_env=False, arg_secret=refuse_secret,
        extra_args=["--arg",
                    "com.vittix.drishtivnc.FakeExternalTest:jacket=uninstall"])
    check(proc.returncode == 1, "destructive secret refusal exits 1")
    all_text = read_all_text(out)
    check(refuse_secret not in all_text,
          "destructive refusal artifacts contain no raw secret")
    summary = json.load(open(os.path.join(out, "summary.json")))
    res = summary["results"][0]
    check(res["raw_log"] and mode(res["raw_log"]) == 0o600,
          "destructive refusal raw log is 0600")
    check(refuse_secret not in res.get("blocked_reason", ""),
          "destructive refusal blocked_reason redacted")

    proc, out, log, leak = run_qualify(
        tmp, adb, "fresh", "success", secret_values=secrets, fresh=True)
    check(proc.returncode == 2, "non-fresh out dir exits 2")
    check(os.path.exists(os.path.join(out, "existing.txt")),
          "existing out dir contents preserved")
    check(not os.path.exists(os.path.join(out, "summary.json")),
          "non-fresh out dir not overwritten")

    env = {
        "PATH": os.environ.get("PATH", "/usr/bin:/bin"),
        "HOME": tmp,
        "TMPDIR": tmp,
        "MOCK_Q_LOG": os.path.join(tmp, "adb-missing.log"),
    }
    out = os.path.join(tmp, "missing-env")
    cmd = [
        sys.executable, QUALIFY, "--adb", adb, "--serial", "emulator-5554",
        "--out-dir", out, "--class",
        "com.vittix.drishtivnc.FakeExternalTest",
        "--arg-env", "com.vittix.drishtivnc.FakeExternalTest:vncPassword=MISSING_ENV",
    ]
    proc = subprocess.run(cmd, env=env, capture_output=True, text=True)
    check(proc.returncode == 2, "missing --arg-env variable blocks with exit 2")

    env_empty = dict(env)
    env_empty["EMPTY_ARG_ENV"] = ""
    out = os.path.join(tmp, "empty-env")
    cmd = [
        sys.executable, QUALIFY, "--adb", adb, "--serial", "emulator-5554",
        "--out-dir", out, "--class",
        "com.vittix.drishtivnc.FakeExternalTest",
        "--arg-env", "com.vittix.drishtivnc.FakeExternalTest:vncPassword=EMPTY_ARG_ENV",
    ]
    proc = subprocess.run(cmd, env=env_empty, capture_output=True, text=True)
    check(proc.returncode == 2, "empty --arg-env variable blocks with exit 2")


def main():
    tmp = tempfile.mkdtemp(prefix="dv10-e2-python-test-")
    try:
        test_secret_tools(tmp)
        test_qualify(tmp)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    if FAILURES:
        print(f"dv10-e2 python tool tests: {FAILURES} failure(s) "
              f"out of {CHECKS} checks", file=sys.stderr)
        return 1
    print(f"dv10-e2 python tool tests: all {CHECKS} checks passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
