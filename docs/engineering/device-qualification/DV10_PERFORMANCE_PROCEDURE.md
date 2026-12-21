# DV-10 — Performance Qualification Procedure

Baseline host assets already exist: `app/src/androidTest/.../PerfInstrumentedTest.kt`
(encodings Tight and ZRLE) and `scripts/perf-summary.py` (parses `DrishtiPerf`
logcat frame lines emitted by the renderer). The busy 1920×1080 slideshow
server runs on port 5974 (`scripts/start-vnc-servers.sh`).

## 1. Environment

- Target: physical device preferred; emulator results are labelled as such.
- Keep the device charging, battery optimisation off, screen awake, no
  background apps. Record model, API, ABI, build fingerprint.
- Run servers as in `DV10_SERVER_TEST_MATRIX.md` (perf fixture :5974, None
  auth, Tight then ZRLE).

## 2. Automated pass

```bash
bash scripts/verify-device.sh --performance --serial <serial> \
  --vnc-host <reachable-host> --vnc-port 5974
```

The runner executes `PerfInstrumentedTest`, then dumps the `DrishtiPerf`
logcat and runs `scripts/perf-summary.py`, appending the summary line to
`summary.txt` under `build/device-verification/<stamp>/`.

Capture per run:
- connection latency (ms)
- first-frame time (ms)
- frame rate (fps) and frame-processing duration (ms; p50/p95/p99 as
  reported by `perf-summary.py`)
- disconnect latency (ms)

## 3. Manual measurements

- M39 CPU: during 5 minutes of the busy fixture, sample
  `adb shell top -b -n 1 -d 1 | grep drishtivnc` and
  `adb shell dumpsys cpuinfo | grep drishtivnc`; record mean %CPU.
- M40 Memory: `adb shell dumpsys meminfo com.vittix.drishtivnc` before
  connect, after 1 minute, after disconnect; record PSS total and native heap.
  Cross-check against `VncSessionInstrumentedTest` memory assertion.
- M41 Long-running stability: 30 minutes on :5974 with periodic clicks; no
  crash, memory growth bounded (< 20 % over the run), disconnect still clean.
- M42 Disconnect during heavy rendering: disconnect under load, measure
  time to return to list and check no ANR (`logcat -b crash` empty).

## 4. Acceptance thresholds

Thresholds remain those of the DV-05 CP-7 performance report and risk
**DV-RISK-013**; no threshold may be relaxed without a recorded decision.
Record every measured value against the threshold; if only host/JVM
instrumentation ran, mark the item NOT RUN — do not extrapolate.

## 5. Evidence

Attach to the run directory: `performance-PerfInstrumentedTest.txt`,
`perf-logcat.txt`, `perf-summary.txt`, `meminfo.txt`, `cpuinfo.txt`, and the
filled `DV10_EVIDENCE_TEMPLATE.md`.
