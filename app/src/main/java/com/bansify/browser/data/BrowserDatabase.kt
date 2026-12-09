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
        version = 4,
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

        internal fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            return runCatching {
                db.query("PRAGMA table_info(`$table`)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                            return@use true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
        }

        internal fun ensureAllTablesAndColumns(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bookmarks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `folder` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `visitedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `downloads` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `fileName` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `downloadedAt` INTEGER NOT NULL,
                    `localPath` TEXT NOT NULL,
                    `managerId` INTEGER NOT NULL DEFAULT -1
                )
                """.trimIndent()
            )
            if (!hasColumn(db, "downloads", "managerId")) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN managerId INTEGER NOT NULL DEFAULT -1")
            }

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `shortcuts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `accentColor` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `saved_tabs` (
                    `tabId` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `isDesktopSite` INTEGER NOT NULL,
                    `lastAccessedAt` INTEGER NOT NULL,
                    `groupName` TEXT DEFAULT NULL,
                    `groupColor` INTEGER DEFAULT NULL,
                    `sortOrder` INTEGER NOT NULL DEFAULT 0,
                    PRIMARY KEY(`tabId`)
                )
                """.trimIndent()
            )
            if (!hasColumn(db, "saved_tabs", "groupName")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupName TEXT DEFAULT NULL")
            }
            if (!hasColumn(db, "saved_tabs", "groupColor")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupColor INTEGER DEFAULT NULL")
            }
            if (!hasColumn(db, "saved_tabs", "sortOrder")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }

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

        /** Adds the DownloadManager id to existing download rows without dropping user data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "downloads", "managerId")) {
                    db.execSQL("ALTER TABLE downloads ADD COLUMN managerId INTEGER NOT NULL DEFAULT -1")
                }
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
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 3 -> 4 schema reconciliation migration:
         * Reconciles any pre-existing v3 database created across intermediate builds by
         * verifying all tables and columns idempotently without losing user data.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        val MIGRATION_4_3 = object : Migration(4, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "bansify_browser.db"
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
