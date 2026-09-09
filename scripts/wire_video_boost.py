from pathlib import Path


def replace_once(path: str, old: str, new: str) -> None:
    p = Path(path)
    text = p.read_text(encoding="utf-8")
    if new in text:
        return
    if old not in text:
        raise SystemExit(f"Expected marker not found in {path}: {old[:140]!r}")
    p.write_text(text.replace(old, new, 1), encoding="utf-8")


account = "android-native/source/app/src/main/java/com/afilishop/app/ui/screens/AccountScreen.kt"
replace_once(
    account,
    "import androidx.compose.material.icons.filled.BusinessCenter\n",
    "import androidx.compose.material.icons.filled.BusinessCenter\nimport androidx.compose.material.icons.filled.RocketLaunch\n",
)
replace_once(
    account,
    "    onCreatorAnalytics: () -> Unit,\n    onCompanyAnalytics: () -> Unit,\n    onNotifications: () -> Unit,",
    "    onCreatorAnalytics: () -> Unit,\n    onCompanyAnalytics: () -> Unit,\n    onBoost: () -> Unit,\n    onNotifications: () -> Unit,",
)
creator_button = '''                    Button(
                        onClick = onCreatorAnalytics,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.TrendingUp, null, modifier = Modifier.size(19.dp))
                        Text(
                            "Abrir Analytics do criador",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
'''
replace_once(
    account,
    creator_button,
    creator_button
    + '''
                    OutlinedButton(
                        onClick = onBoost,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.RocketLaunch, null, modifier = Modifier.size(19.dp))
                        Text(
                            "Impulsionar um vídeo",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
''',
)
company_button = '''                    Button(
                        onClick = onCompanyAnalytics,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.BusinessCenter, null)
                        Text(
                            "Abrir painel da empresa",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
'''
replace_once(
    account,
    company_button,
    company_button
    + '''
                    OutlinedButton(
                        onClick = onBoost,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(Icons.Default.RocketLaunch, null)
                        Text(
                            "Criar campanha patrocinada",
                            modifier = Modifier.padding(start = 8.dp),
                            fontWeight = FontWeight.Bold,
                        )
                    }
''',
)

app = "android-native/source/app/src/main/java/com/afilishop/app/ui/AfiliShopApp.kt"
replace_once(
    app,
    "import com.afilishop.app.ui.screens.UploadScreen\nimport com.afilishop.app.ui.screens.VideosScreen\n",
    "import com.afilishop.app.ui.screens.UploadScreen\nimport com.afilishop.app.ui.screens.VideoBoostScreen\nimport com.afilishop.app.ui.screens.VideosScreen\n",
)
replace_once(
    app,
    '''                    onCreatorAnalytics = { navController.navigate("creator-analytics") },
                    onCompanyAnalytics = { navController.navigate("company-analytics") },
                    onNotifications = { navController.navigate("notifications") },
''',
    '''                    onCreatorAnalytics = { navController.navigate("creator-analytics") },
                    onCompanyAnalytics = { navController.navigate("company-analytics") },
                    onBoost = { navController.navigate("video-boost") },
                    onNotifications = { navController.navigate("notifications") },
''',
)
company_route = '''            composable("company-analytics") {
                if (state.user == null) {
                    LaunchedEffect("company-analytics-login-required") {
                        pendingPrivateRoute = "company-analytics"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    CompanyAnalyticsScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
'''
replace_once(
    app,
    company_route,
    company_route
    + '''            composable("video-boost") {
                if (state.user == null) {
                    LaunchedEffect("video-boost-login-required") {
                        pendingPrivateRoute = "video-boost"
                        navController.navigate("login") { launchSingleTop = true }
                    }
                } else {
                    VideoBoostScreen(
                        viewModel = viewModel,
                        padding = padding,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
''',
)
replace_once(
    app,
    '''                    onProduct = { productId -> navController.navigate("product/$productId") },
                    onLogin = {
                        pendingPrivateRoute = "videos"
''',
    '''                    onProduct = { productId -> navController.navigate("product/$productId") },
                    onBoost = { navController.navigate("video-boost") },
                    onLogin = {
                        pendingPrivateRoute = "videos"
''',
)
replace_once(
    app,
    '''                    creatorUserId = creatorId,
                    startVideoId = selectedVideoId,
                    onBack = { navController.popBackStack() },
                    onLogin = {
''',
    '''                    creatorUserId = creatorId,
                    startVideoId = selectedVideoId,
                    onBack = { navController.popBackStack() },
                    onBoost = { navController.navigate("video-boost") },
                    onLogin = {
''',
)

videos = "android-native/source/app/src/main/java/com/afilishop/app/ui/screens/VideosScreen.kt"
replace_once(
    videos,
    "import androidx.compose.material.icons.filled.Person\n",
    "import androidx.compose.material.icons.filled.Person\nimport androidx.compose.material.icons.filled.RocketLaunch\n",
)
replace_once(
    videos,
    "import com.afilishop.app.data.VideoFeedRepository\nimport com.afilishop.app.data.VideoRecommendationEngine\n",
    "import com.afilishop.app.data.VideoBoostRepository\nimport com.afilishop.app.data.VideoFeedRepository\nimport com.afilishop.app.data.VideoRecommendationEngine\n",
)
replace_once(
    videos,
    "import androidx.compose.runtime.remember\nimport androidx.compose.runtime.setValue\n",
    "import androidx.compose.runtime.remember\nimport androidx.compose.runtime.rememberCoroutineScope\nimport androidx.compose.runtime.setValue\n",
)
replace_once(
    videos,
    "import kotlinx.coroutines.delay\n",
    "import kotlinx.coroutines.delay\nimport kotlinx.coroutines.launch\n",
)
replace_once(
    videos,
    '''    onBack: (() -> Unit)? = null,
    onLogin: () -> Unit = {},
) {
''',
    '''    onBack: (() -> Unit)? = null,
    onBoost: (String) -> Unit = {},
    onLogin: () -> Unit = {},
) {
''',
)
replace_once(
    videos,
    '''    val feedRepository = remember { VideoFeedRepository() }
    val recommendationEngine = remember(state.user?.id) {
''',
    '''    val feedRepository = remember { VideoFeedRepository() }
    val boostRepository = remember { VideoBoostRepository(context) }
    val boostScope = rememberCoroutineScope()
    val boostSessionKey = remember(state.user?.id) { "${System.currentTimeMillis()}-${System.nanoTime()}" }
    val recommendationEngine = remember(state.user?.id) {
''',
)
replace_once(
    videos,
    "    DisposableEffect(feedRepository) { onDispose { feedRepository.close() } }\n",
    '''    DisposableEffect(feedRepository, boostRepository) {
        onDispose {
            feedRepository.close()
            boostRepository.close()
        }
    }
''',
)
replace_once(
    videos,
    '''                onProfile = { video.userId?.let(onProfile) },
                onProduct = onProduct,
''',
    '''                onProfile = {
                    video.boostCampaignId?.let { campaignId ->
                        boostScope.launch {
                            boostRepository.recordEvent(campaignId, "profile_visit", "$boostSessionKey:${video.id}:profile")
                        }
                    }
                    video.userId?.let(onProfile)
                },
                onProduct = { productId ->
                    video.boostCampaignId?.let { campaignId ->
                        boostScope.launch {
                            boostRepository.recordEvent(campaignId, "product_click", "$boostSessionKey:${video.id}:product:$productId")
                        }
                    }
                    onProduct(productId)
                },
''',
)
replace_once(
    videos,
    '''                onDelete = {
                    viewModel.deleteOwnVideo(video.id)
                    videos = videos.filterNot { it.id == video.id }
                },
                onQualifiedView = {
''',
    '''                onDelete = {
                    viewModel.deleteOwnVideo(video.id)
                    videos = videos.filterNot { it.id == video.id }
                },
                onBoost = { onBoost(video.id) },
                onQualifiedView = {
''',
)
replace_once(
    videos,
    '''                        viewModel.recordVideoView(video.id, video)
                        if (creatorUserId == null) {
''',
    '''                        viewModel.recordVideoView(video.id, video)
                        video.boostCampaignId?.let { campaignId ->
                            boostScope.launch {
                                boostRepository.recordEvent(campaignId, "impression", "$boostSessionKey:${video.id}:impression")
                                boostRepository.recordEvent(campaignId, "qualified_view", "$boostSessionKey:${video.id}:qualified")
                            }
                        }
                        if (creatorUserId == null) {
''',
)
replace_once(
    videos,
    '''    onBlock: () -> Unit,
    onDelete: () -> Unit,
    onQualifiedView: () -> Unit,
''',
    '''    onBlock: () -> Unit,
    onDelete: () -> Unit,
    onBoost: () -> Unit,
    onQualifiedView: () -> Unit,
''',
)
replace_once(
    videos,
    '''                    if (isOwner) {
                        DropdownMenuItem(
                            text = { Text("Excluir vídeo") },
''',
    '''                    if (isOwner) {
                        DropdownMenuItem(
                            text = { Text("Impulsionar vídeo") },
                            leadingIcon = { Icon(Icons.Default.RocketLaunch, null) },
                            onClick = {
                                menuExpanded = false
                                onBoost()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Excluir vídeo") },
''',
)
replace_once(
    videos,
    '''                        VerificationBadge(
                            verificationType = video.profile?.verificationType,
                            modifier = Modifier.padding(start = 5.dp),
                            size = 16.dp,
                        )
                    }
''',
    '''                        VerificationBadge(
                            verificationType = video.profile?.verificationType,
                            modifier = Modifier.padding(start = 5.dp),
                            size = 16.dp,
                        )
                        video.promotionLabel?.let { label ->
                            Text(
                                " • $label",
                                color = Color.White.copy(alpha = 0.86f),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
''',
)

print("video boost wiring applied")
