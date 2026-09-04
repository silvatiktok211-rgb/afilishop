package com.afilishop.app.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.afilishop.app.auth.OAuthDeepLink
import com.afilishop.app.ui.components.AfiliBottomBar
import com.afilishop.app.ui.components.AfiliFloatingActions
import com.afilishop.app.ui.components.NativePushRegistrar
import com.afilishop.app.ui.components.SiteSyncEffect
import com.afilishop.app.notifications.AfiliShopMessagingService
import com.afilishop.app.notifications.notificationDestination
import com.afilishop.app.ui.screens.AccountScreen
import com.afilishop.app.ui.screens.AccountSecurityScreen
import com.afilishop.app.ui.screens.AdminScreen
import com.afilishop.app.ui.screens.AdminSponsoredScreen
import com.afilishop.app.ui.screens.AuthScreen
import com.afilishop.app.ui.screens.CommunityScreen
import com.afilishop.app.ui.screens.ConversationScreen
import com.afilishop.app.ui.screens.ExploreScreen
import com.afilishop.app.ui.screens.EditProfileSettingsScreen
import com.afilishop.app.ui.screens.FavoritesScreen
import com.afilishop.app.ui.screens.HomeScreen
import com.afilishop.app.ui.screens.LiveScreen
import com.afilishop.app.ui.screens.LiveEntrySettingsScreen
import com.afilishop.app.ui.screens.NotificationsScreen
import com.afilishop.app.ui.screens.PointsScreen
import com.afilishop.app.ui.screens.ProductDetailScreen
import com.afilishop.app.ui.screens.ProfileScreen
import com.afilishop.app.ui.screens.ResetPasswordScreen
import com.afilishop.app.ui.screens.SettingsScreen
import com.afilishop.app.ui.screens.StoreScreen
import com.afilishop.app.ui.screens.SponsoredAdsScreen
import com.afilishop.app.ui.screens.SponsoredAdvertiseScreen
import com.afilishop.app.ui.screens.TermsScreen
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
    onIntentConsumed: () -> Unit = {},
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pendingPrivateRoute by rememberSaveable { mutableStateOf<String?>(null) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    val bottomRoutes = setOf("home", "videos", "upload", "vip", "account")
    val loginRequiredBottomRoutes = setOf("upload", "vip")
    // A mesma função effective_tier do site decide VIP, expiração e papéis.
    val hasVipFeatureAccess = state.effectiveTier >= 1
    val rawDeepLink = initialIntent?.data?.toString().orEmpty()
    val deepLinkHost = initialIntent?.data?.host
    val sharedText = initialIntent?.getStringExtra(Intent.EXTRA_TEXT)
    val notificationRoute = remember(initialIntent) {
        notificationDestination(
            initialIntent?.getStringExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_LINK),
        )
    }
    val isRecoveryLink = rawDeepLink.contains("type=recovery", ignoreCase = true) ||
        deepLinkHost == "reset-password"
    val isGoogleOAuthCallback = remember(rawDeepLink) {
        OAuthDeepLink.isGoogleCallback(rawDeepLink)
    }
    val authParams = remember(rawDeepLink) { OAuthDeepLink.parameters(rawDeepLink) }
    val presentation = state.home.presentation
    val whatsAppUrl = remember(presentation.whatsappNumber, presentation.whatsappMessage) {
        val digits = presentation.whatsappNumber.orEmpty().filter(Char::isDigit)
        digits.takeIf(String::isNotBlank)?.let {
            "https://wa.me/$it?text=${Uri.encode(presentation.whatsappMessage)}"
        }
    }

    NativePushRegistrar(state.user?.id)
    SiteSyncEffect(viewModel)

    DisposableEffect(context, state.user?.id) {
        val receiver = state.user?.id?.let {
            object : BroadcastReceiver() {
                override fun onReceive(receiverContext: Context?, intent: Intent?) {
                    if (intent?.action == AfiliShopMessagingService.ACTION_NOTIFICATION_RECEIVED) {
                        viewModel.refreshNotifications()
                    }
                }
            }
        }
        if (receiver != null) {
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(AfiliShopMessagingService.ACTION_NOTIFICATION_RECEIVED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        onDispose {
            if (receiver != null) runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(initialIntent, rawDeepLink) {
        val accessToken = authParams["access_token"]
        val refreshToken = authParams["refresh_token"]

        when {
            isGoogleOAuthCallback && !accessToken.isNullOrBlank() -> {
                viewModel.restoreGoogleSession(
                    accessToken = accessToken,
                    refreshToken = refreshToken,
                    returnedState = authParams["oauth_state"] ?: authParams["state"],
                    onSuccess = {
                        val destination = pendingPrivateRoute ?: "account"
                        pendingPrivateRoute = null
                        navController.navigate(destination) {
                            popUpTo("login") { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }

            isGoogleOAuthCallback -> {
                val detail = authParams["error_description"] ?: authParams["error"]
                viewModel.reportGoogleAuthError(
                    returnedState = authParams["oauth_state"] ?: authParams["state"],
                    message = detail?.let { "O Google recusou o login: $it" }
                        ?: "O Google não devolveu uma sessão válida.",
                )
                navController.navigate("login") { launchSingleTop = true }
            }

            isRecoveryLink && !accessToken.isNullOrBlank() -> {
                viewModel.restoreExternalSession(accessToken, refreshToken)
            }

            notificationRoute != null -> {
                navController.navigate(notificationRoute) { launchSingleTop = true }
            }

            else -> {
                val deepLink = initialIntent?.data?.toString()
                if (!sharedText.isNullOrBlank() || !deepLink.isNullOrBlank()) {
                    navController.navigate("explore")
                }
            }
        }

        if (initialIntent != null && !isRecoveryLink) onIntentConsumed()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (currentRoute in bottomRoutes) {
                AfiliBottomBar(
                    selectedRoute = currentRoute,
                    onNavigate = { route ->
                        if (route == "videos") viewModel.beginVideoFeedVisit()
                        val destination = if (
                            state.user == null && route in loginRequiredBottomRoutes
                        ) {
                            pendingPrivateRoute = route
                            "login"
                        } else route
                        navController.navigate(destination) {
                            popUpTo("home") { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
        floatingActionButton = {
            if (
                currentRoute in bottomRoutes &&
                currentRoute != "videos" &&
                (state.user != null || (presentation.whatsappEnabled && whatsAppUrl != null))
            ) {
                AfiliFloatingActions(
                    showMenu = state.user != null,
                    showAdmin = state.isAdmin,
                    onAdmin = { navController.navigate("admin") },
                    onPostVideo = { navController.navigate("upload") },
                    onLive = { navController.navigate("lives") },
                    onCommunity = { navController.navigate("community") },
                    onSupport = { navController.navigate("settings") },
                    onWhatsApp = whatsAppUrl
                        ?.takeIf { presentation.whatsappEnabled }
                        ?.let { url ->
                            {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                                Unit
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
                HomeScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onProduct = { navController.navigate("product/$it") },
                    onExplore = { navController.navigate("explore") },
                    onVideos = {
                        viewModel.beginVideoFeedVisit()
                        navController.navigate("videos")
                    },
                    onVip = {
                        if (state.user == null) pendingPrivateRoute = "vip"
                        navController.navigate(if (state.user == null) "login" else "vip")
                    },
                    onAccount = {
                        if (state.user == null) pendingPrivateRoute = "account"
                        navController.navigate(if (state.user == null) "login" else "account")
                    },
                    onNotifications = {
                        if (state.user == null) pendingPrivateRoute = "notifications"
                        navController.navigate(if (state.user == null) "login" else "notifications")
                    },
                    onCommunity = { navController.navigate("community") },
                    onToggleTheme = {
                        onThemeModeChange(
                            if (themeMode == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK,
                        )
                    },
                    onAdvertise = {
                        when {
                            state.user == null -> {
                                pendingPrivateRoute = "sponsored-advertise"
                                navController.navigate("login")
                            }
                            !hasVipFeatureAccess -> navController.navigate("vip")
                            else -> navController.navigate("sponsored-advertise")
                        }
                    },
                )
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
                    startVideoId = state.lastPublishedVideoId,
                    feedVisitToken = state.videoFeedVisitToken,
                    onLogin = {
                        pendingPrivateRoute = "videos"
                        navController.navigate("login")
                    },
                )
            }
            composable(
                "video/{videoId}",
                arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
            ) { entry ->
                val selectedVideoId = entry.arguments?.getString("videoId").orEmpty()
                VideosScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onProfile = { userId -> navController.navigate("profile/$userId") },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                    startVideoId = selectedVideoId,
                    onBack = { navController.popBackStack() },
                    onLogin = {
                        pendingPrivateRoute = "video/$selectedVideoId"
                        navController.navigate("login")
                    },
                )
            }
            composable("vip") {
                if (state.user == null) {
                    LaunchedEffect("vip-login-required") {
                        pendingPrivateRoute = "vip"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    VipScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onAssistant = { navController.navigate("vip-assistant") },
                        onAdvertise = { navController.navigate("sponsored-advertise") },
                        onSponsoredAds = { navController.navigate("sponsored-ads") },
                    )
                }
            }
            composable("vip-assistant") {
                if (!hasVipFeatureAccess) {
                    LaunchedEffect("vip-assistant-access") {
                        if (state.user == null) pendingPrivateRoute = "vip-assistant"
                        navController.navigate(if (state.user == null) "login" else "vip") {
                            launchSingleTop = true
                        }
                    }
                } else {
                    VipAssistantScreen(
                        padding = padding,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
            composable("account") {
                AccountScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onLogin = {
                        pendingPrivateRoute = "account"
                        navController.navigate("login")
                    },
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
                if (state.user == null) {
                    LaunchedEffect("settings-login-required") {
                        pendingPrivateRoute = "settings"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    SettingsScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onProfile = { navController.navigate("profile-edit") },
                        onSecurity = { navController.navigate("account-security") },
                        onLiveEntry = { navController.navigate("live-entry-settings") },
                        onLives = { navController.navigate("lives") },
                        onNotifications = { navController.navigate("notifications") },
                        onCommunity = { navController.navigate("community") },
                        onFavorites = { navController.navigate("favorites") },
                        onPoints = { navController.navigate("points") },
                        onAdmin = { navController.navigate("admin") },
                        onTerms = { navController.navigate("terms") },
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
            }
            composable("terms") {
                TermsScreen(padding = padding, onBack = { navController.popBackStack() })
            }
            composable("notifications") {
                NotificationsScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onBack = { navController.popBackStack() },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                    onConversation = { conversationId -> navController.navigate("conversation/$conversationId") },
                    onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } },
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
                AdminScreen(
                    viewModel,
                    padding,
                    onBack = { navController.popBackStack() },
                    onSponsoredAds = { navController.navigate("admin-sponsored") },
                )
            }
            composable("admin-sponsored") {
                AdminSponsoredScreen(viewModel, padding, onBack = { navController.popBackStack() })
            }
            composable("sponsored-advertise") {
                when {
                    state.user == null -> LaunchedEffect("sponsored-login-required") {
                        pendingPrivateRoute = "sponsored-advertise"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                    !hasVipFeatureAccess -> LaunchedEffect("sponsored-vip-required") {
                        navController.navigate("vip") {
                            popUpTo("sponsored-advertise") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                    else -> SponsoredAdvertiseScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onUpgrade = { navController.navigate("vip") },
                        onMyAds = { navController.navigate("sponsored-ads") },
                    )
                }
            }
            composable("sponsored-ads") {
                if (state.user == null) {
                    LaunchedEffect("sponsored-list-login-required") {
                        pendingPrivateRoute = "sponsored-ads"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    SponsoredAdsScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onAdvertise = { navController.navigate("sponsored-advertise") },
                    )
                }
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
                    onBack = { navController.popBackStack() },
                    onUpload = { navController.navigate("upload") },
                    onVideo = { userId, videoId ->
                        navController.navigate("creator-videos/$userId/$videoId")
                    },
                    onProduct = { navController.navigate("product/$it") },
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
                    onBack = { navController.popBackStack() },
                    onUpload = {},
                    onVideo = { userId, videoId ->
                        navController.navigate("creator-videos/$userId/$videoId")
                    },
                    onProduct = { navController.navigate("product/$it") },
                    onMessage = { targetUserId ->
                        viewModel.startConversation(targetUserId) { result ->
                            result.onSuccess { conversationId ->
                                navController.navigate("conversation/$conversationId")
                            }
                        }
                    },
                    onLoginRequired = {
                        pendingPrivateRoute = "profile/${entry.arguments?.getString("userId").orEmpty()}"
                        navController.navigate("login")
                    },
                    publicUserId = entry.arguments?.getString("userId"),
                )
            }
            composable(
                "creator-videos/{userId}/{videoId}",
                arguments = listOf(
                    navArgument("userId") { type = NavType.StringType },
                    navArgument("videoId") { type = NavType.StringType },
                ),
            ) { entry ->
                val creatorId = entry.arguments?.getString("userId").orEmpty()
                val selectedVideoId = entry.arguments?.getString("videoId").orEmpty()
                VideosScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onProfile = { userId -> navController.navigate("profile/$userId") },
                    onProduct = { productId -> navController.navigate("product/$productId") },
                    creatorUserId = creatorId,
                    startVideoId = selectedVideoId,
                    onBack = { navController.popBackStack() },
                    onLogin = {
                        pendingPrivateRoute = "creator-videos/$creatorId/$selectedVideoId"
                        navController.navigate("login")
                    },
                )
            }
            composable("profile-edit") {
                if (state.user == null) {
                    LaunchedEffect("profile-edit-login-required") {
                        pendingPrivateRoute = "profile-edit"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    EditProfileSettingsScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
            composable("account-security") {
                if (state.user == null) {
                    LaunchedEffect("security-login-required") {
                        pendingPrivateRoute = "account-security"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    AccountSecurityScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onDeleted = {
                            navController.navigate("home") {
                                popUpTo("home") { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
            }
            composable("live-entry-settings") {
                if (state.user == null) {
                    LaunchedEffect("live-entry-login-required") {
                        pendingPrivateRoute = "live-entry-settings"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    LiveEntrySettingsScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
            composable("upload") {
                if (state.user == null) {
                    LaunchedEffect("upload-login-required") {
                        pendingPrivateRoute = "upload"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else if (!hasVipFeatureAccess) {
                    LaunchedEffect("upload-vip-required") {
                        navController.navigate("vip") {
                            popUpTo("upload") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                } else {
                    UploadScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onPublished = { _ ->
                            navController.navigate("videos") {
                                popUpTo("upload") { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onTerms = { navController.navigate("terms") },
                    )
                }
            }
            composable("login") {
                AuthScreen(
                    viewModel = viewModel,
                    padding = padding,
                    onDone = {
                        val destination = pendingPrivateRoute
                        pendingPrivateRoute = null
                        if (destination == null) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(destination) {
                                popUpTo("login") { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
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
