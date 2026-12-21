package com.vittix.drishtivnc.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.QualityPreset
import com.vittix.drishtivnc.data.SecretsRepository
import com.vittix.drishtivnc.data.SshAuthMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_KEY_BYTES = 64 * 1024

@Composable
fun ProfileEditorScreen(
    initial: ConnectionProfile?,
    repository: ProfileRepository,
    onDone: () -> Unit,
    secrets: SecretsRepository? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Credential and private-key entry must never appear in screenshots or recents.
    SecureScreen()
    val isNew = initial == null || initial.id == 0L
    val key = initial?.id ?: 0L

    var name by rememberSaveable(key) { mutableStateOf(initial?.name ?: "") }
    var host by rememberSaveable(key) { mutableStateOf(initial?.host ?: "") }
    var port by rememberSaveable(key) { mutableStateOf((initial?.port ?: ConnectionProfile.DEFAULT_PORT).toString()) }
    var username by rememberSaveable(key) { mutableStateOf(initial?.username ?: "") }
    var qualityKey by rememberSaveable(key) { mutableStateOf((initial?.qualityPreset ?: QualityPreset.BALANCED).key) }
    var securityKey by rememberSaveable(key) { mutableStateOf((initial?.securityPolicy ?: SecurityPolicy.PREFER_ENCRYPTED).key) }
    var clipboardPolicyKey by rememberSaveable(key) {
        mutableStateOf((initial?.clipboardMode ?: ClipboardPolicy.DISABLED).key)
    }
    var saveVncPassword by rememberSaveable(key) { mutableStateOf(initial?.saveVncPassword ?: false) }
    var requireBiometric by rememberSaveable(key) { mutableStateOf(initial?.requireBiometric ?: false) }
    var sshEnabled by rememberSaveable(key) { mutableStateOf(initial?.sshEnabled ?: false) }
    var sshHost by rememberSaveable(key) { mutableStateOf(initial?.sshHost ?: "") }
    var sshPort by rememberSaveable(key) { mutableStateOf((initial?.sshPort ?: ConnectionProfile.DEFAULT_SSH_PORT).toString()) }
    var sshUsername by rememberSaveable(key) { mutableStateOf(initial?.sshUsername ?: "") }
    var sshAuthKey by rememberSaveable(key) { mutableStateOf((initial?.sshAuthMode ?: SshAuthMode.PASSWORD).key) }
    var sshSavePassword by rememberSaveable(key) { mutableStateOf(initial?.sshSavePassword ?: false) }
    var sshSavePassphrase by rememberSaveable(key) { mutableStateOf(initial?.sshSavePassphrase ?: false) }
    var sshHostKeyFingerprint by rememberSaveable(key) { mutableStateOf(initial?.sshHostKeyFingerprint) }
    var keyRemoved by rememberSaveable(key) { mutableStateOf(false) }
    var pendingKeyText by remember(key) { mutableStateOf<String?>(null) }
    var pendingKeyName by remember(key) { mutableStateOf<String?>(null) }
    // Private-key text lives only for this editing session: dropped on dispose so a
    // rotation or back navigation does not keep the plaintext reachable.
    DisposableEffect(key) {
        onDispose {
            pendingKeyText = null
            pendingKeyName = null
        }
    }
    var error by rememberSaveable(key) { mutableStateOf<String?>(null) }

    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "ssh-key"
                val bytes = readLimited(context, uri, MAX_KEY_BYTES + 1)
                if (bytes == null) {
                    error = "Could not read the selected key file"
                } else if (bytes.size > MAX_KEY_BYTES) {
                    error = "The selected key file is too large"
                } else {
                    val text = String(bytes, Charsets.UTF_8)
                    if (!text.contains("PRIVATE KEY") && !text.contains("PuTTY-User-Key-File-")) {
                        error = "That file does not look like an SSH private key"
                    } else {
                        pendingKeyText = text
                        pendingKeyName = displayName
                        keyRemoved = false
                        error = null
                    }
                }
            } catch (_: Throwable) {
                error = "Could not read the selected key file"
            }
        }
    }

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
            label = { Text("VNC host (or host as seen from the SSH server)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profileHost"),
        )
        OutlinedTextField(
            value = port,
            onValueChange = { value -> port = value.filter(Char::isDigit).take(5); error = null },
            label = { Text("VNC port") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth().testTag("profilePort"),
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Username (VNC/ARD, optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("profileUsername"),
        )

        Text("Encryption", style = MaterialTheme.typography.titleMedium)
        SecurityPolicy.ordered.forEach { policy ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { securityKey = policy.key; error = null }
                    .testTag("security-${policy.key}"),
            ) {
                RadioButton(
                    selected = securityKey == policy.key,
                    onClick = { securityKey = policy.key; error = null },
                )
                Column(Modifier.padding(start = 4.dp)) {
                    Text(policy.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        when (policy) {
                            SecurityPolicy.ENCRYPTED_ONLY -> "Refuse plain VNC; only TLS/VeNCrypt is allowed."
                            SecurityPolicy.PREFER_ENCRYPTED -> "Use TLS/VeNCrypt when offered, otherwise fall back to plain VNC."
                            SecurityPolicy.ALLOW_UNENCRYPTED -> "Allow plain VNC even if the server offers encryption."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }

        Text(
            "Clipboard sharing",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            "Basic Latin-1 clipboard text only, and only in the direction you choose. Off by default; avoid on unencrypted connections.",
            style = MaterialTheme.typography.bodySmall,
        )
        Column(
            modifier = Modifier.selectableGroup().testTag("clipboardPolicyGroup"),
        ) {
            ClipboardPolicy.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = clipboardPolicyKey == mode.key,
                            onClick = { clipboardPolicyKey = mode.key },
                            role = Role.RadioButton,
                        )
                        .testTag("clipboardPolicy_${mode.key}")
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(
                        selected = clipboardPolicyKey == mode.key,
                        onClick = null,
                    )
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }
        SettingRow(
            checked = saveVncPassword,
            onCheckedChange = { saveVncPassword = it },
            label = "Save VNC password",
            description = "Optional. When you enter the password while connecting it is stored encrypted in DataStore.",
            tag = "saveVncPassword",
        )
        SettingRow(
            checked = requireBiometric,
            onCheckedChange = { requireBiometric = it },
            label = "Require biometric or device unlock for saved secrets",
            description = "Ask before using a saved VNC password, SSH password, key or passphrase.",
            tag = "requireBiometric",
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

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { sshEnabled = !sshEnabled; error = null }
                .testTag("sshEnabled"),
        ) {
            Checkbox(checked = sshEnabled, onCheckedChange = { sshEnabled = it; error = null })
            Column(Modifier.padding(start = 4.dp)) {
                Text("Connect through an SSH tunnel", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Uses sshj to forward a loopback-only local port to the VNC host as seen from the SSH server.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        if (sshEnabled) {
            OutlinedTextField(
                value = sshHost,
                onValueChange = { sshHost = it; error = null },
                label = { Text("SSH host (blank = VNC host)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profileSshHost"),
            )
            OutlinedTextField(
                value = sshPort,
                onValueChange = { value -> sshPort = value.filter(Char::isDigit).take(5); error = null },
                label = { Text("SSH port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("profileSshPort"),
            )
            OutlinedTextField(
                value = sshUsername,
                onValueChange = { sshUsername = it; error = null },
                label = { Text("SSH username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profileSshUsername"),
            )
            Text("SSH authentication", style = MaterialTheme.typography.titleMedium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { sshAuthKey = SshAuthMode.PASSWORD.key; error = null }
                    .testTag("sshAuth-password"),
            ) {
                RadioButton(
                    selected = sshAuthKey == SshAuthMode.PASSWORD.key,
                    onClick = { sshAuthKey = SshAuthMode.PASSWORD.key; error = null },
                )
                Text("Password", modifier = Modifier.padding(start = 4.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { sshAuthKey = SshAuthMode.KEY.key; error = null }
                    .testTag("sshAuth-key"),
            ) {
                RadioButton(
                    selected = sshAuthKey == SshAuthMode.KEY.key,
                    onClick = { sshAuthKey = SshAuthMode.KEY.key; error = null },
                )
                Text("Private key (OpenSSH, ECDSA, RSA; Ed25519 with passphrase supported)", modifier = Modifier.padding(start = 4.dp))
            }

            if (sshAuthKey == SshAuthMode.PASSWORD.key) {
                SettingRow(
                    checked = sshSavePassword,
                    onCheckedChange = { sshSavePassword = it },
                    label = "Save SSH password",
                    description = "When you enter the SSH password on connect it is stored encrypted in DataStore.",
                    tag = "sshSavePassword",
                )
            } else {
                val existingKey = initial?.sshKeyRef
                val hasKey = pendingKeyText != null || (!keyRemoved && existingKey != null)
                Text(
                    when {
                        pendingKeyName != null -> "Selected key: $pendingKeyName (will be stored encrypted on save)"
                        hasKey -> "Saved key: ${initial?.sshKeyName ?: "imported key"} (encrypted)"
                        else -> "No SSH private key imported yet"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("sshKeyStatus"),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { keyPicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("importSshKey"),
                    ) { Text(if (hasKey) "Replace key" else "Import key") }
                    if (hasKey) {
                        Spacer(Modifier.padding(start = 6.dp))
                        TextButton(
                            onClick = {
                                pendingKeyText = null
                                pendingKeyName = null
                                keyRemoved = true
                                error = null
                            },
                            modifier = Modifier.testTag("removeSshKey"),
                        ) { Text("Remove key") }
                    }
                }
                SettingRow(
                    checked = sshSavePassphrase,
                    onCheckedChange = { sshSavePassphrase = it },
                    label = "Save key passphrase",
                    description = "When you enter the passphrase on connect it is stored encrypted in DataStore.",
                    tag = "sshSavePassphrase",
                )
            }

            if (sshHostKeyFingerprint != null) {
                Text(
                    "Trusted SSH host key: $sshHostKeyFingerprint",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("sshHostKeyFingerprint"),
                )
                TextButton(
                    onClick = { sshHostKeyFingerprint = null; error = null },
                    modifier = Modifier.testTag("forgetSshHostKey"),
                ) { Text("Forget SSH host key (trust the next key)") }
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
                    val parsedPort = port.toIntOrNull() ?: 0
                    val parsedSshPort = sshPort.toIntOrNull() ?: 0
                    val initialHost = initial?.host?.trim().orEmpty()
                    val initialSshHost = initial?.sshHost?.trim().orEmpty().ifEmpty { initialHost }
                    val newSshHost = sshHost.trim()
                    val effectiveSshHost = newSshHost.ifEmpty { host.trim() }
                    val hostChanged = !isNew && (initialHost != host.trim() || initial?.port != parsedPort)
                    val sshChanged = !isNew && (initialSshHost != effectiveSshHost || initial?.sshPort != parsedSshPort)
                    val existingKeyRef = initial?.sshKeyRef
                    val keyRef = when {
                        pendingKeyText != null -> existingKeyRef ?: "pending-$key"
                        keyRemoved -> null
                        else -> existingKeyRef
                    }
                    val keyName = when {
                        pendingKeyName != null -> pendingKeyName
                        keyRemoved -> null
                        else -> initial?.sshKeyName
                    }
                    val validationProfile = ConnectionProfile(
                        id = if (isNew) 0L else initial.id,
                        name = name,
                        host = host,
                        port = parsedPort,
                        username = username,
                        quality = qualityKey,
                        security = securityKey,
                        clipboardPolicy = clipboardPolicyKey,
                        clipboardEnabled = clipboardPolicyKey == ClipboardPolicy.BIDIRECTIONAL.key,
                        saveVncPassword = saveVncPassword,
                        requireBiometric = requireBiometric,
                        sshEnabled = sshEnabled,
                        sshHost = sshHost,
                        sshPort = parsedSshPort,
                        sshUsername = sshUsername,
                        sshAuth = sshAuthKey,
                        sshSavePassword = sshSavePassword,
                        sshSavePassphrase = sshSavePassphrase,
                        sshKeyRef = keyRef,
                        sshKeyName = keyName,
                    )
                    val problem = repository.validate(validationProfile) ?: when {
                        sshEnabled && sshAuthKey == SshAuthMode.KEY.key && pendingKeyText == null &&
                            (keyRemoved || existingKeyRef == null) -> "Import an SSH private key for this profile"
                        else -> null
                    }
                    if (problem != null) {
                        error = problem
                    } else {
                        val importedKey = pendingKeyText
                        val importedKeyName = pendingKeyName
                        scope.launch(Dispatchers.IO) {
                            try {
                                var profile = ConnectionProfile(
                                    id = if (isNew) 0L else initial.id,
                                    name = name,
                                    host = host,
                                    port = parsedPort,
                                    username = username,
                                    quality = qualityKey,
                                    lastUsedAt = initial?.lastUsedAt ?: 0L,
                                    thumbnailPath = initial?.thumbnailPath,
                                    security = securityKey,
                                    clipboardPolicy = clipboardPolicyKey,
                        clipboardEnabled = clipboardPolicyKey == ClipboardPolicy.BIDIRECTIONAL.key,
                                    saveVncPassword = saveVncPassword,
                                    vncPasswordRef = initial?.vncPasswordRef,
                                    certFingerprint = if (hostChanged) null else initial?.certFingerprint,
                                    requireBiometric = requireBiometric,
                                    sshEnabled = sshEnabled,
                                    sshHost = sshHost,
                                    sshPort = parsedSshPort,
                                    sshUsername = sshUsername,
                                    sshAuth = sshAuthKey,
                                    sshSavePassword = sshSavePassword,
                                    sshPasswordRef = initial?.sshPasswordRef,
                                    sshKeyRef = if (importedKey != null) existingKeyRef else keyRef,
                                    sshKeyName = keyName,
                                    sshSavePassphrase = sshSavePassphrase,
                                    sshKeyPassphraseRef = initial?.sshKeyPassphraseRef,
                                    sshHostKeyFingerprint = if (sshChanged) null else sshHostKeyFingerprint,
                                )
                                val id = repository.save(profile)
                                profile = profile.copy(id = id)
                                if (importedKey != null) {
                                    val ref = SecretsRepository.sshKeyKey(id)
                                    if (secrets == null || !secrets.put(ref, importedKey)) {
                                        withContext(Dispatchers.Main) {
                                            error = "Could not store the SSH key in encrypted storage (device keystore unavailable)."
                                        }
                                        return@launch
                                    }
                                    profile = profile.copy(
                                        sshKeyRef = ref,
                                        sshKeyName = importedKeyName,
                                        sshKeyPassphraseRef = null,
                                        sshSavePassphrase = false,
                                    )
                                    repository.save(profile)
                                    if (existingKeyRef != null && existingKeyRef != ref) secrets.remove(existingKeyRef)
                                    secrets.removeAll(listOf(SecretsRepository.sshPassphraseKey(id)))
                                } else if (keyRemoved && existingKeyRef != null) {
                                    secrets?.remove(existingKeyRef)
                                    secrets?.removeAll(listOf(SecretsRepository.sshPassphraseKey(id)))
                                    profile = profile.copy(sshKeyRef = null, sshKeyName = null, sshKeyPassphraseRef = null, sshSavePassphrase = false)
                                    repository.save(profile)
                                }
                                val oldVncRef = initial?.vncPasswordRef
                                if (!saveVncPassword && oldVncRef != null) {
                                    secrets?.remove(oldVncRef)
                                    profile = profile.copy(vncPasswordRef = null)
                                    repository.save(profile)
                                }
                                val oldSshPasswordRef = initial?.sshPasswordRef
                                if (!sshSavePassword && oldSshPasswordRef != null) {
                                    secrets?.remove(oldSshPasswordRef)
                                    profile = profile.copy(sshPasswordRef = null)
                                    repository.save(profile)
                                }
                                val oldPassphraseRef = initial?.sshKeyPassphraseRef
                                if (!sshSavePassphrase && importedKey == null && oldPassphraseRef != null && !keyRemoved) {
                                    secrets?.remove(oldPassphraseRef)
                                    profile = profile.copy(sshKeyPassphraseRef = null)
                                    repository.save(profile)
                                }
                                withContext(Dispatchers.Main) {
                                    // Drop the imported key text once it is in encrypted storage.
                                    pendingKeyText = null
                                    pendingKeyName = null
                                    onDone()
                                }
                            } catch (t: Throwable) {
                                withContext(Dispatchers.Main) {
                                    error = t.message ?: "Could not save the profile"
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("saveProfile"),
            ) { Text("Save") }
            Spacer(Modifier.weight(1f))
            if (!isNew) {
                TextButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val refs = initial?.secretRefs().orEmpty()
                            repository.delete(initial!!.id)
                            if (secrets != null) secrets.removeAll(refs)
                            withContext(Dispatchers.Main) { onDone() }
                        }
                    },
                    modifier = Modifier.testTag("profileDelete"),
                ) { Text("Delete") }
            }
            TextButton(onClick = onDone, modifier = Modifier.testTag("profileCancel")) { Text("Cancel") }
        }

        Text(
            "Passwords, SSH key passphrases and private keys are never stored in plain files. They are kept in " +
                "encrypted DataStore storage (Tink with an Android Keystore key) only when you choose to save them. " +
                "Saved VNC passwords are optional.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun SettingRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    description: String,
    tag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .testTag(tag),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(Modifier.padding(start = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Throwable) {
        null
    }
}

private fun readLimited(context: Context, uri: Uri, limit: Int): ByteArray? {
    val stream = context.contentResolver.openInputStream(uri) ?: return null
    return stream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (out.size() < limit) {
            val toRead = minOf(buffer.size, limit - out.size())
            val read = input.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
        }
        out.toByteArray()
    }
}
