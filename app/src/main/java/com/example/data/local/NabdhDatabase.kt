package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ArticleEntity::class, BriefingEntity::class, CustomSourceEntity::class],
    version = 4,
    exportSchema = false
)
abstract class NabdhDatabase : RoomDatabase() {
    abstract fun articleDao(): ArticleDao
    abstract fun customSourceDao(): CustomSourceDao

    companion object {
        /** v2: adds the custom_sources table (user-added websites / feeds). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_sources` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `feedType` TEXT NOT NULL,
                        `feedUrl` TEXT NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        /** v3: cached Arabic title translation + in-app Arabic reader content. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `articles` ADD COLUMN `titleAr` TEXT")
                db.execSQL("ALTER TABLE `articles` ADD COLUMN `readerContentAr` TEXT")
            }
        }

        /** v4: cached comprehensive Arabic summary («ملخص كامل»). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `articles` ADD COLUMN `fullSummaryAr` TEXT")
            }
        }

        @Volatile
        private var INSTANCE: NabdhDatabase? = null

        fun getInstance(context: Context): NabdhDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NabdhDatabase::class.java,
                    "nabdh_news_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
