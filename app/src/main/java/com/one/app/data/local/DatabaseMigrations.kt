package com.one.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrações explícitas de schema do Room preservando dados de versões anteriores.
 */
object DatabaseMigrations {
    private const val SQLITE_UUID_V4_EXPR =
        "lower(hex(randomblob(4)) || '-' || hex(randomblob(2)) || '-4' || " +
            "substr(hex(randomblob(2)), 2) || '-' || " +
            "substr('89ab', abs(random()) % 4 + 1, 1) || substr(hex(randomblob(2)), 2) || '-' || " +
            "hex(randomblob(6)))"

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

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `characters` ADD COLUMN `clientId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `characters` ADD COLUMN `userId` TEXT")
            db.execSQL("ALTER TABLE `characters` ADD COLUMN `syncStatusKey` TEXT NOT NULL DEFAULT 'pending'")
            db.execSQL("ALTER TABLE `characters` ADD COLUMN `updatedAtMillis` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                UPDATE `characters`
                SET `clientId` = $SQLITE_UUID_V4_EXPR,
                    `updatedAtMillis` = `createdAtEpochMillis`
                WHERE `clientId` = ''
                """.trimIndent(),
            )

            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `clientId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `userId` TEXT")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `syncStatusKey` TEXT NOT NULL DEFAULT 'pending'")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `retryCount` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `lastSyncAttemptMillis` INTEGER")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `lastSyncError` TEXT")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `updatedAtMillis` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                UPDATE `activity_sessions`
                SET `clientId` = $SQLITE_UUID_V4_EXPR,
                    `updatedAtMillis` = COALESCE(`endedAtMillis`, `startedAtMillis`)
                WHERE `clientId` = ''
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS `index_activity_sessions_clientId`
                ON `activity_sessions` (`clientId`)
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `xpAwarded` INTEGER")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `bonusXpAwarded` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `xpStatusKey` TEXT NOT NULL DEFAULT 'pending_validation'")
            db.execSQL("ALTER TABLE `activity_sessions` ADD COLUMN `leveledUp` INTEGER NOT NULL DEFAULT 0")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `character_progression_local` (
                    `id` INTEGER NOT NULL,
                    `totalXp` INTEGER NOT NULL,
                    `level` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_quests_local` (
                    `id` TEXT NOT NULL,
                    `code` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `weekStartIso` TEXT NOT NULL,
                    `progressValue` INTEGER NOT NULL,
                    `targetValue` INTEGER NOT NULL,
                    `rewardXp` INTEGER NOT NULL,
                    `unitLabel` TEXT NOT NULL,
                    `isCompleted` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `user_achievements_local` (
                    `code` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `rewardXp` INTEGER NOT NULL,
                    `isUnlocked` INTEGER NOT NULL,
                    `unlockedAtMillis` INTEGER,
                    `sortOrder` INTEGER NOT NULL,
                    PRIMARY KEY(`code`)
                )
                """.trimIndent(),
            )
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `characters` ADD COLUMN `genderKey` TEXT NOT NULL DEFAULT 'masculino'")
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `avatar_loadout_local` (
                    `id` INTEGER NOT NULL,
                    `roadBikeCode` TEXT NOT NULL,
                    `helmetCode` TEXT NOT NULL,
                    `jerseyCode` TEXT NOT NULL,
                    `auraCode` TEXT NOT NULL,
                    `frameCode` TEXT NOT NULL,
                    `titleCode` TEXT NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    `pendingSync` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
        }
    }
}
