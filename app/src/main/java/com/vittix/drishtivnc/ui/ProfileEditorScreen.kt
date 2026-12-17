package com.vittix.drishtivnc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.QualityPreset
import kotlinx.coroutines.launch

@Composable
fun ProfileEditorScreen(
    initial: ConnectionProfile?,
    repository: ProfileRepository,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isNew = initial == null || initial.id == 0L
    val key = initial?.id ?: 0L

    var name by rememberSaveable(key) { mutableStateOf(initial?.name ?: "") }
    var host by rememberSaveable(key) { mutableStateOf(initial?.host ?: "") }
    var port by rememberSaveable(key) { mutableStateOf((initial?.port ?: ConnectionProfile.DEFAULT_PORT).toString()) }
    var username by rememberSaveable(key) { mutableStateOf(initial?.username ?: "") }
    var qualityKey by rememberSaveable(key) { mutableStateOf((initial?.qualityPreset ?: QualityPreset.BALANCED).key) }
    var error by rememberSaveable(key) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (isNew) "New connection" else "Edit connection",
                style = MaterialTheme.typography.titleLarge,
            )
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it; error = null },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profileName"),
        )
        OutlinedTextField(
            value = host,
            onValueChange = { host = it; error = null },
            label = { Text("Host") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profileHost"),
        )
        OutlinedTextField(
            value = port,
            onValueChange = { value -> port = value.filter(Char::isDigit).take(5); error = null },
            label = { Text("Port") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("profilePort"),
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profileUsername"),
        )

        Text("View quality", style = MaterialTheme.typography.titleMedium)
        QualityPreset.entries.forEach { preset ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quality-${preset.key}"),
            ) {
                RadioButton(
                    selected = qualityKey == preset.key,
                    onClick = { qualityKey = preset.key; error = null },
                )
                Column(Modifier.padding(start = 4.dp)) {
                    Text(preset.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (preset) {
                            QualityPreset.FAST -> "Lowest JPEG quality and compression; least work per frame"
                            QualityPreset.BALANCED -> "Medium JPEG quality and compression"
                            QualityPreset.BEST -> "Highest JPEG quality and compression"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        error?.let { message ->
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("profileError"),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    val profile = ConnectionProfile(
                        id = if (isNew) 0L else initial.id,
                        name = name,
                        host = host,
                        port = port.toIntOrNull() ?: 0,
                        username = username,
                        quality = qualityKey,
                        lastUsedAt = initial?.lastUsedAt ?: 0L,
                        thumbnailPath = initial?.thumbnailPath,
                    )
                    val problem = repository.validate(profile)
                    if (problem != null) {
                        error = problem
                    } else {
                        scope.launch {
                            repository.save(profile)
                            onDone()
                        }
                    }
                },
                modifier = Modifier.testTag("saveProfile"),
            ) { Text("Save") }
            Spacer(Modifier.weight(1f))
            if (!isNew) {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.delete(initial!!.id)
                            onDone()
                        }
                    },
                    modifier = Modifier.testTag("profileDelete"),
                ) { Text("Delete") }
            }
            TextButton(onClick = onDone, modifier = Modifier.testTag("profileCancel")) { Text("Cancel") }
        }

        Text(
            "Passwords are not saved; Drishti VNC asks for one each time a server requires it.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
