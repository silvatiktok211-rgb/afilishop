package com.afilishop.app.ui

import com.afilishop.app.BuildConfig
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import com.afilishop.app.ui.theme.applyAfiliSystemBars
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.retryWhen
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import com.afilishop.app.data.CommunityRepository
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.afilishop.app.auth.OAuthDeepLink
import com.afilishop.app.model.shouldPresentAgeGate
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.notifications.AfiliShopMessagingService
import com.afilishop.app.notifications.notificationEventDestination
import com.afilishop.app.ui.components.AfiliBottomBar
import com.afilishop.app.ui.components.CheckingAgeScreen
import com.afilishop.app.ui.components.AfiliFloatingActions
import com.afilishop.app.ui.components.NativePushRegistrar
import com.afilishop.app.ui.components.SiteSyncEffect
import com.afilishop.app.ui.components.ProfileFrameProvider
import com.afilishop.app.ui.screens.AccountSecurityScreen
import com.afilishop.app.ui.screens.AdminScreen
import com.afilishop.app.ui.screens.AuthScreen
import com.afilishop.app.ui.screens.CommunityScreen
import com.afilishop.app.ui.screens.CommunityAccessScreen
import com.afilishop.app.ui.screens.CommercialAccountScreen
import com.afilishop.app.ui.screens.ConversationScreen
import com.afilishop.app.ui.screens.CreatorAnalyticsScreen
import com.afilishop.app.ui.screens.CreatorWalletScreen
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
import com.afilishop.app.ui.screens.TermsScreen
import com.afilishop.app.ui.screens.UploadScreen
import com.afilishop.app.ui.screens.VideosScreen
import com.afilishop.app.ui.screens.VideoSearchScreen
import com.afilishop.app.ui.screens.VipAssistantScreen
import com.afilishop.app.ui.screens.VipScreen
import com.afilishop.app.ui.theme.AfiliRouteDarkColors
import com.afilishop.app.ui.theme.ThemeMode
import me.didit.sdk.Configuration
import me.didit.sdk.DiditSdk
import me.didit.sdk.VerificationResult

private val AppleEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun AfiliShopApp(
    viewModel: AfiliShopViewModel,
    startupOverlayVisible: Boolean = false,
    initialIntent: Intent? = null,
    onIntentConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(state.user?.id, lifecycleOwner) {
        if (state.user == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refreshAgeAssurance()
                delay(30_000L)
            }
        }
    }
    val mandatoryAgeGate = state.user != null &&
        (!state.hasDeclaredBirthDate ||
            (state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING && !state.isAgeChecking) ||
            (state.progressiveAgeEnabled && (state.ageAccessStatus == com.afilishop.app.model.AgeAccessStatus.BANNED_UNDERAGE || !state.ageReadAllowed)))
    val socialFeaturesAllowedForCurrentBuild = !mandatoryAgeGate && !state.ageAccessCheckFailed &&
        (state.ageAccessStatus.socialFeaturesAllowed || (BuildConfig.INTERNAL_ADMIN_PREVIEW && state.isAdmin && state.adminAccessOwner == state.user?.id))
    val adultFeaturesAllowedForCurrentBuild = socialFeaturesAllowedForCurrentBuild &&
        (state.adultFeaturesAllowed || (!state.progressiveAgeEnabled && BuildConfig.INTERNAL_ADMIN_PREVIEW && state.isAdmin))
    var ageCheckDeferred by remember(state.user?.id) { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingPrivateRoute by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingUploadSound by remember { mutableStateOf<SocialVideo?>(null) }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route.orEmpty()
    // Navigation keeps outgoing entries visible during animations; keep them secure
    // until they actually leave the screen, not merely until the route changes.
    val visibleEntries by navController.visibleEntries.collectAsStateWithLifecycle()
    val protectedProfileRoutes = remember { setOf("account", "profile/{userId}", "profile", "profile-edit") }
    val protectProfileCapture = currentRoute in protectedProfileRoutes ||
        visibleEntries.any { it.destination.route in protectedProfileRoutes }
    DisposableEffect(activity, view, protectProfileCapture) {
        val window = activity?.window
        val secureFlag = WindowManager.LayoutParams.FLAG_SECURE
        val wasSecure = window?.let { it.attributes.flags and secureFlag != 0 } ?: false
        val previousSensitivity = if (Build.VERSION.SDK_INT >= 35) view.contentSensitivity else 0
        if (protectProfileCapture) {
            window?.addFlags(secureFlag)
            // Independent OS protections for Overview snapshots and media projection.
            if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(false)
            if (Build.VERSION.SDK_INT >= 35) view.setContentSensitivity(View.CONTENT_SENSITIVITY_SENSITIVE)
        }
        onDispose {
            if (protectProfileCapture) {
                if (Build.VERSION.SDK_INT >= 35) {
                    when (previousSensitivity) {
                        View.CONTENT_SENSITIVITY_SENSITIVE -> view.setContentSensitivity(View.CONTENT_SENSITIVITY_SENSITIVE)
                        View.CONTENT_SENSITIVITY_NOT_SENSITIVE -> view.setContentSensitivity(View.CONTENT_SENSITIVITY_NOT_SENSITIVE)
                        else -> view.setContentSensitivity(View.CONTENT_SENSITIVITY_AUTO)
                    }
                }
                if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(true)
                if (!wasSecure) window?.clearFlags(secureFlag)
            }
        }
    }
    val latestUnreadRoute by rememberUpdatedState(currentRoute)
    val unreadViewer = state.user?.id
    var unreadMessageCount by remember(unreadViewer, adultFeaturesAllowedForCurrentBuild) { mutableStateOf(0) }
    LaunchedEffect(unreadViewer, adultFeaturesAllowedForCurrentBuild, lifecycleOwner) {
        val viewer = unreadViewer ?: return@LaunchedEffect
        if (!adultFeaturesAllowedForCurrentBuild) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val repository = CommunityRepository(context.applicationContext)
            try {
                val periodic = flow {
                    while (true) {
                        emit(Unit)
                        delay(30_000L)
                    }
                }
                val changes = repository.observeConversationChanges(includeMessageReceipts = true)
                    .retryWhen { cause, _ ->
                        if (cause is CancellationException) false else {
                            delay(5_000L)
                            true
                        }
                    }
                val navigationChanges = flow {
                    snapshotFlow { latestUnreadRoute }.collect { emit(Unit) }
                }
                merge(periodic, changes, navigationChanges).conflate().collect {
                    try {
                        repository.loadUnreadMessageCount(viewer)?.let { unreadMessageCount = it }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // Keep the last confirmed value during temporary network errors.
                    }
                }
            } finally {
                repository.close()
            }
        }
    }
    val startupReady by viewModel.startupReady.collectAsStateWithLifecycle()
    LaunchedEffect(state.error, startupReady) {
        val message = state.error
        if (startupReady && !message.isNullOrBlank()) {
            if (snackbarHostState.showSnackbar(message, "Tentar novamente", withDismissAction = true) == SnackbarResult.ActionPerformed) {
                viewModel.refresh(forceRefresh = true, manualRefresh = true)
                if (state.user != null) viewModel.loadAccountData()
            }
        }
    }
    LaunchedEffect(currentRoute, startupReady) {
        if (startupReady || currentRoute.isBlank()) return@LaunchedEffect
        viewModel.onStartupRouteChanged(currentRoute)
        if (currentRoute != "home") {
            withFrameNanos { }
            withFrameNanos { }
            viewModel.onStartupSecondaryRoutePresented(currentRoute)
        }
    }
    var inboxRetry by remember { mutableStateOf(0) }
    val bottomRoutes = setOf("home", "videos", "upload", "community", "account")
    val loginRequiredBottomRoutes = setOf("upload", "account")
    val lightRoutes = setOf("home", "product/{id}")
    val darkChrome = currentRoute.isNotBlank() && currentRoute !in lightRoutes
    val hasVipFeatureAccess = state.effectiveTier >= 1
    val rawDeepLink = initialIntent?.data?.toString().orEmpty()
    val deepLinkHost = initialIntent?.data?.host
    val sharedText = initialIntent?.getStringExtra(Intent.EXTRA_TEXT)
    val notificationRoute = remember(initialIntent) {
        val incoming = initialIntent
        val link = incoming?.getStringExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_LINK)
            ?: incoming?.getStringExtra("url") ?: incoming?.getStringExtra("link")
        val type = incoming?.getStringExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_TYPE)
            ?: incoming?.getStringExtra("type")
        notificationEventDestination(
            incoming?.getStringExtra(AfiliShopMessagingService.EXTRA_NOTIFICATION_ROUTE) ?: link,
            type, incoming?.getStringExtra("video_id") ?: incoming?.getStringExtra("videoId"),
            incoming?.getStringExtra("comment_id") ?: incoming?.getStringExtra("commentId"),
            incoming?.getStringExtra("conversation_id") ?: incoming?.getStringExtra("conversationId"),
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

    SideEffect {
        val window = activity?.window
        if (window != null && !startupOverlayVisible && currentRoute.isNotBlank()) {
            val darkBars = currentRoute !in lightRoutes
            applyAfiliSystemBars(window, view,
                if (darkBars) android.graphics.Color.BLACK else android.graphics.Color.WHITE,
                darkIcons = !darkBars)
        }
    }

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
                        val destination = pendingPrivateRoute ?: "videos"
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

    ProfileFrameProvider {
    MaterialTheme(colorScheme = if (darkChrome) AfiliRouteDarkColors else MaterialTheme.colorScheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (currentRoute in bottomRoutes && currentRoute != "upload") {
                    AfiliBottomBar(
                        selectedRoute = currentRoute,
                        unreadMessageCount = unreadMessageCount,
                        onNavigate = navigate@{ route ->
                            if (route == "community" && currentRoute == route) {
                                inboxRetry++
                                return@navigate
                            }
                            if (route == "upload") {
                                viewModel.clearSelectedProduct()
                                pendingUploadSound = null
                            }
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
                    currentRoute != "upload" &&
                    currentRoute != "community" &&
                    currentRoute != "account" &&
                    (currentRoute == "home" || state.user != null || (presentation.whatsappEnabled && whatsAppUrl != null))
                ) {
                    AfiliFloatingActions(
                        showMenu = currentRoute == "home" || state.user != null,
                        showAdmin = state.isAdmin,
                        onAdmin = { navController.navigate("admin") },
                        onPostVideo = {
                            viewModel.clearSelectedProduct()
                            pendingUploadSound = null
                            navController.navigate("upload")
                        },
                        onLive = { navController.navigate("lives") },
                        onCommunity = { navController.navigate("community") { launchSingleTop = true } },
                        onSupport = { navController.navigate("settings") },
                        onWhatsApp = whatsAppUrl
                            ?.takeIf { presentation.whatsappEnabled && currentRoute != "home" }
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
                            animationSpec = tween(240, easing = AppleEase),
                            initialOffsetX = { fullWidth -> fullWidth / 16 },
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
                            animationSpec = tween(230, easing = AppleEase),
                            initialOffsetX = { fullWidth -> -fullWidth / 16 },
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
                        onVideos = { navController.navigate("videos") },
                        onVideo = { videoId ->
                            navController.navigate("video/$videoId")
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
                        onCommunity = {
                            navController.navigate("community") { launchSingleTop = true }
                        },
                    )
                }
                composable("explore") {
                    ExploreScreen(viewModel, padding, onProduct = { navController.navigate("product/$it") })
                }
                composable("video-search") {
                    VideoSearchScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onProfile = { userId -> navController.navigate("profile/$userId") },
                        onProduct = { productId -> navController.navigate("product/$productId") },
                        onLogin = {
                            pendingPrivateRoute = "videos"
                            navController.navigate("login")
                        },
                        onOpenVideo = { videoId ->
                            navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true }
                        },
                        onUseSound = { sound ->
                            pendingUploadSound = sound
                            viewModel.clearSelectedProduct()
                            navController.navigate("upload")
                        },
                    )
                }
                composable("videos") {
                    VideosScreen(
                        onSearch = { navController.navigate("video-search") { launchSingleTop = true } },
                        onLive = { navController.navigate("lives") { launchSingleTop = true } },
                        onLiveRoom = { liveId -> navController.navigate("lives?liveId=${Uri.encode(liveId)}") { launchSingleTop = true } },
                        liveDiscoveryEnabled = state.user != null && adultFeaturesAllowedForCurrentBuild,
                        viewModel = viewModel,
                        padding = padding,
                        onProfile = { userId -> navController.navigate("profile/$userId") },
                        onProduct = { productId -> navController.navigate("product/$productId") },
                        onLogin = {
                            pendingPrivateRoute = "videos"
                            navController.navigate("login")
                        },
                        onOpenVideo = { videoId ->
                            navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true }
                        },
                        onUseSound = { sound ->
                            pendingUploadSound = sound
                            viewModel.clearSelectedProduct()
                            navController.navigate("upload")
                        },
                    )
                }

                composable(
                    route = "videos/{videoId}?activityComment={activityComment}",
                    arguments = listOf(navArgument("videoId") { type = NavType.StringType }, navArgument("activityComment") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    val videoId = entry.arguments?.getString("videoId").orEmpty()
                    VideosScreen(
                        onSearch = { navController.navigate("video-search") { launchSingleTop = true } },
                        onLive = { navController.navigate("lives") { launchSingleTop = true } },
                        onLiveRoom = { liveId -> navController.navigate("lives?liveId=${Uri.encode(liveId)}") { launchSingleTop = true } },
                        liveDiscoveryEnabled = state.user != null && adultFeaturesAllowedForCurrentBuild,
                        viewModel = viewModel,
                        padding = padding,
                        onProfile = { userId -> navController.navigate("profile/$userId") },
                        onProduct = { productId -> navController.navigate("product/$productId") },
                        startVideoId = videoId,
                        activityComment = entry.arguments?.getString("activityComment"),
                        onLogin = {
                            val commentId = entry.arguments?.getString("activityComment")
                            pendingPrivateRoute = "videos/$videoId" + (commentId?.let { "?activityComment=${Uri.encode(it)}" } ?: "")
                            navController.navigate("login")
                        },
                        onOpenVideo = { videoId ->
                            navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true }
                        },
                        onUseSound = { sound ->
                            pendingUploadSound = sound
                            viewModel.clearSelectedProduct()
                            navController.navigate("upload")
                        },
                    )
                }

                composable(
                    "video/{videoId}",
                    arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
                ) { entry ->
                    val selectedVideoId = entry.arguments?.getString("videoId").orEmpty()
                    VideosScreen(
                        onSearch = { navController.navigate("video-search") { launchSingleTop = true } },
                        onLive = { navController.navigate("lives") { launchSingleTop = true } },
                        onLiveRoom = { liveId -> navController.navigate("lives?liveId=${Uri.encode(liveId)}") { launchSingleTop = true } },
                        liveDiscoveryEnabled = state.user != null && adultFeaturesAllowedForCurrentBuild,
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
                        onOpenVideo = { videoId ->
                            navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true }
                        },
                        onUseSound = { sound ->
                            pendingUploadSound = sound
                            viewModel.clearSelectedProduct()
                            navController.navigate("upload")
                        },
                    )
                }
                composable("vip") {
                    if (state.user == null) {
                        LaunchedEffect("vip-login-required") {
                            pendingPrivateRoute = "vip"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("vip-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("usar recursos VIP e de afiliados")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                        }
                    } else {
                        VipScreen(
                            viewModel = viewModel,
                            padding = padding,
                            onAssistant = { navController.navigate("vip-assistant") },
                        )
                    }
                }
                composable("vip-assistant") {
                    when {
                        state.user == null -> {
                            LaunchedEffect("vip-assistant-login-required") {
                                pendingPrivateRoute = "vip-assistant"
                                navController.navigate("login") { launchSingleTop = true }
                            }
                        }
                        !adultFeaturesAllowedForCurrentBuild -> {
                            LaunchedEffect("vip-assistant-age-required", state.ageAccessStatus) {
                                viewModel.requestAdultFeature("usar recursos VIP e de afiliados")
                                if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                            }
                        }
                        !hasVipFeatureAccess -> {
                            LaunchedEffect("vip-assistant-access") {
                                navController.navigate("vip") { launchSingleTop = true }
                            }
                        }
                        else -> {
                            VipAssistantScreen(
                                padding = padding,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
                composable("account") {
                    if (state.user == null) {
                        LaunchedEffect("profile-login-required") {
                            pendingPrivateRoute = "account"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else {
                        ProfileScreen(
                            onProfile = { id -> navController.navigate("profile/$id") },
                            viewModel = viewModel,
                            padding = padding,
                            onBack = { navController.navigate("home") { launchSingleTop = true } },
                            onUpload = {
                                viewModel.clearSelectedProduct()
                                pendingUploadSound = null
                                navController.navigate("upload")
                            },
                            onVideo = { userId, videoId ->
                                navController.navigate("creator-videos/$userId/$videoId")
                            },
                            onProduct = { productId ->
                                pendingUploadSound = null
                                viewModel.clearSelectedProduct()
                                viewModel.selectProduct(productId)
                                navController.navigate("upload")
                            },
                            onWallet = { navController.navigate("creator-wallet") },
                            onAnalytics = { navController.navigate("creator-analytics") },
                            onCommercialAccount = { navController.navigate("commercial-account") },
                            onSettings = { navController.navigate("settings") },
                            showBack = false,
                        )
                    }
                }
                composable("commercial-account") {
                    if (state.user == null) {
                        LaunchedEffect("commercial-account-login-required") {
                            pendingPrivateRoute = "commercial-account"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("commercial-account-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("usar a conta comercial")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                        }
                    } else {
                        CommercialAccountScreen(
                            viewModel = viewModel,
                            userId = state.user?.id.orEmpty(),
                            padding = padding,
                            pricing = state.home.presentation,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
                composable("creator-wallet") {
                    if (state.user == null) {
                        LaunchedEffect("wallet-login-required") {
                            pendingPrivateRoute = "creator-wallet"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("wallet-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("acessar a carteira")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                        }
                    } else {
                        CreatorWalletScreen(
                            viewModel = viewModel,
                            padding = padding,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }
                composable("creator-analytics") {
                    if (state.user == null) {
                        LaunchedEffect("analytics-login-required") {
                            pendingPrivateRoute = "creator-analytics"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!socialFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("analytics-age-required", state.ageAccessStatus) {
                            viewModel.requestAgeVerification("usar as ferramentas de criador")
                        }
                    } else {
                        CreatorAnalyticsScreen(
                            viewModel = viewModel,
                            padding = padding,
                            onBack = { navController.popBackStack() },
                            onVideo = { userId, videoId ->
                                navController.navigate("creator-videos/$userId/$videoId")
                            },
                        )
                    }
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
                            onCommunity = { navController.navigate("community") { launchSingleTop = true } },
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
                    if (state.user == null) {
                        LaunchedEffect("favorites-login-required") {
                            pendingPrivateRoute = "favorites"
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!socialFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("favorites-age-required", state.ageAccessStatus) {
                            viewModel.requestAgeVerification("acessar seus favoritos")
                        }
                    } else {
                        FavoritesScreen(
                            viewModel = viewModel,
                            padding = padding,
                            onBack = { navController.popBackStack() },
                            onProduct = { navController.navigate("product/$it") },
                            onVideo = { userId, videoId ->
                                navController.navigate("creator-videos/$userId/$videoId")
                            },
                        )
                    }
                }
                composable("points") {
                    if (state.user != null && !adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("points-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("acessar recursos financeiros")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                        }
                    } else {
                        PointsScreen(viewModel, padding, onBack = { navController.popBackStack() })
                    }
                }
                composable("community") {
                    when {
                        state.user == null -> {
                            CommunityAccessScreen(
                                padding = padding,
                                checking = state.isSessionRestoring,
                                message = if (state.isSessionRestoring) null else "Entre na sua conta para ver suas mensagens.",
                                onRetry = { navController.navigate("login") { launchSingleTop = true } },
                            )
                            LaunchedEffect(state.isSessionRestoring) {
                                if (state.isSessionRestoring) return@LaunchedEffect
                                pendingPrivateRoute = "community"
                                navController.navigate("login") { launchSingleTop = true }
                            }
                        }
                        !socialFeaturesAllowedForCurrentBuild -> {
                            val checking = state.isAgeChecking
                            CommunityAccessScreen(
                                padding = padding,
                                checking = checking,
                                message = when {
                                    checking -> null
                                    state.ageAccessCheckFailed -> "Não foi possível conectar. Tente novamente."
                                    else -> state.ageGateMessage ?: "Confirme o acesso da sua conta para usar as mensagens."
                                },
                                onRetry = {
                                    if (state.ageAccessCheckFailed || state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING) {
                                        viewModel.refreshAgeAssurance()
                                    } else viewModel.requestAgeVerification("usar a comunidade")
                                },
                            )
                            LaunchedEffect(state.user?.id, inboxRetry) {
                                if (state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING) viewModel.refreshAgeAssurance()
                            }
                        }
                        else -> CommunityScreen(
                            viewModel,
                            padding,
                            onBack = { navController.navigate("home") { launchSingleTop = true } },
                            onConversation = { navController.navigate("conversation/$it") },
                            refreshRequest = inboxRetry,
                            onActivityVideo = { route -> navController.navigate(route) { launchSingleTop = true } },
                        )
                    }
                }
                composable(
                    "conversation/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType }),
                ) { entry ->
                    when {
                        state.user == null -> {
                            LaunchedEffect("conversation-login-required") {
                                pendingPrivateRoute = "conversation/${entry.arguments?.getString("id").orEmpty()}"
                                navController.navigate("login") { launchSingleTop = true }
                            }
                        }
                        !socialFeaturesAllowedForCurrentBuild -> {
                            LaunchedEffect("conversation-age-required", state.ageAccessStatus) {
                                viewModel.requestAgeVerification("enviar mensagens")
                            }
                        }
                        else -> ConversationScreen(
                            viewModel = viewModel,
                            conversationId = entry.arguments?.getString("id").orEmpty(),
                            padding = padding,
                            onBack = { navController.popBackStack() },
                            onProfile = { userId -> navController.navigate("profile/$userId") },
                            onProduct = { productId -> navController.navigate("product/$productId") },
                            onOpenVideo = { videoId -> navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true } },
                        )
                    }
                }
                composable(
                    route = "lives?liveId={liveId}",
                    arguments = listOf(navArgument("liveId") { type = NavType.StringType; nullable = true; defaultValue = null }),
                ) { entry ->
                    val initialLiveId = entry.arguments?.getString("liveId")?.takeIf { it.isNotBlank() }
                    val liveRoute = initialLiveId?.let { "lives?liveId=${Uri.encode(it)}" } ?: "lives"
                    if (state.user == null) {
                        LaunchedEffect("lives-login-required") {
                            pendingPrivateRoute = liveRoute
                            navController.navigate("login") { launchSingleTop = true }
                        }
                    } else if (!adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("lives-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("usar transmissões ao vivo")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
                        }
                    } else {
                        LiveScreen(viewModel, padding, onBack = { navController.popBackStack() }, initialLiveId = initialLiveId)
                    }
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
                    LaunchedEffect("legacy-own-profile") {
                        navController.navigate("account") {
                            popUpTo("profile") { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                }
                composable(
                    "profile/{userId}",
                    arguments = listOf(navArgument("userId") { type = NavType.StringType }),
                ) { entry ->
                    ProfileScreen(
                            onProfile = { id -> navController.navigate("profile/$id") },
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                        onUpload = {},
                        onVideo = { userId, videoId ->
                            navController.navigate("creator-videos/$userId/$videoId")
                        },
                        onProduct = { navController.navigate("product/$it") },
                        onConversation = { id -> navController.navigate("conversation/$id") { launchSingleTop = true } },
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
                        onSearch = { navController.navigate("video-search") { launchSingleTop = true } },
                        onLive = { navController.navigate("lives") { launchSingleTop = true } },
                        onLiveRoom = { liveId -> navController.navigate("lives?liveId=${Uri.encode(liveId)}") { launchSingleTop = true } },
                        liveDiscoveryEnabled = state.user != null && adultFeaturesAllowedForCurrentBuild,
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
                        onOpenVideo = { videoId ->
                            navController.navigate("videos/${Uri.encode(videoId)}") { launchSingleTop = true }
                        },
                        onUseSound = { sound ->
                            pendingUploadSound = sound
                            viewModel.clearSelectedProduct()
                            navController.navigate("upload")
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
                    } else if (!adultFeaturesAllowedForCurrentBuild) {
                        LaunchedEffect("live-entry-age-required", state.ageAccessStatus) {
                            viewModel.requestAdultFeature("configurar transmissões ao vivo")
                            if (state.progressiveAgeEnabled && state.ageAccessStatus.socialFeaturesAllowed) navController.popBackStack()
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
                    } else {
                        val publishingUserId = requireNotNull(state.user).id
                        var publishingTier by remember(publishingUserId) { mutableStateOf<Int?>(null) }
                        var publishingCheckFailed by remember(publishingUserId) { mutableStateOf(false) }
                        var publishingRetry by remember(publishingUserId) { mutableStateOf(0) }
                        LaunchedEffect(publishingUserId, publishingRetry) {
                            publishingCheckFailed = false
                            publishingTier = viewModel.confirmedPublishingTier(publishingUserId)
                            publishingCheckFailed = publishingTier == null
                        }
                        if (state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING &&
                            !state.ageAccessCheckFailed && !socialFeaturesAllowedForCurrentBuild) {
                            // A passive login-time lookup is not a request for identity verification.
                            LaunchedEffect(publishingUserId) { viewModel.refreshAgeAssurance() }
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (!socialFeaturesAllowedForCurrentBuild) {
                            LaunchedEffect(publishingUserId, state.ageAccessStatus, state.ageCheckState) {
                                viewModel.requestAgeVerification("publicar conteúdo")
                            }
                        } else if (publishingTier == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (publishingCheckFailed) {
                                    TextButton(onClick = { publishingRetry++ }) { Text("Não foi possível confirmar seu acesso. Tentar novamente") }
                                } else CircularProgressIndicator()
                            }
                        } else if ((publishingTier ?: 0) < 2) {
                            LaunchedEffect(publishingUserId, publishingTier) {
                                navController.navigate("vip") {
                                    popUpTo("upload") { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        } else {
                        UploadScreen(
                            viewModel = viewModel,
                            padding = padding,
                            initialSound = pendingUploadSound,
                            onBack = {
                                pendingUploadSound = null
                                viewModel.clearSelectedProduct()
                                navController.popBackStack()
                            },
                            onPublished = {
                                pendingUploadSound = null
                                viewModel.clearSelectedProduct()
                                navController.navigate("videos") {
                                    popUpTo("upload") { inclusive = true }
                                    launchSingleTop = true
                                }
                            },
                            onTerms = { navController.navigate("terms") },
                        )
                        }
                    }
                }
                composable("login") {
                    AuthScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onTerms = { navController.navigate("terms") { launchSingleTop = true } },
                        onDone = {
                            val destination = pendingPrivateRoute ?: "videos"
                            pendingPrivateRoute = null
                            navController.navigate(destination) {
                                popUpTo("login") { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                    )
                }
                composable("reset-password") {
                    ResetPasswordScreen(viewModel, padding, onDone = { navController.navigate("account") })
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

        // A cold-start lookup must not cover the public feed with a verification screen.
        // Keep an already visible prompt during an explicit submission/retry; permission
        // checks above remain independent from whether this overlay is displayed.
        var ageGateWasVisible by rememberSaveable(state.user?.id) { mutableStateOf(false) }
        val ageGateRequired =
            state.user != null &&
                (mandatoryAgeGate || (!socialFeaturesAllowedForCurrentBuild &&
                    currentRoute !in setOf("login", "reset-password") &&
                    (!ageCheckDeferred || !state.ageGateMessage.isNullOrBlank())))
        val passiveInboxLookup = currentRoute == "community" &&
            state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING &&
            (state.ageAccessCheckFailed || state.ageGateMessage.isNullOrBlank())
        val passivePublishLookup = currentRoute == "upload" &&
            state.ageCheckState == com.afilishop.app.model.AgeCheckState.CHECKING &&
            !state.ageAccessCheckFailed && state.ageGateMessage.isNullOrBlank()
        val shouldShowCheckingAge = !passiveInboxLookup && !passivePublishLookup && shouldPresentAgeGate(
            state = state.ageCheckState,
            gateRequired = ageGateRequired,
            wasVisible = ageGateWasVisible,
        )
        SideEffect { ageGateWasVisible = shouldShowCheckingAge }

        BackHandler(enabled = shouldShowCheckingAge) { /* Gate cannot be bypassed with Back. */ }
        if (shouldShowCheckingAge) {
            CheckingAgeScreen(
                state = state.ageCheckState,
                message = state.ageGateMessage,
                isChecking = state.isAgeChecking,
                onSubmitBirthDate = { birthDate ->
                    viewModel.submitDeclaredBirthDate(birthDate) { saved ->
                        if (saved) ageCheckDeferred = false
                    }
                },
                onVerifyIdentity = {
                    viewModel.createDiditVerificationSession { sessionToken ->
                        runCatching {
                            DiditSdk.startVerification(
                                token = sessionToken,
                                configuration = Configuration(closeOnComplete = true),
                            ) { result ->
                                when (result) {
                                    is VerificationResult.Completed ->
                                        viewModel.onDiditVerificationCompleted()
                                    is VerificationResult.Cancelled ->
                                        viewModel.onDiditVerificationCancelled()
                                    is VerificationResult.Failed ->
                                        viewModel.reportAgeVerificationError(result.error.message)
                                }
                            }
                        }.onFailure { error ->
                            viewModel.reportAgeVerificationError(
                                error.message
                                    ?: "Não foi possível abrir a verificação de identidade.",
                            )
                        }
                    }
                },
                progressive = state.progressiveAgeEnabled,
                canContinueReadOnly = !mandatoryAgeGate,
                onLogout = viewModel::signOut,
                onAppeal = viewModel::submitAgeAppeal,
                onRetryAgeCheck = viewModel::refreshAgeAssurance,
                onContinueReadOnly = {
                    if (mandatoryAgeGate) return@CheckingAgeScreen
                    ageCheckDeferred = true
                    viewModel.clearAgeGateMessage()
                    navController.navigate("videos") {
                        launchSingleTop = true
                    }
                },
            )
        }
    }
    }
}
