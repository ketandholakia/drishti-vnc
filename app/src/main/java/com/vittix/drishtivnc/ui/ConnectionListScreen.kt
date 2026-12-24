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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    val availableHeightDp = rememberAvailableHeightDp()
    val short = AdaptiveLayout.isShort(availableHeightDp)
    val scheme = MaterialTheme.colorScheme
    // Decided without the search result, so that typing never moves the field.
    val twoPane = !loading && profiles.isNotEmpty() &&
        AdaptiveLayout.twoPaneDashboard(windowWidthDp, availableHeightDp)
    var selectedId by rememberSaveable { mutableStateOf(-1L) }
    val selected = if (!twoPane) {
        null
    } else {
        filtered.firstOrNull { it.id == selectedId } ?: recent.firstOrNull() ?: filtered.firstOrNull()
    }
    val onCard: (ConnectionProfile) -> Unit = if (twoPane) ({ selectedId = it.id }) else onConnect

    val bodyState = when {
        loading -> DashboardBodyState.LOADING
        profiles.isEmpty() -> DashboardBodyState.EMPTY
        filtered.isEmpty() -> DashboardBodyState.EMPTY_SEARCH
        else -> DashboardBodyState.LIST
    }

    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        DrishtiSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(R.string.connection_search_placeholder),
            clearDescription = stringResource(R.string.connection_search_clear),
            modifier = fieldModifier,
            testTag = "searchField",
            clearTestTag = "searchClear",
        )
    }
    val listPane: @Composable (Modifier, Boolean) -> Unit = { paneModifier, searchInTitleRow ->
        Column(
            modifier = paneModifier,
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
                    modifier = if (searchInTitleRow) Modifier else Modifier.weight(1f),
                )
                if (searchInTitleRow) {
                    searchField(Modifier.weight(1f).padding(start = DrishtiSpacing.lg))
                }
                DrishtiIconButton(
                    icon = DrishtiIcons.Info,
                    contentDescription = stringResource(R.string.connection_about),
                    onClick = onAbout,
                    tint = scheme.onBackground,
                    testTag = "aboutButton",
                )
            }
            if (!searchInTitleRow) searchField(Modifier.fillMaxWidth())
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
                            .padding(
                                bottom = if (!twoPane && AdaptiveLayout.addButtonBesideList(windowWidthDp)) {
                                    0.dp
                                } else {
                                    ConnectionPresentation.FAB_CLEARANCE_DP.dp
                                },
                            )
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
                                    selected = if (twoPane) profile.id == selected?.id else null,
                                    onClick = onCard,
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
                                selected = if (twoPane) profile.id == selected?.id else null,
                                onClick = onCard,
                                onConnect = onConnect,
                                onEdit = onEdit,
                                onRequestDelete = { pendingDelete = it },
                            )
                        }
                    }
                }
            }
        }

    }
    val addButton: @Composable (Modifier) -> Unit = { buttonModifier ->
        FloatingActionButton(
            onClick = onAdd,
            shape = RoundedCornerShape(DrishtiRadius.prominent),
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
            modifier = buttonModifier.testTag("addProfile"),
        ) {
            Icon(
                imageVector = DrishtiIcons.Add,
                contentDescription = stringResource(R.string.connection_empty_add),
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (twoPane) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.xl),
                modifier = Modifier.fillMaxSize().padding(horizontal = gutterDp.dp),
            ) {
                Box(Modifier.width(AdaptiveLayout.listPaneWidthDp(windowWidthDp).dp).fillMaxHeight()) {
                    listPane(Modifier.fillMaxSize(), false)
                    addButton(Modifier.align(Alignment.BottomEnd).padding(bottom = DrishtiSpacing.xxl))
                }
                VerticalDivider(color = scheme.outlineVariant)
                Box(Modifier.weight(1f).padding(top = DrishtiSpacing.lg)) {
                    selected?.let { profile ->
                        // A new connection starts at the top of the pane.
                        key(profile.id) {
                            ConnectionDetailPane(
                                profile = profile,
                                onConnect = onConnect,
                                onEdit = onEdit,
                                onRequestDelete = { pendingDelete = it },
                            )
                        }
                    }
                }
            }
        } else {
            listPane(
                Modifier
                    .then(
                        if (contentMaxWidth.isSpecified) Modifier.widthIn(max = contentMaxWidth) else Modifier,
                    )
                    .fillMaxSize()
                    .padding(horizontal = gutterDp.dp),
                short && windowWidthDp >= AdaptiveLayout.MEDIUM_MIN_WIDTH_DP,
            )
            if (!loading) {
                addButton(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = gutterDp.dp, bottom = DrishtiSpacing.xxl),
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
                    modifier = Modifier.heightIn(min = 48.dp).testTag("cancelDelete"),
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
    selected: Boolean?,
    onClick: (ConnectionProfile) -> Unit,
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
        val largeText = fontScale > 1.15f
        val thumb = ConnectionPresentation.thumbnailSize(layout)
        val shape = RoundedCornerShape(DrishtiRadius.card)
        val scheme = MaterialTheme.colorScheme
        val connectLabel = stringResource(R.string.connection_connect_to, profile.name)

        Surface(
            onClick = { onClick(profile) },
            shape = shape,
            color = scheme.surface,
            contentColor = scheme.onSurface,
            border = if (selected == true) {
                BorderStroke(2.dp, scheme.primary)
            } else {
                BorderStroke(1.dp, scheme.outlineVariant)
            },
            shadowElevation = DrishtiElevation.level1,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    role = Role.Button
                    if (selected != null) this.selected = selected
                }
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
                        if (largeText) Spacer(Modifier.weight(1f))
                        if (!largeText) {
                            ProfileHeading(
                                profile,
                                modifier = Modifier
                                    .weight(1f)
                                    .widthIn(min = 0.dp),
                            )
                        }
                        ConnectionOverflowMenu(profile, onEdit, onRequestDelete)
                    }
                    // Beside the picture a large name would break inside words.
                    if (largeText) ProfileHeading(profile, Modifier.fillMaxWidth())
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
private fun ConnectionCardThumbnail(profile: ConnectionProfile, size: CardThumbnailSize) =
    ProfileThumbnail(profile, size.widthDp.dp, size.heightDp.dp)

@Composable
internal fun ProfileThumbnail(profile: ConnectionProfile, width: Dp, height: Dp, modifier: Modifier = Modifier) {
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
        width = width,
        height = height,
        modifier = modifier,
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
        maxLines = if (LocalDensity.current.fontScale > 1.15f) 4 else 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
internal fun ProfileAddress(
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
internal fun ProfileBadges(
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
                    .semantics { role = Role.Button }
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
                    .semantics { role = Role.Button }
                    .testTag("deleteProfile"),
            )
        }
    }
}
