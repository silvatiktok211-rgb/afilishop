package com.afilishop.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.ui.AfiliShopApp
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.screens.NativeSplashScreen
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import com.afilishop.app.ui.theme.ThemePreferences
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val repository by lazy { AfiliShopRepository(this) }
    private val themePreferences by lazy { ThemePreferences(this) }
    private var incomingIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val systemSplash = installSplashScreen()

        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.black)
        incomingIntent = intent

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return AfiliShopViewModel(repository) as T
            }
        }
        val appViewModel = ViewModelProvider(this, factory)[AfiliShopViewModel::class.java]

        // Android owns the launch window. Its plain black theme hands off directly
        // to our branded progress screen, without a second logo or timed animation.
        systemSplash.setOnExitAnimationListener { it.remove() }

        setContent {
            var themeMode by remember { mutableStateOf(themePreferences.read()) }
            val startupProgress by appViewModel.startupProgress.collectAsState()
            val startupReady by appViewModel.startupReady.collectAsState()
            val startupError by appViewModel.startupError.collectAsState()
            LaunchedEffect(startupReady) {
                if (startupReady) {
                    delay(180) // Include the splash exit animation in Android's full-draw metric.
                    withFrameNanos { }
                    reportFullyDrawn()
                }
            }

            // A vitrine/comércio permanece sempre clara. As telas imersivas
            // controlam o próprio fundo escuro conforme a rota.
            AfiliShopTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // A tela real já é composta e aquecida enquanto o splash permanece por cima.
                    AfiliShopApp(
                        viewModel = appViewModel,
                        initialIntent = incomingIntent,
                        onIntentConsumed = {
                            setIntent(Intent(this@MainActivity, MainActivity::class.java))
                            incomingIntent = null
                        },
                        themeMode = themeMode,
                        onThemeModeChange = { nextMode ->
                            themePreferences.save(nextMode)
                            themeMode = nextMode
                        },
                    )

                    AnimatedVisibility(
                        visible = !startupReady,
                        exit = fadeOut(animationSpec = tween(180)),
                    ) {
                        NativeSplashScreen(
                            progress = startupProgress,
                            error = startupError,
                            onRetry = appViewModel::retryStartup,
                        )
                    }
                    BackHandler(enabled = !startupReady) { }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingIntent = intent
    }
}
