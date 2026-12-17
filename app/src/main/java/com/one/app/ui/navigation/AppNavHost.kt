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
import com.one.app.tracking.ActivityTrackingCoordinator
import com.one.app.tracking.TrackingServiceLauncher
import com.one.app.ui.activity.ActivityRecordingRoute
import com.one.app.ui.creation.CharacterCreationRoute
import com.one.app.ui.home.HomeRoute
import com.one.app.ui.summary.ActivitySummaryRoute

/**
 * Grafo de navegação principal conectando criação de personagem, Home, gravação e resumo/mapa.
 */
@Composable
fun AppNavHost(
    characterRepository: CharacterRepository,
    activityRepository: ActivityRepository,
    trackingCoordinator: ActivityTrackingCoordinator,
    trackingServiceLauncher: TrackingServiceLauncher,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    isOnlineOverride: Boolean? = null,
    startupViewModel: AppStartupViewModel = viewModel(
        factory = AppStartupViewModel.factory(
            characterRepository = characterRepository,
            activityRepository = activityRepository,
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
                    CharacterCreationRoute(
                        characterRepository = characterRepository,
                        onCharacterCreated = {
                            navController.navigate(AppDestinations.HOME) {
                                popUpTo(AppDestinations.CHARACTER_CREATION) {
                                    inclusive = true
                                }
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(AppDestinations.HOME) {
                    HomeRoute(
                        characterRepository = characterRepository,
                        activityRepository = activityRepository,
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
                    )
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
