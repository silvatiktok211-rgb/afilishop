package com.afilishop.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.afilishop.app.ui.components.AfiliBottomBar
import com.afilishop.app.ui.screens.AccountScreen
import com.afilishop.app.ui.screens.AdminScreen
import com.afilishop.app.ui.screens.AuthScreen
import com.afilishop.app.ui.screens.CommunityScreen
import com.afilishop.app.ui.screens.ConversationScreen
import com.afilishop.app.ui.screens.ExploreScreen
import com.afilishop.app.ui.screens.FavoritesScreen
import com.afilishop.app.ui.screens.HomeScreen
import com.afilishop.app.ui.screens.LiveScreen
import com.afilishop.app.ui.screens.NotificationsScreen
import com.afilishop.app.ui.screens.PointsScreen
import com.afilishop.app.ui.screens.ProductDetailScreen
import com.afilishop.app.ui.screens.ProfileScreen
import com.afilishop.app.ui.screens.ResetPasswordScreen
import com.afilishop.app.ui.screens.SettingsScreen
import com.afilishop.app.ui.screens.StoreScreen
import com.afilishop.app.ui.screens.UploadScreen
import com.afilishop.app.ui.screens.VideosScreen
import com.afilishop.app.ui.screens.VipAssistantScreen
import com.afilishop.app.ui.screens.VipScreen
import com.afilishop.app.ui.theme.ThemeMode

private val AppleEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun AfiliShopApp(
    viewModel: AfiliShopViewModel,
    initialIntent: Intent? = null,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    val bottomRoutes = setOf("home", "videos", "upload", "vip", "profile")
    val rawDeepLink = initialIntent?.data?.toString().orEmpty()
    val deepLinkHost = initialIntent?.data?.host
    val isRecoveryLink = rawDeepLink.contains("type=recovery", ignoreCase = true) ||
        deepLinkHost == "reset-password"
    val isGoogleOAuthCallback = deepLinkHost == "oauth-callback"
    val authParams = remember(rawDeepLink) { parseAuthParameters(rawDeepLink) }

    LaunchedEffect(rawDeepLink) {
        val accessToken = authParams["access_token"]
        val refreshToken = authParams["refresh_token"]

        when {
            isGoogleOAuthCallback && !accessToken.isNullOrBlank() -> {
                viewModel.restoreGoogleSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    returnedState = authParams["oauth_state"] ?: authParams["state"],
                    onSuccess = {
                        navController.navigate("profile") {
                            popUpTo("home")
                            launchSingleTop = true
                        }
                    },
                )
            }

            isGoogleOAuthCallback -> {
                val detail = authParams["error_description"] ?: authParams["error"]
                viewModel.reportAuthError(
                    detail?.let { "O Google recusou o login: $it" }
                        ?: "O Google não devolveu uma sessão válida.",
                )
                navController.navigate("login") { launchSingleTop = true }
            }

            isRecoveryLink && !accessToken.isNullOrBlank() -> {
                viewModel.restoreExternalSession(accessToken, refreshToken)
            }

            else -> {
                val sharedText = initialIntent?.getStringExtra(Intent.EXTRA_TEXT)
                val deepLink = initialIntent?.data?.toString()
                if (!sharedText.isNullOrBlank() || !deepLink.isNullOrBlank()) {
                    navController.navigate("explore")
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                AfiliBottomBar(
                    selectedRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = if (isRecoveryLink) "reset-password" else "home",
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                fadeIn(animationSpec = tween(220, easing = AppleEase)) +
                    slideInHorizontally(
                        animationSpec = tween(360, easing = AppleEase),
                        initialOffsetX = { fullWidth -> fullWidth / 10 },
                    )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(150, easing = AppleEase)) +
                    slideOutHorizontally(
                        animationSpec = tween(220, easing = AppleEase),
                        targetOffsetX = { fullWidth -> -fullWidth / 18 },
                    )
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(200, easing = AppleEase)) +
                    slideInHorizontally(
                        animationSpec = tween(340, easing = AppleEase),
                        initialOffsetX = { fullWidth -> -fullWidth / 10 },
                    )
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(140, easing = AppleEase)) +
                    slideOutHorizontally(
                        animationSpec = tween(210, easing = AppleEase),
                        targetOffsetX = { fullWidth -> fullWidth / 18 },
                    )
            },
        ) {
            composable("home") {
                HomeScreen(viewModel, padding, onProduct = { navController.navigate("product/$it") })
            }
            composable("explore") {
                ExploreScreen(viewModel, padding, onProduct = { navController.navigate("product/$it") })
            }
            composable("videos") {
                VideosScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onProfile = { userId -> navController.navigate("profile/$userId") },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                )
            }
            composable("vip") {
                VipScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onLogin = { navController.navigate("login") },
                    onAssistant = { navController.navigate("vip-assistant") },
                )
            }
            composable("vip-assistant") {
                VipAssistantScreen(
                    padding = padding,
                    onBack = { navController.popBackStack() },
                )
            }
            composable("account") {
                AccountScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onLogin = { navController.navigate("login") },
                    onProfile = { navController.navigate("profile") },
                    onNotifications = { navController.navigate("notifications") },
                    onCommunity = { navController.navigate("community") },
                    onLives = { navController.navigate("lives") },
                    onAdmin = { navController.navigate("admin") },
                    onFavorites = { navController.navigate("favorites") },
                    onPoints = { navController.navigate("points") },
                    onSettings = { navController.navigate("settings") },
                )
            }
            composable("settings") {
                SettingsScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onBack = { navController.popBackStack() },
                    onProfile = { navController.navigate("profile") },
                    onLives = { navController.navigate("lives") },
                    onNotifications = { navController.navigate("notifications") },
                    onCommunity = { navController.navigate("community") },
                    onFavorites = { navController.navigate("favorites") },
                    onPoints = { navController.navigate("points") },
                    onAdmin = { navController.navigate("admin") },
                    onSignedOut = {
                        navController.navigate("home") {
                            popUpTo("home") { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                )
            }
            composable("notifications") {
                NotificationsScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onBack = { navController.popBackStack() },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                    onConversation = { conversationId -> navController.navigate("conversation/$conversationId") },
                )
            }
            composable("favorites") {
                FavoritesScreen(
                    viewModel,
                    padding,
                    onBack = { navController.popBackStack() },
                    onProduct = { navController.navigate("product/$it") },
                )
            }
            composable("points") {
                PointsScreen(viewModel, padding, onBack = { navController.popBackStack() })
            }
            composable("community") {
                CommunityScreen(
                    viewModel,
                    padding,
                    onBack = { navController.popBackStack() },
                    onConversation = { navController.navigate("conversation/$it") },
                )
            }
            composable(
                "conversation/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                ConversationScreen(
                    viewModel = viewModel,
                    conversationId = entry.arguments?.getString("id").orEmpty(),
                    padding = padding,
                    onBack = { navController.popBackStack() },
                    onProfile = { userId -> navController.navigate("profile/$userId") },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                )
            }
            composable("lives") {
                LiveScreen(viewModel, padding, onBack = { navController.popBackStack() })
            }
            composable("admin") {
                AdminScreen(viewModel, padding, onBack = { navController.popBackStack() })
            }
            composable(
                "store/{slug}",
                arguments = listOf(navArgument("slug") { type = NavType.StringType }),
            ) { entry ->
                StoreScreen(
                    viewModel,
                    entry.arguments?.getString("slug").orEmpty(),
                    padding,
                    onBack = { navController.popBackStack() },
                    onProduct = { navController.navigate("product/$it") },
                )
            }
            composable("profile") {
                ProfileScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onUpload = { navController.navigate("upload") },
                    onSettings = { navController.navigate("settings") },
                    onNotifications = { navController.navigate("notifications") },
                )
            }
            composable(
                "profile/{userId}",
                arguments = listOf(navArgument("userId") { type = NavType.StringType }),
            ) { entry ->
                ProfileScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onUpload = {},
                    publicUserId = entry.arguments?.getString("userId"),
                )
            }
            composable("upload") {
                UploadScreen(viewModel, padding, onBack = { navController.popBackStack() })
            }
            composable("login") {
                AuthScreen(viewModel, padding, onDone = { navController.popBackStack() })
            }
            composable("reset-password") {
                ResetPasswordScreen(viewModel, padding, onDone = { navController.navigate("profile") })
            }
            composable(
                route = "product/{id}",
                arguments = listOf(navArgument("id") { type = NavType.StringType }),
            ) { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                ProductDetailScreen(viewModel, id, padding, onBack = { navController.popBackStack() })
            }
        }
    }
}

private fun parseAuthParameters(rawDeepLink: String): Map<String, String> {
    if (rawDeepLink.isBlank()) return emptyMap()

    val result = linkedMapOf<String, String>()
    val uri = runCatching { Uri.parse(rawDeepLink) }.getOrNull()
    uri?.queryParameterNames?.forEach { key ->
        uri.getQueryParameter(key)?.let { value -> result[key] = value }
    }
    uri?.fragment
        ?.split('&')
        ?.forEach { part ->
            val pieces = part.split('=', limit = 2)
            if (pieces.size == 2 && pieces[0].isNotBlank()) {
                result[Uri.decode(pieces[0])] = Uri.decode(pieces[1])
            }
        }
    return result
}
