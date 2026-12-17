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
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.activity.TrackPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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
    fun migrate1To2PreservesCharacterAndSupportsActivityTables() = runTest {
        val dbName = "migration-test-1-2.db"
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
            2,
            true,
            DatabaseMigrations.MIGRATION_1_2,
        ).close()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(DatabaseMigrations.MIGRATION_1_2)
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
}
