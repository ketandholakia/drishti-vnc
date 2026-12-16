package com.vittix.drishtivnc.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateMachineTest {

    private val machine = SessionStateMachine()

    @Test
    fun startsClosed() {
        assertEquals(SessionState.Closed(), machine.state.value)
    }

    @Test
    fun connectMovesToConnecting() {
        machine.connect()
        assertEquals(SessionState.Connecting, machine.state.value)
    }

    @Test
    fun passwordRequestMovesToAuthenticating() {
        machine.connect()
        machine.authenticationRequired()
        assertEquals(SessionState.Authenticating, machine.state.value)
    }

    @Test
    fun firstFrameAfterPasswordMovesToRunning() {
        machine.connect()
        machine.authenticationRequired()
        machine.firstFrame()
        assertEquals(SessionState.Running, machine.state.value)
    }

    @Test
    fun firstFrameWithoutPasswordMovesToRunning() {
        machine.connect()
        machine.firstFrame()
        assertEquals(SessionState.Running, machine.state.value)
    }

    @Test
    fun firstFrameIsIgnoredWhileClosed() {
        machine.firstFrame()
        assertEquals(SessionState.Closed(), machine.state.value)
    }

    @Test
    fun passwordRequestIsIgnoredOutsideConnecting() {
        machine.authenticationRequired()
        assertEquals(SessionState.Closed(), machine.state.value)

        machine.connect()
        machine.firstFrame()
        machine.authenticationRequired()
        assertEquals(SessionState.Running, machine.state.value)
    }

    @Test
    fun failureClosesWithMessage() {
        machine.connect()
        machine.fail("authentication failed")
        assertEquals(SessionState.Closed("authentication failed"), machine.state.value)
    }

    @Test
    fun disconnectClosesWithoutError() {
        machine.connect()
        machine.firstFrame()
        machine.disconnected()
        assertEquals(SessionState.Closed(), machine.state.value)
    }

    @Test
    fun disconnectDoesNotEraseAnError() {
        machine.connect()
        machine.fail("connection refused")
        machine.disconnected()
        assertEquals(SessionState.Closed("connection refused"), machine.state.value)
    }

    @Test
    fun lateFailureDoesNotOverwriteClosedState() {
        machine.connect()
        machine.disconnected()
        machine.fail("late error")
        assertEquals(SessionState.Closed(), machine.state.value)
    }

    @Test
    fun invalidInputReplacesAClosedState() {
        machine.invalidInput("Enter a host")
        assertEquals(SessionState.Closed("Enter a host"), machine.state.value)
    }

    @Test
    fun connectIsIgnoredWhileRunning() {
        machine.connect()
        machine.firstFrame()
        machine.connect()
        assertEquals(SessionState.Running, machine.state.value)
    }

    @Test
    fun reconnectAfterCloseStartsAgain() {
        machine.connect()
        machine.fail("first attempt failed")
        machine.connect()
        assertEquals(SessionState.Connecting, machine.state.value)

        machine.firstFrame()
        machine.disconnected()
        machine.connect()
        assertEquals(SessionState.Connecting, machine.state.value)
    }

    @Test
    fun concurrentFirstFrameCallsStillEndInRunning() {
        machine.connect()
        val threads = (1..16).map {
            Thread { machine.firstFrame() }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        assertTrue(machine.state.value is SessionState.Running)
    }
}
