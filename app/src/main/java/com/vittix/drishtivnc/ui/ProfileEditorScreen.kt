package com.vittix.drishtivnc.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.R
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
import java.util.UUID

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
    val errorReadKey = stringResource(R.string.profile_error_read_key)
    val errorKeyTooLarge = stringResource(R.string.profile_error_key_too_large)
    val errorNotKeyFile = stringResource(R.string.profile_error_not_key_file)
    val errorMissingSshKey = stringResource(R.string.profile_error_missing_ssh_key)
    val errorStoreKey = stringResource(R.string.profile_error_store_key)
    val errorSave = stringResource(R.string.profile_error_save)
    // Credential and private-key entry must never appear in screenshots or recents.
    SecureScreen()
    val isNew = initial == null || initial.id == 0L
    val key = initial?.id ?: 0L
    val density = LocalDensity.current

    // Non-secret form state only. Credentials, key text and passphrases never
    // enter rememberSaveable, state-restoration bundles or navigation arguments.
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
    var advancedExpanded by rememberSaveable(key) { mutableStateOf(advancedSectionExpandedByDefault(initial)) }
    var error by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var attemptedSave by rememberSaveable(key) { mutableStateOf(false) }
    // In-flight state must not survive rotation: the old composition's coroutine
    // scope is cancelled, so restoring `true` would leave the editor disabled.
    var saving by remember(key) { mutableStateOf(false) }

    // Private-key text lives only for this editing session: dropped on dispose so a
    // rotation or back navigation does not keep the plaintext reachable.
    DisposableEffect(key) {
        onDispose {
            pendingKeyText = null
            pendingKeyName = null
        }
    }

    val keyPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val displayName = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "ssh-key"
                val bytes = readLimited(context, uri, MAX_KEY_BYTES + 1)
                if (bytes == null) {
                    error = errorReadKey
                } else if (bytes.size > MAX_KEY_BYTES) {
                    error = errorKeyTooLarge
                } else {
                    val text = String(bytes, Charsets.UTF_8)
                    if (!text.contains("PRIVATE KEY") && !text.contains("PuTTY-User-Key-File-")) {
                        error = errorNotKeyFile
                    } else {
                        pendingKeyText = text
                        pendingKeyName = displayName
                        keyRemoved = false
                        error = null
                    }
                }
            } catch (_: Throwable) {
                error = errorReadKey
            }
        }
    }

    val draft = ProfileEditorDraft(
        name = name,
        host = host,
        port = port,
        username = username,
        qualityKey = qualityKey,
        securityKey = securityKey,
        clipboardPolicyKey = clipboardPolicyKey,
        saveVncPassword = saveVncPassword,
        requireBiometric = requireBiometric,
        sshEnabled = sshEnabled,
        sshHost = sshHost,
        sshPort = sshPort,
        sshUsername = sshUsername,
        sshAuthKey = sshAuthKey,
        sshSavePassword = sshSavePassword,
        sshSavePassphrase = sshSavePassphrase,
    )
    val errorField = if (shouldShowValidation(attemptedSave, error)) profileFieldForError(error) else null
    val errorFor: (ProfileEditorField) -> String? = { field -> error?.takeIf { errorField == field } }

    val focusRequesters = remember(key) {
        ProfileEditorField.entries.associateWith { FocusRequester() }
    }
    val bringRequesters = remember(key) {
        ProfileEditorField.entries.associateWith { BringIntoViewRequester() }
    }
    LaunchedEffect(error) {
        val message = error ?: return@LaunchedEffect
        val field = profileFieldForError(message) ?: return@LaunchedEffect
        runCatching { bringRequesters[field]?.bringIntoView() }
        runCatching { focusRequesters[field]?.requestFocus() }
    }

    fun submit() {
        if (saving) return
        attemptedSave = true
        error = null
        val parsedPort = draft.parsedPort
        val parsedSshPort = draft.parsedSshPort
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
        val validationProfile = draft.toProfile(
            id = if (isNew) 0L else initial.id,
            sshKeyRef = keyRef,
            sshKeyName = keyName,
        )
        val problem = repository.validate(validationProfile) ?: when {
            sshEnabled && sshAuthKey == SshAuthMode.KEY.key && pendingKeyText == null &&
                (keyRemoved || existingKeyRef == null) -> errorMissingSshKey
            else -> null
        }
        if (problem != null) {
            error = problem
            return
        }
        // Snapshot every value the background save needs so edits made while the
        // write is in flight cannot change what is persisted or cleared.
        val importedKey = pendingKeyText
        val importedKeyName = pendingKeyName
        val removeKeyNow = keyRemoved
        val saveVncPasswordNow = draft.saveVncPassword
        val sshSavePasswordNow = draft.sshSavePassword
        val sshSavePassphraseNow = draft.sshSavePassphrase
        val hostKeyFingerprintNow = sshHostKeyFingerprint
        // An existing profile can already own the standard key slot. Stage a
        // replacement under a distinct ref so a failed profile write cannot
        // destroy the old key or leave the profile pointing at an unsaved key.
        val replacementKeyRef = if (!isNew && importedKey != null) {
            val standardRef = SecretsRepository.sshKeyKey(initial.id)
            if (existingKeyRef == standardRef) "$standardRef-${UUID.randomUUID()}" else standardRef
        } else {
            null
        }
        saving = true
        scope.launch(Dispatchers.IO) {
            var stagedKeyRef: String? = null
            var profileSavedWithStagedKey = false
            try {
                if (importedKey != null && !isNew) {
                    val ref = replacementKeyRef!!
                    if (secrets == null || !secrets.put(ref, importedKey)) {
                        withContext(Dispatchers.Main) {
                            saving = false
                            error = errorStoreKey
                        }
                        return@launch
                    }
                    stagedKeyRef = ref
                }
                var profile = draft.toProfile(
                    id = if (isNew) 0L else initial.id,
                    lastUsedAt = initial?.lastUsedAt ?: 0L,
                    thumbnailPath = initial?.thumbnailPath,
                    certFingerprint = if (hostChanged) null else initial?.certFingerprint,
                    vncPasswordRef = initial?.vncPasswordRef,
                    sshPasswordRef = initial?.sshPasswordRef,
                    sshKeyRef = when {
                        importedKey != null && isNew -> existingKeyRef
                        importedKey != null -> stagedKeyRef
                        else -> keyRef
                    },
                    sshKeyName = if (importedKey != null && !isNew) importedKeyName else keyName,
                    sshKeyPassphraseRef = if (importedKey != null && !isNew) null else initial?.sshKeyPassphraseRef,
                    sshHostKeyFingerprint = if (sshChanged) null else hostKeyFingerprintNow,
                )
                if (importedKey != null && !isNew) {
                    profile = profile.copy(sshSavePassphrase = false)
                }
                val id = repository.save(profile)
                profile = profile.copy(id = id)
                if (importedKey != null) {
                    val ref = SecretsRepository.sshKeyKey(id)
                    if (isNew) {
                        if (secrets == null || !secrets.put(ref, importedKey)) {
                            // Roll back the just-inserted row so a retry cannot create
                            // a duplicate profile when encrypted storage is unavailable.
                            runCatching { repository.delete(id) }
                            withContext(Dispatchers.Main) {
                                saving = false
                                error = errorStoreKey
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
                    } else {
                        profileSavedWithStagedKey = true
                        profile = profile.copy(
                            sshKeyRef = stagedKeyRef,
                            sshKeyName = importedKeyName,
                            sshKeyPassphraseRef = null,
                            sshSavePassphrase = false,
                        )
                    }
                    if (existingKeyRef != null && existingKeyRef != profile.sshKeyRef) secrets?.remove(existingKeyRef)
                    secrets?.removeAll(listOf(SecretsRepository.sshPassphraseKey(id)))
                } else if (removeKeyNow && existingKeyRef != null) {
                    secrets?.remove(existingKeyRef)
                    secrets?.removeAll(listOf(SecretsRepository.sshPassphraseKey(id)))
                    profile = profile.copy(sshKeyRef = null, sshKeyName = null, sshKeyPassphraseRef = null, sshSavePassphrase = false)
                    repository.save(profile)
                }
                val oldVncRef = initial?.vncPasswordRef
                if (!saveVncPasswordNow && oldVncRef != null) {
                    secrets?.remove(oldVncRef)
                    profile = profile.copy(vncPasswordRef = null)
                    repository.save(profile)
                }
                val oldSshPasswordRef = initial?.sshPasswordRef
                if (!sshSavePasswordNow && oldSshPasswordRef != null) {
                    secrets?.remove(oldSshPasswordRef)
                    profile = profile.copy(sshPasswordRef = null)
                    repository.save(profile)
                }
                val oldPassphraseRef = initial?.sshKeyPassphraseRef
                if (!sshSavePassphraseNow && importedKey == null && oldPassphraseRef != null && !removeKeyNow) {
                    secrets?.remove(oldPassphraseRef)
                    profile = profile.copy(sshKeyPassphraseRef = null)
                    repository.save(profile)
                }
                withContext(Dispatchers.Main) {
                    // Drop the imported key text once it is in encrypted storage.
                    pendingKeyText = null
                    pendingKeyName = null
                    saving = false
                    onDone()
                }
            } catch (t: Throwable) {
                if (profileSavedWithStagedKey) {
                    if (existingKeyRef != null && existingKeyRef != stagedKeyRef) {
                        secrets?.remove(existingKeyRef)
                    }
                    initial?.id?.let { id ->
                        secrets?.removeAll(listOf(SecretsRepository.sshPassphraseKey(id)))
                    }
                } else if (stagedKeyRef != null) {
                    secrets?.remove(stagedKeyRef)
                }
                if (t is kotlinx.coroutines.CancellationException) throw t
                withContext(Dispatchers.Main) {
                    saving = false
                    error = t.message ?: errorSave
                }
            }
        }
    }

    val existingKey = initial?.sshKeyRef
    val hasSavedKey = existingKey != null && !keyRemoved
    val hasKey = pendingKeyText != null || hasSavedKey
    val vncCredential = vncCredentialState(initial?.vncPasswordRef != null, saveVncPassword)
    val sshKeyState = sshKeyCredentialState(
        hasSavedKey = existingKey != null,
        hasPendingKey = pendingKeyText != null,
        keyRemoved = keyRemoved,
    )
    val clipboardMode = draft.parsedClipboardPolicy
    val passwordSummary = stringResource(
        when (vncCredential) {
            VncCredentialState.KEPT -> R.string.profile_advanced_summary_password_kept
            VncCredentialState.WILL_SAVE -> R.string.profile_advanced_summary_password_will_save
            VncCredentialState.WILL_REMOVE -> R.string.profile_advanced_summary_password_will_remove
            VncCredentialState.NONE -> R.string.profile_advanced_summary_password_not_saved
        },
    )
    val advancedSummary = stringResource(
        R.string.profile_advanced_summary,
        if (clipboardMode == ClipboardPolicy.DISABLED) {
            stringResource(R.string.profile_advanced_summary_clipboard_off)
        } else {
            stringResource(R.string.profile_advanced_summary_clipboard_on, clipboardMode.label)
        },
        passwordSummary,
    )
    val advancedStateDescription = stringResource(
        if (advancedExpanded) R.string.profile_section_expanded else R.string.profile_section_collapsed,
    )

    // On its side a phone has no height for a button bar above the keyboard:
    // the actions move into the title row, where Close replaces Cancel.
    val short = AdaptiveLayout.isShort(rememberAvailableHeightDp())
    val errorBanner: @Composable () -> Unit = {
        error?.let { message -> DrishtiErrorBanner(message = message, testTag = "profileError") }
    }
    val saveButton: @Composable (Modifier) -> Unit = { modifier ->
        DrishtiPrimaryButton(
            text = stringResource(if (saving) R.string.profile_actions_saving else R.string.profile_actions_save),
            onClick = { submit() },
            enabled = !saving,
            testTag = "saveProfile",
            modifier = modifier,
        )
    }
    val deleteButton: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(
            onClick = {
                if (saving) return@TextButton
                scope.launch(Dispatchers.IO) {
                    val existing = initial ?: return@launch
                    val refs = existing.secretRefs()
                    repository.delete(existing.id)
                    if (secrets != null) secrets.removeAll(refs)
                    withContext(Dispatchers.Main) { onDone() }
                }
            },
            enabled = !saving,
            modifier = modifier.heightIn(min = 48.dp).testTag("profileDelete"),
        ) {
            Text(
                text = stringResource(R.string.profile_actions_delete),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = PROFILE_EDITOR_MAX_WIDTH_DP.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = DrishtiSpacing.sm, end = DrishtiSpacing.lg, top = DrishtiSpacing.sm),
            ) {
                DrishtiIconButton(
                    icon = DrishtiIcons.Close,
                    contentDescription = stringResource(R.string.profile_back),
                    onClick = { if (!saving) onDone() },
                    enabled = !saving,
                    testTag = "profileBack",
                )
                Spacer(Modifier.width(DrishtiSpacing.sm))
                Text(
                    text = stringResource(if (isNew) R.string.profile_title_new else R.string.profile_title_edit),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (short) {
                    if (!isNew) deleteButton(Modifier)
                    saveButton(Modifier)
                }
            }
            if (short && error != null) {
                Box(Modifier.padding(horizontal = DrishtiSpacing.lg, vertical = DrishtiSpacing.xs)) { errorBanner() }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = DrishtiSpacing.lg, vertical = DrishtiSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.lg),
            ) {
                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_connection),
                    icon = DrishtiIcons.Server,
                ) {
                    ProfileTextField(
                        value = name,
                        onValueChange = { name = it; error = null },
                        label = stringResource(R.string.profile_name_label),
                        supporting = stringResource(R.string.profile_name_supporting),
                        required = true,
                        hintRequired = stringResource(R.string.profile_required),
                        hintOptional = stringResource(R.string.profile_optional),
                        error = errorFor(ProfileEditorField.NAME),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        focusRequester = focusRequesters.getValue(ProfileEditorField.NAME),
                        bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.NAME),
                        modifier = Modifier.testTag("profileName"),
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val sideBySide = profileHostPortSideBySide(maxWidth.value, density.fontScale)
                        if (sideBySide) {
                            Row(horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md)) {
                                ProfileTextField(
                                    value = host,
                                    onValueChange = { host = it; error = null },
                                    label = stringResource(R.string.profile_host_label),
                                    supporting = stringResource(R.string.profile_host_supporting),
                                    required = true,
                                    hintRequired = stringResource(R.string.profile_required),
                                    hintOptional = stringResource(R.string.profile_optional),
                                    error = errorFor(ProfileEditorField.HOST),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Next,
                                    ),
                                    focusRequester = focusRequesters.getValue(ProfileEditorField.HOST),
                                    bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.HOST),
                                    modifier = Modifier.weight(2f).testTag("profileHost"),
                                )
                                ProfileTextField(
                                    value = port,
                                    onValueChange = { value -> port = value.filter(Char::isDigit).take(5); error = null },
                                    label = stringResource(R.string.profile_port_label),
                                    supporting = stringResource(R.string.profile_port_supporting),
                                    required = true,
                                    hintRequired = stringResource(R.string.profile_required),
                                    hintOptional = stringResource(R.string.profile_optional),
                                    error = errorFor(ProfileEditorField.PORT),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next,
                                    ),
                                    focusRequester = focusRequesters.getValue(ProfileEditorField.PORT),
                                    bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.PORT),
                                    modifier = Modifier.weight(1f).testTag("profilePort"),
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md)) {
                                ProfileTextField(
                                    value = host,
                                    onValueChange = { host = it; error = null },
                                    label = stringResource(R.string.profile_host_label),
                                    supporting = stringResource(R.string.profile_host_supporting),
                                    required = true,
                                    hintRequired = stringResource(R.string.profile_required),
                                    hintOptional = stringResource(R.string.profile_optional),
                                    error = errorFor(ProfileEditorField.HOST),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Uri,
                                        imeAction = ImeAction.Next,
                                    ),
                                    focusRequester = focusRequesters.getValue(ProfileEditorField.HOST),
                                    bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.HOST),
                                    modifier = Modifier.testTag("profileHost"),
                                )
                                ProfileTextField(
                                    value = port,
                                    onValueChange = { value -> port = value.filter(Char::isDigit).take(5); error = null },
                                    label = stringResource(R.string.profile_port_label),
                                    supporting = stringResource(R.string.profile_port_supporting),
                                    required = true,
                                    hintRequired = stringResource(R.string.profile_required),
                                    hintOptional = stringResource(R.string.profile_optional),
                                    error = errorFor(ProfileEditorField.PORT),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next,
                                    ),
                                    focusRequester = focusRequesters.getValue(ProfileEditorField.PORT),
                                    bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.PORT),
                                    modifier = Modifier.testTag("profilePort"),
                                )
                            }
                        }
                    }
                }

                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_authentication),
                    icon = DrishtiIcons.Person,
                ) {
                    ProfileTextField(
                        value = username,
                        onValueChange = { username = it; error = null },
                        label = stringResource(R.string.profile_username_label),
                        supporting = stringResource(R.string.profile_username_supporting),
                        required = false,
                        hintRequired = stringResource(R.string.profile_required),
                        hintOptional = stringResource(R.string.profile_optional),
                        error = null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.testTag("profileUsername"),
                    )
                    Text(
                        text = stringResource(R.string.profile_password_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProfileSwitchRow(
                        checked = saveVncPassword,
                        onCheckedChange = { saveVncPassword = it; error = null },
                        label = stringResource(R.string.profile_save_vnc_password),
                        description = stringResource(R.string.profile_save_vnc_password_supporting),
                        testTag = "saveVncPassword",
                    )
                    when (vncCredential) {
                        VncCredentialState.KEPT -> ProfileSupportingText(
                            text = stringResource(R.string.profile_credential_kept),
                            state = stringResource(R.string.profile_credential_kept),
                            testTag = "vncCredentialState",
                        )
                        VncCredentialState.WILL_SAVE -> ProfileSupportingText(
                            text = stringResource(R.string.profile_credential_will_save),
                            state = stringResource(R.string.profile_credential_will_save),
                            testTag = "vncCredentialState",
                        )
                        VncCredentialState.WILL_REMOVE -> ProfileSupportingText(
                            text = stringResource(R.string.profile_credential_will_remove),
                            state = stringResource(R.string.profile_credential_will_remove),
                            testTag = "vncCredentialState",
                        )
                        VncCredentialState.NONE -> Unit
                    }
                    ProfileSwitchRow(
                        checked = requireBiometric,
                        onCheckedChange = { requireBiometric = it; error = null },
                        label = stringResource(R.string.profile_require_biometric),
                        description = stringResource(R.string.profile_require_biometric_supporting),
                        testTag = "requireBiometric",
                    )
                }

                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_security),
                    icon = DrishtiIcons.Shield,
                ) {
                    Text(
                        text = stringResource(R.string.profile_security_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.profile_security_supporting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProfileRadioGroup {
                        SecurityPolicy.ordered.forEach { policy ->
                            ProfileRadioRow(
                                label = policy.label,
                                supporting = stringResource(
                                    when (policy) {
                                        SecurityPolicy.ENCRYPTED_ONLY ->
                                            R.string.profile_security_encrypted_only_supporting
                                        SecurityPolicy.PREFER_ENCRYPTED ->
                                            R.string.profile_security_prefer_supporting
                                        SecurityPolicy.ALLOW_UNENCRYPTED ->
                                            R.string.profile_security_allow_supporting
                                    },
                                ),
                                selected = securityKey == policy.key,
                                onClick = { securityKey = policy.key; error = null },
                                modifier = Modifier.testTag("security-${policy.key}"),
                            )
                        }
                    }
                }

                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_ssh),
                    icon = DrishtiIcons.Key,
                    summary = stringResource(
                        if (sshEnabled) R.string.profile_ssh_summary_on else R.string.profile_ssh_summary_off,
                    ),
                ) {
                    ProfileSwitchRow(
                        checked = sshEnabled,
                        onCheckedChange = { sshEnabled = it; error = null },
                        label = stringResource(R.string.profile_ssh_enable),
                        description = stringResource(R.string.profile_ssh_enable_supporting),
                        testTag = "sshEnabled",
                    )
                    if (sshEnabled) {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val sideBySide = profileHostPortSideBySide(maxWidth.value, density.fontScale)
                            if (sideBySide) {
                                Row(horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md)) {
                                    ProfileTextField(
                                        value = sshHost,
                                        onValueChange = { sshHost = it; error = null },
                                        label = stringResource(R.string.profile_ssh_host_label),
                                        supporting = stringResource(R.string.profile_ssh_host_supporting),
                                        required = false,
                                        hintRequired = stringResource(R.string.profile_required),
                                        hintOptional = stringResource(R.string.profile_optional),
                                        error = errorFor(ProfileEditorField.SSH_HOST),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Next,
                                        ),
                                        focusRequester = focusRequesters.getValue(ProfileEditorField.SSH_HOST),
                                        bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.SSH_HOST),
                                        modifier = Modifier.weight(2f).testTag("profileSshHost"),
                                    )
                                    ProfileTextField(
                                        value = sshPort,
                                        onValueChange = { value -> sshPort = value.filter(Char::isDigit).take(5); error = null },
                                        label = stringResource(R.string.profile_ssh_port_label),
                                        supporting = null,
                                        required = true,
                                        hintRequired = stringResource(R.string.profile_required),
                                        hintOptional = stringResource(R.string.profile_optional),
                                        error = errorFor(ProfileEditorField.SSH_PORT),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Next,
                                        ),
                                        focusRequester = focusRequesters.getValue(ProfileEditorField.SSH_PORT),
                                        bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.SSH_PORT),
                                        modifier = Modifier.weight(1f).testTag("profileSshPort"),
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md)) {
                                    ProfileTextField(
                                        value = sshHost,
                                        onValueChange = { sshHost = it; error = null },
                                        label = stringResource(R.string.profile_ssh_host_label),
                                        supporting = stringResource(R.string.profile_ssh_host_supporting),
                                        required = false,
                                        hintRequired = stringResource(R.string.profile_required),
                                        hintOptional = stringResource(R.string.profile_optional),
                                        error = errorFor(ProfileEditorField.SSH_HOST),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Uri,
                                            imeAction = ImeAction.Next,
                                        ),
                                        focusRequester = focusRequesters.getValue(ProfileEditorField.SSH_HOST),
                                        bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.SSH_HOST),
                                        modifier = Modifier.testTag("profileSshHost"),
                                    )
                                    ProfileTextField(
                                        value = sshPort,
                                        onValueChange = { value -> sshPort = value.filter(Char::isDigit).take(5); error = null },
                                        label = stringResource(R.string.profile_ssh_port_label),
                                        supporting = null,
                                        required = true,
                                        hintRequired = stringResource(R.string.profile_required),
                                        hintOptional = stringResource(R.string.profile_optional),
                                        error = errorFor(ProfileEditorField.SSH_PORT),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                            imeAction = ImeAction.Next,
                                        ),
                                        focusRequester = focusRequesters.getValue(ProfileEditorField.SSH_PORT),
                                        bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.SSH_PORT),
                                        modifier = Modifier.testTag("profileSshPort"),
                                    )
                                }
                            }
                        }
                        ProfileTextField(
                            value = sshUsername,
                            onValueChange = { sshUsername = it; error = null },
                            label = stringResource(R.string.profile_ssh_username_label),
                            supporting = null,
                            required = true,
                            hintRequired = stringResource(R.string.profile_required),
                            hintOptional = stringResource(R.string.profile_optional),
                            error = errorFor(ProfileEditorField.SSH_USERNAME),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            focusRequester = focusRequesters.getValue(ProfileEditorField.SSH_USERNAME),
                            bringIntoViewRequester = bringRequesters.getValue(ProfileEditorField.SSH_USERNAME),
                            modifier = Modifier.testTag("profileSshUsername"),
                        )
                        Text(
                            text = stringResource(R.string.profile_ssh_auth_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        ProfileRadioGroup {
                            SshAuthMode.entries.forEach { mode ->
                                ProfileRadioRow(
                                    label = mode.label,
                                    supporting = if (mode == SshAuthMode.KEY) {
                                        stringResource(R.string.profile_ssh_auth_key_supporting)
                                    } else {
                                        null
                                    },
                                    selected = sshAuthKey == mode.key,
                                    onClick = { sshAuthKey = mode.key; error = null },
                                    modifier = Modifier.testTag("sshAuth-${mode.key}"),
                                )
                            }
                        }
                        if (sshAuthKey == SshAuthMode.PASSWORD.key) {
                            ProfileSwitchRow(
                                checked = sshSavePassword,
                                onCheckedChange = { sshSavePassword = it },
                                label = stringResource(R.string.profile_ssh_save_password),
                                description = stringResource(R.string.profile_ssh_save_password_supporting),
                                testTag = "sshSavePassword",
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.profile_ssh_key_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val keyStatus = when (sshKeyState) {
                                SshKeyCredentialState.REPLACEMENT ->
                                    stringResource(R.string.profile_ssh_key_pending, pendingKeyName ?: "ssh-key")
                                SshKeyCredentialState.REMOVED ->
                                    stringResource(R.string.profile_ssh_key_removed)
                                SshKeyCredentialState.SAVED ->
                                    stringResource(R.string.profile_ssh_key_saved, initial?.sshKeyName ?: "ssh-key")
                                SshKeyCredentialState.NONE ->
                                    stringResource(R.string.profile_ssh_key_none)
                            }
                            val sshKeyError = errorFor(ProfileEditorField.SSH_KEY)
                            Text(
                                text = keyStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (sshKeyError != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequesters.getValue(ProfileEditorField.SSH_KEY))
                                    .bringIntoViewRequester(bringRequesters.getValue(ProfileEditorField.SSH_KEY))
                                    .testTag("sshKeyStatus")
                                    .semantics {
                                        if (sshKeyError != null) {
                                            stateDescription = sshKeyError
                                        }
                                    },
                            )
                            sshKeyError?.let { message ->
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
                            ) {
                                DrishtiSecondaryButton(
                                    text = stringResource(
                                        if (hasKey) R.string.profile_ssh_replace_key else R.string.profile_ssh_import_key,
                                    ),
                                    onClick = { keyPicker.launch(arrayOf("*/*")) },
                                    testTag = "importSshKey",
                                )
                                if (hasKey) {
                                    TextButton(
                                        onClick = {
                                            pendingKeyText = null
                                            pendingKeyName = null
                                            keyRemoved = true
                                            error = null
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("removeSshKey"),
                                    ) { Text(stringResource(R.string.profile_ssh_remove_key)) }
                                }
                            }
                            ProfileSwitchRow(
                                checked = sshSavePassphrase,
                                onCheckedChange = { sshSavePassphrase = it },
                                label = stringResource(R.string.profile_ssh_save_passphrase),
                                description = stringResource(R.string.profile_ssh_save_passphrase_supporting),
                                testTag = "sshSavePassphrase",
                            )
                        }
                        if (sshHostKeyFingerprint != null) {
                            Text(
                                text = stringResource(R.string.profile_ssh_host_key_trusted, sshHostKeyFingerprint.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("sshHostKeyFingerprint"),
                            )
                            TextButton(
                                onClick = { sshHostKeyFingerprint = null; error = null },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("forgetSshHostKey"),
                            ) { Text(stringResource(R.string.profile_ssh_host_key_forget)) }
                        }
                    }
                }

                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_display),
                    icon = DrishtiIcons.Monitor,
                ) {
                    Text(
                        text = stringResource(R.string.profile_quality_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.profile_quality_supporting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProfileRadioGroup {
                        QualityPreset.entries.forEach { preset ->
                            ProfileRadioRow(
                                label = preset.label,
                                supporting = stringResource(
                                    when (preset) {
                                        QualityPreset.FAST -> R.string.profile_quality_fast_supporting
                                        QualityPreset.BALANCED -> R.string.profile_quality_balanced_supporting
                                        QualityPreset.BEST -> R.string.profile_quality_best_supporting
                                    },
                                ),
                                selected = qualityKey == preset.key,
                                onClick = { qualityKey = preset.key; error = null },
                                modifier = Modifier.testTag("quality-${preset.key}"),
                            )
                        }
                    }
                }

                ProfileSectionCard(
                    title = stringResource(R.string.profile_section_advanced),
                    icon = DrishtiIcons.Copy,
                    expandable = true,
                    expanded = advancedExpanded,
                    onToggle = { advancedExpanded = !advancedExpanded },
                    summary = advancedSummary,
                    expandLabel = stringResource(R.string.profile_advanced_expand),
                    collapseLabel = stringResource(R.string.profile_advanced_collapse),
                    expandedStateDescription = advancedStateDescription,
                ) {
                    Text(
                        text = stringResource(R.string.profile_clipboard_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.profile_clipboard_supporting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProfileRadioGroup(modifier = Modifier.testTag("clipboardPolicyGroup")) {
                        ClipboardPolicy.entries.forEach { mode ->
                            ProfileRadioRow(
                                label = mode.label,
                                selected = clipboardPolicyKey == mode.key,
                                onClick = { clipboardPolicyKey = mode.key; error = null },
                                modifier = Modifier.testTag("clipboardPolicy_${mode.key}"),
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(R.string.profile_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = DrishtiSpacing.xs),
                )
                Spacer(Modifier.heightIn(min = DrishtiSpacing.xs))
            }

            if (!short) {
                HorizontalDivider(color = Color(LocalDrishtiAppColors.current.divider))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DrishtiSpacing.lg, vertical = DrishtiSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
                ) {
                    errorBanner()
                    saveButton(Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
                    ) {
                        DrishtiSecondaryButton(
                            text = stringResource(R.string.profile_actions_cancel),
                            onClick = onDone,
                            enabled = !saving,
                            testTag = "profileCancel",
                            modifier = Modifier.weight(1f),
                        )
                        if (!isNew) deleteButton(Modifier.weight(1f))
                    }
                }
            }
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
