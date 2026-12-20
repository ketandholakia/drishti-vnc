# DV-01-R1 Test Matrix

**Test files:**
- `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionEventsTest.kt` (new, 20 `@Test` methods)
- `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt` (expanded from 3 to 6 `@Test` methods)

All tests are deterministic (no `Thread.sleep`, no external VNC servers, no credentials). Synchronization uses `CompletableDeferred`, `CountDownLatch`, and `CyclicBarrier`.

**Scope disclaimer:** JVM tests verify event routing, ordering, bounds, coalescing, shutdown, and static/reflection JNI contracts only. They do **not** prove Android `Bitmap` rendering or native `libvncclient.so` execution.

## Event Delivery Scenarios (DV01-E01..E24)

| ID | Scenario | Test / Coverage | Status (standalone JVM) |
|---|---|---|---|
| DV01-E01 | Empty queue behavior | `SessionEventsTest.emptyQueueCompletesOnClose` | PASS |
| DV01-E02 | Single framebuffer update | `SessionEventsTest.singleFramebufferUpdateDelivered` | PASS |
| DV01-E03 | 10,000 consecutive framebuffer updates | `SessionEventsTest.tenThousandConsecutiveFramesCoalesceToOne` | PASS |
| DV01-E04 | 100,000 consecutive framebuffer updates | `SessionEventsTest.hundredThousandConsecutiveFramesCoalesceToOne` | PASS |
| DV01-E05 | Frame burst followed by `Error` | `SessionEventsTest.frameBurstFollowedByErrorDeliversError` | PASS |
| DV01-E06 | Frame burst followed by `Disconnected` | `SessionEventsTest.frameBurstFollowedByDisconnectedDeliversDisconnected` | PASS |
| DV01-E07 | Frame burst followed by `SecurityChanged` | `SessionEventsTest.frameBurstFollowedBySecurityChangedDeliversSecurityChanged` | PASS |
| DV01-E08 | `Connected` followed by frame burst | `SessionEventsTest.connectedFollowedByFrameBurstPreservesConnectedFirst` | PASS |
| DV01-E09 | `Error` followed by `Disconnected` | `SessionEventsTest.errorFollowedByDisconnectedPreservesOrder` | PASS |
| DV01-E10 | Resize during frame burst | `SessionEventsTest.resizeDuringFrameBurstKeepsPostResizeFrameAndBoundsRepeatedResizes` | PASS |
| DV01-E11 | Interleaved lifecycle and frame events | `SessionEventsTest.interleavedLifecycleAndFrameEventsPreserveOrder` | PASS |
| DV01-E12 | Frame received during pending flag reset | `SessionEventsTest.frameArrivingDuringConsumptionTriggersFollowUpNotification` (atomic flag reset in `poll()`) | PASS |
| DV01-E13 | Frame received while consuming another frame | `SessionEventsTest.frameArrivingDuringConsumptionTriggersFollowUpNotification` | PASS |
| DV01-E14 | Slow collector | `SessionEventsTest.slowCollectorNeverCausesUnboundedQueueGrowth` | PASS |
| DV01-E15 | Collector cancellation | `SessionEventsTest.collectorCancellationLeavesQueueStateConsistent` | PASS |
| DV01-E16 | Channel close with pending events | `SessionEventsTest.closeWithPendingEventsDrainsBufferedEvents` | PASS |
| DV01-E17 | Send after closure | `SessionEventsTest.offerAfterCloseReturnsFalseAndDoesNotMutateState` | PASS |
| DV01-E18 | Repeated close | `SessionEventsTest.repeatedCloseIsIdempotent` | PASS |
| DV01-E19 | Concurrent producers | `SessionEventsTest.concurrentProducersAndCloseMaintainInvariants` (4 threads × 2,000 iterations) | PASS |
| DV01-E20 | Final frame visibility (notification contract) | `SessionEventsTest.frameArrivingDuringConsumptionTriggersFollowUpNotification` (actual Bitmap pixel rendering requires instrumented test) | PASS (notification only) |
| DV01-E21 | High-frequency cursor events | Architectural: `VncSession._cursor` is `MutableStateFlow<RemoteCursor?>` (bypasses `SessionEvents`; inherently conflated to 1). Not exercised on JVM because `Bitmap.createBitmap` requires Android runtime. | NOT APPLICABLE (JVM) / INSTRUMENTED |
| DV01-E22 | Repeated clipboard notifications | `SessionEventsTest.repeatedClipboardEventsCoalesceToLatest` | PASS |
| DV01-E23 | Session isolation | `SessionEventsTest.separateSessionEventsInstancesAreIsolated` (`SessionViewModel` session-identity check reviewed at `SessionViewModel.kt:628`) | PASS |
| DV01-E24 | Shutdown during event burst | `SessionEventsTest.concurrentProducersAndCloseMaintainInvariants` | PASS |

## JNI Contract Scenarios (DV01-J01..J07)

| ID | Scenario | Test / Coverage | Status (standalone JVM) |
|---|---|---|---|
| DV01-J01 | Complete native error mapping | `SessionContractsTest.nativeErrorsMatchKotlinOrdinals` (+ `nativeSecurityConstantsMatchKotlin`) | PASS |
| DV01-J02 | Error identifier uniqueness | `SessionContractsTest.nativeErrorsMatchKotlinOrdinals` | PASS |
| DV01-J03 | Unknown native error handling | `SessionContractsTest.unknownNativeErrorFallsBackToUnknown` | PASS |
| DV01-J04 | Callback descriptor consistency | `SessionContractsTest.nativeCallbacksMatchJvmDescriptors` (+ `nativeVncMethodsHaveMatchingJniExports`) | PASS |
| DV01-J05 | Callback parameter consistency | `SessionContractsTest.nativeCallbacksMatchJvmDescriptors` (`MethodType.toMethodDescriptorString()`) | PASS |
| DV01-J06 | Native constant coverage | `SessionContractsTest.nativeErrorsMatchKotlinOrdinals` (`allErrRefs` check) + `nativeSecurityConstantsMatchKotlin` | PASS |
| DV01-J07 | Kotlin mapping coverage | `SessionContractsTest.nativeErrorsMatchKotlinOrdinals` (`kotlinOnly` parity) + `nativeSecurityConstantsMatchKotlin` | PASS |

## Existing Tests Requiring Gradle / Instrumentation

- Gradle unit tests across `:vnc-core`, `:session`, `:data`, `:app`: **BLOCKED** by `[CXX1101]` (`DV-RISK-024`).
- Instrumented Android tests (`VncSessionInstrumentedTest`, `GestureInstrumentedTest`, `ConnectionFlowUiTest`, etc.) for real `Bitmap` rendering and cursor updates: **BLOCKED** (no Linux/WSL2/emulator).
