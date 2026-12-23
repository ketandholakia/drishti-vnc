package com.vittix.drishtivnc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One rounded section card; expandable sections keep advanced fields out of the way. */
@Composable
internal fun ProfileSectionCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    expandable: Boolean = false,
    expanded: Boolean = true,
    onToggle: (() -> Unit)? = null,
    summary: String? = null,
    expandLabel: String = "",
    collapseLabel: String = "",
    expandedStateDescription: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalDrishtiAppColors.current
    Surface(
        shape = RoundedCornerShape(DrishtiRadius.card),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(DrishtiSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        ) {
            val headerModifier = if (expandable && onToggle != null) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics {
                        if (expandedStateDescription != null) {
                            stateDescription = expandedStateDescription
                        }
                    }
                    .clickable(role = Role.Button) { onToggle() }
            } else {
                Modifier.fillMaxWidth()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = headerModifier,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(DrishtiSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (summary != null) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (expandable && onToggle != null) {
                    Icon(
                        imageVector = DrishtiIcons.ChevronDown,
                        contentDescription = if (expanded) collapseLabel else expandLabel,
                        tint = androidx.compose.ui.graphics.Color(colors.muted),
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(if (expanded) 180f else 0f),
                    )
                }
            }
            if (!expandable || expanded) {
                content()
            }
        }
    }
}

/** Rounded text field with a clear required/optional hint and inline error support. */
@Composable
internal fun ProfileTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    supporting: String?,
    required: Boolean?,
    hintRequired: String,
    hintOptional: String,
    error: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
    bringIntoViewRequester: BringIntoViewRequester? = null,
) {
    val requirement = when (required) {
        true -> hintRequired
        false -> hintOptional
        null -> null
    }
    val supportLine = when {
        error != null -> error
        requirement != null && supporting != null -> "$requirement · $supporting"
        requirement != null -> requirement
        else -> supporting
    }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        isError = error != null,
        label = { Text(label) },
        supportingText = supportLine?.let { line -> { Text(line, style = MaterialTheme.typography.bodySmall) } },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(DrishtiRadius.standard),
        modifier = modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(if (bringIntoViewRequester != null) Modifier.bringIntoViewRequester(bringIntoViewRequester) else Modifier)
            .semantics { if (error != null) error(error) },
    )
}

/** Switch row with a 48 dp target, visible description and switch semantics. */
@Composable
internal fun ProfileSwitchRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    description: String?,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .testTag(testTag),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Single-choice option row for a [selectableGroup] section. */
@Composable
internal fun ProfileRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(DrishtiSpacing.xs))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Section-level radio group container that exposes selection semantics to TalkBack. */
@Composable
internal fun ProfileRadioGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
        content = content,
    )
}

/** Short supporting text with an optional state description for TalkBack. */
@Composable
internal fun ProfileSupportingText(
    text: String,
    modifier: Modifier = Modifier,
    state: String? = null,
    testTag: String? = null,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .semantics { if (state != null) stateDescription = state },
    )
}
