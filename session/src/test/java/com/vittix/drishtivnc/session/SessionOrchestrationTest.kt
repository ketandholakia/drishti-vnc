package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.CertificateAnswer
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncErrorKind
import com.vittix.drishtivnc.core.VncEvent
import com.vittix.drishtivnc.core.VncSession
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.ProfileStore
import com.vittix.drishtivnc.data.SecretCipher
import com.vittix.drishtivnc.data.SecretStore
import com.vittix.drishtivnc.data.SecretsRepository
import com.vittix.drishtivnc.data.ThumbnailStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigInteger
import java.security.Principal
import java.security.PublicKey
import java.security.cert.CertificateEncodingException
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * DV-04 CP-6-R1: SessionViewModel orchestration tests. Each test drives the
 * real ViewModel (connect, event handling, prompts, release, lifecycle) and
 * substitutes only the VNC session and the storage backends.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionOrchestrationTest {
    private val dispatcher = StandardTestDispatcher()
    private val scheduler: TestCoroutineScheduler get() = dispatcher.scheduler
    private val executor = Executors.newSingleThreadExecutor()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        executor.shutdownNow()
        Dispatchers.resetMain()
    }

    private fun awaitTrue(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000
        while (!condition()) {
            scheduler.advanceUntilIdle()
            scheduler.runCurrent()
            if (condition()) return
            if (System.nanoTime() > deadline) throw AssertionError("condition not met within ${timeoutMs}ms")
            Thread.sleep(2)
        }
        scheduler.advanceUntilIdle()
    }

    private class FakeVncSession(
        val config: VncConfig,
        val passwordProvider: () -> CharArray?,
        val onAuthenticationRequired: () -> Unit,
        val onCancel: () -> Unit,
        val certificateVerifier: (ServerCertificate) -> CertificateAnswer,
        val unencryptedTransportConsent: (VncSession.UnencryptedTransportRequest) -> Boolean,
    ) : VncSession(
        config = config,
        passwordProvider = passwordProvider,
        onAuthenticationRequired = onAuthenticationRequired,
        onCancel = onCancel,
        certificateVerifier = certificateVerifier,
        unencryptedTransportConsent = unencryptedTransportConsent,
    ) {
        private val eventFlow = MutableSharedFlow<VncEvent>(extraBufferCapacity = 32)
        private val frameReady = MutableStateFlow(false)

        override val events: Flow<VncEvent> = eventFlow
        override val firstFrameReady: StateFlow<Boolean> = frameReady

        var startCount = 0
        var closeCount = 0
        var closed = false
        val sentCutTexts = mutableListOf<String>()
        var thumbnail: ByteArray? = null

        override fun start() {
            startCount++
        }

        override fun close() {
            closeCount++
            closed = true
        }

        override fun sendCutText(text: String) {
            sentCutTexts += text
        }

        override fun makeThumbnailPng(maxWidth: Int, maxHeight: Int, quality: Int): ByteArray? = thumbnail

        override fun prepareThumbnailEncoder(
            maxWidth: Int,
            maxHeight: Int,
            quality: Int,
        ): (() -> ByteArray?)? = thumbnail?.let { bytes -> { bytes } }

        fun emit(event: VncEvent) {
            assertTrue(eventFlow.tryEmit(event))
        }

        fun emitFirstFrame() {
            frameReady.value = true
        }
    }

    private class FakeProfileStore : ProfileStore {
        val rows = LinkedHashMap<Long, ConnectionProfile>()
        val lastUsed = LinkedHashMap<Long, Pair<Long, String?>>()
        var updates = 0
        private var nextId = 1L

        override fun observeAll(): Flow<List<ConnectionProfile>> = flowOf(rows.values.toList())
        override suspend fun all(): List<ConnectionProfile> = rows.values.toList()
        override suspend fun getById(id: Long): ConnectionProfile? = rows[id]
        override suspend fun insert(profile: ConnectionProfile): Long {
            val id = if (profile.id != 0L) profile.id else nextId++
            rows[id] = profile.copy(id = id)
            return id
        }

        override suspend fun update(profile: ConnectionProfile) {
            updates++
            rows[profile.id] = profile
        }

        override suspend fun deleteById(id: Long) {
            rows.remove(id)
        }

        override suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?) {
            lastUsed[id] = lastUsedAt to thumbnailPath
            rows[id]?.let { rows[id] = it.copy(lastUsedAt = lastUsedAt, thumbnailPath = thumbnailPath) }
        }

        override suspend fun setCertificateFingerprint(id: Long, fingerprint: String?) {
            rows[id]?.let { rows[id] = it.copy(certFingerprint = fingerprint) }
        }

        override suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?) {
            rows[id]?.let { rows[id] = it.copy(sshHostKeyFingerprint = fingerprint) }
        }
    }

    private class FakeThumbnailStore : ThumbnailStore {
        val saved = LinkedHashMap<Long, ByteArray>()
        val deleted = mutableListOf<String?>()

        override fun save(profileId: Long, png: ByteArray): String? {
            saved[profileId] = png
            return "/fake/thumbs/profile-$profileId.png"
        }

        override fun delete(path: String?) {
            deleted += path
        }
    }

    private class FakeSecretStore : SecretStore {
        val values = LinkedHashMap<String, String>()
        override suspend fun readAll(): Map<String, String> = values.toMap()
        override suspend fun put(key: String, value: String) {
            values[key] = value
        }

        override suspend fun remove(key: String) {
            values.remove(key)
        }
    }

    private class FakeCipher : SecretCipher {
        override fun encrypt(plaintext: ByteArray, associatedData: ByteArray): ByteArray = plaintext
        override fun decrypt(ciphertext: ByteArray, associatedData: ByteArray): ByteArray = ciphertext
    }

    private class Fixture(
        val profileStore: FakeProfileStore = FakeProfileStore(),
        val thumbnails: FakeThumbnailStore = FakeThumbnailStore(),
        val secretStore: FakeSecretStore = FakeSecretStore(),
    ) {
        val secrets = SecretsRepository(secretStore, FakeCipher())
        val sessions = mutableListOf<FakeVncSession>()
        val viewModel = SessionViewModel(
            ProfileRepository(profileStore, thumbnails, secrets, clock = { 777L }),
            VncConfig.DEFAULT_ENCODINGS,
            secrets,
            VncSessionFactory { config, provider, auth, cancel, consent, cert ->
                FakeVncSession(config, provider, auth, cancel, cert, consent).also { sessions += it }
            },
        )
    }

    private fun storedProfile(
        id: Long,
        name: String = "home",
        host: String = "vnc.test",
        port: Int = 5900,
    ): ConnectionProfile =
        ConnectionProfile(id = id, name = name, host = host, port = port, username = "alice")

    private fun persisted(fixture: Fixture, profile: ConnectionProfile): ConnectionProfile {
        fixture.profileStore.rows[profile.id] = profile
        return profile
    }

    private fun connectAndAwaitSession(fixture: Fixture, profile: ConnectionProfile, index: Int = 0): FakeVncSession {
        awaitTrue { fixture.viewModel.state.value is SessionState.Closed }
        fixture.viewModel.connect(profile)
        awaitTrue { fixture.sessions.size > index && fixture.viewModel.activeSession.value != null }
        return fixture.sessions[index]
    }

    @Test
    fun cp6S17_connectStartsFreshSessionWithProfileConfigAndFirstFrameRuns() {
        val fixture = Fixture()
        val profile = persisted(
            fixture,
            storedProfile(id = 1, host = "vnc.test", port = 5901).copy(
                quality = "best",
                security = SecurityPolicy.ALLOW_UNENCRYPTED.key,
            ),
        )

        val fake = connectAndAwaitSession(fixture, profile)
        val vm = fixture.viewModel
        assertSame(fake, vm.activeSession.value)
        awaitTrue { fake.startCount == 1 }
        assertEquals(1, fake.startCount)
        assertFalse(fake.closed)
        assertEquals("vnc.test", fake.config.host)
        assertEquals(5901, fake.config.port)
        assertEquals("alice", fake.config.username)
        assertEquals("vnc.test", fake.config.tlsHost)
        assertEquals(VncConfig.DEFAULT_ENCODINGS, fake.config.encodings)
        assertEquals(SecurityPolicy.ALLOW_UNENCRYPTED, fake.config.securityPolicy)
        assertEquals(SessionState.Connecting, vm.state.value)

        fake.emitFirstFrame()
        awaitTrue { vm.state.value is SessionState.Running }
        assertTrue(vm.state.value is SessionState.Running)
        assertFalse(fake.closed)
    }

    @Test
    fun cp6S18_lateEventsFromReplacedSessionAreIgnored() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel

        val first = connectAndAwaitSession(fixture, profile, 0)
        vm.disconnect()
        awaitTrue { first.closed }
        assertNull(vm.activeSession.value)
        assertTrue(vm.state.value is SessionState.Closed)

        val second = connectAndAwaitSession(fixture, profile, 1)
        assertNotSame(first, second)
        assertSame(second, vm.activeSession.value)

        val stateBefore = vm.state.value
        val updatesBefore = fixture.profileStore.updates
        first.emit(VncEvent.Error(VncErrorKind.AUTH_FAILED, "stale failure"))
        first.emit(VncEvent.Disconnected)
        awaitTrue { second.startCount == 1 }
        // Give the main dispatcher a chance to process anything queued.
        scheduler.advanceUntilIdle()
        scheduler.runCurrent()

        assertEquals(stateBefore, vm.state.value)
        assertNotSame(SessionState.Closed::class, vm.state.value::class)
        assertSame(second, vm.activeSession.value)
        assertFalse(second.closed)
        assertEquals(updatesBefore, fixture.profileStore.updates)
        assertEquals(profile.copy(), fixture.profileStore.rows[profile.id])
    }

    @Test
    fun cp6S19_authFailureClearsSavedPasswordRemovesSecretAndPersistsProfile() {
        val fixture = Fixture()
        val ref = SecretsRepository.vncPasswordKey(5)
        fixture.secretStore.values[ref] = "stored-secret"
        val profile = persisted(
            fixture,
            storedProfile(id = 5).copy(saveVncPassword = true, vncPasswordRef = ref),
        )
        val vm = fixture.viewModel

        val fake = connectAndAwaitSession(fixture, profile)
        fake.emit(VncEvent.Error(VncErrorKind.AUTH_FAILED, "Authentication failed"))
        awaitTrue { vm.state.value is SessionState.Closed }
        awaitTrue { fixture.profileStore.rows[5]?.vncPasswordRef == null }
        awaitTrue { !fixture.secretStore.values.containsKey(ref) }
        awaitTrue { fake.closed }

        val closed = vm.state.value as SessionState.Closed
        assertEquals(VncErrorKind.AUTH_FAILED, closed.errorKind)
        assertTrue(closed.error!!.contains("Authentication failed"))
        assertTrue(closed.error!!.contains("saved password was rejected"))
        assertTrue(vm.connectionLost.value)
        val updated = fixture.profileStore.rows.getValue(5)
        assertFalse(updated.saveVncPassword)
        assertNull(updated.vncPasswordRef)
        assertEquals(updated, vm.profile.value)
        assertNull(vm.activeSession.value)
        assertFalse(fixture.secretStore.values.containsKey(ref))
    }

    @Test
    fun cp6S20_disconnectEventClosesSessionAndRecordsThumbnailUsage() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 9, name = "archive-me"))
        val vm = fixture.viewModel

        val fake = connectAndAwaitSession(fixture, profile)
        fake.thumbnail = byteArrayOf(1, 2, 3, 4)
        fake.emitFirstFrame()
        awaitTrue { vm.state.value is SessionState.Running }

        fake.emit(VncEvent.Disconnected)
        awaitTrue { vm.state.value is SessionState.Closed }
        awaitTrue { fake.closed }
        awaitTrue { fixture.profileStore.lastUsed.containsKey(9) }

        val closed = vm.state.value as SessionState.Closed
        assertNull(closed.error)
        assertTrue(vm.connectionLost.value)
        assertNull(vm.activeSession.value)
        assertEquals(1, fake.closeCount)
        assertEquals(777L to "/fake/thumbs/profile-9.png", fixture.profileStore.lastUsed[9])
        assertTrue(fake.thumbnail!!.contentEquals(fixture.thumbnails.saved.getValue(9)))
        assertEquals("/fake/thumbs/profile-9.png", fixture.profileStore.rows.getValue(9).thumbnailPath)
    }

    @Test
    fun cp6S20b_disconnectWithoutFrameDoesNotRenderOrRecordThumbnail() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 10))
        val vm = fixture.viewModel

        val fake = connectAndAwaitSession(fixture, profile)
        fake.thumbnail = byteArrayOf(9)
        vm.disconnect()
        awaitTrue { fake.closed }
        awaitTrue { vm.state.value is SessionState.Closed }
        // Give the archiver a moment; no usage should be recorded without a frame.
        Thread.sleep(50)
        scheduler.advanceUntilIdle()

        assertTrue(fixture.profileStore.lastUsed.isEmpty())
        assertTrue(fixture.thumbnails.saved.isEmpty())
        assertTrue(fake.sentCutTexts.isEmpty())
    }

    @Test
    fun cp6S21_backgroundGracePeriodClosesRunningSession() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 11))
        val vm = fixture.viewModel

        val fake = connectAndAwaitSession(fixture, profile)
        fake.thumbnail = byteArrayOf(5, 6)
        fake.emitFirstFrame()
        awaitTrue { vm.state.value is SessionState.Running }

        vm.onAppBackgrounded()
        scheduler.advanceTimeBy(SessionViewModel.GRACE_PERIOD_MS - 1)
        scheduler.runCurrent()
        assertTrue(vm.state.value is SessionState.Running)
        assertFalse(fake.closed)
        assertEquals(0, fake.closeCount)

        scheduler.advanceTimeBy(2)
        awaitTrue { vm.state.value is SessionState.Closed && fake.closed }
        awaitTrue { fixture.profileStore.lastUsed.containsKey(11) }
        assertTrue(vm.closedInBackground.value)
        assertTrue(vm.connectionLost.value)
        assertNull(vm.activeSession.value)
        assertEquals("/fake/thumbs/profile-11.png", fixture.profileStore.rows.getValue(11).thumbnailPath)

        // Returning to the foreground afterwards does not resurrect or re-close the session.
        vm.onAppForegrounded()
        scheduler.advanceTimeBy(SessionViewModel.GRACE_PERIOD_MS * 2)
        scheduler.runCurrent()
        assertEquals(1, fake.closeCount)
        assertTrue(vm.state.value is SessionState.Closed)
    }

    @Test
    fun cp6S21b_foregroundBeforeGraceCancelsDisconnect() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 12))
        val vm = fixture.viewModel

        val fake = connectAndAwaitSession(fixture, profile)
        fake.emitFirstFrame()
        awaitTrue { vm.state.value is SessionState.Running }

        vm.onAppBackgrounded()
        scheduler.advanceTimeBy(SessionViewModel.GRACE_PERIOD_MS / 2)
        scheduler.runCurrent()
        vm.onAppForegrounded()
        scheduler.advanceTimeBy(SessionViewModel.GRACE_PERIOD_MS * 2)
        scheduler.runCurrent()

        assertTrue(vm.state.value is SessionState.Running)
        assertFalse(fake.closed)
        assertFalse(vm.closedInBackground.value)
        assertFalse(vm.connectionLost.value)
    }

    @Test
    fun cp6S22_transportConsentCallbackPromptsAndHonoursApprovalAndDenial() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 2, host = "plain.test", port = 5902))
        val vm = fixture.viewModel
        val fake = connectAndAwaitSession(fixture, profile)
        val request = VncSession.UnencryptedTransportRequest(
            host = "plain.test",
            port = 5902,
            tlsHost = "plain.test",
        )

        // Approve.
        val approve = executor.submit<Boolean> { fake.unencryptedTransportConsent(request) }
        awaitTrue { vm.prompt.value is SessionPrompt.UnencryptedTransport }
        val prompt = vm.prompt.value as SessionPrompt.UnencryptedTransport
        assertEquals("plain.test", prompt.host)
        assertEquals(5902, prompt.port)
        vm.approveTransportConsent()
        assertTrue(approve.get(5, TimeUnit.SECONDS))
        assertNull(vm.prompt.value)

        // Deny.
        val deny = executor.submit<Boolean> { fake.unencryptedTransportConsent(request) }
        awaitTrue { vm.prompt.value is SessionPrompt.UnencryptedTransport }
        vm.denyTransportConsent()
        assertFalse(deny.get(5, TimeUnit.SECONDS))
        assertNull(vm.prompt.value)
    }

    @Test
    fun cp6S23_certificatePromptAcceptsPinsFirstUseAndRejectsChangedOrExpired() {
        val fixture = Fixture()
        val vm = fixture.viewModel
        val now = System.currentTimeMillis()
        val cert = serverCertificate(now, "AA:BB:CC")

        // First use: prompt, accept, fingerprint persisted.
        val firstProfile = persisted(fixture, storedProfile(id = 7, host = "vnc.pin"))
        val firstSession = connectAndAwaitSession(fixture, firstProfile)
        val accept = executor.submit<CertificateAnswer> { firstSession.certificateVerifier(cert) }
        awaitTrue { vm.prompt.value is SessionPrompt.Certificate }
        val shown = vm.prompt.value as SessionPrompt.Certificate
        assertFalse(shown.changed)
        assertNull(shown.oldFingerprint)
        assertEquals("AA:BB:CC", shown.certificate.sha256Fingerprint)
        vm.trustCertificate()
        assertEquals(CertificateAnswer.Accept, accept.get(5, TimeUnit.SECONDS))
        awaitTrue { fixture.profileStore.rows[7]?.certFingerprint == "AA:BB:CC" }
        assertEquals("AA:BB:CC", vm.profile.value?.certFingerprint)
        assertNull(vm.prompt.value)
        vm.disconnect()
        awaitTrue { firstSession.closed }

        // Changed pin: prompt with old fingerprint, reject leaves stored pin untouched.
        val changedProfile = persisted(
            fixture,
            storedProfile(id = 8, host = "vnc.pin").copy(certFingerprint = "11:22:33"),
        )
        val secondSession = connectAndAwaitSession(fixture, changedProfile, 1)
        val reject = executor.submit<CertificateAnswer> { secondSession.certificateVerifier(cert) }
        awaitTrue { vm.prompt.value is SessionPrompt.Certificate }
        val changed = vm.prompt.value as SessionPrompt.Certificate
        assertTrue(changed.changed)
        assertEquals("11:22:33", changed.oldFingerprint)
        vm.rejectCertificate()
        val rejected = reject.get(5, TimeUnit.SECONDS)
        assertTrue(rejected is CertificateAnswer.Reject)
        assertEquals(VncErrorKind.CERTIFICATE_CHANGED, (rejected as CertificateAnswer.Reject).kind)
        awaitTrue { fixture.profileStore.rows[8]?.certFingerprint == "11:22:33" }
        vm.disconnect()
        awaitTrue { secondSession.closed }

        // Expired certificate: rejected immediately, no prompt shown.
        val expiredProfile = persisted(fixture, storedProfile(id = 70, host = "vnc.pin"))
        val thirdSession = connectAndAwaitSession(fixture, expiredProfile, 2)
        val expiredCert = serverCertificate(now, "DD:EE:FF", notAfter = now - 60_000)
        val immediate = thirdSession.certificateVerifier(expiredCert)
        assertTrue(immediate is CertificateAnswer.Reject)
        assertEquals(VncErrorKind.CERTIFICATE_REJECTED, (immediate as CertificateAnswer.Reject).kind)
        assertNull(vm.prompt.value)
        vm.disconnect()
        awaitTrue { thirdSession.closed }
    }

    @Test
    fun cp7T02_repeatedDisconnectClosesSessionOnceAndReachesClosedOnce() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel
        val fake = connectAndAwaitSession(fixture, profile)
        vm.disconnect()
        vm.disconnect()
        awaitTrue { fake.closed }
        vm.disconnect()
        scheduler.advanceUntilIdle()
        assertEquals(1, fake.closeCount)
        assertTrue(vm.state.value is SessionState.Closed)
        assertNull(vm.activeSession.value)
    }

    @Test
    fun cp7T03_disconnectBeforeFirstFrameAndWhileConnecting() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel
        val fake = connectAndAwaitSession(fixture, profile)
        assertTrue(vm.state.value is SessionState.Connecting)
        vm.disconnect()
        awaitTrue { fake.closed }
        assertEquals(1, fake.closeCount)
        assertTrue(vm.state.value is SessionState.Closed)
    }

    @Test
    fun cp7T14_viewModelDestructionClosesActiveSessionExactlyOnce() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel
        val fake = connectAndAwaitSession(fixture, profile)
        val method = SessionViewModel::class.java.getDeclaredMethod("onCleared")
        method.isAccessible = true
        method.invoke(vm)
        awaitTrue { fake.closed }
        // Repeated destruction/cleanup must not close the native session twice.
        method.invoke(vm)
        scheduler.advanceUntilIdle()
        assertEquals(1, fake.closeCount)
        assertNull(vm.activeSession.value)
    }

    @Test
    fun cp7T16_concurrentDisconnectRequestsCloseExactlyOnce() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel
        val fake = connectAndAwaitSession(fixture, profile)
        val multi = Executors.newFixedThreadPool(4)
        try {
            val tasks = (0 until 4).map { multi.submit { vm.disconnect() } }
            tasks.forEach { it.get(5, TimeUnit.SECONDS) }
        } finally {
            multi.shutdownNow()
        }
        awaitTrue { fake.closed }
        scheduler.advanceUntilIdle()
        assertEquals(1, fake.closeCount)
        assertNull(vm.activeSession.value)
    }

    @Test
    fun cp7T15_replacementSessionIsIsolatedFromPreviousTeardown() {
        val fixture = Fixture()
        val profile = persisted(fixture, storedProfile(id = 1))
        val vm = fixture.viewModel
        val first = connectAndAwaitSession(fixture, profile, 0)
        vm.disconnect()
        awaitTrue { first.closed }
        val second = connectAndAwaitSession(fixture, profile, 1)
        assertNotSame(first, second)
        assertFalse(second.closed)
        assertEquals(1, first.closeCount)
        assertEquals(0, second.closeCount)
        assertSame(second, vm.activeSession.value)
    }

    private fun serverCertificate(
        now: Long,
        fingerprint: String,
        notAfter: Long = now + 3_600_000,
    ): ServerCertificate {
        val leaf = FakeX509Certificate(Date(now - 60_000), Date(notAfter))
        return ServerCertificate(
            certificates = listOf(leaf),
            subject = "CN=vnc.pin",
            issuer = "CN=vnc.pin",
            notBefore = leaf.notBefore.time,
            notAfter = leaf.notAfter.time,
            sha256Fingerprint = fingerprint,
        )
    }

    private class FakeX509Certificate(
        private val from: Date,
        private val until: Date,
    ) : X509Certificate() {
        override fun getNotBefore(): Date = from
        override fun getNotAfter(): Date = until
        override fun checkValidity() = Unit
        override fun checkValidity(date: Date?) = Unit
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): BigInteger = BigInteger.ONE
        @Deprecated("Deprecated in Java")
        override fun getIssuerDN(): Principal? = null
        @Deprecated("Deprecated in Java")
        override fun getSubjectDN(): Principal? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = -1
        override fun getEncoded(): ByteArray = throw CertificateEncodingException("test certificate")
        override fun getTBSCertificate(): ByteArray = throw CertificateEncodingException("test certificate")
        override fun getSignature(): ByteArray = ByteArray(0)
        override fun getSigAlgName(): String = "NONE"
        override fun getSigAlgOID(): String = "0.0"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getPublicKey(): PublicKey? = null
        override fun verify(key: PublicKey?) = throw CertificateEncodingException("test certificate")
        override fun verify(key: PublicKey?, sigProvider: String?) =
            throw CertificateEncodingException("test certificate")
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String>? = null
        override fun getNonCriticalExtensionOIDs(): MutableSet<String>? = null
        override fun getExtensionValue(oid: String?): ByteArray? = null
        override fun toString(): String = "FakeX509Certificate($from..$until)"
    }
}
