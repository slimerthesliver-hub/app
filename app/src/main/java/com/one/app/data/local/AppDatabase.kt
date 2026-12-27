package com.one.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Banco de dados local Room do aplicativo.
 */
@Database(
    entities = [
        CharacterEntity::class,
        ActivitySessionEntity::class,
        TrackPointEntity::class,
        CharacterProgressionEntity::class,
        UserQuestEntity::class,
        UserAchievementEntity::class,
        AvatarLoadoutEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun characterDao(): CharacterDao
    abstract fun activityDao(): ActivityDao
    abstract fun progressionDao(): ProgressionDao
    abstract fun avatarDao(): AvatarDao

    companion object {
        private const val DATABASE_NAME = "one_app.db"

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(
                    DatabaseMigrations.MIGRATION_1_2,
                    DatabaseMigrations.MIGRATION_2_3,
                    DatabaseMigrations.MIGRATION_3_4,
                    DatabaseMigrations.MIGRATION_4_5,
                    DatabaseMigrations.MIGRATION_5_6,
                    DatabaseMigrations.MIGRATION_6_7,
                )
                .build()
    }
}
