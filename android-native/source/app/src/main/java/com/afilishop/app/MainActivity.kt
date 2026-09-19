package com.afilishop.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.splashscreen.installSplashScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.ui.AfiliShopApp
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemePreferences

class MainActivity : ComponentActivity() {
    private val repository by lazy { AfiliShopRepository(this) }
    private val themePreferences by lazy { ThemePreferences(this) }
    private var incomingIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartedAt = SystemClock.uptimeMillis()

        super.onCreate(savedInstanceState)
        incomingIntent = intent

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return AfiliShopViewModel(repository) as T
            }
        }
        val appViewModel = ViewModelProvider(this, factory)[AfiliShopViewModel::class.java]

        // Um único splash: o do Android. O ViewModel começa a carregar o app por trás dele.
        // Mantém um mínimo curto para evitar "piscar" e um teto para nunca travar a abertura.
        splashScreen.setKeepOnScreenCondition {
            val elapsed = SystemClock.uptimeMillis() - splashStartedAt
            val minimumVisible = elapsed < 320L
            val waitingForCriticalStartup = !appViewModel.startupReady.value && elapsed < 1_500L
            minimumVisible || waitingForCriticalStartup
        }
        splashScreen.setOnExitAnimationListener { provider ->
            provider.view
                .animate()
                .alpha(0f)
                .setDuration(140L)
                .withEndAction { provider.remove() }
                .start()
        }

        setContent {
            var themeMode by remember { mutableStateOf(themePreferences.read()) }

            AfiliShopTheme(themeMode = themeMode) {
                AfiliShopApp(
                    viewModel = appViewModel,
                    initialIntent = incomingIntent,
                    onIntentConsumed = {
                        setIntent(Intent(this, MainActivity::class.java))
                        incomingIntent = null
                    },
                    themeMode = themeMode,
                    onThemeModeChange = { nextMode ->
                        themePreferences.save(nextMode)
                        themeMode = nextMode
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntent = intent
    }
}
