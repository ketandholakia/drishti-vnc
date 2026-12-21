package com.vittix.drishtivnc.session

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LifecycleGuardTest {

    @Test
    fun cp6S06_noSessionSchedulesNothingAndMarksBackground() = runTest {
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { false }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        assertTrue(guard.inBackground)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, fired)
    }

    @Test
    fun cp6S07_gracePeriodFiresOnceExactlyAtDeadline() = runTest {
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { true }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(999)
        runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, fired)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, fired)
    }

    @Test
    fun cp6S08_foregroundBeforeDeadlineCancelsPendingDisconnect() = runTest {
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { true }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(500)
        runCurrent()
        guard.onForegrounded()
        assertFalse(guard.inBackground)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, fired)
    }

    @Test
    fun cp6S09_repeatedBackgroundRestartsRatherThanStacksTimer() = runTest {
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { true }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(600)
        runCurrent()
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(600)
        runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(400)
        runCurrent()
        assertEquals(1, fired)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1, fired)
    }

    @Test
    fun cp6S10_cancelStopsPendingDisconnectAndIsRepeatable() = runTest {
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { true }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(100)
        runCurrent()
        guard.cancel()
        guard.cancel()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, fired)
    }

    @Test
    fun cp6S11_closedSessionDuringGraceSuppressesDisconnect() = runTest {
        var active = true
        var fired = 0
        val guard = LifecycleGuard(isSessionActive = { active }, onGraceElapsed = { fired++ })
        guard.onBackgrounded(this, 1_000)
        advanceTimeBy(500)
        runCurrent()
        active = false
        advanceTimeBy(500)
        runCurrent()
        assertEquals(0, fired)
    }
}
