package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionPresentationTest {

    private fun profile(
        name: String = "Office Workstation",
        host: String = "192.168.1.20",
        port: Int = 5900,
        username: String = "operator",
        security: SecurityPolicy = SecurityPolicy.PREFER_ENCRYPTED,
        sshEnabled: Boolean = false,
    ) = ConnectionProfile(
        id = 1L,
        name = name,
        host = host,
        port = port,
        username = username,
        security = security.key,
        sshEnabled = sshEnabled,
    )


    @Test
    fun cp17B01_cardLayoutMatchesApprovedContainerBreakpoints() {
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(0f))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(299f))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(299.9f))
        assertEquals(ConnectionCardLayout.COMPACT, ConnectionPresentation.cardLayout(300f))
        assertEquals(ConnectionCardLayout.COMPACT, ConnectionPresentation.cardLayout(320f))
        assertEquals(ConnectionCardLayout.COMPACT, ConnectionPresentation.cardLayout(380f))
        assertEquals(ConnectionCardLayout.COMPACT, ConnectionPresentation.cardLayout(380.9f))
        assertEquals(ConnectionCardLayout.WIDE, ConnectionPresentation.cardLayout(381f))
        assertEquals(ConnectionCardLayout.WIDE, ConnectionPresentation.cardLayout(720f))
        assertEquals(ConnectionCardLayout.WIDE, ConnectionPresentation.cardLayout(1280f))
    }

    @Test
    fun cp17B02_requiredViewportWidthsResolveCardVariant() {
        // Card width = min(viewport, readable cap) - 2 * dashboard gutter.
        fun cardWidth(viewport: Float): Float =
            minOf(viewport, AdaptiveLayout.dashboardContentMaxWidthDp(viewport)) -
                2 * AdaptiveLayout.dashboardGutterDp(viewport)

        assertEquals(288f, cardWidth(320f), 0f)
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(cardWidth(320f)))
        listOf(360f, 375f, 390f, 411f).forEach { viewport ->
            val layout = ConnectionPresentation.cardLayout(cardWidth(viewport))
            assertEquals("at $viewport dp (card ${cardWidth(viewport)})", ConnectionCardLayout.COMPACT, layout)
        }
        listOf(600f, 840f, 1280f).forEach { viewport ->
            val layout = ConnectionPresentation.cardLayout(cardWidth(viewport))
            assertEquals("at $viewport dp (card ${cardWidth(viewport)})", ConnectionCardLayout.WIDE, layout)
        }
    }

    @Test
    fun cp17B03_thumbnailSizesMatchApprovedSpec() {
        assertEquals(CardThumbnailSize(56, 56), ConnectionPresentation.thumbnailSize(ConnectionCardLayout.STACKED))
        assertEquals(CardThumbnailSize(60, 56), ConnectionPresentation.thumbnailSize(ConnectionCardLayout.COMPACT))
        assertEquals(CardThumbnailSize(84, 54), ConnectionPresentation.thumbnailSize(ConnectionCardLayout.WIDE))
        ConnectionCardLayout.entries.forEach { layout ->
            val size = ConnectionPresentation.thumbnailSize(layout)
            assertTrue("thumbnail at least 48 dp thick", size.widthDp >= 48 && size.heightDp >= 48)
            assertTrue("compact thumbnail within 56-64 dp", size.widthDp >= 56 && size.widthDp <= 64 || layout == ConnectionCardLayout.WIDE)
        }
    }

    @Test
    fun cp17B04_formatHostPortBracketsIpv6AndPreservesLongHostnames() {
        assertEquals("192.168.1.20:5900", ConnectionPresentation.formatHostPort("192.168.1.20", 5900))
        assertEquals("workstation.department.example.net:5901",
            ConnectionPresentation.formatHostPort("workstation.department.example.net", 5901))
        assertEquals("[fe80::1]:5900", ConnectionPresentation.formatHostPort("fe80::1", 5900))
        assertEquals("[2001:db8::10]:5901", ConnectionPresentation.formatHostPort("2001:db8::10", 5901))
        assertEquals("[::1]:5900", ConnectionPresentation.formatHostPort("[::1]", 5900))
        assertEquals("host.example:5900", ConnectionPresentation.formatHostPort("  host.example  ", 5900))
    }

    @Test
    fun cp17B05_addressLineNeverShortensSyntheticFixtures() {
        val longHost = "workstation.department.example.net"
        assertEquals("$longHost:5901", ConnectionPresentation.addressLine(profile(host = longHost, port = 5901)))
        assertEquals("Office Workstation", profile().name)
    }

    @Test
    fun cp17B06_secondaryLineUsesOnlyStoredMetadata() {
        val withUser = profile(username = "alice").copy(quality = "best")
        assertEquals("alice \u00B7 Best", ConnectionPresentation.secondaryLine(withUser))
        val noUser = profile(username = "   ").copy(quality = "fast")
        assertEquals("Fast", ConnectionPresentation.secondaryLine(noUser))
        val line = ConnectionPresentation.secondaryLine(profile())
        assertFalse("must not fabricate recent activity", line.contains("ago", ignoreCase = true))
        assertFalse("must not fabricate connection status", line.contains("connected", ignoreCase = true))
    }

    @Test
    fun cp17B07_securityIndicatorReflectsStoredPolicyOnly() {
        val required = ConnectionPresentation.securityIndicator(profile(security = SecurityPolicy.ENCRYPTED_ONLY))
        assertEquals(SecurityIndicatorKind.TLS_REQUIRED, required.kind)
        assertEquals(SecurityIndicatorTone.OK, required.tone)

        val preferred = ConnectionPresentation.securityIndicator(profile(security = SecurityPolicy.PREFER_ENCRYPTED))
        assertEquals(SecurityIndicatorKind.TLS_PREFERRED, preferred.kind)
        assertEquals(SecurityIndicatorTone.OK, preferred.tone)

        val allowed = ConnectionPresentation.securityIndicator(profile(security = SecurityPolicy.ALLOW_UNENCRYPTED))
        assertEquals(SecurityIndicatorKind.UNENCRYPTED_ALLOWED, allowed.kind)
        assertEquals(SecurityIndicatorTone.WARN, allowed.tone)
    }

    @Test
    fun cp17B08_sshBadgeComesFromStoredSshFlag() {
        assertFalse(ConnectionPresentation.hasSshTunnel(profile()))
        assertTrue(ConnectionPresentation.hasSshTunnel(profile(sshEnabled = true)))
    }
}
