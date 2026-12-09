package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalProfileEntity::class,
        AppSettingsEntity::class,
        WatchlistEntity::class,
        WatchHistoryEntity::class,
        ActivityLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LixdoraDatabase : RoomDatabase() {

    abstract fun lixdoraDao(): LixdoraDao

    companion object {
        const val DATABASE_NAME = "lixdora_local.db"

        @Volatile
        private var INSTANCE: LixdoraDatabase? = null

        fun getInstance(context: Context): LixdoraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LixdoraDatabase::class.java,
                    DATABASE_NAME
                )
                    // TRUNCATE keeps all committed state inside lixdora_local.db for clean Android Auto Backup
                    .setJournalMode(JournalMode.TRUNCATE)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
