package com.vittix.drishtivnc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.data.ConnectionProfile
import java.text.DateFormat
import java.util.Date

/**
 * Right-hand pane of the two-pane dashboard. It shows stored facts only: the
 * app does not know whether a server is online before it connects.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ConnectionDetailPane(
    profile: ConnectionProfile,
    onConnect: (ConnectionProfile) -> Unit,
    onEdit: (ConnectionProfile) -> Unit,
    onRequestDelete: (ConnectionProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize().testTag("connectionDetail")) {
        // Leave room for the name and buttons below the preview.
        val previewWidth = minOf(maxWidth, maxHeight * PREVIEW_MAX_HEIGHT_FRACTION * PREVIEW_ASPECT, 640.dp)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = DrishtiSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.lg),
        ) {
            ProfileThumbnail(
                profile,
                width = previewWidth,
                height = previewWidth / PREVIEW_ASPECT,
            )
            Column(verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs)) {
                Text(
                    text = profile.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }.testTag("detailName"),
                )
                ProfileAddress(profile)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
            ) {
                DrishtiPrimaryButton(
                    text = stringResource(R.string.connection_connect),
                    onClick = { onConnect(profile) },
                    testTag = "detailConnect",
                )
                DrishtiSecondaryButton(
                    text = stringResource(R.string.connection_edit),
                    onClick = { onEdit(profile) },
                    testTag = "detailEdit",
                )
                TextButton(
                    onClick = { onRequestDelete(profile) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("detailDelete"),
                ) {
                    Text(stringResource(R.string.connection_delete), color = MaterialTheme.colorScheme.error)
                }
            }
            ProfileBadges(profile)
            val lastUsed = remember(profile.lastUsedAt) {
                profile.lastUsedAt.takeIf { it > 0L }?.let {
                    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
                }
            }
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.xxl),
                verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
            ) {
                DetailFact(
                    stringResource(R.string.connection_detail_last_used),
                    lastUsed ?: stringResource(R.string.connection_detail_never),
                )
                if (profile.username.isNotBlank()) {
                    DetailFact(stringResource(R.string.connection_detail_username), profile.username)
                }
                DetailFact(stringResource(R.string.connection_detail_quality), profile.qualityPreset.label)
                DetailFact(
                    stringResource(R.string.connection_detail_clipboard),
                    stringResource(clipboardModeLabelRes(profile.clipboardMode)),
                )
            }
        }
    }
}

@Composable
private fun DetailFact(label: String, value: String) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(LocalDrishtiAppColors.current.muted),
        )
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
    }
}

private const val PREVIEW_ASPECT = 16f / 10f
private const val PREVIEW_MAX_HEIGHT_FRACTION = 0.45f
