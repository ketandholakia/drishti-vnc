package com.vittix.drishtivnc.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ConnectionProfile::class], version = 3, exportSchema = false)
abstract class DrishtiDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE profiles ADD COLUMN security TEXT NOT NULL DEFAULT 'prefer'")
                db.execSQL("ALTER TABLE profiles ADD COLUMN clipboardEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN saveVncPassword INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN vncPasswordRef TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN certFingerprint TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN requireBiometric INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshHost TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshPort INTEGER NOT NULL DEFAULT 22")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshUsername TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshAuth TEXT NOT NULL DEFAULT 'password'")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshSavePassword INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshPasswordRef TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshKeyRef TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshKeyName TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshSavePassphrase INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshKeyPassphraseRef TEXT")
                db.execSQL("ALTER TABLE profiles ADD COLUMN sshHostKeyFingerprint TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE profiles ADD COLUMN clipboardPolicy TEXT NOT NULL DEFAULT 'disabled'",
                )
                db.execSQL(
                    "UPDATE profiles SET clipboardPolicy = 'both' WHERE clipboardEnabled = 1",
                )
            }
        }

        fun build(context: Context): DrishtiDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DrishtiDatabase::class.java,
                "drishti.db",
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

        /** Builds the app's profile repository without leaking Room types to callers. */
        fun repository(context: Context): ProfileRepository =
            ProfileRepository(build(context).profileDao(), FileThumbnailStore(context))

        fun repository(context: Context, secrets: SecretsRepository): ProfileRepository =
            ProfileRepository(build(context).profileDao(), FileThumbnailStore(context), secrets)
    }
}
