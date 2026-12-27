package com.one.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.one.app.data.repository.HybridAvatarRepository
import com.one.app.data.repository.RoomActivityRepository
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.data.repository.RoomProgressionRepository
import com.one.app.domain.Character
import com.one.app.domain.CharacterGender
import com.one.app.domain.Race
import com.one.app.domain.avatar.AvatarLoadout
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.progression.AchievementProgress
import com.one.app.domain.progression.ActivityXpStatus
import com.one.app.domain.progression.CharacterProgression
import com.one.app.domain.progression.QuestProgress
import com.one.app.domain.progression.RemoteProgressionSnapshot
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migrate1To5PreservesCharacterAndSupportsAllTables() = runTest {
        val dbName = "migration-test-1-5.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO characters (id, name, raceKey, createdAtEpochMillis)
                VALUES (1, 'Thorin', 'anao', 1700000000000)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
                DatabaseMigrations.MIGRATION_4_5,
                DatabaseMigrations.MIGRATION_5_6,
                DatabaseMigrations.MIGRATION_6_7,
            )
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            assertEquals(Character(name = "Thorin", race = Race.ANAO), characterRepo.getCharacter())
            assertTrue(characterRepo.getCharacterRecord()!!.clientId.isNotBlank())

            val activityRepo = RoomActivityRepository(migratedDb.activityDao())
            val session = ActivityStateMachine.start(ActivityType.RUNNING, nowMillis = 1_000L)
            val sessionId = activityRepo.createSession(session)
            activityRepo.addTrackPoint(
                TrackPoint(
                    sessionId = sessionId,
                    segmentIndex = 0,
                    latitude = -23.5505,
                    longitude = -46.6333,
                    timestampMillis = 2_000L,
                    accuracyMeters = 6f,
                ),
            )
            assertEquals(sessionId, activityRepo.getActiveSession()?.id)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrate4To5PreservesSessionsAndPersistsProgressionCacheOffline() = runTest {
        val dbName = "migration-test-4-5.db"
        helper.createDatabase(dbName, 4).apply {
            execSQL(
                """
                INSERT INTO characters (id, name, raceKey, createdAtEpochMillis, clientId, userId, syncStatusKey, updatedAtMillis)
                VALUES (1, 'Lira', 'elfo', 1700000000000, 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'user-1', 'synced', 1700000000000)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO activity_sessions (
                    id, typeKey, statusKey, startedAtMillis, endedAtMillis,
                    activeDurationMillis, lastResumedAtMillis, totalDistanceMeters, currentSegmentIndex,
                    averageSpeedMps, maxSpeedMps, averagePaceSecondsPerKm, validPointCount,
                    clientId, userId, syncStatusKey, retryCount, lastSyncAttemptMillis, lastSyncError, updatedAtMillis
                ) VALUES
                    (10, 'running', 'completed', 0, 1200000, 1200000, NULL, 3000.0, 0, 2.5, 3.2, 400.0, 5,
                     'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb1', 'user-1', 'synced', 0, 1201000, NULL, 1201000),
                    (11, 'cycling', 'completed', 2000000, 2600000, 600000, NULL, 4000.0, 0, 6.6, 8.0, NULL, 5,
                     'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbb2', 'user-1', 'pending', 0, NULL, NULL, 2600000)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
                DatabaseMigrations.MIGRATION_4_5,
                DatabaseMigrations.MIGRATION_5_6,
                DatabaseMigrations.MIGRATION_6_7,
            )
            .allowMainThreadQueries()
            .build()

        try {
            val activityRepo = RoomActivityRepository(migratedDb.activityDao())
            val s10 = activityRepo.getSession(10L)!!
            val s11 = activityRepo.getSession(11L)!!
            assertNotEquals(s10.clientId, s11.clientId)
            assertNull(s10.xpAwarded)
            assertEquals(ActivityXpStatus.PENDING_VALIDATION, s10.xpStatus)
            assertEquals(SyncStatus.PENDING, s11.syncStatus)

            val progRepo = RoomProgressionRepository(migratedDb.progressionDao())
            progRepo.saveProgressionSnapshot(
                RemoteProgressionSnapshot(
                    progression = CharacterProgression(totalXp = 155, level = 2, updatedAtMillis = 9_000L),
                    quests = listOf(
                        QuestProgress("weekly_3_days", "Passos Constantes", "Desc", "2026-12-14", 1, 3, 60, "dias", false, 1),
                    ),
                    achievements = listOf(
                        AchievementProgress("first_run", "Primeira Corrida", "Desc", 30, true, 9_000L, 1),
                    ),
                ),
            )

            assertEquals(2, progRepo.getProgression().level)
            assertEquals(155, progRepo.getProgression().totalXp)
            assertEquals(1, progRepo.observeQuests().first().size)
            assertTrue(progRepo.observeAchievements().first().first().isUnlocked)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrate5To6PreservesExistingCharacterWithDefaultGenderAndSavesFemale() = runTest {
        val dbName = "migration-test-5-6.db"
        helper.createDatabase(dbName, 5).apply {
            execSQL(
                """
                INSERT INTO characters (id, name, raceKey, createdAtEpochMillis, clientId, userId, syncStatusKey, updatedAtMillis)
                VALUES (1, 'Leonardo', 'elfo', 1700000000000, 'cccccccc-cccc-4ccc-8ccc-cccccccccccc', 'user-1', 'synced', 1700000000000)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_5_6,
                DatabaseMigrations.MIGRATION_6_7,
            )
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            assertEquals(
                Character(name = "Leonardo", race = Race.ELFO, gender = CharacterGender.MASCULINO),
                characterRepo.getCharacter(),
            )
            characterRepo.saveCharacter(
                Character(name = "Arwen", race = Race.ELFO, gender = CharacterGender.FEMININO),
            )
            assertEquals(
                Character(name = "Arwen", race = Race.ELFO, gender = CharacterGender.FEMININO),
                characterRepo.getCharacter(),
            )
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrate6To7PreservesCharacterAndPersistsAvatarLoadoutOffline() = runTest {
        val dbName = "migration-test-6-7.db"
        helper.createDatabase(dbName, 6).apply {
            execSQL(
                """
                INSERT INTO characters (id, name, raceKey, createdAtEpochMillis, clientId, userId, syncStatusKey, updatedAtMillis, genderKey)
                VALUES (1, 'Leonardo', 'elfo', 1700000000000, 'dddddddd-dddd-4ddd-8ddd-dddddddddddd', 'user-1', 'synced', 1700000000000, 'masculino')
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            DatabaseMigrations.MIGRATION_6_7,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_6_7)
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            assertEquals(
                Character(name = "Leonardo", race = Race.ELFO, gender = CharacterGender.MASCULINO),
                characterRepo.getCharacter(),
            )

            val avatarRepo = HybridAvatarRepository(avatarDao = migratedDb.avatarDao())
            assertEquals(AvatarLoadout.DEFAULT, avatarRepo.getLoadout())

            val custom = AvatarLoadout(
                roadBikeCode = "bike_obsidiana_forja",
                helmetCode = "helmet_diadema_elfica",
                jerseyCode = "jersey_ouro_real",
                auraCode = "aura_petalas_frieren",
                frameCode = "frame_soberano_reino",
                titleCode = "title_mestre_reinos",
            )
            avatarRepo.saveLoadout(custom)
            val loaded = avatarRepo.getLoadout()
            assertEquals("bike_obsidiana_forja", loaded.roadBikeCode)
            assertEquals("title_mestre_reinos", loaded.titleCode)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
