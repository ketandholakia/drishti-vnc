package com.vittix.drishtivnc.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.KeySyms

private val ToolbarShape = RoundedCornerShape(28.dp)

/**
 * Floating session toolbar (CP-17D). It sizes itself from the width its
 * container offers; see [SessionToolbarPolicy]. Controls without a direct
 * button at that width are offered in the "More" menu.
 */
@Composable
internal fun SessionToolbar(
    fitMode: Boolean,
    keyboardVisible: Boolean,
    extraKeysVisible: Boolean,
    scrollVisible: Boolean,
    immersive: Boolean,
    onKeyboard: () -> Unit,
    onExtraKeys: () -> Unit,
    onScroll: () -> Unit,
    onZoom: () -> Unit,
    onImmersive: () -> Unit,
    onCtrlAltDel: () -> Unit,
    onSendClipboard: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDrishtiSessionColors.current
    val toolbarDescription = stringResource(R.string.session_toolbar_description)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val density = LocalDensity.current
        val layout = SessionToolbarPolicy.layoutFor(constraints.maxWidth) { dp ->
            with(density) { dp.dp.roundToPx() }
        }
        Surface(
            shape = ToolbarShape,
            color = Color(colors.toolbarSurface),
            border = BorderStroke(SessionToolbarPolicy.BORDER_DP.dp, Color(colors.secondaryAction)),
            shadowElevation = 6.dp,
        ) {
            // FlowRow wraps when controls do not fit; it never shrinks them.
            FlowRow(
                modifier = Modifier
                    .padding((SessionToolbarPolicy.PADDING_DP + SessionToolbarPolicy.BORDER_DP).dp)
                    .semantics { contentDescription = toolbarDescription }
                    .testTag("sessionToolbar"),
                horizontalArrangement = Arrangement.spacedBy(
                    SessionToolbarPolicy.GAP_DP.dp,
                    Alignment.CenterHorizontally,
                ),
                verticalArrangement = Arrangement.spacedBy(SessionToolbarPolicy.GAP_DP.dp),
            ) {
                layout.direct.forEach { item ->
                    when (item) {
                        SessionToolbarItem.KEYBOARD -> ToolbarIconControl(
                            icon = DrishtiIcons.Keyboard,
                            description = R.string.session_toolbar_keyboard_description,
                            onClick = onKeyboard,
                            selected = keyboardVisible,
                            state = if (keyboardVisible) {
                                R.string.session_keyboard_visible
                            } else {
                                R.string.session_keyboard_hidden
                            },
                            testTag = "keyboardButton",
                        )
                        SessionToolbarItem.EXTRA_KEYS -> ToolbarIconControl(
                            icon = DrishtiIcons.ExtraKeys,
                            description = R.string.session_toolbar_extra_keys_description,
                            onClick = onExtraKeys,
                            selected = extraKeysVisible,
                            state = if (extraKeysVisible) {
                                R.string.session_extra_keys_visible
                            } else {
                                R.string.session_extra_keys_hidden
                            },
                            testTag = "extraKeysButton",
                        )
                        SessionToolbarItem.SCROLL -> ToolbarIconControl(
                            icon = DrishtiIcons.Mouse,
                            description = R.string.session_toolbar_scroll_description,
                            onClick = onScroll,
                            selected = scrollVisible,
                            state = if (scrollVisible) {
                                R.string.session_scroll_controls_visible
                            } else {
                                R.string.session_scroll_controls_hidden
                            },
                            testTag = "scrollButton",
                        )
                        SessionToolbarItem.ZOOM -> ToolbarIconControl(
                            icon = if (fitMode) DrishtiIcons.ActualSize else DrishtiIcons.FitScreen,
                            description = if (fitMode) {
                                R.string.session_toolbar_zoom_100_description
                            } else {
                                R.string.session_toolbar_fit_screen_description
                            },
                            onClick = onZoom,
                            testTag = "zoomButton",
                        )
                        SessionToolbarItem.FULLSCREEN -> ToolbarIconControl(
                            icon = if (immersive) DrishtiIcons.ExitFullscreen else DrishtiIcons.Fullscreen,
                            description = fullscreenDescription(immersive),
                            onClick = onImmersive,
                            selected = immersive,
                            state = if (immersive) {
                                R.string.session_fullscreen_active
                            } else {
                                R.string.session_fullscreen_inactive
                            },
                            testTag = "immersiveButton",
                        )
                        SessionToolbarItem.MORE -> {
                            if (layout.divider) {
                                VerticalDivider(
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .padding(horizontal = SessionToolbarPolicy.DIVIDER_MARGIN_DP.dp)
                                        .height(24.dp),
                                    thickness = SessionToolbarPolicy.DIVIDER_DP.dp,
                                    color = Color(colors.toolbarContentMuted),
                                )
                            }
                            MoreControl(
                                overflow = layout.overflow,
                                keyboardVisible = keyboardVisible,
                                scrollVisible = scrollVisible,
                                immersive = immersive,
                                onScroll = onScroll,
                                onImmersive = onImmersive,
                                onCtrlAltDel = onCtrlAltDel,
                                onSendClipboard = onSendClipboard,
                            )
                        }
                        SessionToolbarItem.DISCONNECT -> ToolbarIconControl(
                            icon = DrishtiIcons.Disconnect,
                            description = R.string.session_toolbar_disconnect_description,
                            onClick = onDisconnect,
                            tint = Color(colors.errorState),
                            testTag = "disconnectButton",
                        )
                    }
                }
            }
        }
    }
}

@StringRes
private fun fullscreenDescription(immersive: Boolean): Int = if (immersive) {
    R.string.session_toolbar_exit_fullscreen_description
} else {
    R.string.session_toolbar_enter_fullscreen_description
}

@Composable
private fun ToolbarIconControl(
    icon: ImageVector,
    @StringRes description: Int,
    onClick: () -> Unit,
    testTag: String,
    selected: Boolean? = null,
    @StringRes state: Int? = null,
    tint: Color? = null,
) {
    SessionControl(
        onClick = onClick,
        icon = { Icon(icon, contentDescription = null, tint = tint ?: LocalContentColor.current) },
        contentDescription = stringResource(description),
        selected = selected,
        stateDescription = state?.let { stringResource(it) },
        shape = CircleShape,
        testTag = testTag,
    )
}

@Composable
private fun MoreControl(
    overflow: List<SessionToolbarItem>,
    keyboardVisible: Boolean,
    scrollVisible: Boolean,
    immersive: Boolean,
    onScroll: () -> Unit,
    onImmersive: () -> Unit,
    onCtrlAltDel: () -> Unit,
    onSendClipboard: () -> Unit,
) {
    val colors = LocalDrishtiSessionColors.current
    var expanded by remember { mutableStateOf(false) }
    fun choose(action: () -> Unit): () -> Unit = {
        expanded = false
        action()
    }
    // Without window focus the menu does not get Back; it must close the menu,
    // not the session.
    BackHandler(enabled = expanded) { expanded = false }
    Box {
        ToolbarIconControl(
            icon = DrishtiIcons.More,
            description = R.string.session_toolbar_more_description,
            onClick = { expanded = true },
            testTag = "moreButton",
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            // A focusable popup takes the input focus: the on-screen keyboard
            // would close and the toolbar jump away from under the menu.
            properties = PopupProperties(focusable = !keyboardVisible),
            containerColor = Color(colors.toolbarSurface),
            modifier = Modifier.testTag("sessionMenu"),
        ) {
            if (SessionToolbarItem.FULLSCREEN in overflow) {
                SessionMenuItem(
                    icon = if (immersive) DrishtiIcons.ExitFullscreen else DrishtiIcons.Fullscreen,
                    text = fullscreenDescription(immersive),
                    onClick = choose(onImmersive),
                    testTag = "immersiveButton",
                )
            }
            if (SessionToolbarItem.SCROLL in overflow) {
                SessionMenuItem(
                    icon = DrishtiIcons.Mouse,
                    text = if (scrollVisible) {
                        R.string.session_toolbar_hide_scroll
                    } else {
                        R.string.session_toolbar_show_scroll
                    },
                    onClick = choose(onScroll),
                    testTag = "scrollButton",
                )
            }
            SessionMenuItem(
                icon = DrishtiIcons.Keyboard,
                text = R.string.session_toolbar_ctrl_alt_del_description,
                onClick = choose(onCtrlAltDel),
                testTag = "cadButton",
            )
            SessionMenuItem(
                icon = DrishtiIcons.Clipboard,
                text = R.string.session_toolbar_send_clipboard_description,
                onClick = choose(onSendClipboard),
                testTag = "sendClipboardButton",
            )
        }
    }
}

@Composable
private fun SessionMenuItem(
    icon: ImageVector,
    @StringRes text: Int,
    onClick: () -> Unit,
    testTag: String,
) {
    val content = Color(LocalDrishtiSessionColors.current.toolbarContent)
    DropdownMenuItem(
        text = { Text(stringResource(text)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
        colors = MenuDefaults.itemColors(textColor = content, leadingIconColor = content),
        modifier = Modifier.heightIn(min = SessionControlMinTarget).testTag(testTag),
    )
}

/** Always-visible way out of fullscreen, whatever the toolbar width. */
@Composable
internal fun ExitFullscreenControl(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalDrishtiSessionColors.current
    Surface(shape = CircleShape, color = Color(colors.toolbarSurface), modifier = modifier) {
        ToolbarIconControl(
            icon = DrishtiIcons.ExitFullscreen,
            description = R.string.session_toolbar_exit_fullscreen_description,
            onClick = onClick,
            testTag = "exitFullscreenButton",
        )
    }
}

/** Held modifiers while the extra-keys row is closed; tapping one releases it. */
@Composable
internal fun HeldModifiers(
    ctrlHeld: Boolean,
    altHeld: Boolean,
    superHeld: Boolean,
    onCtrl: () -> Unit,
    onAlt: () -> Unit,
    onSuper: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.testTag("heldModifiers"),
    ) {
        if (ctrlHeld) {
            HeldModifier(R.string.session_key_ctrl, R.string.session_modifier_ctrl_pressed, "heldModifier-Ctrl", onCtrl)
        }
        if (altHeld) {
            HeldModifier(R.string.session_key_alt, R.string.session_modifier_alt_pressed, "heldModifier-Alt", onAlt)
        }
        if (superHeld) {
            HeldModifier(
                R.string.session_key_super,
                R.string.session_modifier_super_pressed,
                "heldModifier-Super",
                onSuper,
            )
        }
    }
}

@Composable
private fun HeldModifier(@StringRes label: Int, @StringRes state: Int, tag: String, onClick: () -> Unit) {
    SessionControl(
        onClick = onClick,
        label = stringResource(label),
        selected = true,
        stateDescription = stringResource(state),
        shape = CircleShape,
        testTag = tag,
    )
}

@Composable
internal fun ScrollStrip(
    onLeft: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRight: () -> Unit,
) {
    val colors = LocalDrishtiSessionColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(colors.toolbarSurface),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("scrollStrip"),
        ) {
            SessionControl(
                onClick = onLeft,
                label = stringResource(R.string.session_scroll_left_symbol),
                contentDescription = stringResource(R.string.session_scroll_left_description),
                testTag = "scrollLeft",
            )
            SessionControl(
                onClick = onUp,
                label = stringResource(R.string.session_scroll_up_symbol),
                contentDescription = stringResource(R.string.session_scroll_up_description),
                testTag = "scrollUp",
            )
            SessionControl(
                onClick = onDown,
                label = stringResource(R.string.session_scroll_down_symbol),
                contentDescription = stringResource(R.string.session_scroll_down_description),
                testTag = "scrollDown",
            )
            SessionControl(
                onClick = onRight,
                label = stringResource(R.string.session_scroll_right_symbol),
                contentDescription = stringResource(R.string.session_scroll_right_description),
                testTag = "scrollRight",
            )
        }
    }
}

private data class ExtraKey(
    @StringRes val labelRes: Int,
    val keysym: Int,
    @StringRes val descriptionRes: Int? = null,
)

private val FUNCTION_KEY_LABEL_RES: List<Int> = listOf(
    R.string.session_key_f1, R.string.session_key_f2, R.string.session_key_f3,
    R.string.session_key_f4, R.string.session_key_f5, R.string.session_key_f6,
    R.string.session_key_f7, R.string.session_key_f8, R.string.session_key_f9,
    R.string.session_key_f10, R.string.session_key_f11, R.string.session_key_f12,
)

private val EXTRA_KEYS: List<ExtraKey> = listOf(
    ExtraKey(R.string.session_key_esc, KeySyms.ESCAPE),
    ExtraKey(R.string.session_key_tab, KeySyms.TAB),
    ExtraKey(R.string.session_key_left, KeySyms.LEFT, R.string.session_scroll_left_description),
    ExtraKey(R.string.session_key_up, KeySyms.UP, R.string.session_scroll_up_description),
    ExtraKey(R.string.session_key_down, KeySyms.DOWN, R.string.session_scroll_down_description),
    ExtraKey(R.string.session_key_right, KeySyms.RIGHT, R.string.session_scroll_right_description),
    ExtraKey(R.string.session_key_home, KeySyms.HOME),
    ExtraKey(R.string.session_key_end, KeySyms.END),
    ExtraKey(R.string.session_key_pgup, KeySyms.PAGE_UP),
    ExtraKey(R.string.session_key_pgdn, KeySyms.PAGE_DOWN),
    ExtraKey(R.string.session_key_del, KeySyms.DELETE),
) + KeySyms.F_KEYS.mapIndexed { index, keysym ->
    ExtraKey(FUNCTION_KEY_LABEL_RES[index], keysym)
}

@Composable
internal fun ExtraKeysRow(
    ctrlHeld: Boolean,
    altHeld: Boolean,
    superHeld: Boolean,
    onCtrl: () -> Unit,
    onAlt: () -> Unit,
    onSuper: () -> Unit,
    onKey: (Int) -> Unit,
) {
    val colors = LocalDrishtiSessionColors.current
    Surface(color = Color(colors.toolbarSurface), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("extraKeysRow"),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StickyKey(
                labelRes = R.string.session_key_ctrl,
                held = ctrlHeld,
                tag = "extraKey-Ctrl",
                pressedDescription = R.string.session_modifier_ctrl_pressed,
                releasedDescription = R.string.session_modifier_ctrl_released,
                onClick = onCtrl,
            )
            StickyKey(
                labelRes = R.string.session_key_alt,
                held = altHeld,
                tag = "extraKey-Alt",
                pressedDescription = R.string.session_modifier_alt_pressed,
                releasedDescription = R.string.session_modifier_alt_released,
                onClick = onAlt,
            )
            StickyKey(
                labelRes = R.string.session_key_super,
                held = superHeld,
                tag = "extraKey-Super",
                pressedDescription = R.string.session_modifier_super_pressed,
                releasedDescription = R.string.session_modifier_super_released,
                onClick = onSuper,
            )
            EXTRA_KEYS.forEach { key ->
                val label = stringResource(key.labelRes)
                SessionControl(
                    onClick = { onKey(key.keysym) },
                    label = label,
                    contentDescription = key.descriptionRes?.let { stringResource(it) },
                    testTag = "extraKey-$label",
                )
            }
        }
    }
}

@Composable
private fun StickyKey(
    @StringRes labelRes: Int,
    held: Boolean,
    tag: String,
    @StringRes pressedDescription: Int,
    @StringRes releasedDescription: Int,
    onClick: () -> Unit,
) {
    SessionControl(
        onClick = onClick,
        label = stringResource(labelRes),
        selected = held,
        stateDescription = stringResource(if (held) pressedDescription else releasedDescription),
        testTag = tag,
    )
}
