package com.vittix.drishtivnc.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * CP-17 reusable design-system components. Every interactive control keeps a
 * 48 x 48 dp minimum target and takes colour, shape and type from
 * [DrishtiAppColors], [DrishtiRadius] and [MaterialTheme].
 */

@Composable
internal fun DrishtiIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .size(48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
internal fun DrishtiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(DrishtiRadius.standard),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun DrishtiSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(DrishtiRadius.standard),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Material 3 switch with a 48 dp minimum touch target and the approved 52 x 32 dp track. */
@Composable
internal fun DrishtiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null,
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 52.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 52.dp),
        )
    }
}

internal enum class BadgeTone { OK, WARN, ERROR, NEUTRAL }

@Composable
internal fun DrishtiBadge(
    label: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = LocalDrishtiAppColors.current
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (tone) {
        BadgeTone.OK -> Color(colors.connectedContainer) to Color(colors.onConnectedContainer)
        BadgeTone.WARN -> Color(colors.warningContainer) to Color(colors.onWarningContainer)
        BadgeTone.ERROR -> Color(colors.errorContainer) to Color(colors.onErrorContainer)
        BadgeTone.NEUTRAL -> scheme.surfaceContainerHigh to scheme.onSurface
    }
    Surface(
        color = container,
        contentColor = content,
        shape = RoundedCornerShape(DrishtiRadius.small),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
            modifier = Modifier.padding(horizontal = DrishtiSpacing.sm, vertical = DrishtiSpacing.xs),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = content,
                softWrap = true,
            )
        }
    }
}

@Composable
internal fun ConnectionThumbnail(
    bitmap: ImageBitmap?,
    contentDescription: String?,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(DrishtiRadius.small)
    val colors = LocalDrishtiAppColors.current
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(width, height)
            .clip(shape)
            .background(
                if (bitmap == null) {
                    Brush.linearGradient(
                        listOf(Color(colors.primaryContainer), Color(colors.secondaryContainer)),
                    )
                } else {
                    SolidColor(scheme.surfaceContainer)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width, height),
            )
        } else {
            Icon(
                imageVector = DrishtiIcons.Server,
                contentDescription = contentDescription,
                tint = Color(colors.onPrimaryContainer),
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Pill search field matching the V2.1-R2 dashboard: leading search icon, 48 dp
 * minimum row, clear action when non-empty, visible focus border.
 */
@Composable
internal fun DrishtiSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    clearTestTag: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(DrishtiRadius.standard)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(scheme.surface)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) scheme.primary else scheme.outline,
                shape = shape,
            )
            .padding(start = DrishtiSpacing.md, end = DrishtiSpacing.xs),
    ) {
        Icon(
            imageVector = DrishtiIcons.Search,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(DrishtiSpacing.sm))
        Box(
            modifier = Modifier
                .weight(1f)
                .widthIn(min = 0.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
                    .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        // Inside the field, so that it also names the field.
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color(LocalDrishtiAppColors.current.muted),
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
        if (value.isNotEmpty()) {
            DrishtiIconButton(
                icon = DrishtiIcons.Close,
                contentDescription = clearDescription,
                onClick = { onValueChange("") },
                tint = scheme.onSurfaceVariant,
                testTag = clearTestTag,
            )
        } else {
            Spacer(Modifier.width(DrishtiSpacing.sm))
        }
    }
}

@Composable
internal fun DrishtiSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = DrishtiSpacing.sm, bottom = DrishtiSpacing.xs),
    )
}

@Composable
internal fun DrishtiEmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTestTag: String? = null,
    testTag: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = LocalDrishtiAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .padding(DrishtiSpacing.xxl)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(colors.muted),
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            DrishtiPrimaryButton(
                text = actionLabel,
                onClick = onAction,
                testTag = actionTestTag,
            )
        }
    }
}

/** Static skeleton rows shown until the profile store emits its first list. */
@Composable
internal fun DrishtiLoadingState(
    label: String,
    modifier: Modifier = Modifier,
    rows: Int = 4,
    testTag: String = "loadingState",
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = label }
            .testTag(testTag),
    ) {
        repeat(rows) { index ->
            Surface(
                color = scheme.surface,
                shape = RoundedCornerShape(DrishtiRadius.card),
                border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
                    modifier = Modifier.padding(DrishtiSpacing.md),
                ) {
                    Box(
                        Modifier
                            .size(84.dp, 54.dp)
                            .clip(RoundedCornerShape(DrishtiRadius.small))
                            .background(scheme.surfaceContainerHigh),
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(if (index % 2 == 0) 0.65f else 0.5f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(DrishtiRadius.small))
                                .background(scheme.surfaceContainerHigh),
                        )
                        Box(
                            Modifier
                                .fillMaxWidth(0.8f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(DrishtiRadius.small))
                                .background(scheme.surfaceContainer),
                        )
                    }
                }
            }
        }
    }
}

/** Inline error with a polite live region and an optional retry action. */
@Composable
internal fun DrishtiErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    retryLabel: String? = null,
    testTag: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.errorContainer,
        contentColor = scheme.onErrorContainer,
        shape = RoundedCornerShape(DrishtiRadius.standard),
        modifier = modifier
            .fillMaxWidth()
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
            modifier = Modifier.padding(horizontal = DrishtiSpacing.md, vertical = DrishtiSpacing.sm),
        ) {
            Icon(
                imageVector = DrishtiIcons.Warn,
                contentDescription = null,
                tint = scheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onErrorContainer,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (onRetry != null && retryLabel != null) {
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(retryLabel, color = scheme.onErrorContainer)
                }
            }
        }
    }
}
