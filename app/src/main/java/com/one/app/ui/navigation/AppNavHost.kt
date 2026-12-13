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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.one.app.domain.CharacterRepository
import com.one.app.ui.creation.CharacterCreationRoute
import com.one.app.ui.home.HomeRoute

/**
 * Grafo de navegação principal conectando a criação inicial à tela Home.
 */
@Composable
fun AppNavHost(
    characterRepository: CharacterRepository,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    startupViewModel: AppStartupViewModel = viewModel(
        factory = AppStartupViewModel.factory(characterRepository),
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
                    HomeRoute(characterRepository = characterRepository)
                }
            }
        }
    }
}
