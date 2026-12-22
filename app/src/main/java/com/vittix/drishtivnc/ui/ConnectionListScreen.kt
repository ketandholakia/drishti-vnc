package com.vittix.drishtivnc.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository

private enum class DashboardBodyState { LOADING, EMPTY, EMPTY_SEARCH, LIST }

@Composable
fun ConnectionListScreen(
    profiles: List<ConnectionProfile>,
    onConnect: (ConnectionProfile) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ConnectionProfile) -> Unit,
    onDelete: (ConnectionProfile) -> Unit,
    onAbout: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ConnectionProfile?>(null) }
    val filtered = ProfileRepository.filter(profiles, query)
    val recent = if (query.isBlank()) ProfileRepository.recent(filtered) else emptyList()
    val contentMaxWidth = rememberAdaptiveContentMaxWidth()
    val windowWidthDp = rememberWindowWidthDp()
    val gutterDp = AdaptiveLayout.dashboardGutterDp(windowWidthDp)
    val scheme = MaterialTheme.colorScheme

    val bodyState = when {
        loading -> DashboardBodyState.LOADING
        profiles.isEmpty() -> DashboardBodyState.EMPTY
        filtered.isEmpty() -> DashboardBodyState.EMPTY_SEARCH
        else -> DashboardBodyState.LIST
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (contentMaxWidth.isSpecified) Modifier.widthIn(max = contentMaxWidth) else Modifier,
                )
                .fillMaxSize()
                .padding(horizontal = gutterDp.dp),
            verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = DrishtiSpacing.sm),
            ) {
                Text(
                    text = stringResource(R.string.connection_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                DrishtiIconButton(
                    icon = DrishtiIcons.Info,
                    contentDescription = stringResource(R.string.connection_about),
                    onClick = onAbout,
                    tint = scheme.onBackground,
                    testTag = "aboutButton",
                )
            }
            DrishtiSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.connection_search_placeholder),
                clearDescription = stringResource(R.string.connection_search_clear),
                modifier = Modifier.fillMaxWidth(),
                testTag = "searchField",
                clearTestTag = "searchClear",
            )
            AnimatedContent(
                targetState = bodyState,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "dashboardBody",
            ) { state ->
                when (state) {
                    DashboardBodyState.LOADING -> DrishtiLoadingState(
                        label = stringResource(R.string.connection_loading),
                        modifier = Modifier.padding(top = DrishtiSpacing.xs),
                    )
                    DashboardBodyState.EMPTY -> DrishtiEmptyState(
                        icon = DrishtiIcons.Server,
                        title = stringResource(R.string.connection_empty_title),
                        body = stringResource(R.string.connection_empty_body),
                        actionLabel = stringResource(R.string.connection_empty_add),
                        onAction = onAdd,
                        actionTestTag = "emptyAddProfile",
                        testTag = "emptyState",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DashboardBodyState.EMPTY_SEARCH -> DrishtiEmptyState(
                        icon = DrishtiIcons.Search,
                        title = stringResource(R.string.connection_empty_search_title, query.trim()),
                        body = stringResource(R.string.connection_empty_search_body),
                        actionLabel = stringResource(R.string.connection_empty_search_clear),
                        onAction = { query = "" },
                        actionTestTag = "clearSearch",
                        testTag = "emptySearchState",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DashboardBodyState.LIST -> LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = ConnectionPresentation.FAB_CLEARANCE_DP.dp)
                            .testTag("connectionList"),
                        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            bottom = DrishtiSpacing.sm,
                        ),
                    ) {
                        if (recent.isNotEmpty()) {
                            item(key = "header-recent") {
                                DrishtiSectionHeader(stringResource(R.string.connection_section_recent))
                            }
                            items(recent, key = { "recent-${it.id}" }) { profile ->
                                ConnectionCard(
                                    profile = profile,
                                    onConnect = onConnect,
                                    onEdit = onEdit,
                                    onRequestDelete = { pendingDelete = it },
                                )
                            }
                        }
                        item(key = "header-all") {
                            DrishtiSectionHeader(
                                if (query.isBlank()) {
                                    stringResource(R.string.connection_section_all, filtered.size)
                                } else {
                                    stringResource(R.string.connection_section_results, filtered.size)
                                },
                            )
                        }
                        items(filtered, key = { "all-${it.id}" }) { profile ->
                            ConnectionCard(
                                profile = profile,
                                onConnect = onConnect,
                                onEdit = onEdit,
                                onRequestDelete = { pendingDelete = it },
                            )
                        }
                    }
                }
            }
        }

        if (!loading) {
            FloatingActionButton(
                onClick = onAdd,
                shape = RoundedCornerShape(DrishtiRadius.prominent),
                containerColor = scheme.primary,
                contentColor = scheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = gutterDp.dp, bottom = DrishtiSpacing.xxl)
                    .testTag("addProfile"),
            ) {
                Icon(
                    imageVector = DrishtiIcons.Add,
                    contentDescription = stringResource(R.string.connection_empty_add),
                )
            }
        }
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.connection_delete_title)) },
            text = { Text(stringResource(R.string.connection_delete_body, profile.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(profile)
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirmDelete"),
                ) {
                    Text(stringResource(R.string.connection_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.connection_cancel))
                }
            },
        )
    }
}

@Composable
private fun ConnectionCard(
    profile: ConnectionProfile,
    onConnect: (ConnectionProfile) -> Unit,
    onEdit: (ConnectionProfile) -> Unit,
    onRequestDelete: (ConnectionProfile) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val fontScale = LocalDensity.current.fontScale
        val layout = ConnectionPresentation.cardLayout(
            containerWidthDp = maxWidth.value,
            fontScale = fontScale,
            addressLength = ConnectionPresentation.addressLine(profile).length,
        )
        val thumb = ConnectionPresentation.thumbnailSize(layout)
        val shape = RoundedCornerShape(DrishtiRadius.card)
        val scheme = MaterialTheme.colorScheme
        val connectLabel = stringResource(R.string.connection_connect_to, profile.name)

        Surface(
            onClick = { onConnect(profile) },
            shape = shape,
            color = scheme.surface,
            contentColor = scheme.onSurface,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            shadowElevation = DrishtiElevation.level1,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("connectionItem-${profile.name}"),
        ) {
            if (layout == ConnectionCardLayout.STACKED) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
                    modifier = Modifier.padding(DrishtiSpacing.md),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
                    ) {
                        ConnectionCardThumbnail(profile, thumb)
                        ProfileHeading(
                            profile,
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 0.dp),
                        )
                        ConnectionOverflowMenu(profile, onEdit, onRequestDelete)
                    }
                    ProfileAddress(profile, Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = ConnectionPresentation.secondaryLine(profile),
                            style = MaterialTheme.typography.bodySmall,
                            color = androidx.compose.ui.graphics.Color(LocalDrishtiAppColors.current.muted),
                            modifier = Modifier
                                .weight(1f)
                                .widthIn(min = 0.dp),
                        )
                        DrishtiIconButton(
                            icon = DrishtiIcons.ChevronRight,
                            contentDescription = connectLabel,
                            onClick = { onConnect(profile) },
                            tint = scheme.primary,
                            testTag = "connectButton-${profile.id}",
                        )
                    }
                    ProfileBadges(profile)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
                    modifier = Modifier.padding(DrishtiSpacing.md),
                ) {
                    ConnectionCardThumbnail(profile, thumb)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(min = 0.dp),
                    ) {
                        ProfileHeading(profile)
                        ProfileAddress(profile, Modifier.fillMaxWidth())
                        Text(
                            text = ConnectionPresentation.secondaryLine(profile),
                            style = MaterialTheme.typography.bodySmall,
                            color = androidx.compose.ui.graphics.Color(LocalDrishtiAppColors.current.muted),
                        )
                        ProfileBadges(profile)
                    }
                    ConnectionOverflowMenu(profile, onEdit, onRequestDelete)
                    DrishtiIconButton(
                        icon = DrishtiIcons.ChevronRight,
                        contentDescription = connectLabel,
                        onClick = { onConnect(profile) },
                        tint = scheme.primary,
                        testTag = "connectButton-${profile.id}",
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionCardThumbnail(profile: ConnectionProfile, size: CardThumbnailSize) {
    val path = profile.thumbnailPath
    // Keyed by lastUsedAt too: the file path is stable per profile, so a newer
    // session overwrites the same file and must be decoded again.
    val bitmap = remember(path, profile.lastUsedAt) {
        if (path.isNullOrEmpty()) null else BitmapFactory.decodeFile(path)
    }
    ConnectionThumbnail(
        bitmap = bitmap?.asImageBitmap(),
        contentDescription = if (bitmap != null) {
            stringResource(R.string.connection_thumbnail_frame, profile.name)
        } else {
            null
        },
        width = size.widthDp.dp,
        height = size.heightDp.dp,
    )
}

@Composable
private fun ProfileHeading(
    profile: ConnectionProfile,
    modifier: Modifier = Modifier,
) {
    Text(
        text = profile.name,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun ProfileAddress(
    profile: ConnectionProfile,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = ConnectionPresentation.addressDisplay(profile),
        style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontFeatureSettings = "tnum",
        ),
        color = scheme.onSurface,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileBadges(
    profile: ConnectionProfile,
    modifier: Modifier = Modifier,
) {
    val indicator = ConnectionPresentation.securityIndicator(profile)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
        modifier = modifier.padding(top = DrishtiSpacing.xs),
    ) {
        when (indicator.kind) {
            SecurityIndicatorKind.TLS_REQUIRED -> DrishtiBadge(
                label = stringResource(R.string.connection_badge_tls_required),
                tone = BadgeTone.OK,
                icon = DrishtiIcons.Shield,
            )
            SecurityIndicatorKind.TLS_PREFERRED -> DrishtiBadge(
                label = stringResource(R.string.connection_badge_tls_preferred),
                tone = BadgeTone.OK,
                icon = DrishtiIcons.Shield,
            )
            SecurityIndicatorKind.UNENCRYPTED_ALLOWED -> DrishtiBadge(
                label = stringResource(R.string.connection_badge_unencrypted),
                tone = BadgeTone.WARN,
                icon = DrishtiIcons.Warn,
            )
        }
        if (ConnectionPresentation.hasSshTunnel(profile)) {
            DrishtiBadge(
                label = stringResource(R.string.connection_badge_ssh),
                tone = BadgeTone.NEUTRAL,
                icon = DrishtiIcons.Lock,
            )
        }
    }
}

@Composable
private fun ConnectionOverflowMenu(
    profile: ConnectionProfile,
    onEdit: (ConnectionProfile) -> Unit,
    onRequestDelete: (ConnectionProfile) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Box {
        DrishtiIconButton(
            icon = DrishtiIcons.More,
            contentDescription = stringResource(R.string.connection_more_actions, profile.name),
            onClick = { expanded = true },
            tint = scheme.onSurfaceVariant,
            testTag = "profileMenu-${profile.id}",
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.connection_edit)) },
                leadingIcon = { Icon(DrishtiIcons.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEdit(profile)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("editProfile"),
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.connection_delete),
                        color = scheme.error,
                        textAlign = TextAlign.Start,
                    )
                },
                leadingIcon = {
                    Icon(DrishtiIcons.Delete, contentDescription = null, tint = scheme.error)
                },
                onClick = {
                    expanded = false
                    onRequestDelete(profile)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("deleteProfile"),
            )
        }
    }
}
