package com.bansify.browser.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

    @Database(
        entities = [
            BookmarkEntity::class,
            HistoryEntity::class,
            DownloadEntity::class,
            ShortcutEntity::class,
            SavedTabEntity::class,
            CredentialEntity::class,
            ReadingListEntity::class
        ],
        version = 3,
        // Schema export needs a dedicated KSP/Room schemaLocation setup that currently
        // crashes this project's KSP runtime (ApplicationManager null). Keep false until
        // the toolchain is upgraded; migrations remain explicit in code (AGENTS.md rule 5).
        exportSchema = false
    )
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun browserDao(): BrowserDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        /** Adds the DownloadManager id to existing download rows without dropping user data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN managerId INTEGER NOT NULL DEFAULT -1")
            }
        }

        /**
         * Phase 2 schema migration:
         * - Persists tab group metadata (`groupName`, `groupColor`, `sortOrder`) on `saved_tabs`
         * - Creates `credentials` table for Android Keystore AES-GCM encrypted passwords
         * - Creates `reading_list` table for offline-capable reading list articles
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupName TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupColor INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credentials` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `origin` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `passwordCipher` TEXT NOT NULL,
                        `iv` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reading_list` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `domain` TEXT NOT NULL,
                        `articleText` TEXT NOT NULL,
                        `thumbnailBase64` TEXT NOT NULL,
                        `isRead` INTEGER NOT NULL DEFAULT 0,
                        `savedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "bansify_browser.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
