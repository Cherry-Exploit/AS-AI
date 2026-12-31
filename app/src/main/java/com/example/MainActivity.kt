package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ThemePreference
import com.example.ui.screens.MainScreen
import com.example.ui.theme.AstraOpusTheme
import com.example.ui.viewmodel.ChatViewModel
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI, ViewModel, or Firebase call
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        container = AppContainer(applicationContext)

        setContent {
            val chatViewModel: ChatViewModel = viewModel(
                factory = ChatViewModel.Factory(
                    context = applicationContext,
                    chatRepository = container.chatRepository,
                    preferencesRepository = container.preferencesRepository,
                    aiEngine = container.aiEngine
                )
            )
            val studioViewModel: StudioViewModel = viewModel(
                factory = StudioViewModel.Factory(
                    context = applicationContext,
                    chatRepository = container.chatRepository,
                    aiEngine = container.aiEngine
                )
            )
            val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()

            val useDarkTheme = when (uiState.preferences.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                ThemePreference.SYSTEM -> isSystemInDarkTheme()
            }

            AstraOpusTheme(darkTheme = useDarkTheme) {
                MainScreen(
                    uiState = uiState,
                    viewModel = chatViewModel,
                    studioViewModel = studioViewModel,
                    ttsManager = container.ttsManager
                )
            }
        }
    }

    override fun onDestroy() {
        if (::container.isInitialized) {
            container.ttsManager.release()
        }
        super.onDestroy()
    }
}
