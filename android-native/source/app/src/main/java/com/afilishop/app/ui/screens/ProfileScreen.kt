package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.ui.unit.sp
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import coil3.asDrawable
import coil3.request.ImageRequest
import coil3.request.allowHardware
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.graphics.Brush
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.ButtonDefaults
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliOutlinedButton as OutlinedButton
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.afilishop.app.data.CommunityRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.BuildConfig
import com.afilishop.app.model.Product
import com.afilishop.app.model.formatVideoViews
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import com.afilishop.app.ui.components.ProfileCoverVideo
import com.afilishop.app.data.isProfileCoverVideo
import com.afilishop.app.util.sharePlainText
import com.afilishop.app.ui.theme.profileTypography
import java.text.Normalizer
import java.text.NumberFormat
import java.util.Locale

private val ProfileOrange = Color(0xFFFF6A00)
private val ProfileGold = Color(0xFFFFB000)
private val ProfileDarkColors = com.afilishop.app.ui.theme.AfiliRouteDarkColors
private enum class ProfileTab { VIDEOS, REPOSTS, PRODUCTS }

/** A tiny sample of the displayed media, enlarged with filtering for blur on every Android version. */
private fun sampleCoverReflection(drawable: Drawable): Bitmap {
    val sample = Bitmap.createBitmap(16, 6, Bitmap.Config.ARGB_8888)
    val previous = Rect(drawable.bounds)
    try {
        drawable.setBounds(0, 0, sample.width, sample.height)
        drawable.draw(Canvas(sample))
        return Bitmap.createScaledBitmap(sample, 128, 48, true)
    } finally {
        drawable.bounds = previous
        sample.recycle()
    }
}

private fun sampleGlassTint(frame: Bitmap, start: Int, end: Int): Color {
    val scores = FloatArray(512)
    val swatches = IntArray(512)
    for (y in 0 until frame.height step 4) {
        for (x in start until end step 4) {
            val pixel = frame.getPixel(x, y)
            if (android.graphics.Color.alpha(pixel) < 128) continue
            val r = android.graphics.Color.red(pixel)
            val g = android.graphics.Color.green(pixel)
            val b = android.graphics.Color.blue(pixel)
            val bright = maxOf(r, g, b)
            val chroma = bright - minOf(r, g, b)
            val bin = (r / 32) * 64 + (g / 32) * 8 + b / 32
            scores[bin] += (0.12f + bright / 255f) * (1f + chroma / 32f)
            swatches[bin] = pixel
        }
    }
    val best = scores.indices.maxByOrNull { scores[it] } ?: 0
    return if (scores[best] > 0f) Color(swatches[best]) else Color.Black
}

@Composable
private fun ProfileCoverAmbientReflection(frame: Bitmap?, modifier: Modifier = Modifier) {
    if (frame == null) return
    val palette = remember(frame) {
        val middle = frame.width / 2
        sampleGlassTint(frame, 0, middle) to sampleGlassTint(frame, middle, frame.width)
    }
    val left by androidx.compose.animation.animateColorAsState(palette.first, androidx.compose.animation.core.tween(480))
    val right by androidx.compose.animation.animateColorAsState(palette.second, androidx.compose.animation.core.tween(480))
    Box(modifier.clipToBounds()) {
        Image(
            bitmap = frame.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleY = -1f }.alpha(0.20f),
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            listOf(left.copy(alpha = 0.33f), right.copy(alpha = 0.30f)),
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent,
            0.55f to Color.Black.copy(alpha = 0.42f),
            1f to Color.Black,
        )))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onUpload: () -> Unit,
    onVideo: (userId: String, videoId: String) -> Unit,
    onProduct: (String) -> Unit,
    onProfile: (String) -> Unit = {},
    onConversation: (String) -> Unit = {},
    onWallet: (() -> Unit)? = null,
    onAnalytics: (() -> Unit)? = null,
    onCommercialAccount: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    publicUserId: String? = null,
    startEditing: Boolean = false,
    showBack: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val stackMetrics = screenWidthDp < 340 || configuration.fontScale > 1.3f
    val compactPhone = screenWidthDp <= 360
    val wideScreen = screenWidthDp >= 600
    val avatarSize = when {
        compactPhone -> 86.dp
        wideScreen -> 108.dp
        else -> 96.dp
    }
    val profileHorizontalPadding = when {
        compactPhone -> 14.dp
        wideScreen -> 30.dp
        else -> 16.dp
    }
    val isOwn = publicUserId == null || publicUserId == state.user?.id
    val profileUserId = publicUserId ?: state.user?.id
    val profile = if (isOwn) {
        state.profile ?: state.socialProfile
    } else {
        state.socialProfile?.takeIf { it.id == profileUserId }
    }
    var showAvatarViewer by rememberSaveable(profileUserId) { mutableStateOf(false) }
    val viewableAvatar = profile?.takeIf { it.id == profileUserId }?.avatarUrl?.takeIf { it.isNotBlank() }
    var editing by rememberSaveable(profileUserId) { mutableStateOf(startEditing) }
    var displayName by remember(profileUserId, profile?.displayName) {
        mutableStateOf(profile?.displayName.orEmpty())
    }
    var bio by remember(profileUserId, profile?.bio) {
        mutableStateOf(profile?.bio.orEmpty())
    }
    var selectedTab by rememberSaveable(profileUserId) { mutableStateOf(ProfileTab.VIDEOS) }
    var reposts by remember(profileUserId, state.user?.id) { mutableStateOf<List<SocialVideo>>(emptyList()) }
    var repostsLoading by remember(profileUserId, state.user?.id) { mutableStateOf(true) }
    var repostsError by remember(profileUserId, state.user?.id) { mutableStateOf(false) }
    var repostsRetry by remember(profileUserId, state.user?.id) { mutableStateOf(0) }
    LaunchedEffect(profileUserId, state.user?.id, selectedTab, repostsRetry) {
        val id = profileUserId ?: return@LaunchedEffect
        if (selectedTab != ProfileTab.REPOSTS) return@LaunchedEffect
        repostsLoading = true
        repostsError = false
        try { reposts = viewModel.loadProfileReposts(id) }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { repostsError = true; reposts = emptyList() }
        finally { repostsLoading = false }
    }
    var menuExpanded by rememberSaveable(profileUserId) { mutableStateOf(false) }
    var socialList by rememberSaveable(profileUserId) { mutableStateOf<Boolean?>(null) }
    socialList?.let { followers ->
        profileUserId?.let { id ->
            SocialUsersSheet(viewModel, id, followers, state.user?.id, { socialList = null }, onProfile)
        }
    }
    var pendingCover by rememberSaveable(profileUserId) { mutableStateOf<String?>(null) }
    var confirmRemoveCover by rememberSaveable(profileUserId) { mutableStateOf(false) }
    val coverSnackbar = remember { SnackbarHostState() }
    val conversationRepository = remember(context) { CommunityRepository(context) }
    val conversationScope = rememberCoroutineScope()
    var startingConversation by remember(profileUserId) { mutableStateOf(false) }
    DisposableEffect(conversationRepository) { onDispose { conversationRepository.close() } }
    fun sendProfileMessage() {
        val target = publicUserId ?: return
        val viewer = state.user?.id ?: return
        if (isOwn || startingConversation) return
        startingConversation = true
        conversationScope.launch {
            try {
                conversationRepository.startConversation(target)
                    .onSuccess { id ->
                        val current = viewModel.uiState.value
                        if (current.user?.id == viewer && current.publicProfileId == target) onConversation(id)
                    }
                    .onFailure {
                        if (it is CancellationException) throw it
                        coverSnackbar.showSnackbar("Não foi possível iniciar a conversa agora. Tente novamente.")
                    }
            } finally {
                startingConversation = false
            }
        }
    }
    fun unfollowProfile() {
        val target = publicUserId ?: return
        if (state.user == null || isOwn) return
        conversationScope.launch {
            try {
                viewModel.setSocialFollowing(target, false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                coverSnackbar.showSnackbar("Não foi possível deixar de seguir.")
            }
        }
    }
    val displayedCoverUrl = profile?.takeIf { it.id == profileUserId }?.coverUrl
    var reflectionFrame by remember(displayedCoverUrl, profileUserId) { mutableStateOf<Bitmap?>(null) }
    val hasCoverHeader = isOwn || !profile?.coverUrl.isNullOrBlank()
    val coverHeight = when {
        !hasCoverHeader -> 64.dp
        wideScreen -> 200.dp
        compactPhone -> 156.dp
        else -> 176.dp
    }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        pendingCover = uri?.toString()
    }
    fun chooseCover() {
        coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }
    ProfileCoverNotice(state.profileCoverMessage, isOwn, coverSnackbar, viewModel::consumeProfileCoverMessage)
    val priceFormatter = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }

    LaunchedEffect(profileUserId) {
        profileUserId?.let(viewModel::loadSocialProfile)
    }
    LaunchedEffect(startEditing) {
        if (startEditing) editing = true
    }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.uploadProfileAvatar(
                uri,
                context.contentResolver.getType(uri) ?: "image/jpeg",
            )
        }
    }

    val shownName = profile?.displayName?.takeIf { it.isNotBlank() }
        ?: state.user?.email?.takeIf { isOwn }?.substringBefore('@')
        ?: "Criador AfiliShop"
    val handle = profile?.username?.takeIf { it.isNotBlank() } ?: usernameFrom(shownName)
    val profileVideos = remember(state.profileVideos, isOwn, profileUserId) {
        if (isOwn) state.profileVideos else {
            val videos = state.profileVideos.filter { it.userId == null || it.userId == profileUserId }
            val featured = videos.indexOfFirst { it.isFeatured }
            if (featured <= 0) videos else videos.toMutableList().apply { add(0, removeAt(featured)) }
        }
    }
    val profileProducts = state.profileProducts
    val totalLikes = profileVideos.sumOf { it.likesCount ?: 0 }
    val tier = if (isOwn) state.effectiveTier else 0
    val tierLabel = when {
        tier >= 3 -> "VIP"
        tier >= 2 -> "PRO"
        tier >= 1 -> "VERIFICADO"
        else -> null
    }

    fun shareProfile() {
        val url = "${BuildConfig.API_BASE_URL.trimEnd('/')}/perfil/${profileUserId.orEmpty()}"
        context.sharePlainText(
            text = "Confira @$handle na AfiliShop: $url",
            chooserTitle = "Compartilhar perfil",
            subject = "Perfil no AfiliShop",
        )
    }

    MaterialTheme(
        colorScheme = ProfileDarkColors,
        typography = remember(compactPhone, wideScreen) { profileTypography(compactPhone, wideScreen) },
    ) {
        if (showAvatarViewer && viewableAvatar != null) {
            ProfileAvatarViewer(viewableAvatar, shownName) { showAvatarViewer = false }
        }
        pendingCover?.let { selected ->
            AlertDialog(
                onDismissRequest = { pendingCover = null },
                title = { Text("Prévia da capa") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val selectedIsVideo = remember(selected) { context.contentResolver.getType(Uri.parse(selected))?.startsWith("video/") == true }
                        val previewModifier = Modifier.fillMaxWidth().aspectRatio(screenWidthDp.toFloat() / coverHeight.value).clip(RoundedCornerShape(12.dp))
                        if (selectedIsVideo) {
                            ProfileCoverVideo(selected, profileUserId, state.user?.id, false, true, { false }, previewModifier)
                        } else {
                            AsyncImage(model = Uri.parse(selected), contentDescription = "Prévia da nova capa", modifier = previewModifier, contentScale = ContentScale.Crop)
                        }
                        Text("Recorte central. JPG, PNG, WebP, GIF ou vídeo de até 8 segundos e 8 MB. Vídeos são comprimidos; o áudio fica disponível somente no perfil administrador autorizado.", style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingCover = null
                        viewModel.uploadProfileCover(Uri.parse(selected))
                    }, enabled = isOwn && !state.isProfileCoverSaving) { Text("Salvar capa") }
                },
                dismissButton = { TextButton(onClick = { pendingCover = null }) { Text("Cancelar") } },
            )
        }
        if (confirmRemoveCover && isOwn) {
            AlertDialog(
                onDismissRequest = { confirmRemoveCover = false },
                title = { Text("Remover capa?") },
                text = { Text("Seu perfil ficará sem a imagem de capa.") },
                confirmButton = { TextButton(onClick = {
                    confirmRemoveCover = false
                    viewModel.removeProfileCover()
                }, enabled = !state.isProfileCoverSaving) { Text("Remover") } },
                dismissButton = { TextButton(onClick = { confirmRemoveCover = false }) { Text("Cancelar") } },
            )
        }
        Scaffold(
            modifier = Modifier.padding(padding),
            containerColor = Color.Black,
            snackbarHost = { SnackbarHost(coverSnackbar) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { inner ->
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.fillMaxSize().background(Color.Black).padding(inner),
                contentPadding = PaddingValues(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth()) {
                        // Visual-only layer: preserves every existing profile position/size.
                        // It softly carries the current cover's ambience below the banner.
                        ProfileCoverAmbientReflection(
                            frame = reflectionFrame,
                            modifier = Modifier
                                .matchParentSize()
                                .padding(top = coverHeight * 0.55f),
                        )
                        ProfileCoverHeader(
                            coverUrl = profile?.takeIf { it.id == profileUserId }?.coverUrl,
                            ownerId = profileUserId,
                            viewerId = state.user?.id,
                            audioEnabled = profile?.takeIf { it.id == profileUserId }?.coverAudioEnabled == true,
                            active = pendingCover == null && socialList == null && !editing && !menuExpanded,
                            claimFirstAudio = { profileUserId?.let { viewModel.claimProfileCoverAudio(it) } ?: false },
                            isOwn = isOwn,
                            onReflectionFrame = { reflectionFrame = it },
                            modifier = Modifier.fillMaxWidth().height(coverHeight)
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            0f to Color.White, 0.55f to Color.White,
                                            0.76f to Color.White.copy(alpha = 0.72f),
                                            0.91f to Color.White.copy(alpha = 0.20f),
                                            1f to Color.Transparent,
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                },
                            actions = {
                                ProfileHeaderActions(
                                    showBack = showBack,
                                    isOwn = isOwn,
                                    onBack = onBack,
                                    menuExpanded = menuExpanded,
                                    onMenuExpanded = { menuExpanded = it },
                                    onShare = ::shareProfile,
                                    onEdit = { editing = true },
                                    onChooseCover = ::chooseCover,
                                    coverSaving = state.isProfileCoverSaving,
                                    onUnfollow = if (!isOwn && state.user != null && state.isFollowingPublicProfile && publicUserId != null) {
                                        { unfollowProfile() }
                                    } else null,
                                    onCommercialAccount = onCommercialAccount,
                                    onWallet = onWallet,
                                    onAnalytics = onAnalytics,
                                    onSettings = onSettings,
                                )
                            },
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = profileHorizontalPadding,
                                    end = profileHorizontalPadding,
                                    top = when { !hasCoverHeader -> coverHeight + 8.dp; isOwn -> coverHeight - 28.dp; else -> coverHeight - avatarSize * .64f },
                                    bottom = 8.dp,
                                ),
                            horizontalAlignment = if (isOwn) Alignment.Start else Alignment.CenterHorizontally,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isOwn) Arrangement.Start else Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    ProfileFrameAvatar(
                                        userId = profileUserId,
                                        avatarUrl = profile?.avatarUrl,
                                        displayName = profile?.displayName,
                                        modifier = Modifier.size(avatarSize).clip(CircleShape)
                                            .clickable(enabled = viewableAvatar != null, onClickLabel = "Ampliar foto de perfil") {
                                                showAvatarViewer = true
                                            },
                                    )

                                    if (isOwn) {
                                        IconButton(
                                            onClick = {
                                                avatarPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                                )
                                            },
                                            enabled = !state.isUploading,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier.size(26.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xE61B1B1B))
                                                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    Icons.Default.PhotoCamera,
                                                    "Trocar foto",
                                                    tint = Color.White.copy(alpha = if (state.isUploading) 0.35f else 0.85f),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isOwn && !stackMetrics) {
                                    ProfileMetrics(
                                        following = profile?.followingCount ?: 0,
                                        followers = profile?.followersCount ?: 0,
                                        likes = totalLikes,
                                        onFollowing = { socialList = false },
                                        onFollowers = { socialList = true },
                                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                                    )
                                }
                            }
                            if (isOwn && stackMetrics) {
                                ProfileMetrics(
                                    following = profile?.followingCount ?: 0,
                                    followers = profile?.followersCount ?: 0,
                                    likes = totalLikes,
                                    onFollowing = { socialList = false },
                                    onFollowers = { socialList = true },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                )
                            }

                            Spacer(Modifier.height(if (!isOwn) 4.dp else if (compactPhone) 11.dp else 13.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isOwn) Arrangement.Start else Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    shownName,
                                    modifier = Modifier.weight(1f, fill = false),
                                    style = if (isOwn) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleLarge.copy(fontSize = if (compactPhone) 18.sp else 20.sp, fontWeight = FontWeight.Bold),
                                    fontWeight = if (isOwn) FontWeight.SemiBold else FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )

                                if (profile?.isVerified == true) {
                                    Icon(
                                        Icons.Default.Verified,
                                        "Perfil verificado",
                                        tint = Color(0xFF1687FF),
                                        modifier = Modifier
                                            .padding(start = 5.dp)
                                            .size(if (compactPhone) 17.dp else 18.dp),
                                    )
                                }

                                if (isOwn && tierLabel != null) {
                                    Row(
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color(0xFF2A1A08))
                                            .border(
                                                1.dp,
                                                ProfileGold.copy(alpha = 0.42f),
                                                RoundedCornerShape(50),
                                            )
                                            .padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        if (tier >= 3) {
                                            Icon(
                                                Icons.Default.WorkspacePremium,
                                                "VIP",
                                                tint = ProfileGold,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                        Text(
                                            tierLabel,
                                            color = if (tier >= 3) ProfileGold else Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }

                            if (!isOwn) {
                                Text("@" + handle.trimStart('@'), color = Color.White.copy(alpha = .67f),
                                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ProfileMetrics(
                                    following = profile?.followingCount ?: 0,
                                    followers = profile?.followersCount ?: 0,
                                    likes = totalLikes,
                                    onFollowing = { socialList = false },
                                    onFollowers = { socialList = true },
                                    modifier = Modifier.fillMaxWidth(if (compactPhone) 1f else .91f),
                                )
                            }

                            if (!profile?.bio.isNullOrBlank() || isOwn) {
                                Text(
                                    profile?.bio?.takeIf { it.isNotBlank() }
                                        ?: "Adicione uma bio para contar quem você é.",
                                    textAlign = if (isOwn) TextAlign.Start else TextAlign.Center,
                                    color = if (profile?.bio.isNullOrBlank()) {
                                        Color(0xFF858585)
                                    } else {
                                        Color.White
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = if (isOwn) 9.dp else 2.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            if (isOwn) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 13.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    PremiumActionButton(
                                        label = if (editing) "Fechar edição" else "Editar perfil",
                                        onClick = { editing = !editing },
                                        modifier = Modifier.weight(1f),
                                        dark = true,
                                        icon = Icons.Default.Edit,
                                    )
                                    PremiumActionButton(
                                        label = "Compartilhar",
                                        onClick = ::shareProfile,
                                        modifier = Modifier.weight(1f),
                                        dark = true,
                                        icon = Icons.Default.Share,
                                    )

                                }
                            } else if (state.user != null && publicUserId != null) {
                                Spacer(Modifier.height(9.dp))
                                ProfileSocialActions(viewModel, profileUserId, false, onProfile) {
                                    if (!state.isFollowingPublicProfile) {
                                        VisitorAction("Seguir", Icons.Outlined.PersonAddAlt, Modifier.weight(1.08f),
                                            primary = true, compact = compactPhone || stackMetrics) {
                                            viewModel.toggleFollow(publicUserId)
                                        }
                                    }
                                    VisitorAction(if (startingConversation) "Abrindo…" else "Mensagem",
                                        Icons.Outlined.ChatBubbleOutline, Modifier.weight(1f),
                                        compact = compactPhone || stackMetrics, enabled = !startingConversation,
                                        onClick = ::sendProfileMessage)
                                }
                            }
                            if (isOwn) ProfileSocialActions(viewModel, profileUserId, true, onProfile)

                            if (isOwn && editing) {
                                PremiumProfileEditor(
                                    displayName = displayName,
                                    bio = bio,
                                    onDisplayNameChange = { displayName = it.take(50) },
                                    onBioChange = { bio = it.take(160) },
                                    hasCover = !profile?.coverUrl.isNullOrBlank(),
                                    coverSaving = state.isProfileCoverSaving,
                                    uploading = state.isUploading,
                                    accountMessage = state.accountMessage,
                                    onChooseCover = ::chooseCover,
                                    onRemoveCover = { confirmRemoveCover = true },
                                    onSave = {
                                        viewModel.updateProfile(displayName.trim(), bio.trim())
                                        editing = false
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 13.dp),
                                )
                            }

                            if (isOwn) Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                                    .height(1.dp)
                                    .background(Color(0xFF1F1F1F)),
                            )
                        }
                    }
                }

                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black),
                    ) {
                        ProfileTabButton(
                            selected = selectedTab == ProfileTab.VIDEOS,
                            label = "Vídeos",
                            visitor = !isOwn,
                            icon = Icons.Outlined.GridView,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = ProfileTab.VIDEOS },
                        )
                        ProfileTabButton(
                            selected = selectedTab == ProfileTab.REPOSTS,
                            label = "Republicados",
                            visitor = !isOwn,
                            icon = Icons.Default.Repeat,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = ProfileTab.REPOSTS },
                        )
                        ProfileTabButton(
                            selected = selectedTab == ProfileTab.PRODUCTS,
                            label = "Produtos",
                            visitor = !isOwn,
                            icon = Icons.Outlined.ShoppingBag,
                            modifier = Modifier.weight(1f),
                            onClick = { selectedTab = ProfileTab.PRODUCTS },
                        )
                    }
                }

                val selectedContentIsEmpty = when (selectedTab) {
                    ProfileTab.VIDEOS -> profileVideos.isEmpty()
                    ProfileTab.REPOSTS -> reposts.isEmpty()
                    ProfileTab.PRODUCTS -> profileProducts.isEmpty()
                }
                if (selectedTab == ProfileTab.REPOSTS) {
                    when {
                        repostsLoading -> items(3, span = { GridItemSpan(2) }) {
                            ProfileLoadingCard(Modifier.fillMaxWidth().aspectRatio(4f / 5f))
                        }
                        repostsError -> item(span = { GridItemSpan(maxLineSpan) }) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Não foi possível carregar as republicações.", color = Color.White)
                                TextButton(onClick = { repostsRetry++ }) { Text("Tentar novamente", color = ProfileOrange) }
                            }
                        }
                        reposts.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyProfileSection(
                                text = if (isOwn) "Você ainda não republicou vídeos." else "Nenhum vídeo republicado.",
                                actionLabel = null, onAction = {},
                            )
                        }
                        else -> items(reposts, key = { "repost-${it.id}" }, span = { GridItemSpan(2) }) { video ->
                            ProfileVideoCard(video, visitor = !isOwn) { video.userId?.let { onVideo(it, video.id) } }
                        }
                    }
                } else if (state.isProfileLoading && selectedContentIsEmpty) {
                    if (selectedTab == ProfileTab.VIDEOS) {
                        items(3) {
                            ProfileLoadingCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 5f),
                            )
                        }
                    } else {
                        items(2, span = { GridItemSpan(3) }) {
                            ProfileLoadingCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                        }
                    }
                } else if (selectedTab == ProfileTab.VIDEOS) {
                    if (profileVideos.isEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            EmptyProfileSection(
                                text = if (isOwn) "Seu perfil ainda não tem vídeos publicados."
                                else "Este perfil ainda não publicou vídeos.",
                                actionLabel = if (isOwn) "Publicar primeiro vídeo" else null,
                                onAction = onUpload,
                            )
                        }
                    } else {
                        val withMosaic = !isOwn && profileVideos.size >= 3
                        if (withMosaic) {
                            item(key = "visitor-mosaic-$profileUserId", span = { GridItemSpan(maxLineSpan) }) {
                                VisitorMosaic(profileVideos) { video ->
                                    profileUserId?.let { onVideo(it, video.id) }
                                }
                            }
                        }
                        items(
                            items = if (withMosaic) profileVideos.drop(3) else profileVideos,
                            key = { "video-${it.id}" },
                            span = { GridItemSpan(2) },
                        ) { video ->
                            ProfileVideoCard(video, visitor = !isOwn, pinned = !isOwn && !withMosaic && video.isFeatured) {
                                profileUserId?.let { onVideo(it, video.id) }
                            }
                        }

                    }
                } else if (profileProducts.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyProfileSection(
                            text = "Nenhum produto publicado neste perfil.",
                            actionLabel = null,
                            onAction = {},
                        )
                    }
                } else {
                    items(
                        items = profileProducts,
                        key = { "product-${it.id}" },
                        span = { GridItemSpan(3) },
                    ) { product ->
                        ProfileProductCard(product, priceFormatter) {
                            onProduct(product.id)
                        }
                    }
                }
            }
        }
    }
}

/** Dedicated protected image viewer; the camera shortcut remains independent. */
@Composable
private fun ProfileAvatarViewer(
    avatarUrl: String,
    displayName: String,
    onDismiss: () -> Unit,
) {
    var zoom by remember(avatarUrl) { mutableStateOf(1f) }
    var offset by remember(avatarUrl) { mutableStateOf(Offset.Zero) }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val entranceScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.82f,
        animationSpec = tween(210),
        label = "profile-photo-expand",
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .96f))) {
            Box(Modifier.fillMaxSize().clickable(onClickLabel = "Fechar foto", onClick = onDismiss))
            BoxWithConstraints(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 64.dp),
                contentAlignment = Alignment.Center,
            ) {
                val side = minOf(maxWidth, maxHeight, 560.dp)
                val sidePx = with(LocalDensity.current) { side.toPx() }
                Box(
                    Modifier.size(side).graphicsLayer {
                        scaleX = entranceScale
                        scaleY = entranceScale
                    }.clipToBounds()
                        .pointerInput(avatarUrl, sidePx) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                val next = (zoom * gestureZoom).coerceIn(1f, 4f)
                                val limit = sidePx * (next - 1f) / 2f
                                offset = if (next == 1f) Offset.Zero else Offset(
                                    (offset.x + pan.x).coerceIn(-limit, limit),
                                    (offset.y + pan.y).coerceIn(-limit, limit),
                                )
                                zoom = next
                            }
                        }
                        .pointerInput(avatarUrl) {
                            detectTapGestures(onDoubleTap = {
                                zoom = if (zoom > 1f) 1f else 2f
                                offset = Offset.Zero
                            })
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = "Foto ampliada de $displayName",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offset.x
                            translationY = offset.y
                        },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "Fechar foto", tint = Color.White)
                }
                Text(displayName, color = Color.White, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun ProfileCoverHeader(
    coverUrl: String?,
    ownerId: String?,
    viewerId: String?,
    audioEnabled: Boolean,
    active: Boolean,
    claimFirstAudio: suspend () -> Boolean,
    isOwn: Boolean,
    modifier: Modifier,
    actions: @Composable () -> Unit,
    onReflectionFrame: ((Bitmap?) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val hostView = LocalView.current
    val reflect by rememberUpdatedState(onReflectionFrame)
    var reflectionDrawable by remember(coverUrl) { mutableStateOf<Drawable?>(null) }
    var imageFailed by remember(coverUrl) { mutableStateOf(false) }
    var inViewport by remember(coverUrl) { mutableStateOf(false) }
    LaunchedEffect(coverUrl, reflectionDrawable, active, inViewport, lifecycle) {
        if (reflect == null || !active || !inViewport) return@LaunchedEffect
        val drawable = reflectionDrawable ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                runCatching { sampleCoverReflection(drawable) }.onSuccess { reflect?.invoke(it) }
                if (drawable !is android.graphics.drawable.Animatable) break
                delay(500)
            }
        }
    }
    Box(modifier.clipToBounds().onGloballyPositioned {
        val bounds = it.boundsInWindow()
        inViewport = bounds.width > 1f && bounds.height > 1f && bounds.bottom > 0f && bounds.top < hostView.height
    }.background(Brush.verticalGradient(listOf(Color(0xFF432109), Color.Black)))) {
        if (!coverUrl.isNullOrBlank()) {
            if (isProfileCoverVideo(coverUrl)) {
                ProfileCoverVideo(coverUrl, ownerId, viewerId, audioEnabled, active && inViewport, claimFirstAudio,
                    Modifier.fillMaxSize(), onError = { imageFailed = it; if (it) reflect?.invoke(null) },
                    onReflectionFrame = onReflectionFrame)
            } else AsyncImage(
                model = remember(context, coverUrl) {
                    ImageRequest.Builder(context).data(coverUrl).allowHardware(false).build()
                },
                contentDescription = "Capa do perfil",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true; reflectionDrawable = null; reflect?.invoke(null) },
                onSuccess = {
                    imageFailed = false
                    reflectionDrawable = it.result.image.asDrawable(context.resources)
                },
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.12f), Color.Transparent, Color.Black.copy(alpha = 0.50f)),
        )))
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) { actions() }
        if (isOwn) {
            if (coverUrl.isNullOrBlank() || imageFailed) {
                Text(
                    if (imageFailed) "Não foi possível carregar a capa." else "Seu perfil, do seu jeito",
                    modifier = Modifier.align(Alignment.CenterStart).padding(16.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
            }

        }
    }
}

@Composable
private fun ProfileHeaderActions(
    showBack: Boolean,
    isOwn: Boolean,
    onBack: () -> Unit,
    menuExpanded: Boolean,
    onMenuExpanded: (Boolean) -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onChooseCover: () -> Unit,
    coverSaving: Boolean,
    onUnfollow: (() -> Unit)?,
    onCommercialAccount: (() -> Unit)?,
    onWallet: (() -> Unit)?,
    onAnalytics: (() -> Unit)?,
    onSettings: (() -> Unit)?,
) {
    fun closeAnd(action: () -> Unit) {
        onMenuExpanded(false)
        action()
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            ProfileCoverAction(Icons.Default.ArrowBack, "Voltar", onBack)
        }
        Spacer(Modifier.weight(1f))
        if (!isOwn) ProfileCoverAction(Icons.Outlined.Share, "Compartilhar perfil", onShare)
        Box {
            if (isOwn) ProfileMenuTrigger { onMenuExpanded(true) }
            else ProfileCoverAction(Icons.Default.MoreVert, "Opções do perfil") { onMenuExpanded(true) }
            if (menuExpanded) PremiumDialog(dark = true, onDismiss = { onMenuExpanded(false) }) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isOwn) "Meu perfil" else "Perfil",
                        modifier = Modifier.weight(1f),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(
                        onClick = { onMenuExpanded(false) },
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Fechar menu",
                            tint = Color(0xFFAEB2BA),
                            modifier = Modifier.size(29.dp),
                        )
                    }
                }

                ProfileMenuSectionHeader("PERFIL")

                if (isOwn) ProfileMenuItem(
                    icon = Icons.Default.Edit,
                    title = "Editar perfil",
                    highlighted = true,
                    onClick = { closeAnd(onEdit) },
                )
                ProfileMenuItem(
                    icon = Icons.Default.Share,
                    title = "Compartilhar perfil",
                    onClick = { closeAnd(onShare) },
                )
                if (isOwn) ProfileMenuItem(
                    icon = Icons.Default.Image,
                    title = "Alterar capa",
                    subtitle = "Imagem, GIF ou vídeo",
                    enabled = !coverSaving,
                    onClick = { closeAnd(onChooseCover) },
                )

                if (isOwn) {
                    ProfileMenuSectionHeader("NEGÓCIO", topPadding = 2.dp)

                    onCommercialAccount?.let { action ->
                        ProfileMenuItem(
                            icon = Icons.Default.Storefront,
                            title = "Conta comercial",
                            onClick = { closeAnd(action) },
                        )
                    }
                    onWallet?.let { action ->
                        ProfileMenuItem(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = "Carteira",
                            onClick = { closeAnd(action) },
                        )
                    }
                    onAnalytics?.let { action ->
                        ProfileMenuItem(
                            icon = Icons.Default.Analytics,
                            title = "Estatísticas",
                            onClick = { closeAnd(action) },
                        )
                    }

                    if (onSettings != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .height(1.dp)
                                .background(Color(0xFF34363E)),
                        )
                        ProfileMenuItem(
                            icon = Icons.Default.Settings,
                            title = "Configurações",
                            onClick = { closeAnd(onSettings) },
                        )
                    }
                } else {
                    onUnfollow?.let { action ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp)
                                .height(1.dp)
                                .background(Color(0xFF34363E)),
                        )
                        ProfileMenuItem(
                            icon = Icons.Default.AccountCircle,
                            title = "Deixar de seguir",
                            onClick = { closeAnd(action) },
                        )
                    }
                }


            }
        }
    }
}

@Composable
private fun ProfileMenuTrigger(onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFF191B20))
                .border(1.dp, Color(0xFF34363E), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Menu,
                contentDescription = "Menu do perfil",
                tint = ProfileOrange,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun ProfileMenuSectionHeader(
    title: String,
    topPadding: androidx.compose.ui.unit.Dp = 4.dp,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = topPadding, bottom = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = Color(0xFF9EA2AC),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f)
                .height(1.dp)
                .background(Color(0xFF34363E)),
        )
    }
}

@Composable
private fun ProfileMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    highlighted: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val rowShape = RoundedCornerShape(16.dp)
    val iconShape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF252931), Color(0xFF17191E))))
            .border(1.dp, Color(0xFF343842), rowShape)
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(iconShape)
                .background(Brush.verticalGradient(
                    if (highlighted) listOf(Color(0xFF49301D), Color(0xFF28201B))
                    else listOf(Color(0xFF373C45), Color(0xFF25282E))
                ))
                .border(1.dp, if (highlighted) ProfileOrange else Color(0xFF464B55), iconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (highlighted) ProfileOrange else Color(0xFFD0D3DA),
                modifier = Modifier.size(23.dp),
            )
        }

        Column(
            modifier = Modifier
                .padding(start = 12.dp, end = 6.dp)
                .weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                title,
                color = if (enabled) Color.White else Color(0xFF777B83),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    color = Color(0xFF9EA2AC),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (showChevron) {
            Icon(
                Icons.Default.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFAAAEB7),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun ProfileCoverAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    // A 48 dp touch target around the smaller visible circle.
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = .39f))
                .border(1.dp, Color.White.copy(alpha = .19f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun ProfileTabButton(
    selected: Boolean,
    visitor: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(top = 9.dp, bottom = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (visitor) {
            Icon(icon, null, Modifier.size(22.dp), tint = if (selected) ProfileOrange else Color(0xFFC7C5C9))
            Text(label, modifier = Modifier.padding(top = 4.dp), fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) Color.White else Color(0xFFC7C5C9),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                null,
                modifier = Modifier.size(18.dp),
                tint = if (selected) ProfileOrange else Color(0xFF8D8D8D),
            )
            Text(
                label,
                modifier = Modifier.padding(start = 7.dp),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else Color(0xFF8D8D8D),
            )
        }
        Box(
            Modifier
                .padding(top = 8.dp)
                .height(2.dp)
                .fillMaxWidth(0.82f)
                .clip(CircleShape)
                .background(if (selected) ProfileOrange else Color.Transparent),
        )
    }
}

@Composable
private fun VisitorAction(
    label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier,
    primary: Boolean = false, compact: Boolean, enabled: Boolean = true, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(11.dp)
    val surface = if (primary) Brush.horizontalGradient(listOf(Color(0xFFFF6400), Color(0xFFFF5100)))
        else Brush.horizontalGradient(listOf(Color(0x442E252C), Color(0x55393236)))
    Row(modifier.heightIn(min = 48.dp).clip(shape).background(surface)
        .border(1.dp, Color.White.copy(alpha = if (primary) .10f else .31f), shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(if (compact) 18.dp else 21.dp), tint = Color.White)
        Spacer(Modifier.width(if (compact) 4.dp else 7.dp))
        Text(label, Modifier.weight(1f, fill = false), color = Color.White,
            fontSize = if (compact) 12.sp else 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun VisitorMosaic(videos: List<SocialVideo>, onOpen: (SocialVideo) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).aspectRatio(1.61f),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ProfileVideoCard(videos[0], modifier = Modifier.weight(1.72f).fillMaxHeight(),
            pinned = videos[0].isFeatured, visitor = true) { onOpen(videos[0]) }
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (index in 1..2) {
                val video = videos[index]
                ProfileVideoCard(video, modifier = Modifier.weight(1f).fillMaxWidth(), visitor = true) { onOpen(video) }
            }
        }
    }
}

@Composable
private fun ProfileVideoCard(
    video: SocialVideo,
    modifier: Modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f),
    pinned: Boolean = false,
    visitor: Boolean = false,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(if (visitor) 9.dp else 2.dp),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = video.thumbnailUrl ?: video.coverUrl ?: video.videoUrl,
                contentDescription = video.caption ?: "Vídeo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            if (pinned) Row(
                Modifier.align(Alignment.TopStart).padding(7.dp).background(Color.Black.copy(alpha = .68f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.PushPin, null, Modifier.size(13.dp), tint = Color.White)
                Text(" Fixado", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            if (visitor && (!video.productId.isNullOrBlank() || !video.productExternalUrl.isNullOrBlank() || video.product != null)) {
                Icon(Icons.Outlined.ShoppingBag, "Produto vinculado",
                    Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(Color.Black.copy(alpha = .56f), RoundedCornerShape(8.dp)).padding(5.dp).size(15.dp),
                    tint = Color.White)
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .68f))))
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(15.dp))
                Text(
                    formatVideoViews(video.viewsCount),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun ProfileProductCard(product: Product, priceFormatter: NumberFormat, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                AsyncImage(
                    model = product.imageUrl ?: product.images.firstOrNull(),
                    contentDescription = product.title,
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            Text(
                product.title,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 9.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            product.price?.let {
                Text(
                    priceFormatter.format(it),
                    color = ProfileOrange,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
        }
    }
}

@Composable
private fun ProfileLoadingCard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(2.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF151515)),
    )
}

@Composable
private fun EmptyProfileSection(text: String, actionLabel: String?, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            Button(
                onClick = onAction,
                modifier = Modifier.padding(top = 12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ProfileOrange),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun ProfileMetrics(
    following: Int,
    followers: Int,
    likes: Int,
    onFollowing: () -> Unit,
    onFollowers: () -> Unit,
    modifier: Modifier,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ProfileMetric("Seguindo", formatMetric(following), Modifier.weight(1f), onFollowing)
        Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = .20f)))
        ProfileMetric("Seguidores", formatMetric(followers), Modifier.weight(1f), onFollowers)
        Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = .20f)))
        ProfileMetric("Curtidas", formatMetric(likes), Modifier.weight(1f))
    }
}

@Composable
private fun ProfileMetric(label: String, value: String, modifier: Modifier, onClick: (() -> Unit)? = null) {
    Column(
        modifier = (if (onClick != null) modifier.clickable(onClick = onClick) else modifier)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun usernameFrom(value: String): String {
    val normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9._]"), "")
        .take(24)
    return normalized.ifBlank { "afilishop" }
}

private fun formatMetric(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale.US, "%.1fM", value / 1_000_000.0).replace(".0", "")
    value >= 1_000 -> String.format(Locale.US, "%.1fk", value / 1_000.0).replace(".0", "")
    else -> value.toString()
}

/** A snackbar result is consumed even when its screen leaves composition. */
@Composable
internal fun ProfileCoverNotice(
    message: String?,
    isOwn: Boolean,
    snackbar: SnackbarHostState,
    onConsumed: (String) -> Unit,
) {
    LaunchedEffect(message, isOwn) {
        if (isOwn && message != null) {
            try {
                snackbar.showSnackbar(message)
            } finally {
                onConsumed(message)
            }
        }
    }
}
