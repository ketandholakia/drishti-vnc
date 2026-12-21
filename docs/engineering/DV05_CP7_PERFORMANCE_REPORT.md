# DV-05 CP-7 Performance Report

## Measurement status

No Android device or emulator is attached on this host (`adb devices -l` shows none).
No physical-device rendering, GPU, network or SQLite timing numbers are claimed.

## Host-side evidence (this checkpoint)

| Measurement | Result |
|---|---|
| Host JVM suite (fresh) | 298 tests, 0 failures (vnc-core 98, session 148, data 22, app 30) |
| Host C suites | 8/8 (`vnc_unit_tests`) + 8/8 (`vnc_framebuffer_tests`) |
| Repeated focused concurrency runs | 10 sequential `--rerun-tasks` runs, 163 tests each, 0 failures/errors/timeouts |
| Host microbenchmarks | None introduced for pixel copy; JVM tests assert policy/ordering deterministically with barriers/latches, not sleeps |
| First frame latency / FPS / lock wait / memory | Pending device instrumentation |

## Theoretical memory budgets

See `DV05_CP7_MEMORY_BUDGET.md`: at 1920x1080 steady state is 15.82 MiB and resize peak
23.73 MiB; at 3840x2160 steady state is 63.29 MiB and resize peak 94.92 MiB; policy
maximum resize peak is 99,532,800 bytes.

## Prepared repeatable scenarios

`app/src/androidTest/java/com/vittix/drishtivnc/PerfInstrumentedTest.kt` already runs
30-second real-encoding windows (Tight, ZRLE) against the perf server on a 1920x1080
slideshow, logging `PERF_START`/`PERF_END` and `DrishtiPerf` lines parsed by
`scripts/perf-summary.py`. CP-7 adds theoretical scenario definitions (see below) and
device acceptance instructions; the script reports median/p95/p99 when samples exist.

| Scenario | Status |
|---|---|
| 1280x720 stream | Pending device (server display change) |
| 1920x1080 stream (Tight, ZRLE) | Instrumentation present, device run pending |
| 2560x1440 stream | Pending device |
| 3840x2160 stream | Pending device (subject to policy acceptance) |
| Frequent small dirty rectangles | Pending device (input/touch stress) |
| Full-screen frame updates | Pending device (slideshow) |
| Repeated resizing | Pending device (xrandr / resize server display) |
| Active pan and zoom | Pending device (`GestureInstrumentedTest` + perf tags) |
| Disconnect during heavy updates | Pending device (JVM ordering covered by `cp7T02`/`cp7T16`) |
| Slow archival persistence | JVM ordering covered (`cp7T10`, `cp7T12`); device SQLite timing pending |
| Slow thumbnail encoding | JVM ordering covered (`cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure`); device timing pending |

## Limitations

- Host tests prove allocations/limits/order, not real-time rendering latency or GPU behavior.
- `frameLock` scope reduction (allocation moved outside lock) is expected to reduce
  main-thread and producer stalls; this expectation is unmeasured on device.
- Thumbnail preview scaling (bounded to 160x100) still runs before socket close because
  the live frame is recycled on close; PNG compression and persistence run after closure.
