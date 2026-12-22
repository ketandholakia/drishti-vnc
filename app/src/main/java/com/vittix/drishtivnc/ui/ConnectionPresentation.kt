package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile

/** CP-17 connection card layout variants, chosen from the card's own container width. */
internal enum class ConnectionCardLayout { STACKED, COMPACT, WIDE }

internal data class CardThumbnailSize(val widthDp: Int, val heightDp: Int)

internal enum class SecurityIndicatorKind { TLS_REQUIRED, TLS_PREFERRED, UNENCRYPTED_ALLOWED }

internal enum class SecurityIndicatorTone { OK, WARN }

internal data class SecurityIndicator(val kind: SecurityIndicatorKind, val tone: SecurityIndicatorTone)

/**
 * Display form of host:port. [plain] is the canonical value (what semantics and
 * copy actions see); [segments] are indivisible wrap units; [display] joins
 * them with zero-width spaces so Compose breaks only at meaningful boundaries.
 */
internal data class AddressPresentation(
    val plain: String,
    val segments: List<String>,
    val display: String,
)

/**
 * Pure presentation logic for the connection dashboard, mirroring the
 * browser-validated V2.1-R2 container rules (stacked < 300 dp, compact thumb
 * 300-380 dp, full thumb at 381 dp and above) and extended for large font
 * scales and long addresses.
 */
internal object ConnectionPresentation {
    const val STACKED_BELOW_DP = 300f
    const val COMPACT_BELOW_DP = 381f

    /** Conservative advance width of bodyMedium monospace at font scale 1.0. */
    const val MONOSPACE_CHAR_WIDTH_DP = 8.4f

    /** Metadata column width needed for a comfortably readable title/metadata stack. */
    const val MIN_METADATA_WIDTH_DP = 140f

    /** Material 3 standard FAB size plus its bottom margin and a small safety gap. */
    const val FAB_SIZE_DP = 56f
    const val FAB_BOTTOM_MARGIN_DP = 24f
    const val FAB_SAFETY_GAP_DP = 8f
    const val FAB_CLEARANCE_DP = FAB_SIZE_DP + FAB_BOTTOM_MARGIN_DP + FAB_SAFETY_GAP_DP

    private const val CARD_PADDING_DP = 12f
    private const val CARD_GAP_DP = 12f
    private const val ACTION_TARGET_DP = 48f

    const val ZERO_WIDTH_SPACE = "\u200B"

    /**
     * Chooses the card layout from the card's own width plus the text that has
     * to live in the horizontal metadata column. A horizontal layout is kept
     * only when the metadata column can hold a readable address at the current
     * font scale; otherwise the card stacks so the address gets full width.
     */
    fun cardLayout(
        containerWidthDp: Float,
        fontScale: Float = 1f,
        addressLength: Int = 0,
    ): ConnectionCardLayout {
        val widthLayout = when {
            containerWidthDp < STACKED_BELOW_DP -> ConnectionCardLayout.STACKED
            containerWidthDp < COMPACT_BELOW_DP -> ConnectionCardLayout.COMPACT
            else -> ConnectionCardLayout.WIDE
        }
        if (widthLayout == ConnectionCardLayout.STACKED) return ConnectionCardLayout.STACKED
        if (addressLength <= 0 && fontScale == 1f) return widthLayout
        val metadataWidthDp = horizontalMetadataWidthDp(containerWidthDp, widthLayout)
        val addressWidthDp = addressLength.coerceAtLeast(0) * MONOSPACE_CHAR_WIDTH_DP * fontScale
        val requiredWidthDp = maxOf(addressWidthDp, MIN_METADATA_WIDTH_DP * fontScale)
        return if (metadataWidthDp >= requiredWidthDp) widthLayout else ConnectionCardLayout.STACKED
    }

    /** Width left for the metadata column in a horizontal (compact/wide) card row. */
    fun horizontalMetadataWidthDp(containerWidthDp: Float, layout: ConnectionCardLayout): Float {
        if (layout == ConnectionCardLayout.STACKED) return containerWidthDp - 2 * CARD_PADDING_DP
        val thumbWidth = thumbnailSize(layout).widthDp
        val fixed = 2 * CARD_PADDING_DP + thumbWidth + 2 * ACTION_TARGET_DP + 3 * CARD_GAP_DP
        return (containerWidthDp - fixed).coerceAtLeast(0f)
    }

    fun thumbnailSize(layout: ConnectionCardLayout): CardThumbnailSize = when (layout) {
        ConnectionCardLayout.STACKED -> CardThumbnailSize(56, 56)
        ConnectionCardLayout.COMPACT -> CardThumbnailSize(60, 56)
        ConnectionCardLayout.WIDE -> CardThumbnailSize(84, 54)
    }

    /** Formats host:port, bracketing bare IPv6 literals so the port stays unambiguous. */
    fun formatHostPort(host: String, port: Int): String {
        val trimmed = host.trim()
        val displayHost = if (trimmed.contains(':') && !trimmed.startsWith('[')) "[$trimmed]" else trimmed
        return "$displayHost:$port"
    }

    fun addressLine(profile: ConnectionProfile): String = formatHostPort(profile.host, profile.port)

    /**
     * Splits host:port into wrap units without changing the canonical address:
     * IPv4 octets never split; the port always stays together; IPv6 keeps its
     * brackets and breaks only after colon boundaries; hostnames break after
     * dots and hyphens.
     */
    fun addressPresentation(host: String, port: Int): AddressPresentation {
        val trimmed = host.trim()
        val unbracketed = if (trimmed.startsWith('[') && trimmed.endsWith(']')) {
            trimmed.substring(1, trimmed.length - 1)
        } else {
            trimmed
        }
        val hostSegments = when {
            unbracketed.isEmpty() -> listOf("")
            unbracketed.contains(':') -> ipv6Segments(unbracketed)
            isIpv4(unbracketed) -> listOf(unbracketed)
            else -> hostnameSegments(unbracketed)
        }
        val segments = hostSegments + ":$port"
        return AddressPresentation(
            plain = formatHostPort(host, port),
            segments = segments,
            display = segments.joinToString(ZERO_WIDTH_SPACE),
        )
    }

    fun addressDisplay(profile: ConnectionProfile): String =
        addressPresentation(profile.host, profile.port).display

    private fun isIpv4(host: String): Boolean {
        val parts = host.split('.')
        return parts.size == 4 && parts.all { part -> part.isNotEmpty() && part.all(Char::isDigit) }
    }

    private fun ipv6Segments(address: String): List<String> {
        val groups = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        while (index < address.length) {
            val char = address[index]
            current.append(char)
            if (char == ':') {
                while (index + 1 < address.length && address[index + 1] == ':') {
                    index++
                    current.append(':')
                }
                groups.add(current.toString())
                current.clear()
            }
            index++
        }
        if (current.isNotEmpty()) groups.add(current.toString())
        if (groups.isEmpty()) groups.add("")
        groups[0] = "[${groups[0]}"
        groups[groups.lastIndex] = "${groups.last()}]"
        return groups
    }

    private fun hostnameSegments(host: String): List<String> {
        val segments = mutableListOf<String>()
        val current = StringBuilder()
        for (char in host) {
            current.append(char)
            if (char == '.' || char == '-') {
                segments.add(current.toString())
                current.clear()
            }
        }
        if (current.isNotEmpty()) segments.add(current.toString())
        if (segments.isEmpty()) segments.add(host)
        return segments
    }

    /** Real stored metadata only: username when set, then the quality preset label. */
    fun secondaryLine(profile: ConnectionProfile): String {
        val parts = buildList {
            profile.username.trim().takeIf { it.isNotEmpty() }?.let(::add)
            add(profile.qualityPreset.label)
        }
        return parts.joinToString(" \u00B7 ")
    }

    fun securityIndicator(profile: ConnectionProfile): SecurityIndicator = when (profile.securityPolicy) {
        SecurityPolicy.ENCRYPTED_ONLY ->
            SecurityIndicator(SecurityIndicatorKind.TLS_REQUIRED, SecurityIndicatorTone.OK)
        SecurityPolicy.PREFER_ENCRYPTED ->
            SecurityIndicator(SecurityIndicatorKind.TLS_PREFERRED, SecurityIndicatorTone.OK)
        SecurityPolicy.ALLOW_UNENCRYPTED ->
            SecurityIndicator(SecurityIndicatorKind.UNENCRYPTED_ALLOWED, SecurityIndicatorTone.WARN)
    }

    fun hasSshTunnel(profile: ConnectionProfile): Boolean = profile.sshEnabled
}
