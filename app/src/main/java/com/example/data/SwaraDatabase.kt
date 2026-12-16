package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VoiceModelEntity::class,
        VoiceReviewEntity::class,
        GeneratedClipEntity::class,
        ExternalApiConfigEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SwaraDatabase : RoomDatabase() {
    abstract fun swaraDao(): SwaraDao

    companion object {
        @Volatile
        private var instance: SwaraDatabase? = null

        fun getInstance(context: Context): SwaraDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SwaraDatabase::class.java,
                    "swaralab_studio.db"
                ).build().also { instance = it }
            }
        }
    }
}
