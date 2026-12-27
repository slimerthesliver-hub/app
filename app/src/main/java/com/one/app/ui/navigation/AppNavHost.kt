package com.one.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.one.app.domain.CharacterRepository
import com.one.app.domain.activity.ActivityRepository
import com.one.app.domain.activity.ActivityType
import com.one.app.domain.auth.AuthRepository
import com.one.app.domain.avatar.AvatarRepository
import com.one.app.domain.kingdom.KingdomRepository
import com.one.app.domain.progression.ProgressionRepository
import com.one.app.sync.SyncOrchestrator
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.activity.ActivityRecordingRoute
import com.one.app.ui.auth.AuthRoute
import com.one.app.ui.avatar.AvatarCustomizationRoute
import com.one.app.ui.creation.CharacterCreationRoute
import com.one.app.ui.home.HomeRoute
import com.one.app.ui.kingdom.KingdomDetailRoute
import com.one.app.ui.kingdom.KingdomsRoute
import com.one.app.ui.progression.ProgressionRoute
import com.one.app.ui.summary.ActivitySummaryRoute

/**
 * Grafo de navegação principal conectando criação de personagem, conta/sync, Home, gravação e resumo/mapa.
 */
@Composable
fun AppNavHost(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
    trackingCoordinator: ActivityTrackingCoordinator,
    trackingServiceLauncher: TrackingServiceLauncher,
    modifier: Modifier = Modifier,
    authRepository: AuthRepository? = null,
    syncOrchestrator: SyncOrchestrator? = null,
    workScheduler: ActivityWorkScheduler? = null,
    progressionRepository: ProgressionRepository? = null,
    kingdomRepository: KingdomRepository? = null,
    avatarRepository: AvatarRepository? = null,
    navController: NavHostController = rememberNavController(),
    isOnlineOverride: Boolean? = null,
    startupViewModel: AppStartupViewModel = viewModel(
        factory = AppStartupViewModel.factory(
            characterRepository = characterRepository,
            activityRepository = activityRepository,
            authRepository = authRepository,
        ),
    ),
) {
    val startupState by startupViewModel.uiState.collectAsStateWithLifecycle()

    when (val state = startupState) {
        StartupUiState.Loading -> {
            Box(
                modifier = modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        is StartupUiState.Ready -> {
            NavHost(
                navController = navController,
                startDestination = state.startDestination,
                modifier = modifier,
            ) {
                composable(AppDestinations.CHARACTER_CREATION) {
                    val isSignedIn = authRepository?.currentSession?.collectAsStateWithLifecycle()?.value != null
                    CharacterCreationRoute(
                        characterRepository = characterRepository,
                        onOpenAuth = if (!isSignedIn && authRepository != null && syncOrchestrator != null && workScheduler != null) {
                            { navController.navigate(AppDestinations.AUTH) { launchSingleTop = true } }
                        } else {
                            null
                        },
                        onCharacterCreated = {
                            if (authRepository?.currentSession?.value != null) {
                                workScheduler?.scheduleSync(forceRetryFailed = false)
                            }
                            navController.navigate(AppDestinations.HOME) {
                                popUpTo(AppDestinations.CHARACTER_CREATION) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(AppDestinations.AUTH) {
                    if (authRepository != null && syncOrchestrator != null && workScheduler != null) {
                        val canGoBack = navController.previousBackStackEntry != null
                        AuthRoute(
                            authRepository = authRepository,
                            characterRepository = characterRepository,
                            syncOrchestrator = syncOrchestrator,
                            workScheduler = workScheduler,
                            onNavigateHome = {
                                navController.navigate(AppDestinations.HOME) {
                                    popUpTo(0) {
                                        inclusive = true
                                    }
                                    launchSingleTop = true
                                }
                            },
                            onNavigateCharacterCreation = {
                                navController.navigate(AppDestinations.CHARACTER_CREATION) {
                                    popUpTo(0) {
                                        inclusive = true
                                    }
                                    launchSingleTop = true
                                }
                            },
                            onBack = if (canGoBack) {
                                { navController.popBackStack() }
                            } else {
                                null
                            },
                        )
                    }
                }

                composable(AppDestinations.HOME) {
                    HomeRoute(
                        characterRepository = characterRepository,
                        activityRepository = activityRepository,
                        authRepository = authRepository,
                        syncOrchestrator = syncOrchestrator,
                        workScheduler = workScheduler,
                        progressionRepository = progressionRepository,
                        avatarRepository = avatarRepository,
                        onStartActivity = { activityType ->
                            navController.navigate(AppDestinations.activityRecordingRoute(activityType)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenActiveSession = {
                            navController.navigate(AppDestinations.activityRecordingRoute()) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSessionSummary = { sessionId ->
                            navController.navigate(AppDestinations.activitySummaryRoute(sessionId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenProgression = {
                            navController.navigate(AppDestinations.PROGRESSION) {
                                launchSingleTop = true
                            }
                        },
                        onOpenKingdoms = {
                            navController.navigate(AppDestinations.KINGDOMS) {
                                launchSingleTop = true
                            }
                        },
                        onOpenAvatarCustomization = if (avatarRepository != null) {
                            {
                                navController.navigate(AppDestinations.AVATAR_CUSTOMIZATION) {
                                    launchSingleTop = true
                                }
                            }
                        } else {
                            null
                        },
                        onOpenAuth = {
                            navController.navigate(AppDestinations.AUTH) {
                                launchSingleTop = true
                            }
                        },
                        onSignedOut = {
                            val postSignOutDestination = if (authRepository != null) {
                                AppDestinations.AUTH
                            } else {
                                AppDestinations.CHARACTER_CREATION
                            }
                            navController.navigate(postSignOutDestination) {
                                popUpTo(0) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(AppDestinations.PROGRESSION) {
                    if (progressionRepository != null) {
                        ProgressionRoute(
                            progressionRepository = progressionRepository,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(AppDestinations.AVATAR_CUSTOMIZATION) {
                    if (avatarRepository != null) {
                        AvatarCustomizationRoute(
                            characterRepository = characterRepository,
                            avatarRepository = avatarRepository,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(AppDestinations.KINGDOMS) {
                    if (kingdomRepository != null) {
                        KingdomsRoute(
                            kingdomRepository = kingdomRepository,
                            activityRepository = activityRepository,
                            syncOrchestrator = syncOrchestrator,
                            onOpenKingdomDetail = { kingdomId ->
                                navController.navigate(AppDestinations.kingdomDetailRoute(kingdomId)) {
                                    launchSingleTop = true
                                }
                            },
                            onOpenAuth = {
                                navController.navigate(AppDestinations.AUTH) {
                                    launchSingleTop = true
                                }
                            },
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = AppDestinations.KINGDOM_DETAIL_PATTERN,
                    arguments = listOf(
                        navArgument(AppDestinations.ARG_KINGDOM_ID) {
                            type = NavType.StringType
                        },
                    ),
                ) { backStackEntry ->
                    val kingdomId = backStackEntry.arguments?.getString(AppDestinations.ARG_KINGDOM_ID).orEmpty()
                    if (kingdomRepository != null && kingdomId.isNotBlank()) {
                        KingdomDetailRoute(
                            kingdomId = kingdomId,
                            kingdomRepository = kingdomRepository,
                            isOnlineOverride = isOnlineOverride,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                composable(
                    route = AppDestinations.ACTIVITY_RECORDING_PATTERN,
                    arguments = listOf(
                        navArgument(AppDestinations.ARG_ACTIVITY_TYPE) {
                            type = NavType.StringType
                            defaultValue = ActivityType.RUNNING.storageKey
                        },
                    ),
                ) { backStackEntry ->
                    val typeKey = backStackEntry.arguments?.getString(AppDestinations.ARG_ACTIVITY_TYPE)
                        ?: ActivityType.RUNNING.storageKey
                    val initialType = runCatching { ActivityType.fromStorageKey(typeKey) }
                        .getOrDefault(ActivityType.RUNNING)

                    ActivityRecordingRoute(
                        initialActivityType = initialType,
                        activityRepository = activityRepository,
                        trackingCoordinator = trackingCoordinator,
                        serviceLauncher = trackingServiceLauncher,
                        onNavigateHome = {
                            navController.navigate(AppDestinations.HOME) {
                                popUpTo(navController.graph.startDestinationId) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                        onActivityFinished = { sessionId ->
                            navController.navigate(AppDestinations.activitySummaryRoute(sessionId)) {
                                popUpTo(AppDestinations.ACTIVITY_RECORDING_PATTERN) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(
                    route = AppDestinations.ACTIVITY_SUMMARY_PATTERN,
                    arguments = listOf(
                        navArgument(AppDestinations.ARG_SESSION_ID) {
                            type = NavType.LongType
                        },
                    ),
                ) { backStackEntry ->
                    val sessionId = backStackEntry.arguments?.getLong(AppDestinations.ARG_SESSION_ID) ?: -1L
                    ActivitySummaryRoute(
                        sessionId = sessionId,
                        activityRepository = activityRepository,
                        isOnlineOverride = isOnlineOverride,
                        kingdomRepository = kingdomRepository,
                        onKingdomCreated = { kingdomId ->
                            navController.navigate(AppDestinations.kingdomDetailRoute(kingdomId)) {
                                launchSingleTop = true
                            }
                        },
                        onRetrySyncClick = workScheduler?.let { scheduler ->
                            { scheduler.scheduleSync(forceRetryFailed = true) }
                        },
                        onReturnHome = {
                            navController.navigate(AppDestinations.HOME) {
                                popUpTo(navController.graph.startDestinationId) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
        }
    }
}
