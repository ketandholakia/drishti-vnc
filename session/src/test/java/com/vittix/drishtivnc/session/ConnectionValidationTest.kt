package com.vittix.drishtivnc.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionValidationTest {
    @Test
    fun acceptsOrdinaryHostAndPort() {
        assertTrue(isValidEndpoint("192.168.1.10", 5900))
        assertTrue(isValidEndpoint("vnc.example.com", 5901))
    }

    @Test
    fun acceptsBoundaryPorts() {
        assertTrue(isValidEndpoint("host", 1))
        assertTrue(isValidEndpoint("host", 65535))
    }

    @Test
    fun rejectsOutOfRangePorts() {
        assertFalse(isValidEndpoint("host", 0))
        assertFalse(isValidEndpoint("host", -1))
        assertFalse(isValidEndpoint("host", 65536))
    }

    @Test
    fun rejectsBlankHost() {
        assertFalse(isValidEndpoint("", 5900))
        assertFalse(isValidEndpoint("   ", 5900))
    }

    @Test
    fun invalidEndpointMessageIsStable() {
        assertEquals("Enter a host and a port between 1 and 65535", INVALID_ENDPOINT_MESSAGE)
    }
}
