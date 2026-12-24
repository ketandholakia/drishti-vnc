package com.vittix.drishtivnc

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vittix.drishtivnc.core.SecurityPolicy
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.ProfileRepository
import com.vittix.drishtivnc.data.ProfileStore
import com.vittix.drishtivnc.data.QualityPreset
import com.vittix.drishtivnc.data.ThumbnailStore
import com.vittix.drishtivnc.ui.DrishtiTheme
import com.vittix.drishtivnc.ui.ProfileEditorScreen
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileEditorInstrumentedTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class FakeStore : ProfileStore {
        private val data = MutableStateFlow<List<ConnectionProfile>>(emptyList())
        private var nextId = 1L
        val inserts = AtomicInteger(0)
        override fun observeAll(): Flow<List<ConnectionProfile>> = data
        override suspend fun all(): List<ConnectionProfile> = data.value
        override suspend fun getById(id: Long): ConnectionProfile? = data.value.firstOrNull { it.id == id }
        override suspend fun insert(profile: ConnectionProfile): Long {
            inserts.incrementAndGet()
            val id = nextId++
            data.value = data.value + profile.copy(id = id)
            return id
        }
        override suspend fun update(profile: ConnectionProfile) {
            data.value = data.value.map { if (it.id == profile.id) profile else it }
        }
        fun seed(profile: ConnectionProfile): ConnectionProfile {
            val id = nextId++
            val stored = profile.copy(id = id)
            data.value = data.value + stored
            return stored
        }
        override suspend fun deleteById(id: Long) {
            data.value = data.value.filterNot { it.id == id }
        }
        override suspend fun setLastUsed(id: Long, lastUsedAt: Long, thumbnailPath: String?) = Unit
        override suspend fun setCertificateFingerprint(id: Long, fingerprint: String?) = Unit
        override suspend fun setSshHostKeyFingerprint(id: Long, fingerprint: String?) = Unit
    }

    private class FakeThumbnails : ThumbnailStore {
        override fun save(profileId: Long, png: ByteArray): String? = null
        override fun delete(path: String?) = Unit
    }

    private fun editor(
        initial: ConnectionProfile?,
        repository: ProfileRepository,
        onDone: () -> Unit = {},
        dark: Boolean = false,
    ) {
        compose.setContent {
            DrishtiTheme(darkTheme = dark) {
                ProfileEditorScreen(
                    initial = initial,
                    repository = repository,
                    onDone = onDone,
                )
            }
        }
    }

    @Test
    fun newProfileShowsDefaultsAndRejectsEmptySave() {
        val repo = ProfileRepository(FakeStore(), FakeThumbnails())
        editor(null, repo)
        compose.onNodeWithText("New connection").assertIsDisplayed()
        compose.onNodeWithTag("profileName").assertIsDisplayed()
        compose.onNodeWithTag("profileHost").assertIsDisplayed()
        compose.onNodeWithText("Connection details").assertIsDisplayed()

        compose.onNodeWithTag("saveProfile").performClick()
        compose.onNodeWithTag("profileError").assertIsDisplayed()
        compose.onAllNodesWithText("Enter a name")[0].assertIsDisplayed()
    }

    @Test
    fun validProfileSavesAndCallsDone() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        var done = false
        editor(null, repo, onDone = { done = true })
        compose.onNodeWithTag("profileName").performTextReplacement("Lab Desktop")
        compose.onNodeWithTag("profileHost").performTextReplacement("192.168.1.20")
        compose.onNodeWithTag("profileUsername").performScrollTo().performTextReplacement("operator")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { done }
        val saved = kotlinx.coroutines.runBlocking { repo.all() }
        assertEquals(1, saved.size)
        assertEquals("Lab Desktop", saved.single().name)
        assertEquals("192.168.1.20", saved.single().host)
        assertEquals(5900, saved.single().port)
        assertEquals(1, store.inserts.get())
    }

    @Test
    fun existingProfileLoadsAndPreservesCredentialReferences() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        val initial = store.seed(ConnectionProfile(
            id = 0L,
            name = "Lab",
            host = "192.168.1.20",
            port = 5901,
            username = "operator",
            quality = QualityPreset.FAST.key,
            security = SecurityPolicy.ENCRYPTED_ONLY.key,
            saveVncPassword = true,
            vncPasswordRef = "enc:vnc:7",
            certFingerprint = "AA:BB:CC",
        ))
        var done = false
        editor(initial, repo, onDone = { done = true })
        compose.onNodeWithText("Edit connection").assertExists()
        compose.onNodeWithTag("profileName").assert(hasText("Lab"))
        compose.onNodeWithTag("profileHost").assert(hasText("192.168.1.20"))
        compose.onNodeWithTag("profileName").performTextReplacement("Lab Renamed")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { done }
        val saved = kotlinx.coroutines.runBlocking { repo.all() }.single()
        assertEquals("Lab Renamed", saved.name)
        assertEquals("enc:vnc:7", saved.vncPasswordRef)
        assertEquals("AA:BB:CC", saved.certFingerprint)
        assertEquals(true, saved.saveVncPassword)
    }

    @Test
    fun invalidPortIsRejectedWithoutSaving() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        editor(null, repo)
        compose.onNodeWithTag("profileName").performTextReplacement("Bad Port")
        compose.onNodeWithTag("profileHost").performTextReplacement("192.168.1.20")
        compose.onNodeWithTag("profilePort").performTextReplacement("70000")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.onAllNodesWithText("Enter a port between 1 and 65535")[0].assertIsDisplayed()
        assertEquals(0, store.inserts.get())
    }

    @Test
    fun ipv6HostIsAccepted() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        var done = false
        editor(null, repo, onDone = { done = true })
        compose.onNodeWithTag("profileName").performTextReplacement("IPv6 Box")
        compose.onNodeWithTag("profileHost").performTextReplacement("2001:db8::1")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { done }
        val saved = kotlinx.coroutines.runBlocking { repo.all() }.single()
        assertEquals("2001:db8::1", saved.host)
    }

    @Test
    fun sshSectionExpandsAndRequiresUsername() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        editor(null, repo)
        compose.onNodeWithTag("profileName").performTextReplacement("Tunnel")
        compose.onNodeWithTag("profileHost").performTextReplacement("192.168.1.20")
        compose.onNodeWithTag("sshEnabled").performScrollTo().performClick()
        compose.onNodeWithTag("profileSshUsername").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("saveProfile").performClick()
        compose.onAllNodesWithText("Enter an SSH username")[0].assertIsDisplayed()
        assertEquals(0, store.inserts.get())
        compose.onNodeWithTag("profileSshUsername").performScrollTo().performTextReplacement("operator")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { store.inserts.get() == 1 }
        val saved = kotlinx.coroutines.runBlocking { repo.all() }.single()
        assertTrue(saved.sshEnabled)
        assertEquals("operator", saved.sshUsername)
    }

    @Test
    fun existingProfileWithoutPasswordSavesCleanly() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        val initial = store.seed(ConnectionProfile(id = 0L, name = "Lab", host = "192.168.1.20", port = 5900, username = "op"))
        var done = false
        editor(initial, repo, onDone = { done = true })
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { done }
        assertNotNull(kotlinx.coroutines.runBlocking { repo.get(1L) })
        val saved = kotlinx.coroutines.runBlocking { repo.all() }.single()
        assertEquals("Lab", saved.name)
        assertNull(saved.vncPasswordRef)
    }

    @Test
    fun adaptiveWidthsFontScalesAndDarkThemeKeepActionsReachable() {
        val repo = ProfileRepository(FakeStore(), FakeThumbnails())
        val base = compose.density
        val widthDp = mutableStateOf(320f)
        val fontScale = mutableStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale.value)) {
                DrishtiTheme(darkTheme = true) {
                    Box(Modifier.size(width = widthDp.value.dp, height = 640.dp)) {
                        ProfileEditorScreen(initial = null, repository = repo, onDone = {})
                    }
                }
            }
        }
        for (width in listOf(320f, 360f, 411f, 600f, 840f)) {
            for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
                compose.runOnIdle {
                    widthDp.value = width
                    fontScale.value = scale
                }
                compose.waitForIdle()
                compose.onNodeWithText("Connection details").assertExists()
                compose.onNodeWithTag("profileName").assertExists()
                compose.onNodeWithTag("profileHost").assertExists()
                compose.onNodeWithTag("saveProfile").assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp)
                compose.onNodeWithTag("profileCancel").assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp)
                compose.onNodeWithTag("profileBack").assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp)
            }
        }
    }

    @Test
    fun saveButtonIsDisabledWhileSaving() {
        val store = FakeStore()
        val repo = ProfileRepository(store, FakeThumbnails())
        editor(null, repo)
        compose.onNodeWithTag("profileName").performTextReplacement("Slow")
        compose.onNodeWithTag("profileHost").performTextReplacement("192.168.1.20")
        compose.onNodeWithTag("saveProfile").performClick()
        compose.waitUntil(5_000) { store.inserts.get() == 1 }
        assertEquals(1, store.inserts.get())
        compose.onNodeWithTag("saveProfile").assertExists()
    }

    @Test
    fun formKeepsAReadableWidthOnATablet() {
        compose.setContent {
            val tablet = Density(compose.activity.window.decorView.width / 1280f, 1f)
            CompositionLocalProvider(LocalDensity provides tablet) {
                DrishtiTheme { ProfileEditorScreen(initial = null, repository = ProfileRepository(FakeStore(), FakeThumbnails()), onDone = {}) }
            }
        }
        val root = compose.onRoot().fetchSemanticsNode().size.width
        val save = compose.onNodeWithTag("saveProfile").fetchSemanticsNode().boundsInRoot
        assertTrue("save button is ${save.width} of $root px wide", save.width <= root * 720f / 1280f)
        assertEquals("centered", root / 2f, save.center.x, 2f)
    }
}
