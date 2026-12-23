#!/usr/bin/env python3
"""Runs self-contained instrumentation classes through the selected ADB and
records per-test status, duration, failure details and process exit status.
"""
import argparse
import json
import os
import re
import subprocess
import sys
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
DESTRUCTIVE_TOKENS = ("uninstall", "wipe-data", "-wipe-data")


def destructive_reason(args):
    tokens = [a.strip() for a in args]
    for token in tokens:
        if token in DESTRUCTIVE_TOKENS:
            return ", ".join(tokens)
    for i, token in enumerate(tokens):
        if token != "shell":
            continue
        rest = tokens[i + 1:]
        if len(rest) >= 2 and rest[0] == "pm" and rest[1] in ("clear", "uninstall"):
            return ", ".join(tokens)
        if any(t == "rm" or t.startswith("rm ") for t in rest):
            return ", ".join(tokens)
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


def run_class(adb, serial, runner, fqcn, out_dir, extra_args=None):
    raw_path = os.path.join(out_dir, "raw-" + fqcn.rsplit(".", 1)[-1] + ".txt")
    cmd = [adb, "-s", serial, "shell", "am", "instrument", "-w", "-r",
           "-e", "class", fqcn]
    if extra_args:
        cmd.extend(extra_args)
    cmd.append(runner)

    tests = []
    current = None
    pending_start = None
    raw_lines = []
    summary_lines = []
    class_start = time.monotonic()

    proc = subprocess.Popen(
        cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
        text=True, errors="replace", bufsize=1,
    )
    for line in proc.stdout:
        line = line.rstrip("\r\n")
        raw_lines.append(line)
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
                    "details": "\n".join(details).strip(),
                })
            continue

        if line.startswith("INSTRUMENTATION_RESULT: "):
            summary_lines.append(line[len("INSTRUMENTATION_RESULT: "):])
        elif line.startswith("INSTRUMENTATION_CODE: "):
            summary_lines.append(line)
        elif line.startswith(("OK (", "FAILURES!!!", "Tests run:", "Time:",
                              "There ", "Process crashed",
                              "INSTRUMENTATION_FAILED", "INSTRUMENTATION_ABORTED")):
            summary_lines.append(line)
        elif "shortMsg=" in line:
            summary_lines.append(line)

    rc = proc.wait()
    duration = time.monotonic() - class_start
    raw_text = "\n".join(raw_lines)
    summary = "\n".join(summary_lines)

    m_ok = re.search(r"OK \((\d+) tests?\)", raw_text)
    m_fail = re.search(
        r"FAILURES!!!\s*\nTests run:\s*(\d+),\s*Failures:\s*(\d+)", raw_text
    )
    expected = None
    reported_failures = 0
    if m_ok:
        expected = int(m_ok.group(1))
    if m_fail:
        expected = int(m_fail.group(1))
        reported_failures = int(m_fail.group(2))

    crash_markers = ("INSTRUMENTATION_FAILED", "Process crashed",
                     "shortMsg=", "INSTRUMENTATION_ABORTED")
    crashed = any(marker in raw_text for marker in crash_markers) or rc != 0
    completed = m_ok is not None or m_fail is not None
    incomplete = (not completed) or expected is None or expected != len(tests)
    failed = (reported_failures > 0 or
              any(t["status"] in ("failed", "error") for t in tests))

    with open(raw_path, "w", encoding="utf-8") as fh:
        fh.write("\n".join(raw_lines) + "\n")

    return {
        "class": fqcn,
        "process_exit": rc,
        "duration_seconds": round(duration, 3),
        "expected_tests": expected,
        "recorded_tests": len(tests),
        "reported_failures": reported_failures,
        "completed": completed,
        "incomplete": incomplete,
        "crashed": crashed,
        "failed": failed,
        "blocked_reason": "",
        "tests": tests,
        "raw_log": raw_path,
        "summary": summary.strip(),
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
    args = parser.parse_args()

    os.makedirs(args.out_dir, exist_ok=True)
    classes = args.classes or SELF_CONTAINED
    api = api_level(args.adb, args.serial)
    results = []

    for fqcn in classes:
        print(f"qualify: running {fqcn}", flush=True)
        extra = []
        restore_state = None
        if fqcn == LOCAL_NETWORK_CLASS:
            if api < 37:
                results.append({
                    "class": fqcn,
                    "process_exit": None,
                    "duration_seconds": 0.0,
                    "expected_tests": 0,
                    "recorded_tests": 0,
                    "reported_failures": 0,
                    "completed": False,
                    "incomplete": False,
                    "crashed": False,
                    "failed": False,
                    "blocked_reason": f"requires API 37+, emulator API is {api}",
                    "tests": [],
                    "raw_log": "",
                    "summary": "",
                })
                continue
            restore_state = local_network_state(args.adb, args.serial)
            if restore_state is None:
                print("qualify: WARNING: cannot read original local-network "
                      "permission state; it will not be restored",
                      file=sys.stderr, flush=True)
            # pm grant sets USER_FIXED, which suppresses the system dialog on a
            # later revoke; clear the flags so the denial pass sees the dialog.
            run_adb(args.adb, args.serial,
                    ["shell", "pm", "clear-permission-flags", APP_PACKAGE,
                     LOCAL_NETWORK_PERMISSION, "user-set", "user-fixed"])
            run_adb(args.adb, args.serial,
                    ["shell", "pm", "revoke", APP_PACKAGE,
                     LOCAL_NETWORK_PERMISSION])
            extra = ["-e", "expectLocalNetworkDenied", "true"]

        restore_ok = True
        try:
            result = run_class(args.adb, args.serial, args.runner, fqcn,
                               args.out_dir, extra)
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
        results.append(result)
        ok = not (result["failed"] or result["incomplete"] or
                  result["crashed"])
        print(f"qualify: {fqcn}: {'PASS' if ok else 'FAIL'} "
              f"({len(result['tests'])} tests, exit {result['process_exit']})",
              flush=True)

    all_tests = [t for r in results for t in r["tests"]]
    totals = {
        "classes": len(results),
        "tests": len(all_tests),
        "passed": sum(1 for t in all_tests if t["status"] == "passed"),
        "failed": sum(1 for t in all_tests if t["status"] in ("failed", "error")),
        "skipped": sum(1 for t in all_tests if t["status"] == "skipped"),
        "blocked_classes": sum(1 for r in results if r["blocked_reason"]),
        "crashed_classes": sum(1 for r in results if r["crashed"]),
        "incomplete_classes": sum(1 for r in results if r["incomplete"]),
    }
    summary = {"api_level": api, "totals": totals, "results": results}
    with open(os.path.join(args.out_dir, "summary.json"), "w",
              encoding="utf-8") as fh:
        json.dump(summary, fh, indent=2)
    with open(os.path.join(args.out_dir, "results.tsv"), "w",
              encoding="utf-8") as fh:
        fh.write("class\tmethod\tstatus\tduration_s\tdetails\n")
        for t in all_tests:
            details = t["details"].replace("\t", " ").replace("\n", " | ")
            fh.write(f"{t['class']}\t{t['test']}\t{t['status']}\t"
                     f"{t['duration_seconds']}\t{details}\n")

    print(f"qualify: {totals['tests']} tests, {totals['passed']} passed, "
          f"{totals['failed']} failed, {totals['skipped']} skipped")
    any_problem = any(
        r["failed"] or r["incomplete"] or r["crashed"] or r["blocked_reason"]
        for r in results
    )
    return 1 if any_problem else 0


if __name__ == "__main__":
    sys.exit(main())
