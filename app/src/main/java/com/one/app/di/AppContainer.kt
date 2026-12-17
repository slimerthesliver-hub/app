package com.one.app.di

import android.content.Context
import com.one.app.data.local.AppDatabase
import com.one.app.data.repository.RoomActivityRepository
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.tracking.ActivityLocationSource
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.AndroidTrackingServiceLauncher
import com.one.app.tracking.FusedActivityLocationSource
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.tracking.WorkManagerActivityScheduler

/**
 * Container simples de dependências da aplicação.
 */
interface AppContainer {
    val characterRepository: CharacterRepository
    val activityRepository: ActivityRepository
    val activityLocationSource: ActivityLocationSource
    val activityWorkScheduler: ActivityWorkScheduler
    val activityTrackingCoordinator: ActivityTrackingCoordinator
    val trackingServiceLauncher: TrackingServiceLauncher
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: AppDatabase by lazy {
        AppDatabase.create(appContext)
    }

    override val characterRepository: CharacterRepository by lazy {
        RoomCharacterRepository(database.characterDao())
    }

    override val activityRepository: ActivityRepository by lazy {
        RoomActivityRepository(database.activityDao())
    }

    override val activityLocationSource: ActivityLocationSource by lazy {
        FusedActivityLocationSource(appContext)
    }

    override val activityWorkScheduler: ActivityWorkScheduler by lazy {
        WorkManagerActivityScheduler(appContext)
    }

    override val activityTrackingCoordinator: ActivityTrackingCoordinator by lazy {
        ActivityTrackingCoordinator(
            activityRepository = activityRepository,
            workScheduler = activityWorkScheduler,
        )
    }

    override val trackingServiceLauncher: TrackingServiceLauncher by lazy {
        AndroidTrackingServiceLauncher(appContext)
    }
}
