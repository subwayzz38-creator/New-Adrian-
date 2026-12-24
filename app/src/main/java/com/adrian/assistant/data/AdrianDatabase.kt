package com.adrian.assistant.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [NotificationRecord::class], version = 1, exportSchema = false)
abstract class AdrianDatabase : RoomDatabase() {
    abstract fun notificationDao(): NotificationDao

    companion object {
        @Volatile private var INSTANCE: AdrianDatabase? = null

        fun get(context: Context): AdrianDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(
                context.applicationContext,
                AdrianDatabase::class.java,
                "adrian_local.db"
            ).build().also { INSTANCE = it }
        }
    }
}
