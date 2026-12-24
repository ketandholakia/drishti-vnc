package com.vittix.drishtivnc.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

internal val SessionControlMinTarget = 48.dp
internal val SessionControlIconSize = 24.dp
private const val REPEAT_START_MS = 450L
private const val REPEAT_INTERVAL_MS = 60L
private val SessionControlShape = RoundedCornerShape(8.dp)

/**
 * [onLongClick] applies to controls with a [selected] state. [onRepeat] runs
 * repeatedly while the control is held down, instead of the click on release;
 * [onRepeatEnd] follows the last one.
 */
@Composable
internal fun SessionControl(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
    icon: (@Composable () -> Unit)? = null,
    contentDescription: String? = null,
    stateDescription: String? = null,
    selected: Boolean? = null,
    destructive: Boolean = false,
    onOverlay: Boolean = false,
    shape: Shape = SessionControlShape,
    testTag: String? = null,
    labelPadding: Dp = 10.dp,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    onRepeat: (() -> Unit)? = null,
    onRepeatEnd: () -> Unit = {},
) {
    val colors = LocalDrishtiSessionColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    val repeated = remember { mutableStateOf(false) }
    if (onRepeat != null) {
        val repeat by rememberUpdatedState(onRepeat)
        val repeatEnd by rememberUpdatedState(onRepeatEnd)
        LaunchedEffect(interactionSource) {
            interactionSource.interactions.filterIsInstance<PressInteraction>().collectLatest { press ->
                when (press) {
                    is PressInteraction.Press -> {
                        repeated.value = false
                        delay(REPEAT_START_MS)
                        repeated.value = true
                        try {
                            while (true) {
                                repeat()
                                delay(REPEAT_INTERVAL_MS)
                            }
                        } finally {
                            repeatEnd()
                        }
                    }
                    // No click follows a cancelled press.
                    is PressInteraction.Cancel -> repeated.value = false
                }
            }
        }
    }
    val background = when {
        !enabled -> Color(colors.disabledControl)
        selected == true -> Color(colors.activeModifier)
        destructive -> Color(colors.destructiveAction)
        pressed && !onOverlay -> Color(colors.secondaryAction)
        else -> Color.Transparent
    }
    val contentColor = when {
        !enabled -> Color(colors.disabledContent)
        selected == true -> Color(colors.onActiveModifier)
        destructive -> Color(colors.onDestructiveAction)
        onOverlay -> Color(colors.overlayContent)
        else -> Color(colors.toolbarContent)
    }
    val interactionModifier = when {
        !enabled -> Modifier.semantics {
            role = Role.Button
            disabled()
        }
        selected != null && onLongClick != null -> Modifier
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onLongClickLabel = onLongClickLabel,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics { toggleableState = ToggleableState(selected) }
        selected != null -> Modifier.toggleable(
            value = selected,
            enabled = true,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onValueChange = { onClick() },
        )
        else -> Modifier.clickable(
            enabled = true,
            role = Role.Button,
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = {
                // The release that ends a repeat is not another click.
                if (repeated.value) repeated.value = false else onClick()
            },
        )
    }
    val controlModifier = modifier
        .sizeIn(minWidth = SessionControlMinTarget, minHeight = SessionControlMinTarget)
        .clip(shape)
        .background(background)
        .then(
            if (focused) {
                Modifier.border(2.dp, Color(colors.focusIndicator), shape)
            } else {
                Modifier
            },
        )
        .then(interactionModifier)
        .semantics {
            if (contentDescription != null) this.contentDescription = contentDescription
            if (stateDescription != null) this.stateDescription = stateDescription
        }
        .padding(horizontal = if (label != null) labelPadding else 0.dp, vertical = 6.dp)
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    val childModifier = if (contentDescription != null) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier
    }
    Box(
        modifier = controlModifier,
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = childModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (icon != null) {
                Box(modifier = Modifier.size(SessionControlIconSize), contentAlignment = Alignment.Center) {
                    CompositionLocalProvider(LocalContentColor provides contentColor) { icon() }
                }
            }
            if (label != null) {
                Text(
                    text = label,
                    color = contentColor,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                )
            }
        }
    }
}
