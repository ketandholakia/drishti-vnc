package com.vittix.drishtivnc.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ConnectionProfile::class], version = 1, exportSchema = false)
abstract class DrishtiDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        fun build(context: Context): DrishtiDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                DrishtiDatabase::class.java,
                "drishti.db",
            ).build()

        /** Builds the app's profile repository without leaking Room types to callers. */
        fun repository(context: Context): ProfileRepository =
            ProfileRepository(build(context).profileDao(), FileThumbnailStore(context))
    }
}
