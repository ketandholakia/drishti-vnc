#!/usr/bin/env python3
"""Secret-safe filtering, logcat checking, and artifact scanning helpers.

Secrets are read only from environment variables named on the command line;
values are never placed in argv, printed, or written to output snippets.
"""
import argparse
import os
import sys


def load_secrets(names):
    pairs = []
    for name in names:
        value = os.environ.get(name, "")
        if not value:
            continue
        pairs.append((name, value))
    pairs.sort(key=lambda item: len(item[1]), reverse=True)
    return pairs


def redact(text, pairs):
    for name, value in pairs:
        text = text.replace(value, f"<redacted:{name}>")
    return text


def write_out(path, text):
    if path:
        fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
        try:
            os.fchmod(fd, 0o600)
        except OSError:
            pass
        with os.fdopen(fd, "w", encoding="utf-8", errors="replace") as fh:
            fh.write(text)
    else:
        sys.stdout.write(text)


def cmd_filter(args):
    pairs = load_secrets(args.env)
    text = sys.stdin.buffer.read().decode("utf-8", errors="replace")
    write_out(args.out, redact(text, pairs))
    return 0


def cmd_check_logcat(args):
    pairs = load_secrets(args.env)
    raw = sys.stdin.buffer.read().decode("utf-8", errors="replace")
    out_lines = []
    leaked = False
    for line in raw.splitlines(keepends=True):
        if any(value in line for _, value in pairs):
            if " adbd " not in line and "adbd service requested" not in line:
                leaked = True
        out_lines.append(redact(line, pairs))
    write_out(args.out, "".join(out_lines))
    if leaked:
        print("secret-tools: secret appeared in non-adbd logcat lines (redacted)",
              file=sys.stderr)
        return 1
    return 0


def cmd_scan_dir(args):
    pairs = load_secrets(args.env)
    if not pairs:
        print("secret-tools: no non-empty secret environment values to scan",
              file=sys.stderr)
        return 2
    hits = []
    for root, dirs, files in os.walk(args.directory):
        dirs[:] = [d for d in dirs if not os.path.islink(os.path.join(root, d))]
        for name in files:
            path = os.path.join(root, name)
            if os.path.islink(path):
                continue
            try:
                with open(path, "rb") as fh:
                    data = fh.read()
            except OSError:
                continue
            for env_name, value in pairs:
                if value.encode("utf-8", errors="replace") in data:
                    hits.append((path, env_name))
    if hits:
        for path, env_name in sorted(set(hits)):
            print(f"secret-tools: FOUND {env_name} value in {path}",
                  file=sys.stderr)
        return 1
    print(f"secret-tools: scanned {args.directory}: no secret values found")
    return 0


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    p_filter = sub.add_parser("filter")
    p_filter.add_argument("--out")
    p_filter.add_argument("env", nargs="+")
    p_filter.set_defaults(func=cmd_filter)
    p_log = sub.add_parser("check-logcat")
    p_log.add_argument("--out")
    p_log.add_argument("env", nargs="+")
    p_log.set_defaults(func=cmd_check_logcat)
    p_scan = sub.add_parser("scan-dir")
    p_scan.add_argument("directory")
    p_scan.add_argument("env", nargs="+")
    p_scan.set_defaults(func=cmd_scan_dir)
    args = parser.parse_args()
    return args.func(args)


if __name__ == "__main__":
    sys.exit(main())
