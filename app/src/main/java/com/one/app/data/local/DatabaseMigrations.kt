package com.one.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrações explícitas de schema do Room preservando dados de versões anteriores.
 */
object DatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `activity_sessions` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `typeKey` TEXT NOT NULL,
                    `statusKey` TEXT NOT NULL,
                    `startedAtMillis` INTEGER NOT NULL,
                    `endedAtMillis` INTEGER,
                    `activeDurationMillis` INTEGER NOT NULL,
                    `lastResumedAtMillis` INTEGER,
                    `totalDistanceMeters` REAL NOT NULL,
                    `currentSegmentIndex` INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `track_points` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `sessionId` INTEGER NOT NULL,
                    `segmentIndex` INTEGER NOT NULL,
                    `latitude` REAL NOT NULL,
                    `longitude` REAL NOT NULL,
                    `timestampMillis` INTEGER NOT NULL,
                    `accuracyMeters` REAL NOT NULL,
                    `speedMetersPerSecond` REAL,
                    FOREIGN KEY(`sessionId`) REFERENCES `activity_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE INDEX IF NOT EXISTS `index_track_points_sessionId_timestampMillis`
                ON `track_points` (`sessionId`, `timestampMillis`)
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `averageSpeedMps` REAL")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `maxSpeedMps` REAL")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `averagePaceSecondsPerKm` REAL")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `validPointCount` INTEGER NOT NULL DEFAULT 0")
        }
    }
}
