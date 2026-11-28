package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferenceEntity
import com.example.di.AppContainer
import com.example.ui.navigation.NexaNavHost
import com.example.ui.theme.NexaChatTheme

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge display and initialize container
        enableEdgeToEdge()
        appContainer = AppContainer(applicationContext)

        setContent {
            val prefs by appContainer.chatRepository.observePreferences()
                .collectAsStateWithLifecycle(initialValue = UserPreferenceEntity())
            val themeMode = runCatching { ThemeMode.valueOf(prefs.themeMode) }
                .getOrDefault(ThemeMode.DARK)

            NexaChatTheme(themeMode = themeMode) {
                NexaNavHost(container = appContainer)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::appContainer.isInitialized) {
            appContainer.release()
        }
    }
}
