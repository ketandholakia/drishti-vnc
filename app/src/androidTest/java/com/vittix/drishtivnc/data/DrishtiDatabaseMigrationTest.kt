package com.vittix.drishtivnc.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * DV-04 CP-6: exercises the production migration SQL (MIGRATION_1_2_SQL and
 * MIGRATION_2_3_SQL, the same statements MIGRATION_1_2/MIGRATION_2_3 run)
 * against the exported Room schema on a real framework SQLite database.
 *
 * This is a SQL-level check only: it does not open the database through Room.
 * Room itself opening and migrating a historical v1/v2 file (migration
 * execution, schema validation and DAO read) is covered by
 * RoomMigrationInstrumentedTest.
 */
@RunWith(AndroidJUnit4::class)
class DrishtiDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "cp6-migration-test.db"
    private var db: SQLiteDatabase? = null

    @Before
    fun createV1Database() {
        context.deleteDatabase(dbName)
        val database = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        database.execSQL(
            "CREATE TABLE IF NOT EXISTS `profiles` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `host` TEXT NOT NULL, " +
                "`port` INTEGER NOT NULL, `username` TEXT NOT NULL, " +
                "`quality` TEXT NOT NULL, `lastUsedAt` INTEGER NOT NULL, " +
                "`thumbnailPath` TEXT)",
        )
        database.version = 1
        db = database
    }

    @After
    fun cleanUp() {
        db?.close()
        context.deleteDatabase(dbName)
    }

    private fun migrateTo3() {
        val database = db!!
        DrishtiDatabase.MIGRATION_1_2_SQL.forEach(database::execSQL)
        DrishtiDatabase.MIGRATION_2_3_SQL.forEach(database::execSQL)
        database.version = 3
    }

    private fun columnInfo(): Map<String, Pair<String, Boolean>> {
        val columns = linkedMapOf<String, Pair<String, Boolean>>()
        db!!.rawQuery("PRAGMA table_info(`profiles`)", null).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(c.getColumnIndexOrThrow("name"))
                val type = c.getString(c.getColumnIndexOrThrow("type"))
                val notNull = c.getInt(c.getColumnIndexOrThrow("notnull")) != 0
                columns[name] = type to notNull
            }
        }
        return columns
    }

    private fun expectedColumns(): Map<String, Pair<String, Boolean>> {
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val json = testAssets.open(
            "com.vittix.drishtivnc.data.DrishtiDatabase/3.json",
        ).bufferedReader().use { it.readText() }
        val fields = JSONObject(json)
            .getJSONObject("database")
            .getJSONArray("entities")
            .getJSONObject(0)
            .getJSONArray("fields")
        val expected = linkedMapOf<String, Pair<String, Boolean>>()
        for (i in 0 until fields.length()) {
            val f = fields.getJSONObject(i)
            expected[f.getString("columnName")] =
                f.getString("affinity") to f.optBoolean("notNull", false)
        }
        return expected
    }

    @Test
    fun cp6S01_migrate1to3MatchesExportedSchema() {
        migrateTo3()
        assertEquals(expectedColumns(), columnInfo())
    }

    @Test
    fun cp6S02_migrate1to2DefaultsPreserveExistingRow() {
        db!!.execSQL(
            "INSERT INTO profiles (name, host, port, username, quality, lastUsedAt) " +
                "VALUES ('home', 'vnc.example', 5900, 'me', 'balanced', 0)",
        )
        migrateTo3()
        db!!.rawQuery(
            "SELECT name, security, sshPort, clipboardPolicy FROM profiles",
            null,
        ).use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("home", c.getString(0))
            assertEquals("prefer", c.getString(1))
            assertEquals(22, c.getInt(2))
            assertEquals("disabled", c.getString(3))
        }
    }

    @Test
    fun cp6S03_migrate2to3MapsClipboardEnabledRows() {
        val database = db!!
        DrishtiDatabase.MIGRATION_1_2_SQL.forEach(database::execSQL)
        database.insert(
            "profiles",
            null,
            ContentValues().apply {
                put("name", "on")
                put("host", "a")
                put("port", 5900)
                put("username", "u")
                put("quality", "balanced")
                put("lastUsedAt", 0)
                put("clipboardEnabled", 1)
            },
        )
        database.insert(
            "profiles",
            null,
            ContentValues().apply {
                put("name", "off")
                put("host", "b")
                put("port", 5900)
                put("username", "u")
                put("quality", "balanced")
                put("lastUsedAt", 0)
                put("clipboardEnabled", 0)
            },
        )
        DrishtiDatabase.MIGRATION_2_3_SQL.forEach(database::execSQL)
        database.version = 3

        val rows = buildList {
            database.rawQuery(
                "SELECT name, clipboardPolicy FROM profiles ORDER BY name",
                null,
            ).use { c ->
                while (c.moveToNext()) add(c.getString(0) to c.getString(1))
            }
        }
        assertEquals(listOf("off" to "disabled", "on" to "both"), rows)
    }
}
