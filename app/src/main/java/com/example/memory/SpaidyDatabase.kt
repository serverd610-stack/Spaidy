package com.example.memory

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ConversationMessageEntity::class,
        ApprovedMemoryEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class SpaidyDatabase : RoomDatabase() {
    abstract fun memoryDao(): SpaidyMemoryDao

    companion object {
        private const val DB_NAME = "spaidy_memory.db"

        @Volatile
        private var INSTANCE: SpaidyDatabase? = null

        fun getInstance(context: Context): SpaidyDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpaidyDatabase::class.java,
                    DB_NAME,
                ).build().also { INSTANCE = it }
            }
    }
}
