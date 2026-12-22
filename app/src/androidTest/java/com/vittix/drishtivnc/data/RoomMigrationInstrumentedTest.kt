package com.vittix.drishtivnc.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * DV-04 CP-6-R1: opens historical v1/v2 databases through the real Room
 * database builder (migrations + schema validation + DAO read) on a disposable
 * database file. Never opens the production `drishti.db`.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigrationInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "cp6-room-migration-${UUID.randomUUID()}.db"
    private var room: DrishtiDatabase? = null
    private var raw: SQLiteDatabase? = null

    @After
    fun cleanUp() {
        room?.close()
        raw?.close()
        context.deleteDatabase(dbName)
    }

    private fun createV1(vararg inserts: String) {
        val database = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        database.execSQL(
            "CREATE TABLE IF NOT EXISTS `profiles` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `host` TEXT NOT NULL, " +
                "`port` INTEGER NOT NULL, `username` TEXT NOT NULL, " +
                "`quality` TEXT NOT NULL, `lastUsedAt` INTEGER NOT NULL, " +
                "`thumbnailPath` TEXT)",
        )
        inserts.forEach(database::execSQL)
        database.version = 1
        raw = database
    }

    private fun upgradeToV2() {
        val database = raw!!
        DrishtiDatabase.MIGRATION_1_2_SQL.forEach(database::execSQL)
        database.version = 2
    }

    private fun openWithRoom(): List<ConnectionProfile> {
        val database = DrishtiDatabase.build(context, dbName)
        room = database
        return runBlocking { database.profileDao().all() }
    }

    private fun assertFinalVersionAndColumns() {
        val database = room!!
        assertEquals(3, database.openHelper.writableDatabase.version)
        val columns = linkedSetOf<String>()
        database.openHelper.readableDatabase.query("PRAGMA table_info(`profiles`)").use { c ->
            while (c.moveToNext()) columns += c.getString(c.getColumnIndexOrThrow("name"))
        }
        assertEquals(27, columns.size)
        assertEquals(true, columns.containsAll(expectedColumnNames()))
    }

    private fun expectedColumnNames(): Set<String> = setOf(
        "id", "name", "host", "port", "username", "quality", "lastUsedAt", "thumbnailPath",
        "security", "clipboardEnabled", "saveVncPassword", "vncPasswordRef", "certFingerprint",
        "requireBiometric", "sshEnabled", "sshHost", "sshPort", "sshUsername", "sshAuth",
        "sshSavePassword", "sshPasswordRef", "sshKeyRef", "sshKeyName", "sshSavePassphrase",
        "sshKeyPassphraseRef", "sshHostKeyFingerprint", "clipboardPolicy",
    )

    @Test
    fun cp6r1S08_productionDefaultNameIsUnchanged() {
        assertEquals("drishti.db", DrishtiDatabase.DEFAULT_NAME)
    }

    @Test
    fun cp6r1S09_roomOpenMigratesV1ToV3PreservingRowsAndDefaults() {
        createV1(
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt, thumbnailPath) " +
                "VALUES ('legacy-home', 'vnc.legacy', 5901, 'alice', 'best', 123456789, '/data/thumbnails/legacy.png')",
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt, thumbnailPath) " +
                "VALUES ('legacy-null', 'vnc.legacy', 5900, 'bob', 'fast', 42, NULL)",
        )

        val rows = openWithRoom().associateBy { it.name }
        assertFinalVersionAndColumns()

        val home = rows.getValue("legacy-home")
        assertEquals(5901, home.port)
        assertEquals("vnc.legacy", home.host)
        assertEquals("alice", home.username)
        assertEquals("best", home.quality)
        assertEquals(123456789L, home.lastUsedAt)
        assertEquals("/data/thumbnails/legacy.png", home.thumbnailPath)
        assertEquals("prefer", home.security)
        assertEquals(false, home.clipboardEnabled)
        assertEquals("disabled", home.clipboardPolicy)
        assertEquals(ClipboardPolicy.DISABLED, home.clipboardMode)
        assertEquals(false, home.saveVncPassword)
        assertNull(home.vncPasswordRef)
        assertNull(home.certFingerprint)
        assertEquals(false, home.requireBiometric)
        assertEquals(false, home.sshEnabled)
        assertEquals("", home.sshHost)
        assertEquals(22, home.sshPort)
        assertEquals("", home.sshUsername)
        assertEquals("password", home.sshAuth)
        assertEquals(false, home.sshSavePassword)
        assertNull(home.sshPasswordRef)
        assertNull(home.sshKeyRef)
        assertNull(home.sshKeyName)
        assertEquals(false, home.sshSavePassphrase)
        assertNull(home.sshKeyPassphraseRef)
        assertNull(home.sshHostKeyFingerprint)

        val second = rows.getValue("legacy-null")
        assertNull(second.thumbnailPath)
        assertEquals("fast", second.quality)
        assertEquals("disabled", second.clipboardPolicy)
        assertEquals(22, second.sshPort)
        assertEquals(2, rows.size)
    }

    @Test
    fun cp6r1S10_roomOpenMigratesV2ToV3PreservingSecretsPinsAndNullableFields() {
        createV1(
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt, thumbnailPath) " +
                "VALUES ('full', 'vnc.full', 5900, 'u1', 'balanced', 111, '/data/thumbnails/full.png')",
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt, thumbnailPath) " +
                "VALUES ('minimal', 'vnc.min', 5900, 'u2', 'fast', 222, NULL)",
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt, thumbnailPath) " +
                "VALUES ('clipboard-on', 'vnc.clip', 5900, 'u3', 'best', 333, NULL)",
        )
        upgradeToV2()
        val database = raw!!
        database.execSQL(
            "UPDATE profiles SET security='strict', clipboardEnabled=1, saveVncPassword=1, " +
                "vncPasswordRef='vnc:full:vncPassword', certFingerprint='sha256:AAAA', requireBiometric=1, " +
                "sshEnabled=1, sshHost='bastion', sshPort=2222, sshUsername='tunnel', sshAuth='key', " +
                "sshSavePassword=1, sshPasswordRef='vnc:full:sshPassword', sshKeyRef='vnc:full:sshKey', " +
                "sshKeyName='id_ed25519', sshSavePassphrase=1, sshKeyPassphraseRef='vnc:full:sshKeyPassphrase', " +
                "sshHostKeyFingerprint='ssh-ed25519:BBBB' WHERE name='full'",
        )
        database.execSQL("UPDATE profiles SET clipboardEnabled=1 WHERE name='clipboard-on'")

        val rows = openWithRoom().associateBy { it.name }
        assertFinalVersionAndColumns()

        val full = rows.getValue("full")
        assertEquals("strict", full.security)
        assertEquals(true, full.clipboardEnabled)
        assertEquals("both", full.clipboardPolicy)
        assertEquals(ClipboardPolicy.BIDIRECTIONAL, full.clipboardMode)
        assertEquals(true, full.saveVncPassword)
        assertEquals("vnc:full:vncPassword", full.vncPasswordRef)
        assertEquals("sha256:AAAA", full.certFingerprint)
        assertEquals(true, full.requireBiometric)
        assertEquals(true, full.sshEnabled)
        assertEquals("bastion", full.sshHost)
        assertEquals(2222, full.sshPort)
        assertEquals("tunnel", full.sshUsername)
        assertEquals("key", full.sshAuth)
        assertEquals(true, full.sshSavePassword)
        assertEquals("vnc:full:sshPassword", full.sshPasswordRef)
        assertEquals("vnc:full:sshKey", full.sshKeyRef)
        assertEquals("id_ed25519", full.sshKeyName)
        assertEquals(true, full.sshSavePassphrase)
        assertEquals("vnc:full:sshKeyPassphrase", full.sshKeyPassphraseRef)
        assertEquals("ssh-ed25519:BBBB", full.sshHostKeyFingerprint)
        assertEquals("/data/thumbnails/full.png", full.thumbnailPath)
        assertEquals(111L, full.lastUsedAt)

        val minimal = rows.getValue("minimal")
        assertEquals("prefer", minimal.security)
        assertEquals("disabled", minimal.clipboardPolicy)
        assertNull(minimal.thumbnailPath)
        assertNull(minimal.vncPasswordRef)
        assertNull(minimal.certFingerprint)
        assertNull(minimal.sshPasswordRef)
        assertNull(minimal.sshKeyRef)
        assertNull(minimal.sshKeyName)
        assertNull(minimal.sshHostKeyFingerprint)
        assertEquals("", minimal.sshHost)
        assertEquals(22, minimal.sshPort)
        assertEquals("password", minimal.sshAuth)

        val clip = rows.getValue("clipboard-on")
        assertEquals("both", clip.clipboardPolicy)
        assertEquals(false, clip.saveVncPassword)
        assertNull(clip.vncPasswordRef)
        assertNull(clip.thumbnailPath)
        assertEquals(3, rows.size)
    }
}
