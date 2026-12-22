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
 * Pure presentation logic for the connection dashboard, mirroring the
 * browser-validated V2.1-R2 container rules (stacked < 300 dp, compact thumb
 * 300-380 dp, full thumb at 381 dp and above).
 */
internal object ConnectionPresentation {
    const val STACKED_BELOW_DP = 300f
    const val COMPACT_BELOW_DP = 381f

    fun cardLayout(containerWidthDp: Float): ConnectionCardLayout = when {
        containerWidthDp < STACKED_BELOW_DP -> ConnectionCardLayout.STACKED
        containerWidthDp < COMPACT_BELOW_DP -> ConnectionCardLayout.COMPACT
        else -> ConnectionCardLayout.WIDE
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
