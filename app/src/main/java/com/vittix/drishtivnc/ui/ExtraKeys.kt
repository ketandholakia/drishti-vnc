package com.vittix.drishtivnc.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.core.KeySyms

internal sealed interface ExtraKey {
    data class Modifier(val key: ModifierKey) : ExtraKey

    data class Normal(
        @StringRes val label: Int,
        val keysym: Int,
        @StringRes val description: Int? = null,
        val repeats: Boolean = false,
    ) : ExtraKey
}

private val FUNCTION_KEY_LABELS: List<Int> = listOf(
    R.string.session_key_f1, R.string.session_key_f2, R.string.session_key_f3,
    R.string.session_key_f4, R.string.session_key_f5, R.string.session_key_f6,
    R.string.session_key_f7, R.string.session_key_f8, R.string.session_key_f9,
    R.string.session_key_f10, R.string.session_key_f11, R.string.session_key_f12,
)

/** Columns of (top, bottom) keys: the common keys first, arrows in an inverted T. */
internal val EXTRA_KEY_COLUMNS: List<Pair<ExtraKey, ExtraKey>> = listOf(
    ExtraKey.Normal(R.string.session_key_esc, KeySyms.ESCAPE) to ExtraKey.Modifier(ModifierKey.CTRL),
    ExtraKey.Normal(R.string.session_key_tab, KeySyms.TAB, repeats = true) to ExtraKey.Modifier(ModifierKey.ALT),
    ExtraKey.Modifier(ModifierKey.SHIFT) to ExtraKey.Modifier(ModifierKey.SUPER),
    ExtraKey.Normal(R.string.session_key_home, KeySyms.HOME) to
        ExtraKey.Normal(R.string.session_key_left, KeySyms.LEFT, R.string.session_key_left_description, true),
    ExtraKey.Normal(R.string.session_key_up, KeySyms.UP, R.string.session_key_up_description, true) to
        ExtraKey.Normal(R.string.session_key_down, KeySyms.DOWN, R.string.session_key_down_description, true),
    ExtraKey.Normal(R.string.session_key_end, KeySyms.END) to
        ExtraKey.Normal(R.string.session_key_right, KeySyms.RIGHT, R.string.session_key_right_description, true),
    ExtraKey.Normal(R.string.session_key_pgup, KeySyms.PAGE_UP, repeats = true) to
        ExtraKey.Normal(R.string.session_key_pgdn, KeySyms.PAGE_DOWN, repeats = true),
    ExtraKey.Normal(R.string.session_key_ins, KeySyms.INSERT) to
        ExtraKey.Normal(R.string.session_key_del, KeySyms.DELETE, repeats = true),
) + (0 until 6).map { i ->
    ExtraKey.Normal(FUNCTION_KEY_LABELS[i], KeySyms.F_KEYS[i]) to
        ExtraKey.Normal(FUNCTION_KEY_LABELS[i + 6], KeySyms.F_KEYS[i + 6])
}

/**
 * Two rows of keys that phone keyboards lack. [onKey] is one complete key
 * stroke; [onKeyRepeat] is a stroke of a held key, and [onKeyRepeatEnd] tells
 * that it was let go.
 */
@Composable
internal fun ExtraKeysRow(
    modifiers: ModifierKeys,
    onKey: (Int) -> Unit,
    onKeyRepeat: (Int) -> Unit,
    onKeyRepeatEnd: () -> Unit,
) {
    val surface = Color(LocalDrishtiSessionColors.current.toolbarSurface)
    val scroll = rememberScrollState()
    Surface(color = surface, modifier = Modifier.fillMaxWidth()) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.drawWithContent {
                drawContent()
                // Fade the cut-off edge: there are more keys that way.
                val fade = 20.dp.toPx()
                val edge = size.width - fade
                if (scroll.canScrollForward) {
                    drawRect(
                        Brush.horizontalGradient(listOf(surface.copy(alpha = 0f), surface), edge, size.width),
                        topLeft = Offset(edge, 0f),
                        size = Size(fade, size.height),
                    )
                }
                if (scroll.canScrollBackward) {
                    drawRect(
                        Brush.horizontalGradient(listOf(surface, surface.copy(alpha = 0f)), 0f, fade),
                        size = Size(fade, size.height),
                    )
                }
            },
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(scroll)
                    .padding(4.dp)
                    .testTag("extraKeysRow"),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                EXTRA_KEY_COLUMNS.forEach { (top, bottom) ->
                    Column(
                        modifier = Modifier.width(IntrinsicSize.Max),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf(top, bottom).forEach { key ->
                            when (key) {
                                is ExtraKey.Modifier -> StickyKey(key.key, modifiers)
                                is ExtraKey.Normal -> NormalKey(key, onKey, onKeyRepeat, onKeyRepeatEnd)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NormalKey(
    key: ExtraKey.Normal,
    onKey: (Int) -> Unit,
    onKeyRepeat: (Int) -> Unit,
    onKeyRepeatEnd: () -> Unit,
) {
    val label = stringResource(key.label)
    SessionControl(
        onClick = { onKey(key.keysym) },
        modifier = Modifier.fillMaxWidth(),
        label = label,
        contentDescription = key.description?.let { stringResource(it) },
        testTag = "extraKey-$label",
        labelPadding = 4.dp,
        onRepeat = if (key.repeats) ({ onKeyRepeat(key.keysym) }) else null,
        onRepeatEnd = onKeyRepeatEnd,
    )
}

@Composable
private fun StickyKey(key: ModifierKey, modifiers: ModifierKeys) {
    val held = key in modifiers.held
    val locked = key in modifiers.locked
    val label = stringResource(key.label)
    SessionControl(
        onClick = { modifiers.toggle(key) },
        modifier = Modifier.fillMaxWidth(),
        // The bullet tells a locked key from one held for the next key only.
        label = if (locked) "$label •" else label,
        contentDescription = label,
        selected = held,
        stateDescription = stringResource(
            when {
                locked -> key.locked
                held -> key.pressed
                else -> key.released
            },
        ),
        testTag = "extraKey-${key.tag}",
        labelPadding = 4.dp,
        onLongClick = { modifiers.toggleLock(key) },
        onLongClickLabel = stringResource(R.string.session_modifier_lock_action),
    )
}

/** Keys keep their places in right-to-left layouts: the left arrow stays left of the right one. */
@Composable
internal fun KeyboardOrder(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
