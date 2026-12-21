# DV-05 CP-7 Device Acceptance (Pending)

No authorized Android target was attached (`adb devices -l` empty). Host qualification
and APK assembly are complete; the following must run on a disposable emulator/device.

## Prerequisites

- Android SDK platform-tools with an authorized API 26+ emulator or disposable device.
- For live-server tests: disposable VNC server reachable from the device (TigerVNC or similar).
- Never grant access to a real `drishti.db`; instrumentation creates its own databases.

## Commands

```bash
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# Room migration, screen privacy, connection lifecycle
adb shell am instrument -w \
  -e class com.vittix.drishtivnc.RoomMigrationInstrumentedTest,com.vittix.drishtivnc.ScreenPrivacyInstrumentedTest,com.vittix.drishtivnc.ConnectionFlowUiTest \
  com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner

# Framebuffer resize/allocation-failure and disconnect-ordering device cases:
# add temporary instrumented tests if needed or run existing suites above.

# Performance against the disposable test VNC server (slideshow)
adb logcat -c
adb shell am instrument -w -e vncHost <host> -e vncPort 5900 \
  -e class com.vittix.drishtivnc.PerfInstrumentedTest \
  com.vittix.drishtivnc.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s DrishtiPerf:I PERF_START:I PERF_END:I > /tmp/cp7-perf.log
python3 scripts/perf-summary.py /tmp/cp7-perf.log
```

## Required device evidence

1. Room migration suite passes (CP-6-R1 change).
2. Screen privacy suite passes.
3. Resize to 3840x2160 succeeds; 5000x5000/4096x2160 is rejected with a clear error and
   the session closes without a crash.
4. Allocation-failure injection (debug seam) closes the session and releases resources.
5. Disconnect completes with socket closed before thumbnail/DB writes and no Main-thread block.
6. Perf scenarios in `DV05_CP7_PERFORMANCE_REPORT.md` recorded with median/p95/p99.
