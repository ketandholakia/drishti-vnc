# DV-01-R1 Supplemental Test Results

**Important:** These results are from **standalone JVM compilation and execution** using Android Studio JBR 25.0.4.1, bundled `kotlinc`, `kotlinx-coroutines-core-jvm-1.9.0.jar`, `junit4.jar`, and `android-37.0/android.jar` (plus minimal runtime `Rect` and `Bitmap` stubs in scratch outside the repository). They do **not** replace Android Gradle test execution (`DV-RISK-024` remains BLOCKED), and they do **not** prove Android `Bitmap` rendering.

## 1. Initial Run Note

- `JUnitCore` could not launch because `hamcrest-core` is not bundled in Android Studio's `lib/`. A minimal reflection-based `DirectRunner` in scratch invoked every `@Test` method directly using `org.junit.Assert`.
- First `DirectRunner` run reported `45 passed, 1 failed` solely because the scratch runtime classpath lacked an `android.graphics.Bitmap` stub for `NativeVnc.renderRect(..., Bitmap, ...)` when reflecting `NativeVnc.declaredMethods`.
- Adding `package android.graphics; public class Bitmap {}` in scratch resolved that classpath gap without modifying any repository file.

## 2. Full `vnc-core` Standalone Suite (`DirectRunner`, cwd = `vnc-core/`)

`SUMMARY: passed=46 failed=0` (`exit=0`):

- `SessionContractsTest` (**6/6 passed**):
  - `frameBurstsCannotEvictControls`
  - `nativeCallbacksMatchJvmDescriptors`
  - `nativeErrorsMatchKotlinOrdinals`
  - `nativeSecurityConstantsMatchKotlin`
  - `nativeVncMethodsHaveMatchingJniExports`
  - `unknownNativeErrorFallsBackToUnknown`
- `SessionEventsTest` (**20/20 passed**):
  - `closeWithPendingEventsDrainsBufferedEvents`
  - `collectorCancellationLeavesQueueStateConsistent`
  - `concurrentProducersAndCloseMaintainInvariants`
  - `connectedFollowedByFrameBurstPreservesConnectedFirst`
  - `emptyQueueCompletesOnClose`
  - `errorFollowedByDisconnectedPreservesOrder`
  - `frameArrivingDuringConsumptionTriggersFollowUpNotification`
  - `frameBurstFollowedByDisconnectedDeliversDisconnected`
  - `frameBurstFollowedByErrorDeliversError`
  - `frameBurstFollowedBySecurityChangedDeliversSecurityChanged`
  - `hundredThousandConsecutiveFramesCoalesceToOne`
  - `interleavedLifecycleAndFrameEventsPreserveOrder`
  - `offerAfterCloseReturnsFalseAndDoesNotMutateState`
  - `repeatedClipboardEventsCoalesceToLatest`
  - `repeatedCloseIsIdempotent`
  - `resizeDuringFrameBurstKeepsPostResizeFrameAndBoundsRepeatedResizes`
  - `separateSessionEventsInstancesAreIsolated`
  - `singleFramebufferUpdateDelivered`
  - `slowCollectorNeverCausesUnboundedQueueGrowth`
  - `tenThousandConsecutiveFramesCoalesceToOne`
- `FrameProgressTest` (**9/9 passed**)
- `KeySymsTest` (**6/6 passed**)
- `SecurityTest` (**5/5 passed**)

## 3. 20× Consecutive Repetition (`SessionContractsTest` + `SessionEventsTest`)

`20x repeat: passed_runs=20 failed_runs=0 elapsed_ms=7298` (520/520 test method executions passed, 0 intermittent failures).
