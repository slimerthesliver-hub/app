package com.one.app.di

import android.content.Context
import com.one.app.BuildConfig
import com.one.app.data.auth.KeystoreSessionStorage
import com.one.app.data.auth.SupabaseAuthRepository
import com.one.app.data.local.AppDatabase
import com.one.app.data.remote.SupabaseConfig
import com.one.app.data.remote.SupabaseRemoteSyncDataSource
import com.one.app.data.repository.RoomActivityRepository
import com.one.app.data.repository.RoomCharacterRepository
import com.one.app.data.repository.RoomProgressionRepository
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.domain.sync.RemoteSyncDataSource
import com.one.app.sync.SyncOrchestrator
import com.one.app.tracking.ActivityLocationSource
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.AndroidTrackingServiceLauncher
import com.one.app.tracking.FusedActivityLocationSource
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.tracking.WorkManagerActivityScheduler
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Container simples de dependências da aplicação.
 */
interface AppContainer {
    val characterRepository: CharacterRepository
    val activityRepository: ActivityRepository
    val progressionRepository: ProgressionRepository
    val activityLocationSource: ActivityLocationSource
    val activityWorkScheduler: ActivityWorkScheduler
    val activityTrackingCoordinator: ActivityTrackingCoordinator
    val trackingServiceLauncher: TrackingServiceLauncher
    val authRepository: AuthRepository
    val remoteSyncDataSource: RemoteSyncDataSource
    val syncOrchestrator: SyncOrchestrator
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    private val database: AppDatabase by lazy {
        AppDatabase.create(appContext)
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val supabaseConfig: SupabaseConfig by lazy {
        SupabaseConfig(
            url = BuildConfig.SUPABASE_URL,
            publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        )
    }

    override val characterRepository: CharacterRepository by lazy {
        RoomCharacterRepository(database.characterDao())
    }

    override val activityRepository: ActivityRepository by lazy {
        RoomActivityRepository(database.activityDao())
    }

    override val progressionRepository: ProgressionRepository by lazy {
        RoomProgressionRepository(database.progressionDao())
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

    override val authRepository: AuthRepository by lazy {
        SupabaseAuthRepository(
            config = supabaseConfig,
            httpClient = httpClient,
            sessionStorage = KeystoreSessionStorage(appContext),
            onClearLocalUserData = {
                activityRepository.clearAllSessions()
                characterRepository.clearCharacter()
                progressionRepository.clearProgression()
            },
        )
    }

    override val remoteSyncDataSource: RemoteSyncDataSource by lazy {
        SupabaseRemoteSyncDataSource(
            config = supabaseConfig,
            httpClient = httpClient,
        )
    }

    override val syncOrchestrator: SyncOrchestrator by lazy {
        SyncOrchestrator(
            authRepository = authRepository,
            characterRepository = characterRepository,
            activityRepository = activityRepository,
            remoteSyncDataSource = remoteSyncDataSource,
            progressionRepository = progressionRepository,
        )
    }
}
