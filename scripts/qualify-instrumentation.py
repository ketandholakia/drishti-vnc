#!/usr/bin/env python3
"""Runs self-contained or external instrumentation classes through the selected
ADB and records per-test status, duration, failure details and process exit
status.

Skipped tests (for example missing required -e arguments) are never counted as
passes: any skipped/incomplete/crashed/failed/blocked class returns exit 1.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import threading
import time

SELF_CONTAINED = [
    "com.vittix.drishtivnc.ConnectionDashboardInstrumentedTest",
    "com.vittix.drishtivnc.ProfileEditorInstrumentedTest",
    "com.vittix.drishtivnc.GestureInstrumentedTest",
    "com.vittix.drishtivnc.InputInstrumentedTest",
    "com.vittix.drishtivnc.ScreenPrivacyInstrumentedTest",
    "com.vittix.drishtivnc.SessionAccessibilityInstrumentedTest",
    "com.vittix.drishtivnc.data.RoomMigrationInstrumentedTest",
    "com.vittix.drishtivnc.data.DrishtiDatabaseMigrationTest",
    "com.vittix.drishtivnc.LocalNetworkPermissionUiTest",
]

APP_PACKAGE = "com.vittix.drishtivnc"
LOCAL_NETWORK_CLASS = "com.vittix.drishtivnc.LocalNetworkPermissionUiTest"
LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"

# Qualification must never destroy user data on the target device.
DESTRUCTIVE_TOKENS = ("uninstall", "wipe-data", "-wipe-data", "--remove-all")


class Redactor:
    """Replaces configured secret values with stable redaction markers."""

    def __init__(self, values):
        pairs = []
        for name, value in values:
            if value:
                pairs.append((name, value))
        # Replace longer values first so overlapping substrings are safe.
        pairs.sort(key=lambda item: len(item[1]), reverse=True)
        self.pairs = pairs

    def redact(self, text):
        if not isinstance(text, str):
            return text
        for name, value in self.pairs:
            text = text.replace(value, f"<redacted:{name}>")
        return text


def destructive_reason(args):
    tokens = [a.strip() for a in args]
    for token in tokens:
        if token in DESTRUCTIVE_TOKENS:
            return token
    for i, token in enumerate(tokens):
        if token != "shell":
            continue
        rest = tokens[i + 1:]
        if len(rest) >= 2 and rest[0] == "pm" and rest[1] in ("clear", "uninstall"):
            return f"shell pm {rest[1]}"
        if any(t == "rm" or t.startswith("rm ") for t in rest):
            return "shell rm"
    return None


def run_adb(adb, serial, args, timeout=60):
    refusal = destructive_reason(args)
    if refusal:
        return 2, "", f"refused destructive adb command: {refusal}"
    proc = subprocess.run(
        [adb, "-s", serial] + args,
        capture_output=True, text=True, errors="replace", timeout=timeout,
    )
    return proc.returncode, proc.stdout.replace("\r", ""), proc.stderr.replace("\r", "")


def api_level(adb, serial):
    rc, out, _ = run_adb(adb, serial, ["shell", "getprop", "ro.build.version.sdk"])
    if rc != 0:
        return 0
    try:
        return int(out.strip())
    except ValueError:
        return 0


def local_network_state(adb, serial):
    rc, out, _ = run_adb(adb, serial, ["shell", "dumpsys", "package", APP_PACKAGE])
    if rc != 0:
        return None
    for line in out.splitlines():
        if "android.permission.ACCESS_LOCAL_NETWORK: granted=" not in line:
            continue
        flags = set()
        match = re.search(r"flags=\[([^\]]*)\]", line)
        if match:
            flags = {f.strip() for f in match.group(1).split("|") if f.strip()}
        return {
            "granted": "granted=true" in line,
            "user_set": "USER_SET" in flags,
            "user_fixed": "USER_FIXED" in flags,
        }
    return None


def restore_local_network_state(adb, serial, state):
    if state is None:
        return False
    set_flags = []
    clear_flags = []
    for flag, key in (("user-set", "user_set"), ("user-fixed", "user_fixed")):
        (set_flags if state[key] else clear_flags).append(flag)
    commands = [[
        "shell", "pm", "grant" if state["granted"] else "revoke",
        APP_PACKAGE, LOCAL_NETWORK_PERMISSION,
    ]]
    if clear_flags:
        commands.append([
            "shell", "pm", "clear-permission-flags", APP_PACKAGE,
            LOCAL_NETWORK_PERMISSION, *clear_flags,
        ])
    if set_flags:
        commands.append([
            "shell", "pm", "set-permission-flags", APP_PACKAGE,
            LOCAL_NETWORK_PERMISSION, *set_flags,
        ])
    ok = True
    for cmd in commands:
        rc, _, _ = run_adb(adb, serial, cmd)
        if rc != 0:
            ok = False
    return ok


def write_private(path, text):
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    try:
        os.fchmod(fd, 0o600)
    except OSError:
        pass
    with os.fdopen(fd, "w", encoding="utf-8") as fh:
        fh.write(text)


def run_class(adb, serial, runner, fqcn, out_dir, extra_args, redactor,
              required_tests=None, timeout=600, recorded_args=None):
    raw_path = os.path.join(out_dir, "raw-" + fqcn.rsplit(".", 1)[-1] + ".txt")
    cmd = [adb, "-s", serial, "shell", "am", "instrument", "-w", "-r",
           "-e", "class", fqcn]
    if extra_args:
        cmd.extend(extra_args)
    cmd.append(runner)

    # Never invoke adb with destructive command tokens, even through
    # instrumentation argument paths.
    refusal = destructive_reason(cmd[3:])
    if refusal:
        message = redactor.redact(f"refused destructive adb command: {refusal}")
        write_private(raw_path, message + "\n")
        result = broken_result(fqcn, message, recorded_args, redactor)
        result["raw_log"] = raw_path
        return result

    tests = []
    current = None
    pending_start = None
    raw_lines = []
    summary_lines = []
    class_start = time.monotonic()
    timed_out = False

    proc = subprocess.Popen(
        cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        text=True, errors="replace", bufsize=1,
    )
    timer = None
    if timeout and timeout > 0:
        def kill_on_timeout():
            nonlocal timed_out
            timed_out = True
            try:
                proc.kill()
            except OSError:
                pass
        timer = threading.Timer(timeout, kill_on_timeout)
        timer.daemon = True
        timer.start()

    try:
        for line in proc.stdout:
            line = line.rstrip("\r\n")
            redacted_line = redactor.redact(line)
            raw_lines.append(redacted_line)
            now = time.monotonic()

            if line.startswith("INSTRUMENTATION_STATUS: "):
                body = line[len("INSTRUMENTATION_STATUS: "):]
                if "=" in body:
                    key, value = body.split("=", 1)
                    if current is None:
                        current = {"fields": {}}
                    current["fields"][key] = value
                    continue

            if line.startswith("INSTRUMENTATION_STATUS_CODE: "):
                code = line.split(":", 1)[1].strip()
                fields = (current or {}).get("fields", {})
                current = None
                if code == "1":
                    pending_start = {
                        "class": fields.get("class", fqcn),
                        "test": fields.get("test", "unknown"),
                        "at": now,
                        "started_utc": time.strftime(
                            "%Y-%m-%dT%H:%M:%SZ", time.gmtime(time.time())
                        ),
                    }
                    continue
                if code in ("0", "-1", "-2", "-3"):
                    status = {"0": "passed", "-1": "error", "-2": "failed",
                              "-3": "skipped"}[code]
                    test_name = fields.get("test") or (
                        pending_start["test"] if pending_start else "unknown")
                    cls_name = fields.get("class") or fqcn
                    duration = 0.0
                    started = ""
                    if pending_start and pending_start["test"] in (
                            "unknown", test_name):
                        duration = max(0.0, now - pending_start["at"])
                        started = pending_start["started_utc"]
                        pending_start = None
                    details = []
                    if fields.get("stack"):
                        details.append(fields["stack"])
                    if fields.get("stream"):
                        details.append(fields["stream"])
                    tests.append({
                        "class": cls_name,
                        "test": test_name,
                        "status": status,
                        "duration_seconds": round(duration, 3),
                        "started_at_utc": started,
                        "details": redactor.redact(
                            "\n".join(details).strip()),
                    })
                continue

            if line.startswith("INSTRUMENTATION_RESULT: "):
                summary_lines.append(redactor.redact(
                    line[len("INSTRUMENTATION_RESULT: "):]))
            elif line.startswith("INSTRUMENTATION_CODE: "):
                summary_lines.append(redacted_line)
            elif line.startswith(("OK (", "FAILURES!!!", "Tests run:", "Time:",
                                  "There ", "Process crashed",
                                  "INSTRUMENTATION_FAILED", "INSTRUMENTATION_ABORTED")):
                summary_lines.append(redacted_line)
            elif "shortMsg=" in line:
                summary_lines.append(redacted_line)
    finally:
        if timer is not None:
            timer.cancel()
        try:
            rc = proc.wait(timeout=10)
        except subprocess.TimeoutExpired:
            proc.kill()
            rc = proc.wait()
    duration = time.monotonic() - class_start
    raw_text = redactor.redact("\n".join(raw_lines))
    summary = redactor.redact("\n".join(summary_lines))

    m_ok = re.search(r"OK \((\d+) tests?\)", raw_text)
    m_fail = re.search(
        r"FAILURES!!!\s*\nTests run:\s*(\d+),\s*Failures:\s*(\d+)", raw_text
    )
    reported_total = None
    reported_failures = 0
    if m_ok:
        reported_total = int(m_ok.group(1))
    if m_fail:
        reported_total = int(m_fail.group(1))
        reported_failures = int(m_fail.group(2))

    crash_markers = ("INSTRUMENTATION_FAILED", "Process crashed",
                     "shortMsg=", "INSTRUMENTATION_ABORTED")
    crashed = (timed_out or any(marker in raw_text for marker in crash_markers)
               or rc != 0)
    completed = m_ok is not None or m_fail is not None
    expected = required_tests if required_tests is not None else reported_total
    recorded = len(tests)
    executed = sum(1 for t in tests if t["status"] in
                   ("passed", "failed", "error"))
    skipped = sum(1 for t in tests if t["status"] == "skipped")
    failed = (reported_failures > 0 or
              any(t["status"] in ("failed", "error") for t in tests))
    count_mismatch = expected is None or expected < 1 or recorded == 0 or \
        expected != recorded or expected != executed or skipped > 0
    incomplete = (not completed) or (reported_total is not None and
                                     reported_total != expected) or count_mismatch
    blocked_reason = ""
    if timed_out:
        blocked_reason = ""
        crashed = True
    qualified = not (failed or incomplete or crashed or blocked_reason or
                     skipped > 0)

    write_private(raw_path, raw_text + "\n")

    result = {
        "class": fqcn,
        "process_exit": rc,
        "duration_seconds": round(duration, 3),
        "expected_tests": expected,
        "reported_total": reported_total,
        "recorded_tests": recorded,
        "executed_tests": executed,
        "skipped_tests": skipped,
        "reported_failures": reported_failures,
        "completed": completed,
        "incomplete": incomplete,
        "count_mismatch": count_mismatch,
        "timed_out": timed_out,
        "crashed": crashed,
        "failed": failed,
        "blocked_reason": blocked_reason,
        "qualified": qualified,
        "tests": tests,
        "raw_log": raw_path,
        "summary": summary.strip(),
    }
    if recorded_args is not None:
        result["arguments"] = {
            key: redactor.redact(value) for key, value in recorded_args.items()
        }
    return result


def parse_keyed_spec(spec, flag):
    if ":" not in spec:
        raise ValueError(f"{flag} must be CLASS:KEY=VALUE or CLASS:KEY=ENV")
    cls, rest = spec.split(":", 1)
    if "=" not in rest:
        raise ValueError(f"{flag} must be CLASS:KEY=VALUE or CLASS:KEY=ENV")
    key, value = rest.split("=", 1)
    if not cls or not key:
        raise ValueError(f"{flag} requires non-empty class and key")
    return cls, key, value


def broken_result(fqcn, message, recorded_args=None, redactor=None):
    if redactor is not None:
        message = redactor.redact(message)
    args = {}
    if recorded_args:
        for key, value in recorded_args.items():
            args[key] = redactor.redact(value) if redactor is not None else value
    return {
        "class": fqcn,
        "process_exit": None,
        "duration_seconds": 0.0,
        "expected_tests": None,
        "reported_total": None,
        "recorded_tests": 0,
        "executed_tests": 0,
        "skipped_tests": 0,
        "reported_failures": 0,
        "completed": False,
        "incomplete": True,
        "count_mismatch": True,
        "timed_out": False,
        "crashed": True,
        "failed": True,
        "blocked_reason": message,
        "qualified": False,
        "tests": [],
        "raw_log": "",
        "summary": message,
        "arguments": args,
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--adb", required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument(
        "--runner",
        default="com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner",
    )
    parser.add_argument("--out-dir", required=True)
    parser.add_argument("--class", dest="classes", action="append")
    parser.add_argument(
        "--arg", dest="args", action="append", default=[],
        help="per-class instrumentation argument CLASS:KEY=VALUE (non-secret)",
    )
    parser.add_argument(
        "--arg-env", dest="args_env", action="append", default=[],
        help="per-class instrumentation argument CLASS:KEY=ENV_VAR "
             "(value read from environment, never host argv)",
    )
    parser.add_argument(
        "--expect-class", dest="expect_classes", action="append", default=[],
        help="expected executed test count CLASS:COUNT",
    )
    parser.add_argument(
        "--redact-env", dest="redact_env", action="append", default=[],
        help="environment variable whose value must be redacted from artifacts",
    )
    parser.add_argument(
        "--preserve-local-network", action="store_true",
        help="capture/restore ACCESS_LOCAL_NETWORK state around every class",
    )
    parser.add_argument(
        "--fresh-out-dir", action="store_true",
        help="refuse a non-empty existing output directory",
    )
    parser.add_argument(
        "--class-timeout", type=int, default=600,
        help="per-class timeout seconds (0 disables)",
    )
    args = parser.parse_args()

    os.umask(0o077)
    if os.path.exists(args.out_dir) and not os.path.isdir(args.out_dir):
        print(f"qualify: ERROR: output path is not a directory: {args.out_dir}",
              file=sys.stderr, flush=True)
        return 2
    if args.fresh_out_dir and os.path.isdir(args.out_dir) and os.listdir(args.out_dir):
        print(f"qualify: ERROR: output directory is not fresh: {args.out_dir}",
              file=sys.stderr, flush=True)
        return 2
    os.makedirs(args.out_dir, exist_ok=True)
    try:
        os.chmod(args.out_dir, 0o700)
    except OSError:
        pass

    arg_map = {}
    redact_values = []
    for name in args.redact_env:
        value = os.environ.get(name, "")
        if name not in os.environ:
            print(f"qualify: ERROR: redaction environment variable {name} is not set",
                  file=sys.stderr, flush=True)
            return 2
        redact_values.append((name, value))
    try:
        for spec in args.args:
            cls, key, value = parse_keyed_spec(spec, "--arg")
            arg_map.setdefault(cls, {})[key] = value
            if any(marker in key.lower()
                   for marker in ("password", "passphrase", "secret")):
                redact_values.append((f"{cls}.{key}", value))
        for spec in args.args_env:
            cls, key, env_name = parse_keyed_spec(spec, "--arg-env")
            if env_name not in os.environ:
                print(f"qualify: ERROR: required environment variable {env_name} "
                      f"is not set for {cls}:{key}", file=sys.stderr, flush=True)
                return 2
            value = os.environ[env_name]
            if not value:
                print(f"qualify: ERROR: environment variable {env_name} is empty "
                      f"for {cls}:{key}", file=sys.stderr, flush=True)
                return 2
            arg_map.setdefault(cls, {})[key] = value
            redact_values.append((env_name, value))
    except ValueError as exc:
        print(f"qualify: ERROR: {exc}", file=sys.stderr, flush=True)
        return 2

    expect_map = {}
    for spec in args.expect_classes:
        if ":" not in spec:
            print(f"qualify: ERROR: --expect-class expects CLASS:COUNT, got {spec}",
                  file=sys.stderr, flush=True)
            return 2
        cls, raw_count = spec.split(":", 1)
        try:
            count = int(raw_count)
        except ValueError:
            print(f"qualify: ERROR: invalid expected count '{raw_count}' for {cls}",
                  file=sys.stderr, flush=True)
            return 2
        if count < 1:
            print(f"qualify: ERROR: expected count must be >= 1 for {cls}",
                  file=sys.stderr, flush=True)
            return 2
        expect_map[cls] = count

    redactor = Redactor(redact_values)
    # Secrets are now held for instrumentation arguments/redaction only; do not
    # pass them through the environment of every adb child process.
    for spec in args.args_env:
        _, _, env_name = parse_keyed_spec(spec, "--arg-env")
        os.environ.pop(env_name, None)
    for name in args.redact_env:
        os.environ.pop(name, None)
    classes = args.classes or SELF_CONTAINED
    api = api_level(args.adb, args.serial)
    results = []

    for fqcn in classes:
        print(f"qualify: running {fqcn}", flush=True)
        class_args = arg_map.get(fqcn, {})
        extra = ["-e", "expectLocalNetworkDenied", "true"] \
            if fqcn == LOCAL_NETWORK_CLASS else []
        restore_state = None
        special_local_network = fqcn == LOCAL_NETWORK_CLASS
        if special_local_network:
            if api < 37:
                message = redactor.redact(
                    f"requires API 37+, emulator API is {api}")
                result = broken_result(fqcn, message, class_args, redactor)
                result.update({
                    "blocked_reason": message,
                    "incomplete": False,
                })
                results.append(result)
                continue
            restore_state = local_network_state(args.adb, args.serial)
            if restore_state is None:
                print("qualify: WARNING: cannot read original local-network "
                      "permission state; it will not be restored",
                      file=sys.stderr, flush=True)
            run_adb(args.adb, args.serial,
                    ["shell", "pm", "clear-permission-flags", APP_PACKAGE,
                     LOCAL_NETWORK_PERMISSION, "user-set", "user-fixed"])
            run_adb(args.adb, args.serial,
                    ["shell", "pm", "revoke", APP_PACKAGE,
                     LOCAL_NETWORK_PERMISSION])
        elif args.preserve_local_network and api >= 37:
            restore_state = local_network_state(args.adb, args.serial)
            if restore_state is None:
                print("qualify: WARNING: cannot read original local-network "
                      "permission state; it will not be restored",
                      file=sys.stderr, flush=True)
        for key, value in class_args.items():
            extra.extend(["-e", key, value])
        restore_ok = True
        try:
            result = run_class(
                args.adb, args.serial, args.runner, fqcn, args.out_dir,
                extra, redactor, expect_map.get(fqcn),
                args.class_timeout, class_args,
            )
        except Exception as exc:  # keep evidence and continue other classes
            message = redactor.redact(f"runner exception: {exc}")
            result = broken_result(fqcn, message, class_args, redactor)
        finally:
            if restore_state is not None:
                restore_ok = restore_local_network_state(
                    args.adb, args.serial, restore_state)
                if not restore_ok:
                    print("qualify: ERROR: failed to restore local-network "
                          "permission state", file=sys.stderr, flush=True)
        if restore_state is not None:
            result["permission_state_restored"] = restore_ok
            if not restore_ok:
                result["failed"] = True
                result["qualified"] = False
        results.append(result)
        print(f"qualify: {fqcn}: "
              f"{'PASS' if result['qualified'] else 'FAIL'} "
              f"({result['recorded_tests']} recorded, "
              f"{result['executed_tests']} executed, "
              f"{result['skipped_tests']} skipped, exit {result['process_exit']})",
              flush=True)

    all_tests = [t for r in results for t in r["tests"]]
    totals = {
        "classes": len(results),
        "classes_passed": sum(1 for r in results if r["qualified"]),
        "tests": len(all_tests),
        "expected_tests": sum(r.get("expected_tests") or 0 for r in results),
        "executed": sum(1 for t in all_tests if t["status"] in
                        ("passed", "failed", "error")),
        "passed": sum(1 for t in all_tests if t["status"] == "passed"),
        "failed": sum(1 for t in all_tests if t["status"] in ("failed", "error")),
        "errors": sum(1 for t in all_tests if t["status"] == "error"),
        "skipped": sum(1 for t in all_tests if t["status"] == "skipped"),
        "blocked_classes": sum(1 for r in results if r["blocked_reason"]),
        "crashed_classes": sum(1 for r in results if r["crashed"]),
        "incomplete_classes": sum(1 for r in results if r["incomplete"]),
        "count_mismatch_classes": sum(1 for r in results
                                      if r.get("count_mismatch")),
    }
    totals["qualified"] = all(
        r["qualified"] and r["skipped_tests"] == 0 and
        (r.get("expected_tests") is None or
         r.get("executed_tests") == r.get("expected_tests"))
        for r in results
    )
    summary = {"api_level": api, "totals": totals, "results": results}
    write_private(
        os.path.join(args.out_dir, "summary.json"),
        json.dumps(summary, indent=2) + "\n",
    )
    tsv_lines = ["class\tmethod\tstatus\tduration_s\tdetails\n"]
    for t in all_tests:
        details = redactor.redact(
            t["details"].replace("\t", " ").replace("\n", " | "))
        tsv_lines.append(
            f"{t['class']}\t{t['test']}\t{t['status']}\t"
            f"{t['duration_seconds']}\t{details}\n"
        )
    write_private(
        os.path.join(args.out_dir, "results.tsv"), "".join(tsv_lines))

    print(f"qualify: {totals['tests']} tests, {totals['passed']} passed, "
          f"{totals['failed']} failed, {totals['skipped']} skipped, "
          f"{totals['blocked_classes']} blocked classes")
    any_problem = any(
        not r["qualified"] or r["failed"] or r["incomplete"] or r["crashed"] or
        r["blocked_reason"] or r["skipped_tests"] > 0 or
        (r.get("expected_tests") is not None and
         r.get("executed_tests") != r.get("expected_tests"))
        for r in results
    ) or not results
    return 1 if any_problem else 0


if __name__ == "__main__":
    sys.exit(main())
