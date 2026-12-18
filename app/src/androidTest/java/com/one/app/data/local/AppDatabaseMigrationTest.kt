package com.one.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.one.app.data.repository.RoomActivityRepository
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.domain.Character
import com.one.app.domain.Race
import com.one.app.domain.activity.ActivitySession
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import com.one.app.domain.sync.SyncStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
    fun migrate1To4PreservesCharacterAndSupportsActivityTables() = runTest {
        val dbName = "migration-test-1-4.db"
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
            4,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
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
            assertEquals(1, activityRepo.getTrackPoints(sessionId).size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun migrate3To4AssignsUniqueClientIdsPreservesDataAndSupportsIdempotentUpsert() = runTest {
        val dbName = "migration-test-3-4.db"
        helper.createDatabase(dbName, 3).apply {
            execSQL(
                """
                INSERT INTO characters (id, name, raceKey, createdAtEpochMillis)
                VALUES (1, 'Lira', 'elfo', 1700000000000)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO activity_sessions (
                    id, typeKey, statusKey, startedAtMillis, endedAtMillis,
                    activeDurationMillis, lastResumedAtMillis, totalDistanceMeters, currentSegmentIndex,
                    averageSpeedMps, maxSpeedMps, averagePaceSecondsPerKm, validPointCount
                ) VALUES
                    (10, 'running', 'completed', 0, 20000, 20000, NULL, 55.6, 0, 2.78, 3.0, 359.7, 2),
                    (11, 'cycling', 'completed', 30000, 40000, 10000, NULL, 111.2, 0, 11.12, 11.5, NULL, 2)
                """.trimIndent(),
            )
            execSQL(
                """
                INSERT INTO track_points (
                    id, sessionId, segmentIndex, latitude, longitude,
                    timestampMillis, accuracyMeters, speedMetersPerSecond
                ) VALUES
                    (1, 10, 0, 0.0, 0.0, 0, 5.0, 2.5),
                    (2, 10, 0, 0.0005, 0.0, 20000, 5.0, 3.0)
                """.trimIndent(),
            )
            close()
        }

        helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            DatabaseMigrations.MIGRATION_3_4,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3,
                DatabaseMigrations.MIGRATION_3_4,
            )
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            val charRecord = characterRepo.getCharacterRecord()!!
            assertEquals(Character(name = "Lira", race = Race.ELFO), charRecord.character)
            assertTrue(charRecord.clientId.length == 36)
            assertEquals(SyncStatus.PENDING, charRecord.syncStatus)

            val activityRepo = RoomActivityRepository(migratedDb.activityDao())
            val s10 = activityRepo.getSession(10L)!!
            val s11 = activityRepo.getSession(11L)!!
            assertTrue(s10.clientId.length == 36)
            assertTrue(s11.clientId.length == 36)
            assertNotEquals(s10.clientId, s11.clientId)
            assertEquals(SyncStatus.PENDING, s10.syncStatus)
            assertEquals(2, activityRepo.getPendingCompletedSessions().size)

            // Valida upsert idempotente por clientId (não duplica ao receber do backend)
            val remoteSameClient = ActivitySession(
                clientId = s10.clientId,
                userId = "user-1",
                type = ActivityType.RUNNING,
                status = ActivityStatus.COMPLETED,
                startedAtMillis = 0L,
                endedAtMillis = 20_000L,
                activeDurationMillis = 20_000L,
                totalDistanceMeters = 55.6,
                averageSpeedMps = 2.78,
                maxSpeedMps = 3.0,
                averagePaceSecondsPerKm = 359.7,
                validPointCount = 2,
                syncStatus = SyncStatus.SYNCED,
            )
            activityRepo.upsertSyncedSessionWithPoints(
                session = remoteSameClient,
                points = activityRepo.getTrackPoints(10L),
            )
            assertEquals(SyncStatus.SYNCED, activityRepo.getSessionByClientId(s10.clientId)?.syncStatus)
            assertEquals(1, activityRepo.getPendingCompletedSessions().size)
            assertNotNull(
                ActivitySummaryCalculator.computeMetrics(
                    activityType = s10.type,
                    activeDurationMillis = s10.activeDurationMillis,
                    points = activityRepo.getTrackPoints(10L),
                ).averageSpeedMps,
            )
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
