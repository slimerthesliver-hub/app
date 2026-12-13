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
        val characterRepository = (application as OneApplication).appContainer.characterRepository
        setContent {
            OneTheme {
                AppNavHost(characterRepository = characterRepository)
            }
        }
    }
}
