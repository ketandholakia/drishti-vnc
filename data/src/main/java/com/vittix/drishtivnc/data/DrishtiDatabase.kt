package com.vittix.drishtivnc.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ConnectionProfile::class], version = 3, exportSchema = true)
abstract class DrishtiDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        /** Statements of the 1→2 migration; shared with the instrumented migration test. */
        val MIGRATION_1_2_SQL: List<String> = listOf(
            "ALTER TABLE profiles ADD COLUMN security TEXT NOT NULL DEFAULT 'prefer'",
            "ALTER TABLE profiles ADD COLUMN clipboardEnabled INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN saveVncPassword INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN vncPasswordRef TEXT",
            "ALTER TABLE profiles ADD COLUMN certFingerprint TEXT",
            "ALTER TABLE profiles ADD COLUMN requireBiometric INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN sshEnabled INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN sshHost TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE profiles ADD COLUMN sshPort INTEGER NOT NULL DEFAULT 22",
            "ALTER TABLE profiles ADD COLUMN sshUsername TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE profiles ADD COLUMN sshAuth TEXT NOT NULL DEFAULT 'password'",
            "ALTER TABLE profiles ADD COLUMN sshSavePassword INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN sshPasswordRef TEXT",
            "ALTER TABLE profiles ADD COLUMN sshKeyRef TEXT",
            "ALTER TABLE profiles ADD COLUMN sshKeyName TEXT",
            "ALTER TABLE profiles ADD COLUMN sshSavePassphrase INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE profiles ADD COLUMN sshKeyPassphraseRef TEXT",
            "ALTER TABLE profiles ADD COLUMN sshHostKeyFingerprint TEXT",
        )

        /** Statements of the 2→3 migration; shared with the instrumented migration test. */
        val MIGRATION_2_3_SQL: List<String> = listOf(
            "ALTER TABLE profiles ADD COLUMN clipboardPolicy TEXT NOT NULL DEFAULT 'disabled'",
            "UPDATE profiles SET clipboardPolicy = 'both' WHERE clipboardEnabled = 1",
        )

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_1_2_SQL.forEach(db::execSQL)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_2_3_SQL.forEach(db::execSQL)
            }
        }

        /** Production database file name. */
        const val DEFAULT_NAME: String = "drishti.db"

        fun build(context: Context): DrishtiDatabase = build(context, DEFAULT_NAME)

        /**
         * Same builder with an explicit file name, so instrumented tests can
         * open a disposable database without touching the user's `drishti.db`.
         */
        fun build(context: Context, databaseName: String): DrishtiDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DrishtiDatabase::class.java,
                databaseName,
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

        /** Builds the app's profile repository without leaking Room types to callers. */
        fun repository(context: Context): ProfileRepository =
            ProfileRepository(build(context).profileDao(), FileThumbnailStore(context))

        fun repository(context: Context, secrets: SecretsRepository): ProfileRepository =
            ProfileRepository(build(context).profileDao(), FileThumbnailStore(context), secrets)
    }
}
