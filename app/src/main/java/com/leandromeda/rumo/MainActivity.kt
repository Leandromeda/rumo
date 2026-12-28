package com.leandromeda.rumo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.leandromeda.rumo.ui.navigation.RumoNavHost
import com.leandromeda.rumo.ui.screens.AnimeSplashScreen
import com.leandromeda.rumo.ui.screens.WelcomeOnboardingScreen
import com.leandromeda.rumo.ui.theme.RumoTheme
import com.leandromeda.rumo.ui.viewmodel.RumoViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RumoViewModel by viewModels {
        RumoViewModel.factory((application as RumoApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.preferences.collectAsState()
            var splashDone by rememberSaveable { mutableStateOf(false) }

            RumoTheme(themeMode = prefs.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!prefs.onboardingCompleted) {
                        WelcomeOnboardingScreen(
                            onComplete = { name -> viewModel.completeOnboarding(name) }
                        )
                    } else {
                        RumoNavHost(viewModel = viewModel)
                    }

                    if (!splashDone) {
                        AnimeSplashScreen(
                            onFinished = { splashDone = true }
                        )
                    }
                }
            }
        }
    }
}
