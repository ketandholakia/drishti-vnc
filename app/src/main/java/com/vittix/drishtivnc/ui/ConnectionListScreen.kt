package com.vittix.drishtivnc.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository

@Composable
fun ConnectionListScreen(
    profiles: List<ConnectionProfile>,
    onConnect: (ConnectionProfile) -> Unit,
    onAdd: () -> Unit,
    onEdit: (ConnectionProfile) -> Unit,
    onDelete: (ConnectionProfile) -> Unit,
    onAbout: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<ConnectionProfile?>(null) }
    val filtered = ProfileRepository.filter(profiles, query)
    val recent = if (query.isBlank()) ProfileRepository.recent(filtered) else emptyList()
    val contentMaxWidth = rememberAdaptiveContentMaxWidth()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
    Column(
        modifier = Modifier
            .then(if (contentMaxWidth.isSpecified) Modifier.widthIn(max = contentMaxWidth) else Modifier)
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Drishti VNC", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onAbout, modifier = Modifier.testTag("aboutButton")) { Text("About") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("Search") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("searchField"),
            )
            Spacer(Modifier.width(10.dp))
            Button(onClick = onAdd, modifier = Modifier.testTag("addProfile")) { Text("Add") }
        }

        if (profiles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No connections yet. Tap Add to save a VNC server.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else if (filtered.isEmpty()) {
            Text("No connections match \"$query\".", style = MaterialTheme.typography.bodyMedium)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (recent.isNotEmpty()) {
                    item { SectionHeader("Recent") }
                    items(recent, key = { "recent-${it.id}" }) { profile ->
                        ConnectionItem(profile, onConnect, onEdit, onDelete = { pendingDelete = it })
                    }
                }
                if (query.isBlank()) item { SectionHeader("Saved") }
                items(filtered, key = { "saved-${it.id}" }) { profile ->
                    ConnectionItem(profile, onConnect, onEdit, onDelete = { pendingDelete = it })
                }
            }
        }
    }
    }

    pendingDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete connection") },
            text = { Text("Delete \"${profile.name}\"?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(profile)
                    },
                    modifier = Modifier.testTag("confirmDelete"),
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun ConnectionItem(
    profile: ConnectionProfile,
    onConnect: (ConnectionProfile) -> Unit,
    onEdit: (ConnectionProfile) -> Unit,
    onDelete: (ConnectionProfile) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clickable { onConnect(profile) }
                .padding(10.dp)
                .testTag("connectionItem-${profile.name}"),
        ) {
            Thumbnail(profile)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(profile.host).append(":").append(profile.port)
                        if (profile.username.isNotBlank()) append(" · ").append(profile.username)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    profile.qualityPreset.label,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            TextButton(
                onClick = { onEdit(profile) },
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.testTag("editProfile"),
            ) { Text("Edit") }
            TextButton(
                onClick = { onDelete(profile) },
                contentPadding = PaddingValues(horizontal = 6.dp),
                modifier = Modifier.testTag("deleteProfile"),
            ) { Text("Delete") }
        }
    }
}

@Composable
private fun Thumbnail(profile: ConnectionProfile) {
    val path = profile.thumbnailPath
    // Keyed by lastUsedAt too: the file path is stable per profile, so a newer
    // session overwrites the same file and must be decoded again.
    val bitmap = remember(path, profile.lastUsedAt) {
        if (path.isNullOrEmpty()) null else BitmapFactory.decodeFile(path)
    }
    Box(
        modifier = Modifier
            .size(72.dp, 45.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Last frame of ${profile.name}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
