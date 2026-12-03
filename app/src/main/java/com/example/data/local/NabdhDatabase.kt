package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ArticleEntity::class, BriefingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NabdhDatabase : RoomDatabase() {
    abstract fun articleDao(): ArticleDao

    companion object {
        @Volatile
        private var INSTANCE: NabdhDatabase? = null

        fun getInstance(context: Context): NabdhDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NabdhDatabase::class.java,
                    "nabdh_news_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
