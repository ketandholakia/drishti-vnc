package com.vittix.drishtivnc.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
    address: String,
    onTrust: () -> Unit,
    onReject: () -> Unit,
) {
    val cert = prompt.certificate
    val dateFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    var answered by remember { mutableStateOf(false) }
    val trust = {
        answered = true
        onTrust()
    }
    val reject = {
        answered = true
        onReject()
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(prompt) {
        focusRequester.requestFocus()
    }
    Column(verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.md)) {
        // Only the details scroll: the answer buttons are always on screen.
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .testTag("certificateDetails"),
            verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm),
        ) {
            PromptHeader(
                icon = if (prompt.changed) DrishtiIcons.Warn else DrishtiIcons.Shield,
                title = stringResource(
                    if (prompt.changed) {
                        R.string.session_certificate_changed_title
                    } else {
                        R.string.session_certificate_trust_title
                    },
                ),
                warning = prompt.changed,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .focusable()
                    .semantics { liveRegion = LiveRegionMode.Assertive }
                    .testTag("certificatePrompt"),
            )
            Text(
                text = stringResource(
                    if (prompt.changed) {
                        R.string.session_certificate_changed_message
                    } else {
                        R.string.session_certificate_first_connection_message
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            FingerprintBlock(
                fingerprint = cert.sha256Fingerprint,
                label = stringResource(
                    if (prompt.changed) R.string.session_certificate_new_sha256 else R.string.session_certificate_sha256,
                ),
                emphasized = true,
                testTag = "certificateFingerprint",
            )
            if (prompt.changed) {
                FingerprintBlock(
                    fingerprint = prompt.oldFingerprint.orEmpty(),
                    label = stringResource(R.string.session_certificate_known_sha256),
                    emphasized = false,
                    testTag = "certificateOldFingerprint",
                )
            }
            CertificateDetail(stringResource(R.string.session_certificate_server, address), "certificateServer")
            CertificateDetail(stringResource(R.string.session_certificate_subject, cert.subject), "certificateSubject")
            CertificateDetail(stringResource(R.string.session_certificate_issuer, cert.issuer), "certificateIssuer")
            CertificateDetail(
                stringResource(
                    R.string.session_certificate_validity,
                    dateFormat.format(Date(cert.notBefore)),
                    dateFormat.format(Date(cert.notAfter)),
                ),
                "certificateValidity",
            )
        }
        PromptActions {
            if (prompt.changed) {
                OutlinedButton(
                    enabled = !answered,
                    onClick = trust,
                    shape = RoundedCornerShape(DrishtiRadius.standard),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("trustNewCertificate"),
                ) {
                    Text(stringResource(R.string.session_certificate_trust_new))
                }
                DrishtiPrimaryButton(
                    text = stringResource(R.string.session_action_cancel),
                    enabled = !answered,
                    onClick = reject,
                    testTag = "rejectCertificate",
                )
            } else {
                DrishtiSecondaryButton(
                    text = stringResource(R.string.session_action_cancel),
                    enabled = !answered,
                    onClick = reject,
                    testTag = "rejectCertificate",
                )
                DrishtiPrimaryButton(
                    text = stringResource(R.string.session_certificate_trust_and_connect),
                    enabled = !answered,
                    onClick = trust,
                    testTag = "trustCertificate",
                )
            }
        }
    }
}

@Composable
private fun CertificateDetail(text: String, testTag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = Color(LocalDrishtiAppColors.current.muted),
        modifier = Modifier.testTag(testTag),
    )
}

/** The full fingerprint; the emphasized one is what the server presents now. */
@Composable
private fun FingerprintBlock(fingerprint: String, label: String, emphasized: Boolean, testTag: String) {
    val scheme = MaterialTheme.colorScheme
    val spoken = stringResource(
        R.string.session_certificate_fingerprint_description,
        label,
        FingerprintFormat.spoken(fingerprint),
    )
    Surface(
        shape = RoundedCornerShape(DrishtiRadius.standard),
        color = if (emphasized) scheme.surfaceContainerHigh else Color.Transparent,
        contentColor = scheme.onSurface,
        border = BorderStroke(
            if (emphasized) 2.dp else 1.dp,
            if (emphasized) scheme.primary else scheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Column(modifier = Modifier.padding(DrishtiSpacing.md)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            FingerprintFormat.lines(fingerprint).forEach { line ->
                Text(
                    // Large text may wrap, but only between two bytes.
                    text = line.replace(":", ":\u200B"),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}

/** [modifier] applies to the title, which carries focus and semantics. */
@Composable
private fun PromptHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
    ) {
        Surface(
            shape = CircleShape,
            color = if (warning) scheme.errorContainer else scheme.primaryContainer,
            contentColor = if (warning) scheme.onErrorContainer else scheme.onPrimaryContainer,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(DrishtiSpacing.sm).size(24.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = if (warning) scheme.error else scheme.onSurface,
            modifier = modifier.semantics { heading() },
        )
    }
}

/** Buttons wrap onto the next line instead of scrolling out of sight. */
@Composable
internal fun PromptActions(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(DrishtiSpacing.xs),
    ) {
        content()
    }
}

/** Hidden by default; [promptId] resets the choice for every new prompt. */
@Composable
private fun SecretField(
    promptId: PromptId?,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    onDone: () -> Unit,
    focusRequester: FocusRequester,
    testTag: String,
) {
    var shown by remember(promptId) { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(DrishtiRadius.standard),
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            DrishtiIconButton(
                icon = if (shown) DrishtiIcons.EyeOff else DrishtiIcons.Eye,
                contentDescription = stringResource(
                    if (shown) R.string.session_secret_hide else R.string.session_secret_show,
                    label,
                ),
                onClick = { shown = !shown },
                enabled = enabled,
                testTag = "$testTag-visibility",
            )
        },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .testTag(testTag),
    )
}

@Composable
private fun SaveSecretRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    label: String,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DrishtiSpacing.md),
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .testTag(testTag),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun SecretPrompt(
    promptId: PromptId,
    title: String,
    message: String,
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
    val submit = {
        if (!submitted) {
            submitted = true
            val chars = value.toCharArray()
            onSubmit(promptId, chars, save)
            // The receiver owns [chars]; this scratch copy is zeroed here.
            chars.fill('\u0000')
            value = ""
        }
    }
    PromptHeader(icon = DrishtiIcons.Key, title = title)
    Text(message, style = MaterialTheme.typography.bodyMedium)
    notice?.let { DrishtiErrorBanner(it, testTag = "secretNotice") }
    SecretField(
        promptId = promptId,
        value = value,
        onValueChange = { value = it },
        label = fieldLabel,
        enabled = !submitted,
        onDone = submit,
        focusRequester = focusRequester,
        testTag = fieldTag,
    )
    SaveSecretRow(save, { save = it }, enabled = !submitted, label = saveLabel, testTag = saveTag)
    PromptActions {
        DrishtiSecondaryButton(
            text = stringResource(R.string.session_action_cancel),
            enabled = !submitted,
            onClick = {
                value = ""
                onCancel(promptId)
            },
            testTag = cancelTag,
        )
        DrishtiPrimaryButton(
            text = stringResource(R.string.session_action_connect),
            enabled = !submitted,
            onClick = submit,
            testTag = submitTag,
        )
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
    val submit = {
        val id = promptId
        if (id != null && !submitted) {
            submitted = true
            val chars = password.toCharArray()
            onSubmitPassword(id, chars, save)
            chars.fill('\u0000')
            password = ""
        }
    }
    PromptHeader(icon = DrishtiIcons.Lock, title = stringResource(R.string.session_password_required))
    Text(
        text = stringResource(R.string.session_password_message, profile.name, profile.host, profile.port),
        style = MaterialTheme.typography.bodyMedium,
    )
    secretNotice?.let { DrishtiErrorBanner(it, testTag = "secretNotice") }
    SecretField(
        promptId = promptId,
        value = password,
        onValueChange = { password = it },
        label = stringResource(R.string.session_password_label),
        enabled = !submitted,
        onDone = submit,
        focusRequester = focusRequester,
        testTag = "passwordField",
    )
    SaveSecretRow(
        checked = save,
        onCheckedChange = { save = it },
        enabled = promptId != null && !submitted,
        label = stringResource(R.string.session_save_password_label),
        testTag = "savePasswordCheckbox",
    )
    Text(
        text = stringResource(R.string.session_password_storage_notice),
        style = MaterialTheme.typography.bodySmall,
        color = Color(LocalDrishtiAppColors.current.muted),
    )
    PromptActions {
        DrishtiSecondaryButton(
            text = stringResource(R.string.session_action_cancel),
            onClick = {
                val id = promptId
                password = ""
                if (id != null) onCancel(id) else onBack()
            },
            testTag = "cancelPassword",
        )
        DrishtiPrimaryButton(
            text = stringResource(R.string.session_action_connect),
            enabled = promptId != null && !submitted,
            onClick = submit,
            testTag = "passwordSubmit",
        )
    }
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
