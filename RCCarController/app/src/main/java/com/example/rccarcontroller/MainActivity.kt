package com.example.rccarcontroller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.example.rccarcontroller.ui.theme.RCCarControllerTheme
import kotlinx.coroutines.delay

enum class AppScreen {
    Home,
    Settings,
    RemoteControl
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RCCarControllerTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                var currentScreen by rememberSaveable { mutableStateOf(AppScreen.Home) }

                LaunchedEffect(Unit) {
                    if (showSplash) {
                        delay(1500)
                        showSplash = false
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    if (showSplash) {
                        SplashScreen()
                    } else {
                        when (currentScreen) {
                            AppScreen.Home -> HomeScreen(
                                onNavigateToSettings = { currentScreen = AppScreen.Settings },
                                onNavigateToRemoteControl = { currentScreen = AppScreen.RemoteControl }
                            )
                            AppScreen.Settings -> SettingsScreen(
                                onBack = { currentScreen = AppScreen.Home }
                            )
                            AppScreen.RemoteControl -> RemoteControlScreen(
                                onBack = { currentScreen = AppScreen.Home }
                            )
                        }
                    }
                }
            }
        }
    }
}
