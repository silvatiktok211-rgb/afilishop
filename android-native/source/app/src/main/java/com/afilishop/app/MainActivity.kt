package com.afilishop.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.afilishop.app.data.AfiliShopRepository
import com.afilishop.app.security.StartupSecurityResult
import com.afilishop.app.security.DeviceSecurityGuard
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.widget.Toast
import com.afilishop.app.security.createStartupSecurityVerifier
import com.afilishop.app.ui.AfiliShopApp
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.screens.NativeSplashScreen
import com.afilishop.app.ui.theme.AfiliShopTheme
import com.afilishop.app.ui.theme.ThemeMode
import com.afilishop.app.ui.theme.ThemePreferences
import com.afilishop.app.ui.theme.applyAfiliSystemBars
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.didit.sdk.DiditSdk
import me.didit.sdk.DiditSdkState

class MainActivity : ComponentActivity() {
    private val repository by lazy { AfiliShopRepository(this) }
    private var incomingIntent by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val launchSplash = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Hand the plain launch background to the first Compose frame without a
        // second system exit animation. NativeSplashScreen owns the branded splash.
        launchSplash.setOnExitAnimationListener { splash -> splash.remove() }
        window.setBackgroundDrawableResource(R.color.afili_splash_background)
        val splashBarColor = ContextCompat.getColor(this, R.color.afili_splash_background)
        applyAfiliSystemBars(window, window.decorView, splashBarColor, darkIcons = false)
        incomingIntent = intent

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return AfiliShopViewModel(repository, autoStart = false) as T
            }
        }
        val appViewModel = ViewModelProvider(this, factory)[AfiliShopViewModel::class.java]
        val startupSecurityVerifier = createStartupSecurityVerifier(this)

        // Didit prepares the native verification flow asynchronously. Launch its
        // UI only after the SDK reports that the backend-created session is ready.
        lifecycleScope.launch {
            DiditSdk.state.collect { state ->
                if (state is DiditSdkState.Ready) {
                    DiditSdk.launchVerificationUI(this@MainActivity)
                }
            }
        }

        // Start both expensive paths together. Public Home data can warm in the
        // background, but the UI remains covered until the release integrity
        // verdict is accepted. Auth/session restoration starts only after allow.
        // Debug-only builds are kept usable by automated instrumentation.
        // Preview APKs and release builds must pass the local guard.
        val localSecurityEnabled = BuildConfig.BUILD_TYPE != "debug"

        setContent {
            val startupProgress by appViewModel.startupProgress.collectAsState()
            val startupReady by appViewModel.startupReady.collectAsState()
            val startupError by appViewModel.startupError.collectAsState()
            var securityAttempt by remember { mutableIntStateOf(0) }
            var securityState by remember {
                mutableStateOf<StartupSecurityResult>(StartupSecurityResult.Checking)
            }

            LaunchedEffect(securityAttempt) {
                securityState = StartupSecurityResult.Checking
                val localBlock = if (localSecurityEnabled) withContext(Dispatchers.IO) {
                    DeviceSecurityGuard.blockedReason(this@MainActivity)
                } else null
                if (localBlock != null) {
                    securityState = StartupSecurityResult.Blocked(localBlock)
                    return@LaunchedEffect
                }
                startupSecurityVerifier.warmUp()
                val result = startupSecurityVerifier.verify()
                val finalBlock = if (localSecurityEnabled) withContext(Dispatchers.IO) {
                    DeviceSecurityGuard.blockedReason(this@MainActivity)
                } else null
                securityState = if (finalBlock != null) StartupSecurityResult.Blocked(finalBlock) else result
                if (securityState is StartupSecurityResult.Allowed) {
                    appViewModel.preloadPublicContent()
                    appViewModel.start()
                }
            }

            // Recheck after returning from settings or enabling a VPN while the app is open.
            LaunchedEffect(localSecurityEnabled, securityState is StartupSecurityResult.Allowed) {
                if (!localSecurityEnabled || securityState !is StartupSecurityResult.Allowed) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        val reason = withContext(Dispatchers.IO) {
                            DeviceSecurityGuard.blockedReason(this@MainActivity)
                        }
                        if (reason != null) {
                            securityState = StartupSecurityResult.Blocked(reason)
                            Toast.makeText(this@MainActivity, reason, Toast.LENGTH_LONG).show()
                            finishAndRemoveTask()
                            break
                        }
                        delay(2_000)
                    }
                }
            }

            val securityAllowed = securityState is StartupSecurityResult.Allowed
            val effectiveStartupReady = securityAllowed && startupReady
            val splashTransition = remember { MutableTransitionState(true) }
            splashTransition.targetState = !effectiveStartupReady
            val splashBarsVisible = splashTransition.currentState || splashTransition.targetState
            val effectiveStartupProgress =
                if (securityAllowed) startupProgress else startupProgress.coerceAtMost(92)
            val effectiveStartupError = when (val state = securityState) {
                is StartupSecurityResult.Blocked -> state.message
                is StartupSecurityResult.Retryable -> state.message
                StartupSecurityResult.Allowed -> startupError
                StartupSecurityResult.Checking -> null
            }

            LaunchedEffect(effectiveStartupReady) {
                if (effectiveStartupReady) {
                    delay(180) // Include the splash exit animation in Android's full-draw metric.
                    withFrameNanos { }
                    reportFullyDrawn()
                }
            }

            // A vitrine/comércio permanece sempre clara. As telas imersivas
            // controlam o próprio fundo escuro conforme a rota.
            AfiliShopTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (securityAllowed) {
                        // Release never composes the app before the server accepts
                        // the Play Integrity verdict. Preview also requires local security checks; debug is for internal tests.
                        AfiliShopApp(
                            viewModel = appViewModel,
                            startupOverlayVisible = splashBarsVisible,
                            initialIntent = incomingIntent,
                            onIntentConsumed = {
                                setIntent(Intent(this@MainActivity, MainActivity::class.java))
                                incomingIntent = null
                            },
                        )
                    }

                    AnimatedVisibility(
                        visibleState = splashTransition,
                        exit = fadeOut(animationSpec = tween(180)),
                    ) {
                        NativeSplashScreen(
                            progress = effectiveStartupProgress,
                            error = effectiveStartupError,
                            onRetry = {
                                if (securityAllowed) {
                                    appViewModel.retryStartup()
                                } else {
                                    securityAttempt += 1
                                }
                            },
                        )
                    }
                    BackHandler(enabled = !effectiveStartupReady) { }
                }
                // Applied after the screen composition, including startup errors
                // and the entire fade-out. The underlying route takes over next.
                if (splashBarsVisible) SideEffect {
                    applyAfiliSystemBars(window, window.decorView, splashBarColor, darkIcons = false)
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
