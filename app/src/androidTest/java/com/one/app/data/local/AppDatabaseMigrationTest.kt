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
import com.one.app.domain.activity.ActivityStateMachine
import com.one.app.domain.activity.ActivityStatus
import com.one.app.domain.activity.ActivitySummaryCalculator
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    fun migrate1To3PreservesCharacterAndSupportsActivityTables() = runTest {
        val dbName = "migration-test-1-3.db"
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
            3,
            true,
            DatabaseMigrations.MIGRATION_1_2,
            DatabaseMigrations.MIGRATION_2_3,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            assertEquals(Character(name = "Thorin", race = Race.ANAO), characterRepo.getCharacter())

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
    fun migrate2To3PreservesCharacterSessionsPointsAndPersistsSummaryMetrics() = runTest {
        val dbName = "migration-test-2-3.db"
        helper.createDatabase(dbName, 2).apply {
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
                    activeDurationMillis, lastResumedAtMillis, totalDistanceMeters, currentSegmentIndex
                ) VALUES (10, 'running', 'completed', 0, 20000, 20000, NULL, 55.6, 0)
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
            3,
            true,
            DatabaseMigrations.MIGRATION_2_3,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()

        try {
            val characterRepo = RoomCharacterRepository(migratedDb.characterDao())
            assertEquals(Character(name = "Lira", race = Race.ELFO), characterRepo.getCharacter())

            val activityRepo = RoomActivityRepository(migratedDb.activityDao())
            val session = activityRepo.getSession(10L)!!
            val points = activityRepo.getTrackPoints(10L)
            assertEquals(ActivityStatus.COMPLETED, session.status)
            assertEquals(2, points.size)
            assertEquals(0, session.validPointCount)

            val computed = ActivitySummaryCalculator.computeMetrics(
                activityType = session.type,
                activeDurationMillis = session.activeDurationMillis,
                points = points,
            )
            activityRepo.updateSession(
                session.copy(
                    totalDistanceMeters = computed.totalDistanceMeters,
                    averageSpeedMps = computed.averageSpeedMps,
                    maxSpeedMps = computed.maxSpeedMps,
                    averagePaceSecondsPerKm = computed.averagePaceSecondsPerKm,
                    validPointCount = computed.validPointCount,
                ),
            )
        } finally {
            migratedDb.close()
        }

        // Reabre o banco para validar persistência offline completa
        val reopenedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2, DatabaseMigrations.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val activityRepo = RoomActivityRepository(reopenedDb.activityDao())
            val persisted = activityRepo.getSession(10L)!!
            assertEquals(2, persisted.validPointCount)
            assertNotNull(persisted.averageSpeedMps)
            assertNotNull(persisted.maxSpeedMps)
            assertNotNull(persisted.averagePaceSecondsPerKm)
        } finally {
            reopenedDb.close()
            context.deleteDatabase(dbName)
        }
    }
}
