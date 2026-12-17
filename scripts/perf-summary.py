#!/usr/bin/env python3
"""Summarize DrishtiPerf logcat captured during the perf instrumentation pass.

Input: threadtime logcat from `adb logcat -d -v threadtime -s DrishtiPerf:V`.
The renderer logs one line per frame:
    frame=<n> update_to_screen=<ms>ms fps=<window fps>
and PerfInstrumentedTest brackets each 30 s run with (same tag):
    PERF_START encoding=<tight|zrle>
    PERF_END encoding=<tight|zrle>

The summary prints, per forced encoding, rendered frames, frames per second
over the bracketed window, and the median / 95th percentile update-to-screen
latency (nearest linear interpolation on the sorted samples; zero-latency
redraws with no pending update are excluded from latency stats).
"""
import math
import re
import sys

LINE_RE = re.compile(
    r"^(\d\d)-(\d\d)\s+(\d\d):(\d\d):(\d\d)\.(\d+)\s+\d+\s+\d+\s+[A-Z]\s+"
    r"DrishtiPerf\s*:\s*(.*)$"
)
FRAME_RE = re.compile(
    r"^frame=(\d+)\s+update_to_screen=([0-9.]+)ms\s+fps=([0-9.]+)"
)
MARK_RE = re.compile(r"^PERF_(START|END)\s+encoding=(\w+)")
ENCODINGS = ("tight", "zrle")


def parse_time(match):
    month, day, hour, minute, second, fraction = match.groups()[:6]
    # Every month is treated as 31 days here; only differences within one
    # run matter, and this stays monotonic across day/month boundaries.
    days = int(month) * 31 + int(day)
    frac_seconds = int(fraction) / (10**len(fraction))
    return (
        days * 86400
        + int(hour) * 3600
        + int(minute) * 60
        + int(second)
        + frac_seconds
    )


def percentile(sorted_values, p):
    if len(sorted_values) == 1:
        return sorted_values[0]
    rank = (len(sorted_values) - 1) * p
    low = math.floor(rank)
    high = math.ceil(rank)
    if low == high:
        return sorted_values[int(rank)]
    weight = rank - low
    return sorted_values[low] * (1.0 - weight) + sorted_values[high] * weight


def main(path):
    windows = {}
    active = None
    with open(path, "r", encoding="utf-8", errors="replace") as handle:
        for raw in handle:
            match = LINE_RE.match(raw.rstrip("\r\n"))
            if not match:
                continue
            timestamp = parse_time(match)
            message = match.group(7).strip()
            marker = MARK_RE.match(message)
            if marker:
                kind, encoding = marker.groups()
                window = windows.setdefault(
                    encoding, {"start": None, "end": None, "frames": [], "latencies": []}
                )
                if kind == "START":
                    window["start"] = timestamp
                    window["end"] = None
                    window["frames"] = []
                    window["latencies"] = []
                    active = encoding
                else:
                    window["end"] = timestamp
                    if active == encoding:
                        active = None
                continue
            frame = FRAME_RE.match(message)
            if frame and active is not None:
                window = windows[active]
                window["frames"].append(timestamp)
                latency_ms = float(frame.group(2))
                if latency_ms > 0.0:
                    window["latencies"].append(latency_ms)

    ok = True
    for encoding in ENCODINGS:
        window = windows.get(encoding)
        if (
            not window
            or window["start"] is None
            or window["end"] is None
            or not window["frames"]
            or not window["latencies"]
        ):
            print(
                f"DrishtiPerf encoding={encoding} MISSING "
                "(no completed perf window with frames and latency samples)"
            )
            ok = False
            continue
        duration = max(window["end"] - window["start"], 1e-3)
        frames = len(window["frames"])
        fps = frames / duration
        latencies = sorted(window["latencies"])
        median = percentile(latencies, 0.5)
        p95 = percentile(latencies, 0.95)
        print(
            "DrishtiPerf "
            f"encoding={encoding} frames={frames} latency_samples={len(latencies)} "
            f"duration={duration:.2f}s fps={fps:.2f} "
            f"update_to_screen_median={median:.2f}ms p95={p95:.2f}ms "
            f"min={latencies[0]:.2f}ms max={latencies[-1]:.2f}ms"
        )
    return 0 if ok else 1


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print("usage: perf-summary.py <drishti-perf-logcat.txt>", file=sys.stderr)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
