package com.one.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.one.app.ui.navigation.AppNavHost
import com.one.app.ui.theme.OneTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as OneApplication).appContainer
        setContent {
            OneTheme {
                AppNavHost(
                    characterRepository = container.characterRepository,
                    activityRepository = container.activityRepository,
                    trackingCoordinator = container.activityTrackingCoordinator,
                    trackingServiceLauncher = container.trackingServiceLauncher,
                    authRepository = container.authRepository,
                    syncOrchestrator = container.syncOrchestrator,
                    workScheduler = container.activityWorkScheduler,
                    progressionRepository = container.progressionRepository,
                    kingdomRepository = container.kingdomRepository,
                    avatarRepository = container.avatarRepository,
                )
            }
        }
    }
}
