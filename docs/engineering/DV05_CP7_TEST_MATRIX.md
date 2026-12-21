# DV-05 CP-7 Test Matrix

## Framebuffer bounds (CP7-F01..F20)

| ID | Scenario | Coverage | Test |
|---|---|---|---|
| F01 | Valid small framebuffer | JVM | `FramebufferLimitsTest.cp7F01_validSmallFramebuffer` |
| F02 | Valid 1080p framebuffer | JVM | `FramebufferLimitsTest.cp7F02_valid1080pFramebuffer` |
| F03 | Valid 4K framebuffer under policy | JVM | `FramebufferLimitsTest.cp7F03_valid4KUnderApprovedPolicy` |
| F04 | Zero width | JVM | `FramebufferLimitsTest.cp7F04_zeroWidthRejected` |
| F05 | Zero height | JVM | `FramebufferLimitsTest.cp7F05_zeroHeightRejected` |
| F06 | Negative dimensions | JVM | `FramebufferLimitsTest.cp7F06_negativeDimensionsRejected` |
| F07 | Maximum supported width | JVM | `FramebufferLimitsTest.cp7F07_maximumSupportedWidthAcceptedWithinPixelBudget` |
| F08 | Maximum supported height | JVM | `FramebufferLimitsTest.cp7F08_maximumSupportedHeightAcceptedWithinPixelBudget` |
| F09 | Width above maximum | JVM | `FramebufferLimitsTest.cp7F09_widthAboveMaximumRejected` |
| F10 | Height above maximum | JVM | `FramebufferLimitsTest.cp7F10_heightAboveMaximumRejected` |
| F11 | Combined pixel limit exceeded | JVM | `FramebufferLimitsTest.cp7F11_combinedPixelLimitExceededRejected` |
| F12 | Byte budget exceeded | JVM | `FramebufferLimitsTest.cp7F12_byteBudgetMatchesPixelLimit` |
| F13 | Checked arithmetic boundary | JVM | `FramebufferLimitsTest.cp7F13_checkedArithmeticBoundary` |
| F14 | Native/Kotlin policy parity | JVM | `FramebufferLimitsTest.cp7F14_nativeAndKotlinPolicyParity` |
| F15 | Unsupported pixel format | JVM | `FramebufferLimitsTest.cp7F15_unsupportedPixelFormatRejected` |
| F16 | Repeated valid resize | JVM | `FramebufferControllerTest.cp7F16_repeatedValidResizeReplacesAndRecyclesOldFrame` |
| F17 | Rejected resize | JVM | `FramebufferControllerTest.cp7F17_rejectedResizeKeepsPolicyAndMarksTerminal`, `VncSessionFramebufferTest.cp7F17_policyRejectedResizeReportsErrorWithoutAllocating` |
| F18 | Native allocation failure | JVM + C | `FramebufferControllerTest.cp7F18_*`, `vnc_framebuffer_tests.c test_allocation_and_failure` |
| F19 | Bitmap allocation failure | JVM | `FramebufferControllerTest.cp7F19_*`, `VncSessionFramebufferTest.cp7F19_injectedOutOfMemoryReportsSessionErrorAndTerminates` |
| F20 | No rendering after terminal allocation failure | JVM | `FramebufferControllerTest.cp7F20_*`, `VncSessionFramebufferTest.cp7F20_*` |

C-level dimension, format, overflow and bounds coverage: `native/tests/vnc_framebuffer_tests.c`
(valid 720p/1080p/1440p/4K, zero/negative, over-width/height, pixel budget, format, allocation
failure injection, rect bounds, rect offsets).

## Frame synchronization (CP7-R01..R10)

| ID | Scenario | Coverage | Test |
|---|---|---|---|
| R01 | Dirty rect within bounds | JVM + C | `FramebufferLimitsTest.cp7R01_R03_rectValidationBoundsAndOverflow`, C `test_rect_bounds` |
| R02 | Rect at final valid pixel | JVM + C | same + C `test_rect_offset` |
| R03 | Invalid rect rejected | JVM + C | same + `VncSessionFramebufferTest.cp7R03_outOfBoundsFramesAreDroppedBeforeLock` |
| R04 | Stride-aware copy | C/JNI | `vnc_jni.c renderRect` stride/dimension guards (device instrumentation pending) |
| R05 | Resize during pending frame | JVM | `FramebufferControllerTest.cp7R05_resizeDuringPendingFrameInvalidatesGeneration` |
| R06 | Stale frame after resize | JVM | `FramebufferControllerTest.cp7R06_staleCopyCannotPublishAgainstReplacementDimensions` |
| R07 | Session replacement during pending update | JVM | `FramebufferControllerTest.cp7R07_sessionReplacementDoesNotTouchNewSessionFrame` |
| R08 | Frame coalescing remains correct | JVM | `SessionEventsTest` (existing) |
| R09 | Rendering during disconnect | JVM | `SessionOrchestrationTest.cp7T02/cp7T16`, `FramebufferControllerTest.cp7T16` |
| R10 | Thumbnail capture ownership | JVM | `FramebufferControllerTest.cp7R10_thumbnailSnapshotRunsUnderLockAndPatternIsConsistent`, `SessionArchiverTest.cp6S12` |

## Session teardown (CP7-T01..T20)

| ID | Scenario | Coverage | Test |
|---|---|---|---|
| T01 | Normal disconnect | JVM | existing orchestration disconnect tests, `cp7T02` |
| T02 | Repeated disconnect | JVM | `SessionOrchestrationTest.cp7T02_repeatedDisconnectClosesSessionOnceAndReachesClosedOnce` |
| T03 | Disconnect before first frame | JVM | `SessionOrchestrationTest.cp7T03_disconnectBeforeFirstFrameAndWhileConnecting` |
| T04 | Disconnect during connection | JVM | same |
| T05 | Disconnect during authentication | JVM | existing prompt/auth cancellation tests + `releaseSession` prompt clearing |
| T06 | Server-initiated disconnect | JVM | existing orchestration disconnect event tests |
| T07 | Connection timeout | JVM | existing timeout tests |
| T08 | Native close before persistence | JVM | `SessionArchiverTest.cp6S12_archiveCapturesThumbnailThenClosesNativeBeforePersistingUsage` |
| T09 | Slow thumbnail generation / encoding | JVM | `SessionArchiverTest.cp7T09_deferredThumbnailEncodingRunsAfterSocketAndTunnelClosure`, `cp7T09_deferredEncodingFailureAfterCloseStillRecordsNull`, `cp7T11` |
| T10 | Slow database operation | JVM | `SessionArchiverTest.cp7T10_slowDatabaseOperationRunsAfterSocketClosure` |
| T11 | Thumbnail failure | JVM | `SessionArchiverTest.cp7T11_thumbnailFailureStillClosesSocketAndPersistsNullThumbnail` |
| T12 | Database failure | JVM | `SessionArchiverTest.cp7T12_databaseFailureDoesNotPreventClosureOrTunnelClose` |
| T13 | Background lifecycle timeout | JVM | `LifecycleGuardTest` (existing) |
| T14 | ViewModel destruction | JVM | `SessionOrchestrationTest.cp7T14_viewModelDestructionClosesActiveSessionExactlyOnce` |
| T15 | Replacement session isolation | JVM | `SessionOrchestrationTest.cp7T15_replacementSessionIsIsolatedFromPreviousTeardown` |
| T16 | Concurrent disconnect requests | JVM | `SessionOrchestrationTest.cp7T16_concurrentDisconnectRequestsCloseExactlyOnce`, `FramebufferControllerTest.cp7T16` |
| T17 | Native shutdown completion | JVM/host | `SessionArchiverTest.cp6S12` ordering; device join timing pending |
| T18 | Pending prompt release | JVM | existing prompt release tests; `releaseSession` clears broker/coordinator |
| T19 | Exactly-once cleanup | JVM | `cp7T02`, `cp7T14`, `cp7T16` (closeCount == 1) |
| T20 | Dispatcher verification | JVM | `SessionArchiver` runs on injected IO scope; Main never calls thumbnail/close synchronously |

## Android instrumentation (compiled, execution pending)

Existing suites: `RoomMigrationInstrumentedTest`, `ScreenPrivacyInstrumentedTest`,
`ConnectionFlowUiTest`, `GestureInstrumentedTest`, clipboard tests, `PerfInstrumentedTest`.
Device acceptance procedure for CP-7 is in `DV05_CP7_DEVICE_ACCEPTANCE.md`.
