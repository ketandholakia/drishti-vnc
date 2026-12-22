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

    private fun cardWidthFor(viewport: Float): Float =
        minOf(viewport, AdaptiveLayout.dashboardContentMaxWidthDp(viewport)) -
            2 * AdaptiveLayout.dashboardGutterDp(viewport)

    @Test
    fun cp17ABR1_largeFontOrLongAddressFallsBackToStacked() {
        val typ = "192.168.40.12:5900".length
        // 411 dp phone at 1.0x keeps the approved compact row, but not at 1.3x.
        val phone = cardWidthFor(411f)
        assertEquals(ConnectionCardLayout.COMPACT, ConnectionPresentation.cardLayout(phone, 1f, typ))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(phone, 1.3f, typ))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(phone, 1.5f, typ))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(phone, 2.0f, typ))

        // Every phone width stacks at 1.5x and above for a typical address.
        listOf(320f, 360f, 390f, 411f).forEach { viewport ->
            val width = cardWidthFor(viewport)
            listOf(1.3f, 1.5f, 2.0f).forEach { scale ->
                assertEquals(
                    "viewport $viewport at ${scale}x",
                    ConnectionCardLayout.STACKED,
                    ConnectionPresentation.cardLayout(width, scale, typ),
                )
            }
        }

        // Tablet stays horizontal at 1.0x/1.3x, stacks once text can no longer fit.
        val tablet = cardWidthFor(840f)
        assertEquals(ConnectionCardLayout.WIDE, ConnectionPresentation.cardLayout(tablet, 1f, typ))
        assertEquals(ConnectionCardLayout.WIDE, ConnectionPresentation.cardLayout(tablet, 1.3f, typ))

        // Long hostname exceeds even the 600 dp wide column at 2.0x.
        val longHost = "archive-lisbon-01.internal.example.com:5900".length
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(cardWidthFor(600f), 2f, longHost))
        assertEquals(ConnectionCardLayout.STACKED, ConnectionPresentation.cardLayout(tablet, 2f, longHost))
    }

    @Test
    fun cp17ABR1_metadataWidthReservesAllActionTargets() {
        // Compact: 24 padding + 60 thumb + 96 actions + 36 gaps = 216 dp fixed.
        assertEquals(112f, ConnectionPresentation.horizontalMetadataWidthDp(328f, ConnectionCardLayout.COMPACT), 0f)
        // Wide: 24 padding + 84 thumb + 96 actions + 36 gaps = 240 dp fixed.
        assertEquals(180f, ConnectionPresentation.horizontalMetadataWidthDp(420f, ConnectionCardLayout.WIDE), 0f)
        assertEquals(0f, ConnectionPresentation.horizontalMetadataWidthDp(100f, ConnectionCardLayout.COMPACT), 0f)
    }

    @Test
    fun cp17ABR1_ipv4AddressKeepsOctetsAndPortTogether() {
        val presentation = ConnectionPresentation.addressPresentation("10.20.30.55", 5900)
        assertEquals("10.20.30.55:5900", presentation.plain)
        assertEquals(listOf("10.20.30.55", ":5900"), presentation.segments)
        assertEquals("10.20.30.55\u200B:5900", presentation.display)
        assertEquals(presentation.plain, presentation.display.replace("\u200B", ""))
        assertFalse(presentation.segments.dropLast(1).any { it.contains(':') })
        assertTrue(presentation.segments.last().all { it == ':' || it.isDigit() })
        assertTrue(presentation.segments.last().endsWith("5900"))
    }

    @Test
    fun cp17ABR1_ipv6AddressPreservesBracketsAndBreaksAtColons() {
        val presentation = ConnectionPresentation.addressPresentation("2001:db8:4a2f::17", 5900)
        assertEquals("[2001:db8:4a2f::17]:5900", presentation.plain)
        assertEquals(listOf("[2001:", "db8:", "4a2f::", "17]", ":5900"), presentation.segments)
        assertEquals(presentation.plain, presentation.display.replace("\u200B", ""))
        assertTrue(presentation.segments.first().startsWith("["))
        assertTrue(presentation.segments[presentation.segments.lastIndex - 1].endsWith("]"))
        assertEquals(":5900", presentation.segments.last())

        val compressed = ConnectionPresentation.addressPresentation("::1", 5900)
        assertEquals("[::1]:5900", compressed.plain)
        assertEquals(compressed.plain, compressed.display.replace("\u200B", ""))
        assertTrue(compressed.segments.first().startsWith("["))
        assertTrue(compressed.segments[compressed.segments.lastIndex - 1].endsWith("]"))
    }

    @Test
    fun cp17ABR1_hostnameBreaksAtSeparatorsNotInsideLabels() {
        val host = "archive-lisbon-01.internal.example.com"
        val presentation = ConnectionPresentation.addressPresentation(host, 5900)
        assertEquals("$host:5900", presentation.plain)
        assertEquals(
            listOf("archive-", "lisbon-", "01.", "internal.", "example.", "com", ":5900"),
            presentation.segments,
        )
        assertEquals(presentation.plain, presentation.display.replace("\u200B", ""))
        presentation.segments.dropLast(1).forEach { segment ->
            assertFalse("no zero-width space inside a segment", segment.contains('\u200B'))
        }
    }

    @Test
    fun cp17ABR1_addressDisplayMatchesExistingFormattingForAllProfiles() {
        val fixtures = listOf(
            profile(host = "10.20.30.55", port = 5900),
            profile(host = "192.168.40.12", port = 5900),
            profile(host = "2001:db8:4a2f::17", port = 5900),
            profile(host = "[2001:db8:4a2f::17]", port = 5900),
            profile(host = "archive-lisbon-01.internal.example.com", port = 5900),
        )
        fixtures.forEach { fixture ->
            val expected = ConnectionPresentation.formatHostPort(fixture.host, fixture.port)
            val display = ConnectionPresentation.addressDisplay(fixture)
            assertEquals(expected, display.replace("\u200B", ""))
            assertEquals(expected, ConnectionPresentation.addressLine(fixture))
        }
    }

    @Test
    fun cp17ABR1_fabClearanceIncludesSizeMarginAndGap() {
        assertEquals(56f, ConnectionPresentation.FAB_SIZE_DP, 0f)
        assertEquals(24f, ConnectionPresentation.FAB_BOTTOM_MARGIN_DP, 0f)
        assertEquals(
            ConnectionPresentation.FAB_SIZE_DP + ConnectionPresentation.FAB_BOTTOM_MARGIN_DP +
                ConnectionPresentation.FAB_SAFETY_GAP_DP,
            ConnectionPresentation.FAB_CLEARANCE_DP,
            0f,
        )
        assertTrue(ConnectionPresentation.FAB_CLEARANCE_DP >= 80f)
    }
}
