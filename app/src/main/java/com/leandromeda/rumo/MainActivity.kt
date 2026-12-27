package com.leandromeda.rumo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.leandromeda.rumo.ui.navigation.RumoNavHost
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
            RumoTheme(themeMode = prefs.themeMode) {
                if (!prefs.onboardingCompleted) {
                    WelcomeOnboardingScreen(
                        onComplete = { name -> viewModel.completeOnboarding(name) }
                    )
                } else {
                    RumoNavHost(viewModel = viewModel)
                }
            }
        }
    }
}
