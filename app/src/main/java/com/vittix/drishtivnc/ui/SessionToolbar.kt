package com.vittix.drishtivnc.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.KeySyms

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
) {
    val colors = LocalDrishtiSessionColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(colors.toolbarSurface),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).testTag("sessionToolbar"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                SessionControl(
                    onClick = onKeyboard,
                    label = stringResource(
                        if (keyboardVisible) R.string.session_toolbar_hide_keys else R.string.session_toolbar_keys,
                    ),
                    selected = keyboardVisible,
                    stateDescription = stringResource(
                        if (keyboardVisible) R.string.session_keyboard_visible else R.string.session_keyboard_hidden,
                    ),
                    testTag = "keyboardButton",
                )
                SessionControl(
                    onClick = onExtraKeys,
                    label = stringResource(R.string.session_toolbar_extra),
                    selected = extraKeysVisible,
                    stateDescription = stringResource(
                        if (extraKeysVisible) R.string.session_extra_keys_visible else R.string.session_extra_keys_hidden,
                    ),
                    testTag = "extraKeysButton",
                )
                SessionControl(
                    onClick = onScroll,
                    label = stringResource(R.string.session_toolbar_scroll),
                    selected = scrollVisible,
                    stateDescription = stringResource(
                        if (scrollVisible) R.string.session_scroll_controls_visible else R.string.session_scroll_controls_hidden,
                    ),
                    testTag = "scrollButton",
                )
                SessionControl(
                    onClick = onZoom,
                    label = stringResource(
                        if (fitMode) R.string.session_toolbar_zoom_100_label else R.string.session_toolbar_zoom_fit_label,
                    ),
                    contentDescription = stringResource(
                        if (fitMode) R.string.session_toolbar_zoom_100_description else R.string.session_toolbar_fit_screen_description,
                    ),
                    testTag = "zoomButton",
                )
                SessionControl(
                    onClick = onImmersive,
                    label = stringResource(
                        if (immersive) {
                            R.string.session_toolbar_exit_fullscreen_label
                        } else {
                            R.string.session_toolbar_fullscreen_label
                        },
                    ),
                    contentDescription = stringResource(
                        if (immersive) {
                            R.string.session_toolbar_exit_fullscreen_description
                        } else {
                            R.string.session_toolbar_enter_fullscreen_description
                        },
                    ),
                    selected = immersive,
                    stateDescription = stringResource(
                        if (immersive) R.string.session_fullscreen_active else R.string.session_fullscreen_inactive,
                    ),
                    testTag = "immersiveButton",
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                SessionControl(
                    onClick = onCtrlAltDel,
                    label = stringResource(R.string.session_toolbar_ctrl_alt_del_label),
                    contentDescription = stringResource(R.string.session_toolbar_ctrl_alt_del_description),
                    testTag = "cadButton",
                )
                SessionControl(
                    onClick = onSendClipboard,
                    label = stringResource(R.string.session_toolbar_send_clipboard_label),
                    contentDescription = stringResource(R.string.session_toolbar_send_clipboard_description),
                    testTag = "sendClipboardButton",
                )
                SessionControl(
                    onClick = onDisconnect,
                    label = stringResource(R.string.session_toolbar_disconnect_label),
                    contentDescription = stringResource(R.string.session_toolbar_disconnect_description),
                    destructive = true,
                    testTag = "disconnectButton",
                )
            }
        }
    }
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
