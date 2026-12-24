package com.vittix.drishtivnc.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.vittix.drishtivnc.R
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.session.PromptId
import com.vittix.drishtivnc.session.SessionPrompt
import java.text.DateFormat
import java.util.Date

@Composable
internal fun CertificatePrompt(
    prompt: SessionPrompt.Certificate,
    onTrust: () -> Unit,
    onReject: () -> Unit,
) {
    val cert = prompt.certificate
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var answered by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(prompt) {
        focusRequester.requestFocus()
    }
    Text(
        text = stringResource(
            if (prompt.changed) {
                R.string.session_certificate_changed_title
            } else {
                R.string.session_certificate_trust_title
            },
        ),
        style = MaterialTheme.typography.titleLarge,
        color = if (prompt.changed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .focusRequester(focusRequester)
            .focusable()
            .semantics {
                heading()
                liveRegion = LiveRegionMode.Assertive
            }
            .testTag("certificatePrompt"),
    )
    if (prompt.changed) {
        Text(
            text = stringResource(R.string.session_certificate_changed_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        Text(
            text = stringResource(R.string.session_certificate_known_sha256, prompt.oldFingerprint.orEmpty()),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("certificateOldFingerprint"),
        )
    } else {
        Text(
            text = stringResource(R.string.session_certificate_first_connection_message),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Text(
        text = stringResource(R.string.session_certificate_subject, cert.subject),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateSubject"),
    )
    Text(
        text = stringResource(R.string.session_certificate_issuer, cert.issuer),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateIssuer"),
    )
    Text(
        text = stringResource(
            R.string.session_certificate_validity,
            dateFormat.format(Date(cert.notBefore)),
            dateFormat.format(Date(cert.notAfter)),
        ),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateValidity"),
    )
    Text(
        text = stringResource(R.string.session_certificate_sha256, cert.sha256Fingerprint),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("certificateFingerprint"),
    )
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            enabled = !answered,
            onClick = {
                answered = true
                onTrust()
            },
            modifier = Modifier.testTag(if (prompt.changed) "trustNewCertificate" else "trustCertificate"),
        ) {
            Text(
                stringResource(
                    if (prompt.changed) {
                        R.string.session_certificate_trust_new
                    } else {
                        R.string.session_certificate_trust_and_connect
                    },
                ),
            )
        }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !answered,
            onClick = {
                answered = true
                onReject()
            },
            modifier = Modifier.testTag("rejectCertificate"),
        ) { Text(stringResource(R.string.session_action_cancel)) }
    }
}

@Composable
internal fun SecretPrompt(
    promptId: PromptId,
    title: String,
    notice: String?,
    saveLabel: String,
    defaultSave: Boolean,
    fieldLabel: String,
    fieldTag: String,
    saveTag: String,
    submitTag: String,
    cancelTag: String,
    onSubmit: (PromptId, CharArray, Boolean) -> Unit,
    onCancel: (PromptId) -> Unit,
) {
    // Secret input is request-scoped and deliberately not saveable: rotation or
    // process-state restore must never bring plaintext credentials back.
    var value by remember(promptId) { mutableStateOf("") }
    var save by remember(promptId) { mutableStateOf(defaultSave) }
    var submitted by remember(promptId) { mutableStateOf(false) }
    val focusRequester = remember(promptId) { FocusRequester() }
    DisposableEffect(promptId) {
        onDispose { value = "" }
    }
    LaunchedEffect(promptId) {
        focusRequester.requestFocus()
    }
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    notice?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("secretNotice"),
        )
    }
    OutlinedTextField(
        value = value,
        onValueChange = { value = it },
        label = { Text(fieldLabel) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag(fieldTag),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .toggleable(
                value = save,
                enabled = !submitted,
                role = Role.Checkbox,
                onValueChange = { save = it },
            )
            .testTag(saveTag),
    ) {
        Checkbox(
            checked = save,
            onCheckedChange = null,
            enabled = !submitted,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(saveLabel, style = MaterialTheme.typography.bodyMedium)
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            enabled = !submitted,
            onClick = {
                if (!submitted) {
                    submitted = true
                    val chars = value.toCharArray()
                    onSubmit(promptId, chars, save)
                    // The receiver owns [chars]; this scratch copy is zeroed here.
                    chars.fill('\u0000')
                    value = ""
                }
            },
            modifier = Modifier.testTag(submitTag),
        ) { Text(stringResource(R.string.session_action_connect)) }
        Spacer(Modifier.width(8.dp))
        TextButton(
            enabled = !submitted,
            onClick = {
                value = ""
                onCancel(promptId)
            },
            modifier = Modifier.testTag(cancelTag),
        ) { Text(stringResource(R.string.session_action_cancel)) }
    }
}

@Composable
internal fun PasswordPrompt(
    profile: ConnectionProfile,
    promptId: PromptId?,
    secretNotice: String?,
    onSubmitPassword: (PromptId, CharArray, Boolean) -> Unit,
    onCancel: (PromptId) -> Unit,
    onBack: () -> Unit,
) {
    // Request-scoped, non-saveable state; see SecretPrompt.
    var password by remember(promptId) { mutableStateOf("") }
    var save by remember(promptId) { mutableStateOf(profile.saveVncPassword) }
    var submitted by remember(promptId) { mutableStateOf(false) }
    val focusRequester = remember(promptId) { FocusRequester() }
    DisposableEffect(promptId) {
        onDispose { password = "" }
    }
    LaunchedEffect(promptId) {
        focusRequester.requestFocus()
    }
    Text(
        text = stringResource(R.string.session_password_required),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(R.string.session_address, profile.host, profile.port),
        style = MaterialTheme.typography.bodyMedium,
    )
    secretNotice?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("secretNotice"),
        )
    }
    OutlinedTextField(
        value = password,
        onValueChange = { password = it },
        label = { Text(stringResource(R.string.session_password_label)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag("passwordField"),
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .toggleable(
                value = save,
                enabled = promptId != null && !submitted,
                role = Role.Checkbox,
                onValueChange = { save = it },
            )
            .testTag("savePasswordCheckbox"),
    ) {
        Checkbox(
            checked = save,
            onCheckedChange = null,
            enabled = promptId != null && !submitted,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            text = stringResource(R.string.session_save_password_label),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            enabled = promptId != null && !submitted,
            onClick = {
                val id = promptId
                if (id != null && !submitted) {
                    submitted = true
                    val chars = password.toCharArray()
                    onSubmitPassword(id, chars, save)
                    chars.fill('\u0000')
                    password = ""
                }
            },
            modifier = Modifier.testTag("passwordSubmit"),
        ) { Text(stringResource(R.string.session_action_connect)) }
        Spacer(Modifier.width(8.dp))
        TextButton(
            onClick = {
                val id = promptId
                password = ""
                if (id != null) onCancel(id) else onBack()
            },
            modifier = Modifier.testTag("cancelPassword"),
        ) { Text(stringResource(R.string.session_action_cancel)) }
    }
    Text(
        text = stringResource(R.string.session_password_storage_notice),
        style = MaterialTheme.typography.bodySmall,
    )
}

/** Asks before a running session is closed by the toolbar or the Back button. */
@Composable
internal fun DisconnectDialog(profileName: String, onDisconnect: () -> Unit, onStay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onStay,
        title = { Text(stringResource(R.string.session_disconnect_title)) },
        text = { Text(stringResource(R.string.session_disconnect_body, profileName)) },
        confirmButton = {
            TextButton(
                onClick = onDisconnect,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirmDisconnect"),
            ) {
                Text(stringResource(R.string.session_disconnect_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onStay,
                modifier = Modifier.heightIn(min = 48.dp).testTag("stayConnected"),
            ) {
                Text(stringResource(R.string.session_disconnect_stay))
            }
        },
    )
}
