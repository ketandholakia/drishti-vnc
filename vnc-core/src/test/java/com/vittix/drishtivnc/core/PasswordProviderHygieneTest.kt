package com.vittix.drishtivnc.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** DV-03 CP-3: the native password callback zeroes the provider-owned buffer (DV-RISK-016). */
class PasswordProviderHygieneTest {

    private fun session(provider: () -> CharArray?): VncSession =
        VncSession(
            config = VncConfig(host = "127.0.0.1", port = 5900),
            passwordProvider = provider,
        )

    @Test
    fun cp3V01_providerBufferZeroedAfterConsumption() {
        val provided = "synthetic-vnc-password".toCharArray()
        val session = session { provided }
        assertEquals("synthetic-vnc-password", session.onPasswordRequested())
        assertTrue(provided.all { it == '\u0000' })
    }

    @Test
    fun cp3V02_eachRequestZeroesItsOwnBuffer() {
        val first = "synthetic-first".toCharArray()
        val second = "synthetic-second".toCharArray()
        var call = 0
        val session = session { if (call++ == 0) first else second }
        assertEquals("synthetic-first", session.onPasswordRequested())
        assertTrue(first.all { it == '\u0000' })
        assertEquals("synthetic-second", session.onPasswordRequested())
        assertTrue(second.all { it == '\u0000' })
    }

    @Test
    fun cp3V03_nullProviderReturnsNull() {
        val session = session { null }
        assertNull(session.onPasswordRequested())
    }

    @Test
    fun cp3V04_authenticationHookFailureReturnsNull() {
        var providerCalled = false
        val session = VncSession(
            config = VncConfig(host = "127.0.0.1", port = 5900),
            passwordProvider = { providerCalled = true; "unused".toCharArray() },
            onAuthenticationRequired = { throw IllegalStateException("hook failed") },
        )
        assertNull(session.onPasswordRequested())
        assertEquals(false, providerCalled)
    }

    @Test
    fun cp3V05_providerFailureReturnsNullWithoutLeaking() {
        val session = session { throw IllegalStateException("no password") }
        assertNull(session.onPasswordRequested())
    }
}
