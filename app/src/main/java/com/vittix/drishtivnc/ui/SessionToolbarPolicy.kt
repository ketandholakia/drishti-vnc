package com.vittix.drishtivnc.ui

/** Controls the session toolbar can show directly. [MORE] opens the overflow menu. */
internal enum class SessionToolbarItem {
    KEYBOARD,
    EXTRA_KEYS,
    SCROLL,
    ZOOM,
    FULLSCREEN,
    MORE,
    DISCONNECT,
}

internal enum class SessionToolbarVariant {
    /** Every control is direct. */
    WIDE,

    /** The six-control toolbar of the V2.1-R2 design; scroll is in the menu. */
    FULL,

    /** The five-control toolbar; scroll and fullscreen are in the menu. */
    COMPACT,

    /** The compact controls on more than one row. */
    WRAPPED,
}

/**
 * CP-17D container-aware toolbar sizing. Widths are derived from the toolbar's
 * own geometry in dp and compared with the width its container really offers,
 * never with the screen width. Controls move to the menu; they never shrink.
 */
internal object SessionToolbarPolicy {
    const val CONTROL_DP = 48
    const val GAP_DP = 2
    const val PADDING_DP = 4
    const val BORDER_DP = 1
    const val DIVIDER_DP = 1
    const val DIVIDER_MARGIN_DP = 2

    private val wide = listOf(
        SessionToolbarItem.KEYBOARD,
        SessionToolbarItem.EXTRA_KEYS,
        SessionToolbarItem.SCROLL,
        SessionToolbarItem.ZOOM,
        SessionToolbarItem.FULLSCREEN,
        SessionToolbarItem.MORE,
        SessionToolbarItem.DISCONNECT,
    )
    private val full = wide - SessionToolbarItem.SCROLL
    private val compact = full - SessionToolbarItem.FULLSCREEN

    data class Layout(
        val variant: SessionToolbarVariant,
        val direct: List<SessionToolbarItem>,
        /** Controls that lost their direct button and must be offered in the menu. */
        val overflow: List<SessionToolbarItem>,
        val divider: Boolean,
    )

    /**
     * Width the toolbar needs. [toPx] converts one dp length to whole pixels
     * exactly as the layout does; the default keeps the result in dp.
     */
    fun intrinsicWidth(controls: Int, divider: Boolean, toPx: (Int) -> Int = { it }): Int {
        val items = controls + if (divider) 1 else 0
        val dividerWidth = if (divider) toPx(DIVIDER_DP) + 2 * toPx(DIVIDER_MARGIN_DP) else 0
        return controls * toPx(CONTROL_DP) + (items - 1) * toPx(GAP_DP) + dividerWidth +
            2 * toPx(PADDING_DP + BORDER_DP)
    }

    /** [availableWidth] is in the unit [toPx] returns. */
    fun layoutFor(availableWidth: Int, toPx: (Int) -> Int = { it }): Layout = when {
        availableWidth >= intrinsicWidth(wide.size, divider = true, toPx) ->
            layout(SessionToolbarVariant.WIDE, wide, divider = true)
        availableWidth >= intrinsicWidth(full.size, divider = true, toPx) ->
            layout(SessionToolbarVariant.FULL, full, divider = true)
        availableWidth >= intrinsicWidth(compact.size, divider = false, toPx) ->
            layout(SessionToolbarVariant.COMPACT, compact, divider = false)
        else -> layout(SessionToolbarVariant.WRAPPED, compact, divider = false)
    }

    private fun layout(
        variant: SessionToolbarVariant,
        direct: List<SessionToolbarItem>,
        divider: Boolean,
    ) = Layout(variant, direct, overflow = wide - direct.toSet(), divider = divider)
}
