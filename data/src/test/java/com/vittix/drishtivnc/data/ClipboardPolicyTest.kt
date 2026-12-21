package com.vittix.drishtivnc.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipboardPolicyTest {

    @Test
    fun cp4C01_policyKeysRoundTripAndDefaultOff() {
        assertEquals(ClipboardPolicy.DISABLED, ClipboardPolicy.fromKey(null))
        assertEquals(ClipboardPolicy.DISABLED, ClipboardPolicy.fromKey("unknown"))
        ClipboardPolicy.entries.forEach { policy ->
            assertEquals(policy, ClipboardPolicy.fromKey(policy.key))
        }
    }

    @Test
    fun cp4C02_legacyFlagMapsToTwoWayOnlyWhenEnabled() {
        assertEquals(ClipboardPolicy.DISABLED, ClipboardPolicy.fromLegacy(false))
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, ClipboardPolicy.fromLegacy(true))
    }

    @Test
    fun cp4C03_profilePrefersStoredPolicyAndFallsBackToLegacyFlag() {
        val legacy = ConnectionProfile(name = "hp", host = "h", clipboardEnabled = true)
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, legacy.clipboardMode)

        val off = ConnectionProfile(name = "hp", host = "h")
        assertEquals(ClipboardPolicy.DISABLED, off.clipboardMode)

        val download = ConnectionProfile(
            name = "hp",
            host = "h",
            clipboardEnabled = true,
            clipboardPolicy = ClipboardPolicy.DOWNLOAD_ONLY.key,
        )
        assertEquals(ClipboardPolicy.DOWNLOAD_ONLY, download.clipboardMode)

        val disabled = ConnectionProfile(
            name = "hp",
            host = "h",
            clipboardEnabled = false,
            clipboardPolicy = ClipboardPolicy.UPLOAD_ONLY.key,
        )
        assertEquals(ClipboardPolicy.UPLOAD_ONLY, disabled.clipboardMode)
    }
}
