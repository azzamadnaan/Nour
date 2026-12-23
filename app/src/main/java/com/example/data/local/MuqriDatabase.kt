package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SurahEntity::class,
        AyahEntity::class,
        RecitationSessionEntity::class,
        OfflineModelEntity::class,
        ReciterAudioCacheEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MuqriDatabase : RoomDatabase() {
    abstract fun quranDao(): QuranDao

    companion object {
        @Volatile
        private var INSTANCE: MuqriDatabase? = null

        fun getInstance(context: Context): MuqriDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MuqriDatabase::class.java,
                    "muqri_quran_offline.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
