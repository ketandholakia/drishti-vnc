package com.vittix.drishtivnc.ui

import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ClipboardPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.ProfileStore
import com.vittix.drishtivnc.data.QualityPreset
import com.vittix.drishtivnc.data.SshAuthMode
import com.vittix.drishtivnc.data.ThumbnailStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * CP-17C profile editor presentation and source contracts. Compose runtime
 * behaviour is covered by ProfileEditorInstrumentedTest on a device/emulator.
 */
class ProfileEditorPresentationTest {

    private class FakeStore : ProfileStore {
        private val data = MutableStateFlow<List<ConnectionProfile>>(emptyList())
        private var nextId = 1L
        override fun observeAll(): Flow<List<ConnectionProfile>> = data
        override suspend fun all(): List<ConnectionProfile> = data.value
        override suspend fun getById(id: Long): ConnectionProfile? = data.value.firstOrNull { it.id == id }
        override suspend fun insert(profile: ConnectionProfile): Long {
            val id = nextId++
            data.value = data.value + profile.copy(id = id)
            return id
        }
        override suspend fun update(profile: ConnectionProfile) {
            data.value = data.value.map { if (it.id == profile.id) profile else it }
        }
        override suspend fun deleteById(id: Long) {
            data.value = data.value.filterNot { it.id == id }
        }
        override suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?) {
            data.value = data.value.map { if (it.id == id) it.copy(lastUsedAt = lastUsedAt, thumbnailPath = thumbnailPath) else it }
        }
        override suspend fun setCertificateFingerprint(id: Long, fingerprint: String?) {
            data.value = data.value.map { if (it.id == id) it.copy(certFingerprint = fingerprint) else it }
        }
        override suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?) {
            data.value = data.value.map { if (it.id == id) it.copy(sshHostKeyFingerprint = fingerprint) else it }
        }
    }

    private class FakeThumbnails : ThumbnailStore {
        override fun save(profileId: Long, png: ByteArray): String? = null
        override fun delete(path: String?) = Unit
    }

    private fun repository() = ProfileRepository(FakeStore(), FakeThumbnails())

    private fun existingProfile() = ConnectionProfile(
        id = 0L,
        name = "Lab",
        host = "192.168.1.20",
        port = 5901,
        username = "operator",
        quality = QualityPreset.FAST.key,
        security = SecurityPolicy.ENCRYPTED_ONLY.key,
        clipboardPolicy = ClipboardPolicy.UPLOAD_ONLY.key,
        saveVncPassword = true,
        vncPasswordRef = "vnc-ref-1",
        certFingerprint = "AA:BB",
        requireBiometric = true,
        sshEnabled = true,
        sshHost = "bastion.local",
        sshPort = 2222,
        sshUsername = "tunnel",
        sshAuth = SshAuthMode.KEY.key,
        sshSavePassword = false,
        sshKeyRef = "key-ref-1",
        sshKeyName = "lab.pem",
        sshSavePassphrase = true,
        sshKeyPassphraseRef = "pass-ref-1",
        sshHostKeyFingerprint = "SHA256:test",
    )

    private fun repoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("Could not find $relative from ${File("").absolutePath}")
    }

    private fun editorSource(): String =
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorScreen.kt").readText()

    private fun sectionsSource(): String =
        repoFile("app/src/main/java/com/vittix/drishtivnc/ui/ProfileEditorSections.kt").readText()

    private fun stringsSource(): String =
        repoFile("app/src/main/res/values/strings.xml").readText()

    @Test
    fun cp17C01_newProfileDefaultsMatchLegacyDefaults() {
        val draft = ProfileEditorDraft.from(null)
        assertEquals("", draft.name)
        assertEquals("", draft.host)
        assertEquals(ConnectionProfile.DEFAULT_PORT.toString(), draft.port)
        assertEquals("", draft.username)
        assertEquals(QualityPreset.BALANCED.key, draft.qualityKey)
        assertEquals(SecurityPolicy.PREFER_ENCRYPTED.key, draft.securityKey)
        assertEquals(ClipboardPolicy.DISABLED.key, draft.clipboardPolicyKey)
        assertFalse(draft.saveVncPassword)
        assertFalse(draft.requireBiometric)
        assertFalse(draft.sshEnabled)
        assertEquals(ConnectionProfile.DEFAULT_SSH_PORT.toString(), draft.sshPort)
        assertEquals(SshAuthMode.PASSWORD.key, draft.sshAuthKey)
        assertEquals(5900, draft.parsedPort)
        assertEquals(22, draft.parsedSshPort)
    }

    @Test
    fun cp17C02_existingProfileLoadsEveryEditorField() {
        val profile = existingProfile()
        val draft = ProfileEditorDraft.from(profile)
        assertEquals("Lab", draft.name)
        assertEquals("192.168.1.20", draft.host)
        assertEquals("5901", draft.port)
        assertEquals("operator", draft.username)
        assertEquals(QualityPreset.FAST.key, draft.qualityKey)
        assertEquals(SecurityPolicy.ENCRYPTED_ONLY.key, draft.securityKey)
        assertEquals(ClipboardPolicy.UPLOAD_ONLY.key, draft.clipboardPolicyKey)
        assertTrue(draft.saveVncPassword)
        assertTrue(draft.requireBiometric)
        assertTrue(draft.sshEnabled)
        assertEquals("bastion.local", draft.sshHost)
        assertEquals("2222", draft.sshPort)
        assertEquals("tunnel", draft.sshUsername)
        assertEquals(SshAuthMode.KEY.key, draft.sshAuthKey)
        assertTrue(draft.sshSavePassphrase)
    }

    @Test
    fun cp17C03_validDraftBuildsSavableProfileAndValidatesIpv4Ipv6Dns() = runBlocking {
        val repository = repository()
        listOf("192.168.1.5", "2001:db8::1", "vnc.example.lab").forEach { address ->
            val draft = ProfileEditorDraft.from(null).copy(name = "Synthetic", host = address, port = "5900")
            val profile = draft.toProfile(id = 0L)
            assertNull("expected $address to validate", repository.validate(profile))
            val id = repository.save(profile)
            assertTrue(id > 0L)
        }
    }

    @Test
    fun cp17C04_invalidHostAndPortMapToInlineFields() {
        val repository = repository()
        val base = ProfileEditorDraft(name = "Synthetic", host = "host.lan", port = "5900").toProfile(id = 0L)
        assertEquals("Enter a name", repository.validate(base.copy(name = " ")))
        assertEquals("Enter a host name or address", repository.validate(base.copy(host = "")))
        assertEquals("The host must not contain spaces", repository.validate(base.copy(host = "my host")))
        assertEquals("Enter a port between 1 and 65535", repository.validate(base.copy(port = 0)))
        assertEquals("Enter a port between 1 and 65535", repository.validate(base.copy(port = 65536)))
        assertNull(repository.validate(base.copy(port = 59000)))
        assertEquals(ProfileEditorField.NAME, profileFieldForError("Enter a name"))
        assertEquals(ProfileEditorField.HOST, profileFieldForError("Enter a host name or address"))
        assertEquals(ProfileEditorField.HOST, profileFieldForError("The host must not contain spaces"))
        assertEquals(ProfileEditorField.PORT, profileFieldForError("Enter a port between 1 and 65535"))
        assertEquals(ProfileEditorField.SSH_HOST, profileFieldForError("The SSH host must not contain spaces"))
        assertEquals(ProfileEditorField.SSH_PORT, profileFieldForError("Enter an SSH port between 1 and 65535"))
        assertEquals(ProfileEditorField.SSH_USERNAME, profileFieldForError("Enter an SSH username"))
        assertEquals(ProfileEditorField.SSH_KEY, profileFieldForError("Import an SSH private key for this profile"))
        assertNull(profileFieldForError("Unexpected error"))
    }

    @Test
    fun cp17C05_sshSectionValidationAndState() {
        val repository = repository()
        val ssh = ProfileEditorDraft.from(null).copy(
            name = "Synthetic",
            host = "vnc.lan",
            sshEnabled = true,
            sshUsername = "",
            sshPort = "2222",
            sshAuthKey = SshAuthMode.KEY.key,
        )
        assertEquals("Enter an SSH username", repository.validate(ssh.toProfile(id = 0L)))
        assertEquals(
            "Enter an SSH port between 1 and 65535",
            repository.validate(ssh.copy(sshUsername = "u", sshPort = "0").toProfile(id = 0L)),
        )
        val off = ssh.copy(sshEnabled = false, sshUsername = "")
        assertNull(repository.validate(off.toProfile(id = 0L)))
    }

    @Test
    fun cp17C06_hostPortRowAdaptsToWidthAndFontScale() {
        assertFalse(profileHostPortSideBySide(contentWidthDp = 288f, fontScale = 1.0f))
        assertTrue(profileHostPortSideBySide(contentWidthDp = 320f, fontScale = 1.0f))
        assertTrue(profileHostPortSideBySide(contentWidthDp = 480f, fontScale = 1.0f))
        assertFalse(profileHostPortSideBySide(contentWidthDp = 480f, fontScale = 1.3f))
        assertFalse(profileHostPortSideBySide(contentWidthDp = 720f, fontScale = 1.5f))
        assertFalse(profileHostPortSideBySide(contentWidthDp = 720f, fontScale = 2.0f))
    }

    @Test
    fun cp17C07_credentialStatesDistinguishSavedReplacementRemoval() {
        assertEquals(VncCredentialState.NONE, vncCredentialState(hasSavedCredential = false, saveVncPassword = false))
        assertEquals(VncCredentialState.WILL_SAVE, vncCredentialState(hasSavedCredential = false, saveVncPassword = true))
        assertEquals(VncCredentialState.KEPT, vncCredentialState(hasSavedCredential = true, saveVncPassword = true))
        assertEquals(VncCredentialState.WILL_REMOVE, vncCredentialState(hasSavedCredential = true, saveVncPassword = false))

        assertEquals(SshKeyCredentialState.NONE, sshKeyCredentialState(false, false, false))
        assertEquals(SshKeyCredentialState.SAVED, sshKeyCredentialState(true, false, false))
        assertEquals(SshKeyCredentialState.REPLACEMENT, sshKeyCredentialState(true, true, false))
        assertEquals(SshKeyCredentialState.REMOVED, sshKeyCredentialState(true, false, true))
        assertEquals(SshKeyCredentialState.REPLACEMENT, sshKeyCredentialState(false, true, false))
        assertEquals(SshKeyCredentialState.NONE, sshKeyCredentialState(false, false, true))
    }

    @Test
    fun cp17C08_editingUnrelatedFieldsKeepsStoredCredentialReferences() = runBlocking {
        val repository = repository()
        val original = existingProfile()
        val saved = repository.save(original)
        val draft = ProfileEditorDraft.from(original).copy(name = "Renamed")
        val updated = draft.toProfile(
            id = saved,
            vncPasswordRef = original.vncPasswordRef,
            sshPasswordRef = original.sshPasswordRef,
            sshKeyRef = original.sshKeyRef,
            sshKeyName = original.sshKeyName,
            sshKeyPassphraseRef = original.sshKeyPassphraseRef,
            sshHostKeyFingerprint = original.sshHostKeyFingerprint,
        )
        repository.save(updated)
        val stored = repository.get(saved)!!
        assertEquals("Renamed", stored.name)
        assertEquals("vnc-ref-1", stored.vncPasswordRef)
        assertEquals("key-ref-1", stored.sshKeyRef)
        assertEquals("pass-ref-1", stored.sshKeyPassphraseRef)
        assertEquals("SHA256:test", stored.sshHostKeyFingerprint)
        assertEquals(listOf("vnc-ref-1", "key-ref-1", "pass-ref-1"), stored.secretRefs())
    }

    @Test
    fun cp17C09_explicitPasswordRemovalAndReplacementSemantics() {
        val original = existingProfile()
        val removed = ProfileEditorDraft.from(original).copy(saveVncPassword = false).toProfile(
            id = original.id,
            vncPasswordRef = null,
        )
        assertNull(removed.vncPasswordRef)
        assertFalse(removed.saveVncPassword)

        val replacement = ProfileEditorDraft.from(original).toProfile(
            id = original.id,
            vncPasswordRef = original.vncPasswordRef,
            sshKeyRef = "pending-7",
            sshKeyName = "new-key.pem",
        )
        assertEquals("pending-7", replacement.sshKeyRef)
        assertEquals("new-key.pem", replacement.sshKeyName)
        assertEquals("vnc-ref-1", replacement.vncPasswordRef)
    }

    @Test
    fun cp17C10_advancedSectionDisclosureDefaults() {
        assertFalse(advancedSectionExpandedByDefault(null))
        assertFalse(advancedSectionExpandedByDefault(ConnectionProfile(id = 1, name = "A", host = "h")))
        assertTrue(
            advancedSectionExpandedByDefault(
                ConnectionProfile(id = 1, name = "A", host = "h", clipboardPolicy = ClipboardPolicy.UPLOAD_ONLY.key),
            ),
        )
        assertTrue(
            advancedSectionExpandedByDefault(
                ConnectionProfile(id = 1, name = "A", host = "h", saveVncPassword = true),
            ),
        )
        assertTrue(
            advancedSectionExpandedByDefault(existingProfile()),
        )
    }

    @Test
    fun cp17C11_validationOnlyShownAfterSaveAttempt() {
        assertFalse(shouldShowValidation(attemptedSave = false, error = "Enter a name"))
        assertFalse(shouldShowValidation(attemptedSave = true, error = null))
        assertTrue(shouldShowValidation(attemptedSave = true, error = "Enter a name"))
    }

    @Test
    fun cp17C12_editorPreservesSecurityHardeningContract() {
        val source = editorSource()
        assertTrue("FLAG_SECURE owner must stay first", source.contains("SecureScreen()"))
        assertTrue("imported key text dropped on dispose", source.contains("pendingKeyText = null"))
        assertTrue("duplicate save blocked", source.contains("if (saving) return"))
        assertTrue("save disabled while saving", source.contains("enabled = !saving"))
        assertTrue("host change clears certificate pin", source.contains("if (hostChanged) null else initial?.certFingerprint"))
        assertTrue("ssh change clears host-key pin", source.contains("if (sshChanged) null else hostKeyFingerprintNow"))
        assertTrue("host-key pin is snapshotted before IO", source.contains("val hostKeyFingerprintNow = sshHostKeyFingerprint"))
        assertTrue("saved vnc password removal stays explicit", source.contains("if (!saveVncPasswordNow && oldVncRef != null)"))
        assertTrue("encrypted key reference preserved", source.contains("else -> keyRef"))
        assertTrue("existing-profile key replacement is staged", source.contains("stagedKeyRef = ref"))
        assertTrue("staged replacement avoids overwriting the active key slot", source.contains("UUID.randomUUID()"))
        assertTrue("failed existing-profile save cleans the staged key", source.contains("else if (stagedKeyRef != null)"))
        assertTrue("saved replacement key is retained", source.contains("profileSavedWithStagedKey = true"))
        assertTrue("in-flight save state is not restored across rotation", source.contains("var saving by remember(key)"))
        assertFalse("in-flight save state must not be saveable", source.contains("saving by rememberSaveable"))
        assertTrue("back action is blocked during save", source.contains("onClick = { if (!saving) onDone() }"))
        assertTrue("failed new-profile key storage rolls back the row", source.contains("runCatching { repository.delete(id) }"))
        assertTrue("save snapshots credential flags before IO", source.contains("val saveVncPasswordNow = draft.saveVncPassword"))
        assertTrue("save snapshots host-key pin before IO", source.contains("val hostKeyFingerprintNow = sshHostKeyFingerprint"))
        // Secret material must never be rememberSaveable, SavedStateHandle or nav arguments.
        val saveableLines = source.lines().filter { it.contains("rememberSaveable") }
        listOf("pendingKeyText", "passphrase", "passwordValue", "vncPassword\"", "secretText")
            .forEach { token ->
                assertTrue("secret token $token leaked into rememberSaveable", saveableLines.none { it.contains(token) })
            }
        assertFalse(source.contains("SavedStateHandle"))
        assertFalse(source.contains("pendingKeyText by rememberSaveable"))
        assertFalse(source.contains("Log."))
    }

    @Test
    fun cp17C13_editorUsesDesignSystemAccessiblePrimitivesAndStrings() {
        val source = editorSource()
        val sections = sectionsSource()
        listOf(
            "ProfileSectionCard",
            "ProfileTextField",
            "ProfileSwitchRow",
            "ProfileRadioGroup",
            "ProfileRadioRow",
            "DrishtiPrimaryButton",
            "DrishtiSecondaryButton",
            "DrishtiIconButton",
            "DrishtiErrorBanner",
            "HorizontalDivider",
        ).forEach { assertTrue("missing $it", source.contains(it)) }
        listOf(
            "MaterialTheme.colorScheme",
            "DrishtiSpacing.",
            "PROFILE_EDITOR_MAX_WIDTH_DP",
            "BoxWithConstraints",
            "fontScale",
            "imePadding()",
            "WindowInsets.safeDrawing",
            "verticalScroll",
            "KeyboardType.Number",
            "KeyboardType.Uri",
            "ImeAction.Next",
            "ImeAction.Done",
            "semantics { heading() }",
            "liveRegion",
            "stringResource(",
            "bringIntoView()",
            "requestFocus()",
        ).forEach { assertTrue("missing editor rule $it", source.contains(it)) }
        listOf("DrishtiRadius.", "selectableGroup", "Role.Switch", "Role.RadioButton")
            .forEach { assertTrue("missing section rule $it", sections.contains(it)) }
        assertTrue("switch rows keep 48 dp targets", sections.contains("heightIn(min = 48.dp)"))
        assertTrue("inline error semantics on text fields", sections.contains("error(error)"))
        assertTrue("expandable section heading semantics", sections.contains("stateDescription"))
        val literalText = Regex("""Text\(\s*"[^"]+""")
        assertFalse("hardcoded Text literal in editor", literalText.containsMatchIn(source))
        assertFalse("hardcoded Text literal in sections", literalText.containsMatchIn(sections))
        val hex = Regex("0x[0-9A-Fa-f]{8}")
        assertFalse("editor must not hardcode colours", hex.containsMatchIn(source))
        assertFalse("sections must not hardcode colours", hex.containsMatchIn(sections))
        assertFalse("RTL-unsafe left padding", source.contains(".padding(left =") || source.contains(".padding(right ="))
        assertFalse("RTL-unsafe absolute positioning", source.contains("AbsoluteAlignment"))
    }

    @Test
    fun cp17C14_sectionOrderAndCopyExistInStrings() {
        val source = editorSource()
        val order = listOf(
            "profile_section_connection",
            "profile_section_authentication",
            "profile_section_security",
            "profile_section_ssh",
            "profile_section_display",
            "profile_section_advanced",
        ).map { token -> source.indexOf("R.string.$token") }
        order.forEachIndexed { index, position ->
            assertTrue("section ${index + 1} missing", position >= 0)
            if (index > 0) assertTrue("sections must appear in documented order", position > order[index - 1])
        }
        listOf(
            "profile_title_new", "profile_title_edit", "profile_actions_save", "profile_actions_cancel",
            "profile_actions_delete", "profile_credential_kept", "profile_credential_will_remove",
            "profile_credential_will_save", "profile_ssh_key_removed", "profile_privacy_note",
            "profile_error_missing_ssh_key", "profile_error_store_key",
        ).forEach { name -> assertTrue("missing string $name", stringsSource().contains("name=\"$name\"")) }
    }

    @Test
    fun cp17C15_editorPreservesExistingTestTags() {
        val source = editorSource()
        listOf(
            "\"profileName\"", "\"profileHost\"", "\"profilePort\"", "\"profileUsername\"",
            "\"security-\${policy.key}\"", "\"clipboardPolicyGroup\"", "\"clipboardPolicy_\${mode.key}\"",
            "\"quality-\${preset.key}\"", "\"sshEnabled\"", "\"profileSshHost\"", "\"profileSshPort\"",
            "\"profileSshUsername\"", "\"sshAuth-\${mode.key}\"", "\"sshSavePassword\"",
            "\"sshKeyStatus\"", "\"importSshKey\"", "\"removeSshKey\"", "\"sshSavePassphrase\"",
            "\"sshHostKeyFingerprint\"", "\"forgetSshHostKey\"", "\"profileError\"",
            "\"saveProfile\"", "\"profileDelete\"", "\"profileCancel\"", "\"saveVncPassword\"",
            "\"requireBiometric\"",
        ).forEach { tag -> assertTrue("missing test tag $tag", source.contains(tag)) }
    }
}
