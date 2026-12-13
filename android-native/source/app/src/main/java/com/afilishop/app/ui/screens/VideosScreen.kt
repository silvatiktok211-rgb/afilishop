package com.afilishop.app.ui.screens

import com.afilishop.app.model.socialInteractionAllowed

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import com.afilishop.app.MainActivity
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.LayoutInflater
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.key
import com.afilishop.app.data.VideoTopicSearchResult
import com.afilishop.app.data.SearchChoice
import com.afilishop.app.data.normalizedSearchText
import com.afilishop.app.data.pruneSearchChoices
import com.afilishop.app.data.decodeSearchChoices
import com.afilishop.app.data.encodeSearchChoices
import com.afilishop.app.data.adaptiveSearchSuggestions
import com.afilishop.app.data.adaptiveSearchOrder
import com.afilishop.app.data.mergeTopicSearch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import coil3.compose.AsyncImage
import com.afilishop.app.ui.components.FeedLiveHeader
import com.afilishop.app.ui.components.FeedLiveCard
import com.afilishop.app.ui.components.ProfileFrameAvatar
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.data.VideoFeedRepository
import com.afilishop.app.data.VideoPromotionRepository
import com.afilishop.app.data.VideoRecommendationEngine
import com.afilishop.app.data.FeedLoadTrigger
import com.afilishop.app.data.FeedLiveQueue
import com.afilishop.app.data.FeedPage
import com.afilishop.app.data.feedPages
import com.afilishop.app.data.feedVideoIndex
import com.afilishop.app.data.protectedFeedVideoCount
import com.afilishop.app.data.reconcileFeedLives
import com.afilishop.app.model.formatVideoViews
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.model.VideoComment
import com.afilishop.app.ui.QualifiedVideoPlayback
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.MediaZoom
import com.afilishop.app.model.PhotoAlbum
import com.afilishop.app.ui.components.PhotoAlbumCarousel
import com.afilishop.app.ui.components.feedMediaGestures
import com.afilishop.app.ui.components.AfiliVideoPlayerView
import com.afilishop.app.util.openHttpUrl
import com.afilishop.app.model.forAudioReuse
import com.afilishop.app.util.sharePlainText
import java.text.NumberFormat
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.json.Json
import kotlin.random.Random

private val FeedLiveQueueSaver = Saver<FeedLiveQueue, String>(
    save = { Json.encodeToString(FeedLiveQueue.serializer(), it) },
    restore = { runCatching { Json.decodeFromString(FeedLiveQueue.serializer(), it) }.getOrDefault(FeedLiveQueue()) },
)

@Composable
fun VideosScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProfile: (String) -> Unit,
    onProduct: (String) -> Unit,
    onLive: () -> Unit,
    onSearch: () -> Unit,
    onLiveRoom: (String) -> Unit,
    liveDiscoveryEnabled: Boolean = false,
    startVideoId: String? = null,
    activityComment: String? = null,
    creatorUserId: String? = null,
    onBack: (() -> Unit)? = null,
    onLogin: () -> Unit = {},
    onUseSound: (SocialVideo) -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
) {
    VideoFeedContent(
        viewModel = viewModel, padding = padding, onProfile = onProfile,
        onProduct = onProduct, onLive = onLive, onSearch = onSearch,
        onLiveRoom = onLiveRoom, liveDiscoveryEnabled = liveDiscoveryEnabled,
        startVideoId = startVideoId, activityComment = activityComment,
        creatorUserId = creatorUserId, onBack = onBack, onLogin = onLogin,
        onUseSound = onUseSound, onOpenVideo = onOpenVideo,
    )
}

/** Dedicated search destination. Searching never replaces or appends the ordinary feed. */
@Composable
fun VideoSearchScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProfile: (String) -> Unit,
    onProduct: (String) -> Unit,
    onLogin: () -> Unit,
    onUseSound: (SocialVideo) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    val context = LocalContext.current
    val searchState = viewModel.uiState.collectAsStateWithLifecycle()
    val accountId = remember(searchState) {
        androidx.compose.runtime.derivedStateOf { searchState.value.user?.id }
    }.value
    val preferences = remember(context.applicationContext) {
        context.applicationContext.getSharedPreferences("video_topic_search_history", Context.MODE_PRIVATE)
    }
    val historyKey = accountId?.let { "recent_$it" }
    val choiceKey = accountId?.let { "adaptive_$it" }
    var choices by remember(choiceKey) {
        mutableStateOf(pruneSearchChoices(decodeSearchChoices(choiceKey?.let { preferences.getString(it, null) }),
            System.currentTimeMillis()))
    }
    fun saveChoices(items: List<SearchChoice>) {
        choices = pruneSearchChoices(items, System.currentTimeMillis())
        choiceKey?.let { preferences.edit().putString(it, encodeSearchChoices(choices)).apply() }
    }
    fun rememberChoice(query: String, videoId: String? = null, creatorId: String? = null) {
        val q = normalizedSearchText(query.take(120))
        if (choiceKey == null || q.length < 2) return
        val now = System.currentTimeMillis()
        val event = SearchChoice(q, now, videoId, creatorId)
        // Retry/rapid repeated taps are not independent preference signals.
        if (choices.any { it.query == q && it.videoId == videoId && it.creatorId == creatorId && now - it.atMs in 0L..30_000L }) return
        saveChoices(listOf(event) + choices)
    }
    var history by remember(historyKey) {
        mutableStateOf(
            historyKey?.let { k ->
                runCatching {
                    val array = org.json.JSONArray(preferences.getString(k, "[]") ?: "[]")
                    List(array.length()) { array.getString(it) }
                }.getOrDefault(emptyList())
            }.orEmpty()
        )
    }
    fun saveHistory(items: List<String>) {
        history = items
        historyKey?.let { k ->
            preferences.edit().putString(k, org.json.JSONArray(items).toString()).apply()
        }
    }
    var draft by rememberSaveable(accountId) { mutableStateOf("") }
    var submitted by rememberSaveable(accountId) { mutableStateOf("") }
    var requestVersion by rememberSaveable(accountId) { mutableIntStateOf(0) }
    var selectedTab by rememberSaveable(accountId) { mutableIntStateOf(1) }
    var selectedVideoId by remember(accountId) { mutableStateOf<String?>(null) }
    var editing by rememberSaveable(accountId) { mutableStateOf(true) }
    // Typing is a lightweight lexical lookup, never a model request per key.
    val activeQuery = if (editing) draft.trim().replace(Regex("\\s+"), " ").take(120) else submitted
    var result by remember(accountId, activeQuery, requestVersion) { mutableStateOf<VideoTopicSearchResult?>(null) }
    var related by remember(accountId, activeQuery, requestVersion) { mutableStateOf<VideoTopicSearchResult?>(null) }
    var loading by remember(accountId, activeQuery, requestVersion) { mutableStateOf(false) }
    var error by remember(accountId, activeQuery, requestVersion) { mutableStateOf<SearchEmptyReason?>(null) }
    var resultQuery by remember(accountId) { mutableStateOf("") }
    var lexicalDone by remember(accountId, activeQuery, requestVersion) { mutableStateOf(false) }
    var enriching by remember(accountId, activeQuery, requestVersion) { mutableStateOf(false) }
    val latestEditing by rememberUpdatedState(editing)
    val gridState = key(accountId, activeQuery, requestVersion) { rememberLazyGridState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val repository = remember(context.applicationContext) { VideoFeedRepository(context.applicationContext) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    var trending by remember(accountId) { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(accountId) {
        if (accountId != null) {
            try { trending = repository.recentTopicHashtags() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* No fake trends when the server is unavailable. */ }
        }
    }

    fun submit(value: String = draft) {
        val normalized = value.trim().replace(Regex("\\s+"), " ").take(120)
        if (normalized.length < 2) return
        if (accountId == null) {
            keyboard?.hide()
            onLogin()
            return
        }
        draft = normalized
        submitted = normalized
        saveHistory((listOf(normalized) + history.filterNot { it.equals(normalized, ignoreCase = true) }).take(20))
        rememberChoice(normalized)
        editing = false
        selectedVideoId = null
        // Confirming exactly the preloaded text must not clear results or
        // cancel a request that is already retrieving them.
        if (resultQuery != normalized) {
            result = null
            error = null
        } else if (error != null && !loading) {
            error = null
            requestVersion++
        }
        focusManager.clearFocus()
        keyboard?.hide()
    }

    LaunchedEffect(accountId, activeQuery, requestVersion) {
        resultQuery = activeQuery
        result = null
        error = null
        loading = false
        if (accountId == null || activeQuery.length < 2) return@LaunchedEffect
        loading = true
        try {
            if (latestEditing) {
                withTimeoutOrNull(150L) { snapshotFlow { latestEditing }.first { !it } }
            }
            val memory = pruneSearchChoices(choices, System.currentTimeMillis())
            val found = withTimeoutOrNull(8_000L) {
                repository.searchVideoTopics(activeQuery, includeSemantic = false) { partial ->
                    if (error != SearchEmptyReason.SESSION && (partial.videos.isNotEmpty() || partial.creators.isNotEmpty())) result = partial
                }
            } ?: run {
                if (result == null && related == null && error == null) error = SearchEmptyReason.SERVER
                return@LaunchedEffect
            }
            val ordered = withContext(Dispatchers.Default) { adaptiveSearchOrder(found, activeQuery, memory) }
            if (error != SearchEmptyReason.SESSION) result = ordered
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Keep already verified results when a supplementary lookup fails.
            if (error == SearchEmptyReason.SESSION) return@LaunchedEffect
            if ((failure as? com.afilishop.app.data.VideoSearchFailure)?.kind ==
                com.afilishop.app.data.VideoSearchFailureKind.SESSION) result = null
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val connected = runCatching {
                manager?.activeNetwork?.let { manager.getNetworkCapabilities(it) }
                    ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            }.getOrNull()
            error = if (result?.let { it.videos.isNotEmpty() || it.creators.isNotEmpty() } == true) null
            else when ((failure as? com.afilishop.app.data.VideoSearchFailure)?.kind) {
                com.afilishop.app.data.VideoSearchFailureKind.SESSION -> SearchEmptyReason.SESSION
                com.afilishop.app.data.VideoSearchFailureKind.INVALID_QUERY -> SearchEmptyReason.INVALID
                com.afilishop.app.data.VideoSearchFailureKind.SERVER -> SearchEmptyReason.SERVER
                null -> if (connected == false && manager != null) SearchEmptyReason.OFFLINE else SearchEmptyReason.SERVER
            }
        } finally {
            loading = false
            lexicalDone = true
        }
    }

    // Give fast direct matches a head start. A slow source cannot hold up
    // related videos. Independent state keeps late lexical results from erasing them.
    LaunchedEffect(accountId, activeQuery, submitted, editing, requestVersion, error == SearchEmptyReason.SESSION) {
        if (accountId == null || editing || activeQuery.length < 2 || submitted != activeQuery ||
            error == SearchEmptyReason.SESSION || related != null) return@LaunchedEffect
        enriching = true
        try {
            withTimeoutOrNull(350L) { snapshotFlow { lexicalDone }.first { it } }
            if ((result?.videos?.size ?: 0) >= 6) return@LaunchedEffect
            val extra = repository.searchSemanticTopics(activeQuery)
            if (selectedVideoId == null && (extra.videos.isNotEmpty() || extra.creators.isNotEmpty())) {
                related = extra
                error = null
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: com.afilishop.app.data.VideoSearchFailure) {
            if (failure.kind == com.afilishop.app.data.VideoSearchFailureKind.SESSION) {
                result = null
                error = SearchEmptyReason.SESSION
            }
        } catch (_: Exception) {
            // Existing lexical results remain usable if the optional service fails.
        } finally {
            enriching = false
        }
    }

    var suggesting by remember(accountId, activeQuery, requestVersion) { mutableStateOf(false) }
    var suggestions by remember(accountId, activeQuery, requestVersion) {
        mutableStateOf<List<SocialVideo>>(emptyList())
    }
    fun openSearchVideo(video: SocialVideo) {
        if (accountId != null && suggestions.none { it.id == video.id }) {
            saveHistory((listOf(activeQuery) + history.filterNot { normalizedSearchText(it) == normalizedSearchText(activeQuery) }).take(20))
            rememberChoice(activeQuery)
            rememberChoice(activeQuery, video.id, video.userId)
        }
        keyboard?.hide()
        selectedVideoId = video.id
    }
    fun openSearchCreator(id: String) {
        if (accountId != null) {
            saveHistory((listOf(activeQuery) + history.filterNot { normalizedSearchText(it) == normalizedSearchText(activeQuery) }).take(20))
            rememberChoice(activeQuery)
            rememberChoice(activeQuery, creatorId = id)
        }
        keyboard?.hide()
        onProfile(id)
    }
    val selected = selectedVideoId
    LaunchedEffect(accountId, activeQuery, requestVersion, editing, lexicalDone, selectedTab, error, result, related) {
        if (editing || !lexicalDone || selectedTab == 2 || accountId == null || error != null ||
            result?.videos?.isNotEmpty() != false || !related?.videos.isNullOrEmpty() ||
            suggestions.isNotEmpty()) return@LaunchedEffect
        try {
            suggesting = true
            suggestions = repository.discoverySuggestions(activeQuery, accountId, result?.recentCandidates.orEmpty())
        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
        catch (_: Exception) { /* Keep the normal empty state. */ }
        finally { suggesting = false }
    }
    val showSuggestions = !editing && selectedTab != 2 && error == null &&
        result?.videos?.isEmpty() == true && related?.videos.isNullOrEmpty() && suggestions.isNotEmpty()
    val currentResult = remember(suggestions, showSuggestions, result, related, resultQuery, activeQuery, error) {
        val direct = result
        val extra = related
        when {
            resultQuery != activeQuery || error == SearchEmptyReason.SESSION -> null
            showSuggestions && direct != null -> direct.copy(videos = suggestions,
                creators = (direct.creators + extra?.creators.orEmpty()).distinctBy { it.id })
            direct == null -> extra
            extra == null -> direct
            else -> mergeTopicSearch(direct, extra)
        }
    }
    // Switching tabs uses the same verified response; no additional request.
    val principalVideos = remember(currentResult, activeQuery, selectedTab, showSuggestions) {
        if (selectedTab != 0) return@remember emptyList<SocialVideo>()
        val words = normalizedSearchText(activeQuery).split(" ").filter { it.length >= 2 }
        val names = currentResult?.creators.orEmpty().associate { it.id to it.displayName.orEmpty() }
        fun relevance(video: SocialVideo): Int {
            val topics = normalizedSearchText(video.aiTopics.joinToString(" ")).split(" ")
            val caption = normalizedSearchText(listOf(video.caption.orEmpty(), video.productTitle.orEmpty(),
                video.profile?.displayName ?: video.userId?.let(names::get).orEmpty()).joinToString(" ")).split(" ")
            return words.fold(0) { score, word ->
                score + (if (topics.any { it.startsWith(word) }) 3
                else if (caption.any { it.startsWith(word) }) 2 else 0)
            }
        }
        val candidates = currentResult?.videos.orEmpty()
        if (showSuggestions) return@remember candidates
        val scores = candidates.associate { it.id to relevance(it) }
        candidates.sortedWith(compareByDescending<SocialVideo> { scores.getValue(it.id) }
            .thenByDescending { it.likesCount ?: 0 }.thenByDescending { it.viewsCount })
    }
    if (selected != null && currentResult != null) {
        BackHandler { selectedVideoId = null }
        key(selected, activeQuery) {
            VideoFeedContent(
                viewModel = viewModel, padding = padding,
                onProfile = onProfile, onProduct = onProduct,
                onLive = {}, onLiveRoom = {}, onSearch = { selectedVideoId = null },
                onBack = { selectedVideoId = null }, onLogin = onLogin,
                onUseSound = onUseSound, onOpenVideo = onOpenVideo,
                startVideoId = selected, topicQuery = activeQuery, initialTopicResult = currentResult,
            )
        }
        return
    }

    LaunchedEffect(editing) {
        if (editing) {
            focusRequester.requestFocus()
            delay(160)
            keyboard?.show()
        }
    }
    val foreground = MaterialTheme.colorScheme.onSurface
    val accent = Color(0xFFFF7900)
    val surface = MaterialTheme.colorScheme.surface
    Column(
        Modifier.fillMaxSize().background(surface).statusBarsPadding()
            .padding(bottom = padding.calculateBottomPadding()).imePadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { keyboard?.hide(); onBack() }) {
                Icon(Icons.Default.ArrowBack, "Voltar", tint = foreground)
            }
            Row(
                Modifier.weight(1f).height(44.dp)
                    .clip(RoundedCornerShape(8.dp)).background(foreground.copy(alpha = .08f))
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = foreground.copy(alpha = .6f), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it.take(120); editing = true; selectedVideoId = null },
                    modifier = Modifier.weight(1f).focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused) editing = true },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = foreground),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { submit() }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (draft.isEmpty()) Text("Pesquisar vídeos", color = foreground.copy(alpha = .5f), style = MaterialTheme.typography.bodyMedium)
                            inner()
                        }
                    },
                )
                if (draft.isNotEmpty()) IconButton(
                    onClick = { draft = ""; editing = true; focusRequester.requestFocus(); keyboard?.show() },
                    modifier = Modifier.size(32.dp),
                ) { Icon(Icons.Default.Close, "Limpar texto", tint = foreground.copy(alpha = .7f), modifier = Modifier.size(17.dp)) }
            }
            TextButton(onClick = { submit() }, enabled = draft.trim().length >= 2) {
                Text("Pesquisar", color = if (draft.trim().length >= 2) accent else foreground.copy(alpha = .4f), fontWeight = FontWeight.SemiBold)
            }
        }

        if (activeQuery.length < 2 || accountId == null) {
            val matching = adaptiveSearchSuggestions(history, pruneSearchChoices(choices, System.currentTimeMillis()), draft)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                if (matching.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(if (draft.isBlank()) "Pesquisas recentes" else "Pesquisas relacionadas", fontWeight = FontWeight.Bold)
                            if (draft.isBlank()) TextButton(onClick = { saveHistory(emptyList()); saveChoices(emptyList()) }) { Text("Limpar", color = accent) }
                        }
                    }
                    items(matching, key = { it }) { term ->
                        Row(
                            Modifier.fillMaxWidth().clickable { submit(term) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.History, null, tint = foreground.copy(alpha = .55f), modifier = Modifier.size(20.dp))
                            Text(term, Modifier.weight(1f).padding(horizontal = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = {
                                saveHistory(history.filterNot { it == term })
                                saveChoices(choices.filterNot { it.query == normalizedSearchText(term) })
                            }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Close, "Excluir pesquisa", tint = foreground.copy(alpha = .55f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                val topicMatches = if (draft.isBlank()) trending else trending.filter {
                    it.removePrefix("#").contains(draft.trim().removePrefix("#"), ignoreCase = true)
                }
                if (topicMatches.isNotEmpty()) {
                    item {
                        Text(if (draft.isBlank()) "Assuntos em alta" else "Assuntos relacionados",
                            fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                        Text("Assuntos de vídeos recentes", color = foreground.copy(alpha = .55f),
                            style = MaterialTheme.typography.labelSmall)
                    }
                    items(topicMatches, key = { "trend-$it" }) { topic ->
                        Row(Modifier.fillMaxWidth().clickable { submit(topic) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.TrendingUp, null, tint = accent, modifier = Modifier.size(20.dp))
                            Text(topic, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (draft.trim().length >= 2 && matching.none { it.equals(draft.trim(), ignoreCase = true) }) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { submit() }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, null, tint = foreground.copy(alpha = .55f), modifier = Modifier.size(20.dp))
                            Text(draft.trim(), Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else if (matching.isEmpty() && topicMatches.isEmpty()) {
                    item { Text("Encontre vídeos e criadores pelo assunto que você procura.", color = foreground.copy(alpha = .6f), modifier = Modifier.padding(top = 12.dp)) }
                }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                listOf(1 to "Vídeos", 0 to "Principais", 2 to "Criadores").forEach { (index, label) ->
                    Column(Modifier.weight(1f).clickable { selectedTab = index }.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, color = foreground.copy(alpha = if (selectedTab == index) 1f else .55f), fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal)
                        Spacer(Modifier.height(9.dp))
                        Box(Modifier.fillMaxWidth(.65f).height(2.dp).background(if (selectedTab == index) accent else Color.Transparent))
                    }
                }
            }
            val relatedHistory = remember(editing, history, choices, activeQuery, trending) {
                if (!editing) return@remember emptyList<String>()
                val needle = normalizedSearchText(activeQuery)
                val previous = adaptiveSearchSuggestions(history,
                    pruneSearchChoices(choices, System.currentTimeMillis()), activeQuery)
                (previous + trending.filter { normalizedSearchText(it).contains(needle) })
                    .distinctBy(::normalizedSearchText).filterNot { normalizedSearchText(it) == needle }.take(4)
            }
            if (relatedHistory.isNotEmpty()) {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(relatedHistory, key = { it }) { term ->
                        Text(term, modifier = Modifier.clip(RoundedCornerShape(16.dp))
                            .background(foreground.copy(alpha = .07f)).clickable { submit(term) }
                            .padding(horizontal = 12.dp, vertical = 8.dp), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            val hasTabResults = currentResult?.let {
                if (selectedTab == 2) it.creators.isNotEmpty() else it.videos.isNotEmpty() || it.creators.isNotEmpty()
            } == true
            when {
                (loading || resultQuery != activeQuery || !lexicalDone || (selectedTab != 2 && (suggesting || enriching))) && !hasTabResults ->
                    VideoSearchSkeleton(creatorsOnly = selectedTab == 2)
                error != null && !hasTabResults -> SearchEmptyPanel(
                    query = activeQuery,
                    reason = error ?: SearchEmptyReason.SERVER,
                    onRetry = { error = null; loading = true; requestVersion++ },
                    onEdit = { editing = true; focusRequester.requestFocus(); keyboard?.show() },
                    onLogin = onLogin,
                )
                !hasTabResults -> SearchEmptyPanel(
                    query = activeQuery,
                    reason = when (selectedTab) {
                        1 -> SearchEmptyReason.NO_VIDEOS
                        2 -> SearchEmptyReason.NO_CREATORS
                        else -> SearchEmptyReason.NO_RESULTS
                    },
                    onRetry = { requestVersion++ },
                    onEdit = { editing = true; focusRequester.requestFocus(); keyboard?.show() },
                    onLogin = onLogin,
                    alternativeTab = when {
                        selectedTab == 1 && currentResult?.creators?.isNotEmpty() == true -> "Ver criadores"
                        selectedTab == 2 && currentResult?.videos?.isNotEmpty() == true -> "Ver vídeos"
                        else -> null
                    },
                    onAlternative = { selectedTab = if (selectedTab == 1) 2 else 1 },
                )
                currentResult != null -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Principais mixes the strongest real matches and related creators.
                    // Videos retains the existing personalized search order.
                    val tabVideos = if (selectedTab == 0) principalVideos else currentResult.videos
                    if ((showSuggestions || selectedTab == 0) && tabVideos.isNotEmpty()) {
                        item(key = "principal-videos-title", span = { GridItemSpan(maxLineSpan) }) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(if (showSuggestions) "Sugestões para explorar" else "Vídeos relevantes", fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleSmall)
                                if (selectedTab == 0) TextButton(onClick = { selectedTab = 1 }) { Text("Ver todos", color = accent) }
                            }
                        }
                    }
                    val firstVideos = if (selectedTab == 2) emptyList() else tabVideos.take(2)
                    gridItems(firstVideos, key = { "video-${it.id}" }) { video ->
                        VideoSearchTile(video, onOpen = { openSearchVideo(video) })
                    }
                    if (currentResult.creators.isNotEmpty() && selectedTab != 2) {
                        item(key = "related-creators", span = { GridItemSpan(maxLineSpan) }) {
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Criadores relacionados", fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleSmall)
                                    TextButton(onClick = { selectedTab = 2 }) { Text("Ver todos", color = accent) }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(currentResult.creators.take(8), key = { it.id }) { creator ->
                                        Column(Modifier.width(82.dp).clickable { openSearchCreator(creator.id) }.padding(vertical = 4.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally) {
                                            val avatar = creator.avatarUrl ?: currentResult.videos.firstOrNull { it.userId == creator.id }?.profile?.avatarUrl
                                            Box(Modifier.size(48.dp).clip(CircleShape).background(foreground.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
                                                if (avatar.isNullOrBlank()) Icon(Icons.Default.Person, null, tint = foreground.copy(alpha = .7f))
                                                else AsyncImage(model = avatar, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                            }
                                            Text(creator.displayName ?: "Criador", maxLines = 1, overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (selectedTab == 2) {
                        currentResult.creators.forEach { creator ->
                            item(key = "creator-${creator.id}", span = { GridItemSpan(maxLineSpan) }) {
                                Row(Modifier.fillMaxWidth().clickable { openSearchCreator(creator.id) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    val avatar = creator.avatarUrl ?: currentResult.videos.firstOrNull { it.userId == creator.id }?.profile?.avatarUrl
                                    Box(Modifier.size(44.dp).clip(CircleShape).background(foreground.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                                        if (avatar.isNullOrBlank()) Icon(Icons.Default.Person, null, tint = foreground)
                                        else AsyncImage(model = avatar, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    }
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(creator.displayName ?: "Criador", fontWeight = FontWeight.SemiBold)
                                        if (creator.videoCount > 0) Text("${creator.videoCount} vídeos relacionados", style = MaterialTheme.typography.bodySmall, color = foreground.copy(alpha = .6f))
                                    }
                                    Text("Ver perfil", color = accent, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    } else {
                        gridItems(tabVideos.drop(firstVideos.size), key = { "video-${it.id}" }) { video ->
                            VideoSearchTile(video, onOpen = { openSearchVideo(video) })
                        }
                        if (!loading && !enriching && currentResult.videos.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Nenhum vídeo relacionado encontrado.", color = foreground.copy(alpha = .6f),
                                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                        }
                    }
                    if (loading || enriching) item(key = "search-progress", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = accent, strokeWidth = 2.dp)
                        }
                    }
                }
                else -> SearchEmptyPanel(
                    query = activeQuery, reason = SearchEmptyReason.NO_RESULTS,
                    onRetry = { requestVersion++ },
                    onEdit = { editing = true; focusRequester.requestFocus(); keyboard?.show() },
                    onLogin = onLogin,
                )
            }
        }
    }
}

/** Match result geometry during load; no mascot or blocking hero illustration. */
@Composable
private fun VideoSearchSkeleton(creatorsOnly: Boolean) {
    val shade = MaterialTheme.colorScheme.onSurface.copy(alpha = .07f)
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp),
            color = MaterialTheme.colorScheme.primary, trackColor = shade)
        if (creatorsOnly) {
            repeat(5) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(shade))
                    Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.fillMaxWidth(.65f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shade))
                        Box(Modifier.fillMaxWidth(.4f).height(9.dp).clip(RoundedCornerShape(4.dp)).background(shade))
                    }
                }
            }
        } else {
            repeat(2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(2) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(RoundedCornerShape(5.dp)).background(shade))
                            Box(Modifier.fillMaxWidth(.95f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shade))
                            Box(Modifier.fillMaxWidth(.72f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(shade))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoSearchTile(video: SocialVideo, onOpen: () -> Unit) {
    val foreground = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(RoundedCornerShape(5.dp)).background(Color.Black),
            contentAlignment = Alignment.Center) {
            val cover = video.thumbnailUrl?.takeIf { it.isNotBlank() } ?: video.coverUrl?.takeIf { it.isNotBlank() }
            if (cover == null) Icon(Icons.Default.PlayArrow, null, tint = Color.White.copy(alpha = .55f), modifier = Modifier.size(36.dp))
            else AsyncImage(model = cover, contentDescription = video.caption ?: "Vídeo",
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Text(video.caption.orEmpty().ifBlank { video.productTitle ?: "Vídeo AfiliShop" },
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(top = 5.dp))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(foreground.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                val avatar = video.profile?.avatarUrl
                if (avatar.isNullOrBlank()) Icon(Icons.Default.Person, null, tint = foreground.copy(alpha = .6f), modifier = Modifier.size(12.dp))
                else AsyncImage(model = avatar, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Text(video.profile?.displayName ?: "Criador", modifier = Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, color = foreground.copy(alpha = .65f),
                style = MaterialTheme.typography.labelSmall)
            Icon(Icons.Default.FavoriteBorder, contentDescription = "Curtidas", tint = foreground.copy(alpha = .65f),
                modifier = Modifier.size(14.dp))
            Text(formatVideoViews((video.likesCount ?: 0).toLong()), color = foreground.copy(alpha = .65f),
                style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun VideoFeedContent(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onProfile: (String) -> Unit,
    onProduct: (String) -> Unit,
    onLive: () -> Unit,
    onSearch: () -> Unit,
    onLiveRoom: (String) -> Unit,
    liveDiscoveryEnabled: Boolean = false,
    startVideoId: String? = null,
    activityComment: String? = null,
    creatorUserId: String? = null,
    onBack: (() -> Unit)? = null,
    onLogin: () -> Unit = {},
    onUseSound: (SocialVideo) -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
    topicQuery: String? = null,
    initialTopicResult: VideoTopicSearchResult? = null,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val liveController = viewModel.liveController
    val liveState by liveController.state.collectAsStateWithLifecycle()
    val showLiveDiscovery = liveDiscoveryEnabled && creatorUserId == null && topicQuery == null
    var topicResult by remember(topicQuery) { mutableStateOf(initialTopicResult) }
    val liveSeed = rememberSaveable(state.user?.id, creatorUserId, startVideoId) { Random.nextInt() }
    var liveQueue by rememberSaveable(state.user?.id, creatorUserId, startVideoId, stateSaver = FeedLiveQueueSaver) {
        mutableStateOf(FeedLiveQueue())
    }
    var excludedLiveHosts by remember(state.user?.id) { mutableStateOf(emptySet<String>()) }
    val prefetchAdjacentVideo = remember(context) { context.shouldPrefetchAdjacentVideo() }
    val feedRepository = remember(context) { VideoFeedRepository(context) }
    val promotionRepository = remember(context.applicationContext) {
        VideoPromotionRepository(context.applicationContext)
    }
    val recommendationEngine = remember(state.user?.id) {
        VideoRecommendationEngine(context, state.user?.id)
    }
    val feedCategoryNames = remember(state.home.categories) { state.home.categories.associate { it.id to it.name } }
    recommendationEngine.setCategoryNames(feedCategoryNames)
    val ordinaryFeed = creatorUserId == null && topicQuery == null && startVideoId == null
    // Paint unseen cached videos immediately; an exhausted cache must not
    // force the last watched clip to play before looking for new candidates.
    // Personalization of refreshed candidates runs
    // on Dispatchers.Default below so regex/affinity scoring never blocks first frame.
    val initialVideos = remember(creatorUserId, state.user?.id, startVideoId, topicQuery) {
        when {
            ordinaryFeed -> listOfNotNull(viewModel.recentClip(state.user?.id))
            topicQuery != null -> initialTopicResult?.videos.orEmpty()
            // The cache effect below ranks the feed on Dispatchers.Default.
            creatorUserId == null -> emptyList()
            state.publicProfileId == creatorUserId && state.profileVideos.isNotEmpty() -> state.profileVideos
            else -> state.videos.filter { it.userId == creatorUserId }
        }
    }
    var videos by remember(creatorUserId, state.user?.id, startVideoId, topicQuery) { mutableStateOf(initialVideos) }
    var loading by remember(creatorUserId, startVideoId, state.user?.id) {
        mutableStateOf(initialVideos.isEmpty() || (startVideoId != null && initialVideos.none { it.id == startVideoId }))
    }
    var requestedVideoUnavailable by remember(creatorUserId, startVideoId) { mutableStateOf(false) }
    var nextFeedOffset by remember(creatorUserId, state.user?.id) { mutableIntStateOf(40) }
    var loadingMore by remember(creatorUserId, state.user?.id) { mutableStateOf(false) }
    var refreshingFeed by remember(creatorUserId, state.user?.id) { mutableStateOf(true) }
    var protectedVideoPrefix by remember(creatorUserId, startVideoId, state.user?.id) { mutableIntStateOf(if (ordinaryFeed && initialVideos.isNotEmpty()) 1 else 0) }
    var feedLoadError by remember(creatorUserId, state.user?.id) { mutableStateOf<String?>(null) }
    var feedRetryToken by remember(creatorUserId, state.user?.id) { mutableIntStateOf(0) }
    var feedExhausted by remember(creatorUserId, state.user?.id) { mutableStateOf(false) }
    var nextPageError by remember(creatorUserId, state.user?.id) { mutableStateOf<String?>(null) }
    var nextPageRetry by remember(creatorUserId, state.user?.id) { mutableIntStateOf(0) }
    var commentsVideoId by remember { mutableStateOf<String?>(null) }
    var activityOpened by rememberSaveable(startVideoId, activityComment) { mutableStateOf(false) }
    LaunchedEffect(startVideoId, activityComment) {
        if (!activityOpened && startVideoId != null && activityComment != null) {
            activityOpened = true
            commentsVideoId = startVideoId
            viewModel.loadVideoComments(startVideoId)
        }
    }
    var floatingVideo by remember(state.user?.id, creatorUserId, startVideoId) { mutableStateOf<FloatingFeedVideo?>(null) }
    var cleanScreen by rememberSaveable { mutableStateOf(false) }
    var autoScrollEnabled by rememberSaveable { mutableStateOf(false) }
    var zoomedVideoId by remember { mutableStateOf<String?>(null) }
    val feedBottomPadding = padding.calculateBottomPadding()
    val lifecycleOwner = LocalLifecycleOwner.current
    val pagerScope = rememberCoroutineScope()
    val feedHostView = LocalView.current
    var appInForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> appInForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> appInForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Keep the display awake for this visible feed, including creator feeds and search playback.
    // This does not acquire a wake lock or prevent the user from pressing the power button.
    DisposableEffect(feedHostView, appInForeground) {
        val previous = feedHostView.keepScreenOn
        if (appInForeground) feedHostView.keepScreenOn = true
        onDispose { if (appInForeground) feedHostView.keepScreenOn = previous }
    }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) viewModel.loadVideoInteractions()
    }

    LaunchedEffect(showLiveDiscovery, appInForeground, state.user?.id) {
        if (!showLiveDiscovery || !appInForeground) return@LaunchedEffect
        while (true) {
            liveController.loadRooms()
            delay(30_000)
        }
    }

    LaunchedEffect(creatorUserId, startVideoId, state.user?.id, feedRetryToken) {
        refreshingFeed = true
        feedLoadError = null
        if (videos.isEmpty()) loading = true
        if (topicQuery != null) {
            try {
                val result = if (feedRetryToken == 0 && initialTopicResult != null) initialTopicResult
                else feedRepository.searchVideoTopics(topicQuery) { partial ->
                    if (partial.videos.isNotEmpty() && (startVideoId == null || partial.videos.any { it.id == startVideoId })) {
                        topicResult = partial
                        videos = partial.videos
                        loading = false
                    }
                }
                topicResult = result
                videos = result.videos
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                feedLoadError = failure.message ?: "Não foi possível pesquisar agora."
            } finally {
                loading = false
                refreshingFeed = false
            }
            return@LaunchedEffect
        }
        val initialLimit = if (creatorUserId == null) 40 else 100
        var organicFirstPaint = false
        var refreshedVideos = try {
            feedRepository.loadVideos(
                limit = initialLimit,
                creatorUserId = creatorUserId,
                // Reuse the just-warmed Home catalog rather than queue a duplicate
                // fetch behind its refresh lock. Force a new read if it is exhausted.
                forceRefresh = feedRetryToken > 0 || (ordinaryFeed && state.videos.isNotEmpty() &&
                    !recommendationEngine.hasFreshOrganic(state.videos)),
                offset = 0,
                onOrganicReady = { organic ->
                    if (ordinaryFeed && videos.isEmpty() && recommendationEngine.hasFreshOrganic(organic)) {
                        val ranked = withContext(Dispatchers.Default) {
                            recommendationEngine.orderQueue(organic, allowExhaustedCatalog = true)
                        }
                        if (ranked.isNotEmpty()) {
                            videos = ranked
                            organicFirstPaint = true
                            loading = false
                        }
                    }
                },
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed API request is not evidence that nobody has published.
            feedLoadError = "Não foi possível carregar os vídeos. Verifique a conexão e tente novamente."
            emptyList()
        }
        // The home screen also fetches videos. Reuse them when a separate
        // feed request fails instead of leaving the whole feed black.
        if (creatorUserId == null && refreshedVideos.isEmpty() &&
            feedLoadError != null && state.videos.isNotEmpty()) {
            refreshedVideos = state.videos
        }
        if (creatorUserId == null) {
            // Sponsored cards occupy visual slots but do not consume an organic
            // candidate offset. This recovers organic rows displaced on page one.
            nextFeedOffset = if (feedLoadError == null) feedRepository.firstPageOrganicOffset
                else refreshedVideos.count { it.promotionCampaignId.isNullOrBlank() }
            // Shared Home cache may contain fewer than 40 rows. Only a later
            // uncached page can establish that the remote catalog has ended.
            feedExhausted = false
            nextPageError = null
            loadingMore = false
        }
        // If the first candidate page is all repeats, search up to two more
        // pages before replaying anything. Preserve cursor and existing safety filters.
        if (ordinaryFeed && feedLoadError == null && videos.isEmpty() &&
            !recommendationEngine.hasFreshOrganic(refreshedVideos)) {
            for (attempt in 0 until 2) {
                if (feedExhausted || recommendationEngine.hasFreshOrganic(refreshedVideos)) break
                try {
                    val page = feedRepository.loadVideos(limit = initialLimit, offset = nextFeedOffset)
                    nextFeedOffset += page.size
                    if (page.size < initialLimit) feedExhausted = true
                    refreshedVideos = (refreshedVideos + page).distinctBy { it.id }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    nextPageError = "Não foi possível buscar mais vídeos. Tentar novamente"
                    break
                }
            }
        }
        if (startVideoId != null && refreshedVideos.none { it.id == startVideoId }) {
            val target = try {
                feedRepository.loadVideoById(startVideoId, creatorUserId)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } ?: videos.firstOrNull { it.id == startVideoId }
            if (target != null) refreshedVideos = listOf(target) + refreshedVideos
            else requestedVideoUnavailable = true
        }
        if (refreshedVideos.isNotEmpty() || videos.isEmpty()) {
            val ordered = if (creatorUserId == null) {
                withContext(Dispatchers.Default) {
                    recommendationEngine.orderQueue(
                        refreshedVideos,
                        selectedVideoId = startVideoId,
                        allowExhaustedCatalog = true,
                    )
                }
            } else {
                refreshedVideos
            }
            // Refresh metadata and reorder only unconsumed candidates. Never
            // replace a currently playing cached item just because it is now seen.
            val freshById = ordered.associateBy { it.id }
            val prefix = if (ordinaryFeed) videos.take(
                if (organicFirstPaint) maxOf(1, protectedVideoPrefix) else protectedVideoPrefix
            ) else emptyList()
            videos = if (prefix.isNotEmpty() && (organicFirstPaint || prefix.all { it.id in freshById })) {
                // A confirmed organic item must not jump just because a sponsored
                // insertion displaced it from this same response's final page.
                prefix.map { freshById[it.id] ?: it } +
                    ordered.filterNot { item -> prefix.any { it.id == item.id } }
            } else ordered
        }
        loading = false
        refreshingFeed = false
    }
    // Home prefetch and feed refresh may finish in either order. Paint fresh
    // shared candidates immediately; do not wait for optional feed enrichment.
    LaunchedEffect(state.videos, creatorUserId, startVideoId, topicQuery, refreshingFeed) {
        if (topicQuery == null && creatorUserId == null && videos.isEmpty() && state.videos.isNotEmpty() &&
            (!refreshingFeed || (ordinaryFeed && recommendationEngine.hasFreshOrganic(state.videos)) ||
                (startVideoId != null && state.videos.any { it.id == startVideoId }))) {
            val ranked = withContext(Dispatchers.Default) {
                recommendationEngine.orderQueue(
                    state.videos,
                    selectedVideoId = startVideoId,
                    allowExhaustedCatalog = true,
                )
            }
            // Another request may already have populated the player while ranking.
            if (videos.isEmpty() && ranked.isNotEmpty() && !requestedVideoUnavailable &&
                (startVideoId == null || ranked.any { it.id == startVideoId })) {
                videos = ranked
                feedLoadError = null
                loading = false
            }
        }
    }
    DisposableEffect(feedRepository) { onDispose { feedRepository.close() } }
    DisposableEffect(promotionRepository) { onDispose { promotionRepository.close() } }

    if (loading) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).padding(bottom = feedBottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            if (ordinaryFeed) {
                // Quiet cold-start indicator; never cover a playable cached feed.
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                        .padding(top = 52.dp).width(56.dp).height(2.dp),
                    color = Color.White.copy(alpha = .7f),
                    trackColor = Color.White.copy(alpha = .12f),
                )
            } else {
                CircularProgressIndicator(color = Color.White)
            }
            if (onBack == null) {
                FeedLiveHeader(
                    onLive = onLive,
                    onSearch = onSearch,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding().padding(top = 4.dp),
                )
            }
        }
        return
    }

    if (videos.isEmpty() || requestedVideoUnavailable) {
        Box(
            Modifier.fillMaxSize().background(Color.Black).padding(bottom = feedBottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (requestedVideoUnavailable) "Não foi possível abrir este vídeo. Tente novamente."
                    else feedLoadError ?: if (topicQuery != null) "Nenhum vídeo encontrado para “$topicQuery”." else "Nenhum vídeo publicado ainda.",
                    color = Color.White,
                )
                if (creatorUserId == null && !requestedVideoUnavailable) {
                    TextButton(
                        onClick = { if (topicQuery != null && feedLoadError == null) onSearch() else feedRetryToken++ },
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Text(if (topicQuery != null && feedLoadError == null) "Pesquisar novamente" else if (feedLoadError == null) "Atualizar vídeos" else "Tentar novamente")
                    }
                }
                onBack?.let { back ->
                    TextButton(onClick = back, modifier = Modifier.padding(top = 8.dp)) { Text("Voltar") }
                }
            }
            if (onBack == null) {
                FeedLiveHeader(
                    onLive = onLive,
                    onSearch = onSearch,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding().padding(top = 4.dp),
                )
            }
        }
        return
    }

    val pages = remember(videos, liveQueue, showLiveDiscovery) {
        feedPages(videos.map { it.id }, if (showLiveDiscovery) liveQueue.slots else emptyList())
    }
    val latestPages by rememberUpdatedState(pages)
    val initialPage = remember(pages, startVideoId) {
        pages.indexOfFirst { it is FeedPage.Video && it.id == startVideoId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pages.size })
    // Navigation may restore a stale numeric pager index. On a new ordinary
    // feed entry use the freshly ranked first item, not yesterday's position.
    var entryPositionReady by remember(pagerState, state.user?.id, ordinaryFeed) { mutableStateOf(!ordinaryFeed) }
    LaunchedEffect(pagerState, state.user?.id, ordinaryFeed) {
        if (ordinaryFeed) {
            pagerState.scrollToPage(0)
            entryPositionReady = true
        }
    }
    androidx.compose.runtime.SideEffect {
        if (ordinaryFeed && entryPositionReady) {
            protectedVideoPrefix = protectedFeedVideoCount(pages, pagerState.currentPage,
                pagerState.targetPage, pagerState.settledPage)
        }
    }
    var initialSelectionHandled by rememberSaveable(startVideoId, creatorUserId, state.user?.id) { mutableStateOf(false) }

    LaunchedEffect(liveState.rooms, videos.size, showLiveDiscovery, excludedLiveHosts) {
        liveQueue = if (showLiveDiscovery) reconcileFeedLives(
            liveQueue, liveState.rooms, videos.size,
            protectedFeedVideoCount(pages, pagerState.currentPage, pagerState.targetPage, pagerState.settledPage),
            state.user?.id, liveSeed, excludedLiveHosts,
        ) else FeedLiveQueue()
    }

    LaunchedEffect(startVideoId) {
        if (initialSelectionHandled) return@LaunchedEffect
        initialSelectionHandled = true
        val target = pages.indexOfFirst { it is FeedPage.Video && it.id == startVideoId }
        if (target >= 0 && target != pagerState.currentPage) pagerState.scrollToPage(target)
    }

    val visibleVideo = pages.getOrNull(pagerState.currentPage) as? FeedPage.Video
    if (ordinaryFeed) {
        val leavingClip by rememberUpdatedState(visibleVideo?.let { videos.getOrNull(it.videoIndex) })
        DisposableEffect(viewModel, state.user?.id) {
            onDispose { viewModel.saveReturnClip(state.user?.id, leavingClip) }
        }
    }
    val currentCampaignId = visibleVideo?.let { videos.getOrNull(it.videoIndex)?.promotionCampaignId }
    LaunchedEffect(visibleVideo?.id, currentCampaignId, appInForeground, entryPositionReady) {
        if (!appInForeground || !entryPositionReady) return@LaunchedEffect
        val campaignId = currentCampaignId
        if (!campaignId.isNullOrBlank()) {
            promotionRepository.recordEvent(campaignId, "impression")
        }
    }

    // Load the next candidate page before the viewer reaches the end. Existing
    // pages never get re-ranked, so the video currently on screen cannot jump.
    LaunchedEffect(pagerState, creatorUserId, state.user?.id) {
        if (creatorUserId != null || topicQuery != null) return@LaunchedEffect
        // Sequential collection deliberately survives page changes while a
        // request is in flight; collectLatest/page-keyed effects would cancel it.
        snapshotFlow {
            FeedLoadTrigger(feedVideoIndex(latestPages, pagerState.currentPage), videos.size, refreshingFeed, appInForeground, nextPageRetry)
        }.collect { trigger ->
            if (!trigger.needsPage(feedExhausted, nextPageError != null)) return@collect
            loadingMore = true
            try {
                val existingIds = videos.mapTo(HashSet(videos.size)) { it.id }
                val pageSize = 40
                var attempts = 0
                var appended = emptyList<SocialVideo>()
                while (attempts < 2 && appended.isEmpty() && !feedExhausted) {
                    val page = feedRepository.loadVideos(limit = pageSize, offset = nextFeedOffset)
                    // Commit the cursor only after successful retrieval. A
                    // failed request can retry exactly the same remote page.
                    nextFeedOffset += page.size
                    if (page.size < pageSize) feedExhausted = true
                    appended = page.filter { it.id !in existingIds }
                    attempts++
                }
                if (appended.isNotEmpty()) {
                    val currentIds = videos.mapTo(HashSet(videos.size)) { it.id }
                    val additions = appended.filter { it.id !in currentIds }
                    val keep = protectedFeedVideoCount(latestPages, pagerState.currentPage,
                        pagerState.targetPage, pagerState.settledPage)
                    val prefix = videos.take(keep)
                    val tail = videos.drop(keep) + additions
                    val snapshot = videos
                    val ordered = withContext(Dispatchers.Default) {
                        if (ordinaryFeed) recommendationEngine.orderQueue(tail, prefix.takeLast(2))
                        else recommendationEngine.orderQueue(additions, snapshot.takeLast(2))
                    }
                    val visibleCount = protectedFeedVideoCount(latestPages, pagerState.currentPage,
                        pagerState.targetPage, pagerState.settledPage)
                    videos = if (videos !== snapshot || visibleCount > keep) {
                        val known = videos.mapTo(hashSetOf()) { it.id }
                        videos + additions.filter { known.add(it.id) }
                    } else if (ordinaryFeed) prefix + ordered else snapshot + ordered
                } else if (!feedExhausted) {
                    nextPageError = "Continuar buscando vídeos"
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                nextPageError = "Não foi possível buscar mais vídeos. Tentar novamente"
            } finally {
                loadingMore = false
            }
        }
    }

    var rerankJob by remember(recommendationEngine) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun rerankFuture(keepPage: Int = pagerState.currentPage) {
        if (creatorUserId != null || topicQuery != null) return
        val keep = protectedFeedVideoCount(pages, pagerState.currentPage,
            pagerState.targetPage, pagerState.settledPage, keepPage)
        rerankJob?.cancel()
        val snapshot = videos
        if (keep >= snapshot.size) return
        rerankJob = pagerScope.launch {
            val ordered = withContext(Dispatchers.Default) {
                val prefix = snapshot.take(keep)
                prefix + recommendationEngine.orderQueue(snapshot.drop(keep), prefix.takeLast(2))
            }
            val nowVisible = protectedFeedVideoCount(latestPages, pagerState.currentPage,
                pagerState.targetPage, pagerState.settledPage)
            if (videos === snapshot && nowVisible <= keep) videos = ordered
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).padding(bottom = feedBottomPadding)) {
        VerticalPager(
            state = pagerState,
            key = { pages[it].key },
            modifier = Modifier.fillMaxSize().background(Color.Black).clipToBounds(),
            beyondViewportPageCount = if (prefetchAdjacentVideo) 1 else 0,
            userScrollEnabled = zoomedVideoId == null,
            pageSpacing = 0.dp,
        ) { page ->
            val item = pages[page]
            if (item is FeedPage.Live) {
                FeedLiveCard(item.slot.room, onEnter = onLiveRoom, onOtherLives = onLive)
                return@VerticalPager
            }
            val video = videos[(item as FeedPage.Video).videoIndex]
            VideoFeedItem(
                ordinaryFeed = ordinaryFeed,
                video = video,
                showFeedHeader = onBack == null,
                viewModel = viewModel,
                isActive = entryPositionReady && pagerState.currentPage == page && floatingVideo?.video?.id != video.id,
                muteForFloatingVideo = floatingVideo != null,
                onPopOut = { position, speed ->
                    floatingVideo = FloatingFeedVideo(video, position, speed)
                    zoomedVideoId = null
                    pagerScope.launch {
                        val next = latestPages.indices.firstOrNull { it > page && latestPages[it] is FeedPage.Video }
                        if (next != null) pagerState.animateScrollToPage(next)
                    }
                },
                isLeaving = pagerState.isScrollInProgress && pagerState.targetPage != page && pagerState.settledPage == page,
                recommendationReason = if (video.id == startVideoId) "Aberto a partir da sua seleção" else recommendationEngine.explain(video.id),
                onSeenLocally = { recommendationEngine.rememberPlayback(video) },
                onLocalPlayback = { watchedMs, durationMs ->
                    if (creatorUserId == null) recommendationEngine.recordPlayback(video, watchedMs, durationMs)
                },
                isAppForeground = appInForeground,
                onZoomChanged = { zoomed ->
                    if (zoomed) zoomedVideoId = video.id
                    else if (zoomedVideoId == video.id) zoomedVideoId = null
                },
                cleanScreen = cleanScreen,
                autoScrollEnabled = autoScrollEnabled && zoomedVideoId == null,
                onCleanScreenChange = { cleanScreen = it },
                onAutoScrollChange = { autoScrollEnabled = it },
                onProfile = {
                    video.promotionCampaignId?.let { campaignId ->
                        pagerScope.launch {
                            promotionRepository.recordEvent(campaignId, "profile_visit")
                        }
                    }
                    if (state.user != null && state.user?.id != video.userId) {
                        viewModel.recordVideoRecommendationSignal(video.id, "profile_open")
                        if (creatorUserId == null) {
                            pagerScope.launch(Dispatchers.Default) {
                                recommendationEngine.recordProfileOpen(video)
                            }
                        }
                    }
                    video.userId?.let(onProfile)
                },
                onProduct = { productId ->
                    video.promotionCampaignId?.let { campaignId ->
                        pagerScope.launch {
                            promotionRepository.recordEvent(campaignId, "product_click")
                        }
                    }
                    if (state.user != null) {
                        // onProductSignal already records recommendation affinity;
                        // this call is only the durable product-click analytics event.
                        viewModel.recordProductClick(productId)
                    }
                    onProduct(productId)
                },
                onUseSound = { onUseSound(video.forAudioReuse()) },
                onOpenAudioVideo = { onOpenVideo(it.id) },
                onComments = {
                    commentsVideoId = video.id
                    viewModel.loadVideoComments(video.id)
                },
                onReport = { reason ->
                    video.userId?.let { viewModel.reportVideo(video.id, it, reason) }
                },
                onBlock = {
                    val creatorId = video.userId
                    if (creatorId != null) {
                        viewModel.blockCreator(creatorId)
                        excludedLiveHosts = excludedLiveHosts + creatorId
                        videos = videos.filterNot { it.userId == creatorId }
                    }
                },
                onDelete = {
                    viewModel.deleteOwnVideo(video.id)
                    videos = videos.filterNot { it.id == video.id }
                },
                onNotInterested = {
                    if (creatorUserId == null) {
                        recommendationEngine.recordNotInterested(video)
                    }
                    viewModel.markVideoNotInterested(video.id)
                    videos = videos.filterNot { it.id == video.id }
                },
                onRequireLogin = onLogin,
                onPlaybackEnded = {
                    if (autoScrollEnabled && zoomedVideoId == null && page < pages.lastIndex) {
                        pagerScope.launch { pagerState.animateScrollToPage(page + 1) }
                    }
                },
                onEngagedWatch = {
                    if (state.user != null) {
                    // Keep quality/recommendation separate from the public view counter.
                    // Six seconds (or full playback for shorter videos) is a stronger watch signal.
                    video.promotionCampaignId?.let { campaignId ->
                        pagerScope.launch {
                            promotionRepository.recordEvent(campaignId, "qualified_view")
                        }
                    }
                    if (state.user?.id != null && state.user?.id != video.userId) {
                        pagerScope.launch {
                            val reward = runCatching {
                                promotionRepository.rewardView(video.id)
                            }.getOrNull()
                            if (reward?.credited == true) viewModel.loadPoints()
                        }
                    }
                    }
                },
                onWatchQuality = { completionRate, completed, replayCount, quickSkip, watchedMs, durationMs ->
                    if (creatorUserId == null) {
                        recommendationEngine.recordWatchQuality(video, completionRate, completed, replayCount,
                            quickSkip, watchedMs, durationMs)
                        // Commit feedback before the swipe settles, protecting the outgoing
                        // page; the next slot is chosen with this session's latest signal.
                        rerankFuture(maxOf(page, pagerState.currentPage))
                    }
                },
                onLikeSignal = { confirmedLiked ->
                    if (creatorUserId == null) {
                        if (confirmedLiked) recommendationEngine.recordLike(video)
                        else recommendationEngine.recordUnlike(video)
                        rerankFuture()
                    }
                },
                onSaveSignal = { confirmedSaved ->
                    if (creatorUserId == null) {
                        if (confirmedSaved) recommendationEngine.recordSave(video)
                        else recommendationEngine.recordUnsave(video)
                        rerankFuture()
                    }
                },
                onShareSignal = {
                    if (creatorUserId == null) {
                        recommendationEngine.recordShare(video)
                        rerankFuture()
                    }
                },
                onProductSignal = { affiliateClick ->
                    if (state.user != null && state.user?.id != video.userId) {
                        viewModel.recordVideoRecommendationSignal(video.id, "product_open")
                    }
                    if (creatorUserId == null) {
                        if (affiliateClick) recommendationEngine.recordAffiliateClick(video)
                        else recommendationEngine.recordProductOpen(video)
                        rerankFuture()
                    }
                },
                onReplaySignal = {
                    if (creatorUserId == null) {
                        recommendationEngine.recordReplay(video)
                        rerankFuture()
                    }
                },
            )
        }

        floatingVideo?.let { floating ->
            FloatingVideoOnlyPlayer(
                floating = floating,
                foreground = appInForeground,
                onClose = { floatingVideo = null },
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 88.dp),
            )
        }
        if (pagerState.currentPage == pages.lastIndex && creatorUserId == null && topicQuery == null && !cleanScreen) {
            if (loadingMore) {
                CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(22.dp),
                    color = Color.White, strokeWidth = 2.dp)
            } else if (nextPageError != null) {
                TextButton(
                    onClick = { nextPageError = null; nextPageRetry++ },
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                        .padding(top = 58.dp, start = 24.dp, end = 24.dp)
                        .background(Color.Black.copy(alpha = .8f), RoundedCornerShape(14.dp)),
                ) { Text(nextPageError.orEmpty(), color = Color.White) }
            }
        }

        if (!cleanScreen) {
            onBack?.let { back ->
                IconButton(
                    onClick = back,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 4.dp, top = 4.dp)
                        .size(42.dp),
                ) {
                    Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(25.dp))
                }
            }

            if (onBack == null) {
                FeedLiveHeader(
                    onLive = onLive,
                    onSearch = onSearch,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .statusBarsPadding().padding(top = 4.dp),
                )
            }

            if (topicQuery != null) {
                TextButton(
                    onClick = onSearch,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                        .padding(start = 48.dp, end = 16.dp, top = 5.dp)
                        .background(Color.Black.copy(alpha = .62f), RoundedCornerShape(8.dp)),
                ) {
                    Icon(Icons.Default.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(topicQuery, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            (state.videoActionMessage ?: state.moderationMessage)?.let { message ->
                LaunchedEffect(message) {
                    delay(3_200)
                    if (state.videoActionMessage == message) viewModel.clearVideoActionMessage()
                    else viewModel.clearModerationMessage()
                }
                Text(
                    message,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = if (onBack == null) 64.dp else 18.dp, start = 58.dp, end = 58.dp)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
            }
        }
    }

    commentsVideoId?.let { videoId ->
        VideoCommentsSheet(
            viewModel = viewModel,
            videoId = videoId,
            creatorId = videos.firstOrNull { it.id == videoId }?.userId,
            highlight = activityComment.takeIf { videoId == startVideoId },
            onDismiss = { commentsVideoId = null },
            onLogin = onLogin,
            onCommentSent = {
                if (creatorUserId == null) {
                    videos.firstOrNull { it.id == videoId }?.let { commentedVideo ->
                        pagerScope.launch(Dispatchers.Default) {
                            recommendationEngine.recordComment(commentedVideo)
                        }
                    }
                }
            },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoFeedItem(
    ordinaryFeed: Boolean,
    video: SocialVideo,
    showFeedHeader: Boolean,
    viewModel: AfiliShopViewModel,
    isActive: Boolean,
    isAppForeground: Boolean,
    muteForFloatingVideo: Boolean,
    onPopOut: (Long, Float) -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    cleanScreen: Boolean,
    autoScrollEnabled: Boolean,
    onCleanScreenChange: (Boolean) -> Unit,
    onAutoScrollChange: (Boolean) -> Unit,
    onProfile: () -> Unit,
    onProduct: (String) -> Unit,
    onUseSound: () -> Unit,
    onOpenAudioVideo: (SocialVideo) -> Unit,
    onComments: () -> Unit,
    onReport: (String) -> Unit,
    onBlock: () -> Unit,
    onDelete: () -> Unit,
    onNotInterested: () -> Unit,
    onRequireLogin: () -> Unit,
    onPlaybackEnded: () -> Unit,
    onEngagedWatch: () -> Unit,
    isLeaving: Boolean,
    recommendationReason: String,
    onSeenLocally: () -> Unit,
    onLocalPlayback: (Long, Long) -> Unit,
    onWatchQuality: (Float, Boolean, Int, Boolean, Long, Long) -> Unit,
    onLikeSignal: (Boolean) -> Unit,
    onSaveSignal: (Boolean) -> Unit,
    onShareSignal: () -> Unit,
    onProductSignal: (Boolean) -> Unit,
    onReplaySignal: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val formatter = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    var viewerWarnings by remember(video.id, video.videoUrl) { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(video.id, video.videoUrl, isActive, isAppForeground) {
        if (!isActive || !isAppForeground) return@LaunchedEffect
        while (true) {
            try {
                viewerWarnings = viewModel.viewerVideoWarnings(video.id, video.videoUrl)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failed refresh must not clear an already received warning.
                // No notice is not a verdict that the video is safe.
            }
            delay(60_000L)
        }
    }
    val followViewer = state.user?.id
    val followCreator = video.userId
    var followingCreator by remember(followViewer, followCreator) { mutableStateOf<Boolean?>(null) }
    var followingPending by remember(followViewer, followCreator) { mutableStateOf(false) }
    val followScope = rememberCoroutineScope()
    LaunchedEffect(followViewer, followCreator, isActive, state.isFollowingPublicProfile, state.publicProfileId) {
        if (!isActive || followViewer == null || followCreator.isNullOrBlank() || followViewer == followCreator) return@LaunchedEffect
        if (followingPending) return@LaunchedEffect
        followingCreator = null
        try {
            val confirmed = viewModel.feedFollowingStatus(followViewer, followCreator)
            if (!followingPending) followingCreator = confirmed
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Unknown state is not permission to offer an unnecessary follow action.
            followingCreator = null
        }
    }
    val photoAlbum = remember(video.videoUrl) { PhotoAlbum.fromVideoUrl(video.videoUrl) }
    val viewerKey = state.user?.id
    val resumedPlayer = remember(viewerKey, video.id, video.videoUrl, ordinaryFeed) {
        if (ordinaryFeed && photoAlbum == null) viewModel.takeFeedPlayer(viewerKey, video) else null
    }
    val player = resumedPlayer ?: remember(viewerKey, video.id, video.videoUrl) {
        val renderersFactory = DefaultRenderersFactory(context.applicationContext)
            .setEnableDecoderFallback(true)
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setUserAgent("AfiliShop-Android")
        ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                if (photoAlbum != null) {
                    // JPEG pages render in Compose; the MP4 supplies only the shared audio.
                    trackSelectionParameters = trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
                }
                setMediaItem(MediaItem.fromUri(video.videoUrl))
                repeatMode = ExoPlayer.REPEAT_MODE_ONE
                playWhenReady = false
                prepare()
            }
    }

    val countOverride = state.videoCountOverrides[video.id]
    val liked = video.id in state.likedVideoIds
    val saved = video.id in state.savedVideoIds
    val likePending = video.id in state.pendingVideoLikeIds
    val savePending = video.id in state.pendingVideoSaveIds
    val likes = countOverride?.likesCount ?: video.likesCount ?: 0
    val comments = countOverride?.commentsCount ?: video.commentsCount ?: 0
    val saves = countOverride?.savesCount ?: video.savesCount ?: 0
    val shares = countOverride?.sharesCount ?: video.sharesCount
    val repostCount = state.videoRepostCounts[video.id]
    val views = countOverride?.viewsCount ?: video.viewsCount
    var paused by remember(video.id) { mutableStateOf(false) }
    var timelineScrubbing by remember(video.id) { mutableStateOf(false) }
    var showAudioPanel by remember(video.id) { mutableStateOf(false) }
    var pausedBeforeAudio by remember(video.id) { mutableStateOf(false) }
    if (showAudioPanel && isActive) {
        AudioDetailsSheet(
            video = video,
            userId = state.user?.id,
            onDismiss = { showAudioPanel = false; paused = pausedBeforeAudio },
            onUseAudio = { showAudioPanel = false; paused = true; onUseSound() },
            onOpenVideo = { selected ->
                showAudioPanel = false
                if (selected.id == video.id) paused = pausedBeforeAudio
                else { paused = true; onOpenAudioVideo(selected) }
            },
            onRequireLogin = { showAudioPanel = false; paused = true; onRequireLogin() },
        )
    }
    LaunchedEffect(isActive) { if (!isActive) showAudioPanel = false }
    var speed by remember(video.id) { mutableStateOf(1f) }
    var heartBurst by remember(video.id) { mutableStateOf(false) }
    var heartBurstNonce by remember(video.id) { mutableIntStateOf(0) }
    var showTapFeedback by remember(video.id) { mutableStateOf(false) }
    var mediaZoom by remember(video.id) { mutableStateOf(MediaZoom()) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val transformState = rememberTransformableState { zoomChange, pan, _ ->
        if (isActive) {
            mediaZoom = mediaZoom.transform(zoomChange, pan.x, pan.y, viewport.width, viewport.height)
        }
    }
    LaunchedEffect(mediaZoom.scale, isActive) {
        onZoomChanged(isActive && mediaZoom.scale > 1.01f)
    }
    DisposableEffect(video.id) { onDispose { onZoomChanged(false) } }
    var showActions by remember(video.id) { mutableStateOf(false) }
    var showShareSheet by remember(video.id, state.user?.id) { mutableStateOf(false) }
    var showReport by remember(video.id) { mutableStateOf(false) }
    var showBlock by remember(video.id) { mutableStateOf(false) }
    var showDelete by remember(video.id) { mutableStateOf(false) }
    var showPromotion by remember(video.id) { mutableStateOf(false) }
    var showWhy by remember(video.id) { mutableStateOf(false) }
    var infoMessage by remember(video.id) { mutableStateOf<String?>(null) }
    var showProductCard by remember(video.id) { mutableStateOf(false) }
    var playbackError by remember(video.id) { mutableStateOf(false) }
    var playerPlaying by remember(player) { mutableStateOf(player.isPlaying) }
    var firstVideoFrame by remember(player) { mutableStateOf(false) }
    val loadingPoster = remember(video.thumbnailUrl, video.coverUrl) {
        video.thumbnailUrl?.takeIf { it.isNotBlank() } ?: video.coverUrl?.takeIf { it.isNotBlank() }
    }
    var backgroundAudioEnabled by remember(video.id) { mutableStateOf(false) }
    var captionsAvailable by remember(video.id) { mutableStateOf(false) }
    var captionsEnabled by remember(video.id) { mutableStateOf(false) }
    var videoResizeMode by remember(video.id) { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    val currentOnEngagedWatch by rememberUpdatedState(onEngagedWatch)
    val currentOnWatchQuality by rememberUpdatedState(onWatchQuality)
    val currentOnLocalPlayback by rememberUpdatedState(onLocalPlayback)
    val currentOnSeenLocally by rememberUpdatedState(onSeenLocally)
    val currentIsActive by rememberUpdatedState(isActive)
    val currentIsForeground by rememberUpdatedState(isAppForeground)
    val currentOnReplaySignal by rememberUpdatedState(onReplaySignal)
    val currentOnPlaybackEnded by rememberUpdatedState(onPlaybackEnded)
    val currentAutoScrollEnabled by rememberUpdatedState(autoScrollEnabled && photoAlbum == null && !timelineScrubbing)
    val isOwner = state.user?.id != null && state.user?.id == video.userId
    val hasProduct = !video.productId.isNullOrBlank() || !video.productExternalUrl.isNullOrBlank()
    val productImage = video.productImage ?: video.product?.imageUrl
    val productTitle = video.productTitle ?: video.product?.title
    val productPrice = video.productPrice ?: video.product?.price
    val productDiscount = video.product?.discountPercentage?.takeIf { it > 0 }
    val soundLabel = video.soundTitle?.takeIf { it.isNotBlank() }
        ?: video.profile?.displayName?.takeIf { it.isNotBlank() }?.let { "Som original - $it" }
        ?: "Áudio original"

    var resumeOnce by remember(player) { mutableStateOf(resumedPlayer != null) }
    LaunchedEffect(player, isActive) {
        if (isActive) {
            paused = false
            if (!resumeOnce) player.seekTo(0)
            resumeOnce = false
            viewModel.refreshVideoInteractionCounts(video.id)
        } else {
            player.pause()
            mediaZoom = MediaZoom()
        }
    }
    LaunchedEffect(muteForFloatingVideo) { player.volume = if (muteForFloatingVideo) 0f else 1f }
    LaunchedEffect(player, paused, isActive, isAppForeground, backgroundAudioEnabled, timelineScrubbing) {
        if (isActive && !paused && !timelineScrubbing && (isAppForeground || backgroundAudioEnabled)) player.play() else player.pause()
    }
    LaunchedEffect(autoScrollEnabled, photoAlbum) {
        player.repeatMode = if (autoScrollEnabled && photoAlbum == null) ExoPlayer.REPEAT_MODE_OFF else ExoPlayer.REPEAT_MODE_ONE
    }
    LaunchedEffect(video.id, isActive, isAppForeground, hasProduct, cleanScreen) {
        showProductCard = false
        if (isActive && isAppForeground && hasProduct && !cleanScreen) {
            delay(1_000)
            showProductCard = true
        }
    }
    var nextImpressionId by rememberSaveable(video.id, state.user?.id) {
        mutableStateOf(UUID.randomUUID().toString())
    }
    var impression by remember(video.id, state.user?.id) { mutableStateOf<VideoPlaybackImpression?>(null) }
    val currentViewerId by rememberUpdatedState(state.user?.id)
    var priorMeaningfulImpressions by remember(video.id, state.user?.id) { mutableIntStateOf(0) }

    fun updateQualifiedView(playing: Boolean = player.isPlaying) {
        if (photoAlbum != null) return
        val active = impression ?: return
        val viewer = active.viewerId ?: return
        if (viewer != currentViewerId) return
        if (active.qualifiedView.update(SystemClock.elapsedRealtime(), playing, currentIsForeground, currentIsActive)) {
            viewModel.recordVideoView(video.id, active.id, active.qualifiedView.playedMs, viewer)
        }
    }

    LaunchedEffect(isActive, isAppForeground, paused) {
        updateQualifiedView()
    }

    fun submitEngagement(active: VideoPlaybackImpression, durationMs: Long, completed: Boolean, quickSkip: Boolean) {
        // The server fixes duration on the first write of an impression.
        val viewer = active.viewerId ?: return
        if (viewer != currentViewerId || viewer == video.userId || !active.viewStarted ||
            playbackError || durationMs !in 1_000L..3_600_000L) return
        if (active.engagementDurationMs == 0L) active.engagementDurationMs = durationMs
        viewModel.recordVideoEngagement(
            videoId = video.id,
            impressionId = active.id,
            watchTimeMs = active.watchTimeMs,
            videoDurationMs = active.engagementDurationMs,
            completed = completed,
            replayCount = active.replayCount,
            quickSkip = quickSkip,
            viewerId = viewer,
        )
        active.lastEngagementWatchMs = active.watchTimeMs
    }

    fun finishImpression() {
        val activeImpression = impression ?: return
        if (activeImpression.submitted) return
        updateQualifiedView()
        activeImpression.submitted = true

        // Buffering/error-only appearances are not quality sessions. Public view
        // and recommendation quality start only after real playback.
        if (!activeImpression.hadRealPlayback) {
            impression = null
            return
        }

        val durationMs = activeImpression.durationMs.takeIf { it > 0L }
            ?: player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: 0L
        val completionRate = if (durationMs > 0L) {
            (activeImpression.watchTimeMs.toDouble() / durationMs.toDouble())
                .coerceIn(0.0, 1.0)
                .toFloat()
        } else {
            0f
        }
        val completed = activeImpression.completed || completionRate >= 0.98f
        val quickSkip = !playbackError &&
            !completed &&
            activeImpression.watchTimeMs < 1_500L

        val meaningfulThresholdMs = if (durationMs > 0L) {
            (durationMs / 2L).coerceIn(1_500L, 5_000L)
        } else {
            3_000L
        }
        if (completed || activeImpression.watchTimeMs >= meaningfulThresholdMs) {
            priorMeaningfulImpressions = (priorMeaningfulImpressions + 1).coerceAtMost(100)
        }

        submitEngagement(activeImpression, activeImpression.engagementDurationMs.takeIf { it > 0L } ?: durationMs, completed, quickSkip)
        currentOnWatchQuality(
            completionRate,
            completed,
            activeImpression.replayCount,
            quickSkip,
            activeImpression.watchTimeMs,
            durationMs,
        )
        impression = null
    }

    LaunchedEffect(isLeaving) {
        if (isLeaving) finishImpression()
    }

    // One impression is created only when this page actually becomes active.
    // Returning later creates a new UUID; automatic replay keeps the same UUID.
    LaunchedEffect(video.id, isActive, state.user?.id) {
        if (isActive && currentViewerId != null) {
            if (impression == null) {
                impression = VideoPlaybackImpression(
                    id = nextImpressionId,
                    viewerId = currentViewerId,
                    replayCount = if (priorMeaningfulImpressions > 0) 1 else 0,
                    returnReplayPending = priorMeaningfulImpressions > 0,
                )
            }
        } else {
            finishImpression()
            // A genuine swipe away ends the exposure. Activity recreation keeps
            // nextImpressionId through rememberSaveable and therefore cannot
            // create another public view for the same exposure.
            nextImpressionId = UUID.randomUUID().toString()
        }
    }

    // Remember real local playback even for visitors, without creating a public
    // view or calling the backend. One write per active exposure, never per loop.
    var seenThisExposure by remember(video.id, state.user?.id, isActive) { mutableStateOf(false) }
    LaunchedEffect(video.id, state.user?.id, isActive, isAppForeground, paused, photoAlbum, playerPlaying) {
        if (!isActive || !isAppForeground || paused || seenThisExposure) return@LaunchedEffect
        if (photoAlbum != null) {
            delay(1_000)
        } else if (!playerPlaying) return@LaunchedEffect
        if (!currentIsActive || !currentIsForeground) return@LaunchedEffect
        seenThisExposure = true
        currentOnSeenLocally()
    }

    // Start the server challenge on real playback. Qualification happens only
    // after 3 seconds of foreground playing time in the tick loop below.
    LaunchedEffect(video.id, isActive, isAppForeground, paused, photoAlbum, impression?.id, playerPlaying) {
        if (photoAlbum == null && isActive && isAppForeground && !paused && playerPlaying) {
            val activeImpression = impression
            if (player.isPlaying && activeImpression != null && !activeImpression.viewStarted) {
                activeImpression.viewStarted = true
                activeImpression.hadRealPlayback = true
                currentOnLocalPlayback(0L, player.duration.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L)
                updateQualifiedView()
                activeImpression.viewerId?.takeIf { it == currentViewerId }?.let { viewer ->
                    viewModel.beginVideoView(video.id, activeImpression.id, viewer)
                }
                if (activeImpression.returnReplayPending && !activeImpression.replaySignaled) {
                    activeImpression.replaySignaled = true
                    currentOnReplaySignal()
                }
            }
        }
    }

    // Checkpoint cumulative real playing time at 5 seconds, then every 15 seconds.
    // Final submission uses the same impression. No per-second network events.
    LaunchedEffect(video.id, isActive, isAppForeground, paused, photoAlbum, impression?.id, playerPlaying) {
        if (photoAlbum == null && isActive && isAppForeground && !paused &&
            impression != null && playerPlaying) {
            var lastTick = SystemClock.elapsedRealtime()
            while (isActive && isAppForeground && !paused) {
                delay(250)
                val now = SystemClock.elapsedRealtime()
                val delta = (now - lastTick).coerceIn(0L, 500L)
                lastTick = now
                val activeImpression = impression ?: continue
                val playerDuration = player.duration
                if (playerDuration > 0L && playerDuration != C.TIME_UNSET) {
                    activeImpression.durationMs = playerDuration
                }
                updateQualifiedView()
                if (player.isPlaying) {
                    activeImpression.hadRealPlayback = true
                    activeImpression.watchTimeMs += delta
                    val previous = activeImpression.lastEngagementWatchMs
                    val target = if (previous < 0L) 5_000L else previous + 15_000L
                    if (activeImpression.watchTimeMs >= target) {
                        submitEngagement(
                            activeImpression,
                            activeImpression.engagementDurationMs.takeIf { it > 0L } ?: activeImpression.durationMs,
                            activeImpression.completed,
                            false,
                        )
                    }
                    currentOnLocalPlayback(activeImpression.watchTimeMs, activeImpression.durationMs)
                    val engagedTarget = activeImpression.durationMs
                        .takeIf { it > 0L }
                        ?.coerceAtMost(6_000L)
                        ?: 6_000L
                    if (!activeImpression.engagedRecorded &&
                        activeImpression.watchTimeMs >= engagedTarget
                    ) {
                        activeImpression.engagedRecorded = true
                        currentOnEngagedWatch()
                    }
                }
            }
        }
    }
    LaunchedEffect(video.id, isActive, isAppForeground, state.user?.id) {
        if (isActive && isAppForeground) viewModel.watchVideoCounts(video.id)
    }
    LaunchedEffect(speed) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(heartBurstNonce) {
        if (heartBurstNonce > 0) {
            heartBurst = true
            delay(620)
            heartBurst = false
        }
    }
    LaunchedEffect(showTapFeedback) {
        if (showTapFeedback) {
            delay(650)
            showTapFeedback = false
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playerPlaying = isPlaying
                updateQualifiedView(isPlaying)
            }

            override fun onRenderedFirstFrame() {
                firstVideoFrame = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                // The default fits the original frame; only an explicit pinch enlarges it.
                videoResizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            }

            override fun onTracksChanged(tracks: Tracks) {
                captionsAvailable = tracks.groups.any { it.type == C.TRACK_TYPE_TEXT }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) playbackError = false
                if (playbackState == Player.STATE_ENDED) {
                    impression?.completed = true
                    if (currentAutoScrollEnabled) currentOnPlaybackEnded()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                    // ExoPlayer REPEAT_MODE_ONE is an automatic loop. It confirms
                    // completion, but it must not be treated as a voluntary replay
                    // or create artificial recommendation/view inflation.
                    impression?.completed = true
                }
            }
        }
        player.addListener(listener)
        playerPlaying = player.isPlaying
        onDispose {
            finishImpression()
            player.removeListener(listener)
            if (ordinaryFeed && currentIsActive && photoAlbum == null) {
                viewModel.parkFeedPlayer(viewerKey, video, player)
            } else player.release()
        }
    }

    if (showReport) {
        ReportReasonDialog(
            title = "Denunciar este vídeo",
            onDismiss = { showReport = false },
            onReason = {
                showReport = false
                onReport(it)
            },
        )
    }
    if (showBlock) {
        ConfirmModerationDialog(
            title = "Bloquear esta conta?",
            message = "Você deixará de ver os vídeos desta pessoa. É possível desbloquear em Configurações e privacidade.",
            confirmLabel = "Bloquear",
            onDismiss = { showBlock = false },
            onConfirm = {
                showBlock = false
                onBlock()
            },
        )
    }
    if (showDelete) {
        ConfirmModerationDialog(
            title = "Excluir este vídeo?",
            message = "A publicação será removida do seu perfil e do feed. Essa ação só é liberada para o dono do vídeo.",
            confirmLabel = "Excluir",
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                onDelete()
            },
        )
    }
    if (showPromotion && isOwner) {
        VideoBoostReferenceScreen(
            videoId = video.id,
            onDismiss = { showPromotion = false },
            onPointsChanged = viewModel::loadPoints,
        )
    }
    if (showWhy) {
        InfoDialog(
            title = "Por que esta publicação?",
            message = recommendationReason,
            onDismiss = { showWhy = false },
        )
    }
    infoMessage?.let { message ->
        InfoDialog(title = "Vídeo", message = message, onDismiss = { infoMessage = null })
    }

    if (showActions) {
        VideoFeedActionsSheet(
            isOwner = isOwner,
            speed = speed,
            cleanScreen = cleanScreen,
            autoScrollEnabled = autoScrollEnabled,
            backgroundAudioEnabled = backgroundAudioEnabled,
            captionsAvailable = captionsAvailable,
            captionsEnabled = captionsEnabled,
            onDismiss = { showActions = false },
            onDelete = {
                showActions = false
                showDelete = true
            },
            onNotInterested = {
                showActions = false
                if (state.user == null) onRequireLogin() else onNotInterested()
            },
            onReport = {
                showActions = false
                if (state.user == null) onRequireLogin() else showReport = true
            },
            onSpeedChange = { speed = it },
            onCleanScreenChange = {
                onCleanScreenChange(it)
                showActions = false
            },
            onAutoScrollChange = onAutoScrollChange,
            onCaptionsClick = {
                if (!captionsAvailable) {
                    showActions = false
                    infoMessage = "Este vídeo não possui uma faixa de legenda disponível. Quando o vídeo trouxer legendas, esta opção permite ativá-las ou desativá-las."
                } else {
                    captionsEnabled = !captionsEnabled
                    player.trackSelectionParameters = player.trackSelectionParameters
                        .buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled)
                        .build()
                }
            },
            onPictureInPicture = {
                showActions = false
                if (photoAlbum != null || playbackError) {
                    infoMessage = "O pop-out está disponível para vídeos."
                } else {
                    val position = player.currentPosition.coerceAtLeast(0L)
                    player.pause()
                    onPopOut(position, player.playbackParameters.speed)
                }
            },
            onBackgroundAudioChange = { backgroundAudioEnabled = it },
            onWhyThisPost = {
                showActions = false
                showWhy = true
            },
        )
    }

    fun shareVideo() { if (state.user == null) onRequireLogin() else showShareSheet = true }

    if (showShareSheet) {
        VideoShareSheet(
            video = video, viewerId = state.user?.id, viewModel = viewModel,
            saved = saved, savePending = savePending, isOwner = isOwner,
            repostCount = repostCount,
            onPromote = {
                showShareSheet = false
                if (isOwner && viewModel.uiState.value.user?.id == video.userId &&
                    viewModel.requestAgeVerification("impulsionar vídeos")) {
                    showPromotion = true
                }
            },
            onDismiss = { showShareSheet = false },
            onLogin = { showShareSheet = false; onRequireLogin() },
            onShared = {
                viewModel.recordVideoShare(video.id, video)
                onShareSignal()
            },
            onSave = {
                if (state.user == null) { showShareSheet = false; onRequireLogin() }
                else if (!savePending) viewModel.toggleVideoSave(video.id, video) { confirmed ->
                    onSaveSignal(confirmed)
                }
            },
            onNotInterested = { showShareSheet = false; onNotInterested() },
            onReport = {
                showShareSheet = false
                if (state.user == null) onRequireLogin() else showReport = true
            },
        )
    }

    fun openProduct() {
        val productId = video.productId
        if (!productId.isNullOrBlank()) {
            onProductSignal(false)
            onProduct(productId)
            return
        }
        video.productExternalUrl?.takeIf(String::isNotBlank)?.let { external ->
            if (context.openHttpUrl(external)) onProductSignal(true)
            else infoMessage = "Não foi possível abrir o link deste produto."
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged {
                viewport = it
                mediaZoom = mediaZoom.transform(1f, 0f, 0f, it.width, it.height)
            }
    ) {
        if (photoAlbum == null) AndroidView(
            factory = {
                (LayoutInflater.from(it).inflate(R.layout.view_video_feed_player, null) as AfiliVideoPlayerView).apply {
                    useController = false
                    resizeMode = videoResizeMode
                    this.player = player
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    setBackgroundColor(android.graphics.Color.BLACK)
                    isClickable = false
                    isFocusable = false
                    setOnTouchListener { _, _ -> false }
                }
            },
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = mediaZoom.scale
                scaleY = mediaZoom.scale
                translationX = mediaZoom.x
                translationY = mediaZoom.y
            },
            // A parked ExoPlayer must not retain the previous Activity via PlayerView.
            onReset = null,
            onRelease = { it.player = null },
            update = {
                it.player = player
                it.useController = false
                it.isClickable = false
                it.isFocusable = false
                it.resizeMode = videoResizeMode
            },
        )

        // Use the existing cached cover only while the first real frame loads.
        // No indefinite shimmer, extra video download or animation over playback.
        if (photoAlbum == null && loadingPoster != null) {
            AnimatedVisibility(
                visible = !firstVideoFrame && !playbackError,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(160)),
            ) {
                AsyncImage(
                    model = loadingPoster,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }

        // Camada de gesto acima do AndroidView: garante que o player nativo não engula
        // o toque simples (pausar/continuar) nem o toque duplo (curtir + coração).
        val mediaGestures = Modifier.feedMediaGestures(
            gestureKey = listOf(video.id, state.user?.id, liked, likePending),
            transformState = transformState,
            canPan = { mediaZoom.scale > 1.01f },
            onTap = { paused = !paused; showTapFeedback = true },
            onDoubleTap = {
                if (state.user == null) onRequireLogin()
                else {
                    if (!socialInteractionAllowed(state.ageAccessStatus.socialFeaturesAllowed, state.isAdmin, BuildConfig.INTERNAL_ADMIN_PREVIEW)) {
                        viewModel.requestAgeVerification("curtir vídeos")
                    } else {
                        if (!liked && !likePending) {
                            viewModel.toggleVideoLike(video.id, video) { confirmed ->
                                onLikeSignal(confirmed)
                            }
                        }
                        heartBurstNonce += 1
                    }
                }
            },
            onLongPress = { showActions = true },
        )

        if (photoAlbum == null) {
            Box(modifier = mediaGestures)
        } else {
            PhotoAlbumCarousel(
                publicationId = video.id,
                imageUrls = photoAlbum.imageUrls,
                mediaGestures = mediaGestures,
                userScrollEnabled = mediaZoom.scale <= 1.01f,
                imageTransform = {
                    scaleX = mediaZoom.scale
                    scaleY = mediaZoom.scale
                    translationX = mediaZoom.x
                    translationY = mediaZoom.y
                },
            )
        }

        if (mediaZoom.scale > 1.01f) {
            TextButton(
                onClick = { mediaZoom = MediaZoom() },
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding()
                    .padding(start = 10.dp, top = 52.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(20.dp)),
            ) {
                Text("${String.format(Locale.ROOT, "%.1f", mediaZoom.scale)}× · Redefinir", color = Color.White)
            }
        }

        if (playbackError) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(if (photoAlbum == null) "Não foi possível carregar o vídeo." else "Não foi possível carregar o som.", color = Color.White)
                TextButton(
                    onClick = {
                        playbackError = false
                        player.prepare()
                        if (isActive && (isAppForeground || backgroundAudioEnabled) && !paused) player.play()
                    },
                ) { Text("Tentar novamente", color = Color.White) }
            }
        }

        androidx.compose.runtime.key(heartBurstNonce) {
            AnimatedVisibility(
                visible = heartBurst,
                enter = fadeIn() + scaleIn(initialScale = 0.35f),
                exit = fadeOut() + scaleOut(targetScale = 1.3f),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Icon(
                    Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF6A00),
                    modifier = Modifier.size(104.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = showTapFeedback && !cleanScreen,
            enter = fadeIn(animationSpec = tween(90)) + scaleIn(initialScale = 0.82f),
            exit = fadeOut(animationSpec = tween(180)) + scaleOut(targetScale = 1.08f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.48f)) {
                Icon(
                    imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (paused) "Reproduzir" else "Pausar",
                    tint = Color.White,
                    modifier = Modifier.padding(18.dp).size(42.dp),
                )
            }
        }

        if (!cleanScreen) {
            if (!showFeedHeader) Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 2.dp, end = 2.dp),
            ) {
                IconButton(onClick = { showActions = true }, modifier = Modifier.size(42.dp)) {
                    Icon(Icons.Default.MoreVert, "Mais ações", tint = Color.White, modifier = Modifier.size(25.dp))
                }
            }

            if (speed != 1f) {
                Text(
                    "${speed}x",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 14.dp, top = 18.dp)
                        .background(Color.Black.copy(alpha = 0.68f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = !cleanScreen,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(120)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0f to Color.Transparent,
                                0.44f to Color.Black.copy(alpha = 0.20f),
                                0.72f to Color.Black.copy(alpha = 0.52f),
                                1f to Color.Black.copy(alpha = 0.78f),
                            ),
                        ),
                    )
                    .padding(start = 14.dp, end = 8.dp, bottom = 14.dp, top = 110.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        val publicationLabel by produceState(
                            initialValue = videoPublicationLabel(video.createdAt),
                            key1 = video.createdAt,
                            key2 = isActive,
                        ) {
                            value = videoPublicationLabel(video.createdAt)
                            if (isActive && !video.createdAt.isNullOrBlank()) {
                                while (true) {
                                    delay(60_000L)
                                    value = videoPublicationLabel(video.createdAt)
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(
                                enabled = !video.userId.isNullOrBlank(),
                                onClick = onProfile,
                            ),
                        ) {
                            Text(
                                video.profile?.displayName ?: "Criador AfiliShop",
                                modifier = Modifier.weight(1f, fill = false),
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (video.profile?.isVerified == true) {
                                Icon(
                                    Icons.Default.Verified,
                                    contentDescription = "Perfil verificado",
                                    tint = Color(0xFF1687FF),
                                    modifier = Modifier.padding(start = 5.dp).size(17.dp),
                                )
                            }
                            publicationLabel?.let { label ->
                                Text(
                                    text = "· $label",
                                    color = Color.White.copy(alpha = 0.76f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                    fontWeight = FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 6.dp).widthIn(max = 120.dp),
                                )
                            }
                        }

                        if (isOwner) {
                            Text(
                                "${formatVideoViews(views)} visualizações",
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }

                        if (!video.promotionCampaignId.isNullOrBlank()) {
                            Spacer(Modifier.height(7.dp))
                            Text(
                                "Patrocinado",
                                color = Color.White.copy(alpha = 0.82f),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        if (viewerWarnings.isNotEmpty()) {
                            VideoViewerWarnings(
                                codes = viewerWarnings,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        if (!video.caption.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                video.caption,
                                color = Color.White,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }


                        AnimatedVisibility(
                            visible = showProductCard,
                            enter = fadeIn(
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                            ) + slideInVertically(
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                                initialOffsetY = { height -> height / 3 },
                            ) + scaleIn(
                                animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                                initialScale = 0.95f,
                            ),
                            exit = fadeOut(animationSpec = tween(140)) + slideOutVertically(
                                animationSpec = tween(140),
                                targetOffsetY = { height -> height / 4 },
                            ) + scaleOut(animationSpec = tween(140), targetScale = 0.98f),
                        ) {
                            Card(
                                onClick = ::openProduct,
                                modifier = Modifier.padding(top = 12.dp).widthIn(max = 320.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.94f)),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFFFF2E8)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!productImage.isNullOrBlank()) {
                                            AsyncImage(
                                                model = productImage,
                                                contentDescription = productTitle ?: "Produto",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop,
                                            )
                                        } else {
                                            Icon(Icons.Default.ShoppingBag, null, tint = Color(0xFFFF6A00))
                                        }
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(
                                            productTitle ?: "Ver produto",
                                            color = Color(0xFF111827),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        productPrice?.takeIf { it > 0 }?.let { price ->
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    formatter.format(price),
                                                    color = Color(0xFFFF6A00),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                productDiscount?.let { discount ->
                                                    Text(
                                                        "-${discount.roundToInt()}%",
                                                        color = Color(0xFF15803D),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(start = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        "Ver oferta",
                                        color = Color(0xFFFF6A00),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    VideoInteractionRail(
                        userId = video.userId,
                        avatarUrl = video.profile?.avatarUrl,
                        canOpenProfile = !video.userId.isNullOrBlank(),
                        showFollow = isActive && !followCreator.isNullOrBlank() &&
                            followViewer != followCreator && (followViewer == null || followingCreator == false),
                        followPending = followingPending,
                        onFollow = {
                            if (followViewer == null) onRequireLogin()
                            else if (followCreator != null && followViewer != followCreator &&
                                followingCreator == false && !followingPending) {
                                followingPending = true
                                followScope.launch {
                                    try {
                                        if (viewModel.followCreatorFromFeed(followViewer, followCreator)) {
                                            followingCreator = true
                                        }
                                    } finally {
                                        followingPending = false
                                    }
                                }
                            }
                        },
                        liked = liked,
                        saved = saved,
                        likePending = likePending,
                        savePending = savePending,
                        likes = likes,
                        comments = comments,
                        shares = shares,
                        saves = saves,
                        soundTitle = soundLabel,
                        onProfile = onProfile,
                        onLike = {
                            if (state.user == null) onRequireLogin()
                            else if (!likePending) {
                                viewModel.toggleVideoLike(video.id, video) { confirmed ->
                                    onLikeSignal(confirmed)
                                }
                            }
                        },
                        onComments = { if (state.user == null) onRequireLogin() else onComments() },
                        onMore = { showActions = true },
                        onShare = ::shareVideo,
                        onSave = {
                            if (state.user == null) onRequireLogin()
                            else if (!savePending) {
                                viewModel.toggleVideoSave(video.id, video) { confirmed ->
                                    onSaveSignal(confirmed)
                                }
                            }
                        },
                        onSound = {
                            pausedBeforeAudio = paused
                            paused = true
                            player.pause()
                            showAudioPanel = true
                        },
                    )
                }
            }
        }
        // Safety notices remain visible when the viewer hides the ordinary feed controls.
        if (cleanScreen && viewerWarnings.isNotEmpty()) {
            VideoViewerWarnings(viewerWarnings, Modifier.align(Alignment.BottomStart)
                .padding(start = 14.dp, end = 14.dp, bottom = 16.dp).widthIn(max = 320.dp))
        }
        // Topmost, narrow hit area above the bottom navigation: seek gestures
        // never go through to the pause/like layer under the video.
        if (photoAlbum == null && isActive && isAppForeground && !playbackError && !cleanScreen) {
            FeedPlaybackTimeline(
                player = player,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                onScrubbingChanged = { timelineScrubbing = it },
            )
        }
    }
}

/** Compact viewer-facing notices; a missing notice is never a safety verdict. */
@Composable
private fun VideoViewerWarnings(codes: Set<String>, modifier: Modifier = Modifier) {
    val notices = listOf(
        Triple("age_18", "18+", "Conteúdo para adultos"),
        Triple("dangerous_activity", "!", "Atividade perigosa · Não tente repetir. Risco de ferimentos."),
        Triple("sensitive_conflict", "!", "Conteúdo sensível · Pode conter violência."),
        Triple("ai_generated", "IA", "Gerado por inteligência artificial"),
        Triple("ai_suspected", "IA", "Possível conteúdo gerado por IA"),
    ).filter { it.first in codes && (it.first != "ai_suspected" || "ai_generated" !in codes) }
    if (notices.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        notices.forEach { (code, symbol, message) ->
            val background = when (code) {
                "age_18" -> Color(0xFF9F2828)
                "dangerous_activity" -> Color(0xFF9A5511)
                "sensitive_conflict" -> Color(0xFF6D3545)
                else -> Color(0xFF41454D)
            }
            Row(
                modifier = Modifier.widthIn(max = 320.dp)
                    .background(Color.Black.copy(alpha = 0.70f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(Modifier.size(23.dp, 18.dp)
                    .background(background, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                    if (code == "age_18") {
                        Text(symbol, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    } else {
                        val icon = when (code) {
                            "dangerous_activity" -> Icons.Default.Warning
                            "sensitive_conflict" -> Icons.Default.Shield
                            else -> Icons.Default.AutoAwesome
                        }
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
                Text(message, modifier = Modifier.weight(1f, fill = false),
                    color = Color.White, fontSize = 11.sp, lineHeight = 14.sp,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private data class FloatingFeedVideo(val video: SocialVideo, val position: Long, val speed: Float)

/** Only the video surface is floating; the rest of the feed stays full size. */
@Composable
private fun FloatingVideoOnlyPlayer(
    floating: FloatingFeedVideo,
    foreground: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFloatingHost() }
    val player = remember(floating) {
        val source = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(25_000)
            .setUserAgent("AfiliShop-Android")
        ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .build().apply {
                setMediaItem(MediaItem.fromUri(floating.video.videoUrl))
                seekTo(floating.position)
                setPlaybackSpeed(floating.speed)
                repeatMode = ExoPlayer.REPEAT_MODE_ONE
                prepare()
            }
    }
    DisposableEffect(player, activity) {
        onDispose {
            activity?.unregisterFloatingVideo(player)
            player.release()
        }
    }
    val systemPip = activity?.isFloatingVideoInSystemPip(player) == true
    LaunchedEffect(player, foreground, systemPip) {
        if (foreground || systemPip) player.play() else player.pause()
    }
    var controls by remember(floating) { mutableStateOf(false) }
    LaunchedEffect(controls) { if (controls) { delay(3_000); controls = false } }
    BackHandler { onClose() }
    Box(modifier.width(126.dp).aspectRatio(9f / 16f)
        .clip(RoundedCornerShape(12.dp)).background(Color.Black)
        .clipToBounds()) {
        AndroidView(
            factory = {
                (LayoutInflater.from(it).inflate(R.layout.view_video_feed_player, null) as AfiliVideoPlayerView).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    this.player = player
                    isClickable = false
                    isFocusable = false
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = {
                if (activity != null) activity.registerFloatingVideo(player, it)
                else if (it.player !== player) it.player = player
            },
        )
        Box(Modifier.fillMaxSize().pointerInput(floating) {
            detectTapGestures(onTap = { controls = !controls }, onLongPress = { controls = true })
        })
        if (controls && !systemPip) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).size(36.dp)
                    .background(Color.Black.copy(alpha = .6f), CircleShape),
            ) { Icon(Icons.Default.Close, "Fechar vídeo flutuante", tint = Color.White) }
        }
    }
}

private tailrec fun Context.findFloatingHost(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findFloatingHost()
    else -> null
}

private fun Context.shouldPrefetchAdjacentVideo(): Boolean {
    val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    if (activityManager?.isLowRamDevice == true) return false

    val connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
}

private fun compactCount(value: Int): String = when {
    value >= 1_000_000 -> String.format(Locale("pt", "BR"), "%.1f mi", value / 1_000_000.0)
    value >= 1_000 -> String.format(Locale("pt", "BR"), "%.1f mil", value / 1_000.0)
    else -> value.toString()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoCommentsSheet(
    creatorId: String?,
    highlight: String?,
    viewModel: AfiliShopViewModel,
    videoId: String,
    onDismiss: () -> Unit,
    onLogin: () -> Unit,
    onCommentSent: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var comment by remember(videoId) { mutableStateOf("") }
    var menuComment by remember { mutableStateOf<VideoComment?>(null) }
    var reportComment by remember { mutableStateOf<VideoComment?>(null) }
    var replyingTo by remember(videoId) { mutableStateOf<VideoComment?>(null) }
    var editingComment by remember(videoId) { mutableStateOf<VideoComment?>(null) }
    val focusRequester = remember(videoId) { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val comments = state.videoComments.takeIf { state.commentsForVideoId == videoId }.orEmpty()
    val byId = remember(comments) { comments.associateBy { it.id } }
    // Replies can target other replies. Keep each discussion under its original comment.
    val rootById = remember(byId) {
        byId.values.associate { item ->
            var root = item
            val seen = mutableSetOf(root.id)
            while (true) {
                val parent = byId[root.parentId] ?: break
                if (!seen.add(parent.id)) break
                root = parent
            }
            item.id to root.id
        }
    }
    val discussions = remember(comments, rootById) { comments.groupBy { rootById[it.id] } }
    var threadId by rememberSaveable(videoId) { mutableStateOf<String?>(null) }
    var newest by rememberSaveable(videoId) { mutableStateOf(false) }
    val notificationTarget = byId[highlight]
    var focusedNotification by rememberSaveable(videoId, highlight) {
        mutableStateOf(highlight != null && highlight != "open")
    }
    LaunchedEffect(focusedNotification, notificationTarget?.id) {
        if (focusedNotification && notificationTarget != null) {
            threadId = rootById[notificationTarget.id]?.takeIf { it != notificationTarget.id }
            replyingTo = notificationTarget
        }
    }
    val thread = byId[threadId]
    BackHandler(enabled = thread != null || focusedNotification) {
        focusedNotification = false
        threadId = null; replyingTo = null; editingComment = null; comment = ""
        keyboardController?.hide()
    }
    var shownLimit by remember(videoId, threadId, newest) { mutableIntStateOf(40) }
    val visibleComments = remember(discussions, newest, highlight, thread, focusedNotification, notificationTarget) {
        if (focusedNotification) {
            listOfNotNull(notificationTarget?.parentId?.let(byId::get), notificationTarget).distinctBy { it.id }
        } else if (thread != null) {
            listOf(thread) + discussions[thread.id].orEmpty()
                .filter { it.id != thread.id }
                .sortedWith(compareByDescending<VideoComment> { it.id == highlight }.thenBy { it.createdAt })
        } else {
            comments.filter { it.id == rootById[it.id] }.sortedWith(
                compareByDescending<VideoComment> { it.pinned }
                    .thenByDescending { it.id == rootById[highlight] }
                    .thenByDescending { if (newest) 0 else it.likesCount }
                    .thenByDescending { it.createdAt },
            )
        }
    }
    val mainList = rememberLazyListState()
    val listState = if (thread == null) mainList else key(thread.id) { rememberLazyListState() }

    reportComment?.let { selected ->
        ReportReasonDialog(
            title = "Denunciar comentário",
            onDismiss = { reportComment = null },
            onReason = { reason ->
                reportComment = null
                viewModel.reportVideoComment(selected.id, selected.userId, reason)
            },
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF111111),
        contentColor = Color.White,
        dragHandle = { Surface(color = Color(0xFF494949), shape = RoundedCornerShape(50)) { Spacer(Modifier.size(width = 34.dp, height = 4.dp)) } },
    ) {
        val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        val compactHeight = LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val panelFraction = when {
            compactHeight -> 0.84f
            typing -> 0.60f
            else -> 0.66f
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(panelFraction)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Box(Modifier.fillMaxWidth().height(54.dp)) {
                if (thread != null || focusedNotification) {
                    IconButton(onClick = {
                        focusedNotification = false
                        threadId = null
                        replyingTo = null
                        editingComment = null
                        comment = ""
                        keyboardController?.hide()
                    }, modifier = Modifier.align(Alignment.CenterStart)) {
                        Icon(Icons.Default.ArrowBack, "Voltar aos comentários")
                    }
                }
                Text(
                    if (focusedNotification) "Comentário" else if (thread == null) "Comentários" else "Respostas",
                    fontSize = 20.sp,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = if (thread == null && !focusedNotification) 16.dp else 52.dp),
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                ) { Icon(Icons.Default.Close, "Fechar comentários", tint = Color.White) }
            }

            if (focusedNotification) {
                TextButton(
                    onClick = {
                        focusedNotification = false
                        threadId = null
                        replyingTo = null
                    },
                    modifier = Modifier.padding(start = 8.dp),
                ) { Text("Ver todos os comentários", color = Color(0xFFFFA665)) }
            } else if (highlight == "open") {
                Text("Notificação antiga sem comentário vinculado.", color = Color(0xFFAAAAAA),
                    fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            when {
                state.isCommentsLoading && (comments.isEmpty() || focusedNotification && notificationTarget == null) -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                focusedNotification && notificationTarget == null -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Este comentário não está disponível.", color = Color(0xFFAAAAAA))
                }

                comments.isEmpty() -> Box(
                    Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) { Text("Seja o primeiro a comentar.", color = MaterialTheme.colorScheme.onSurfaceVariant) }

                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (thread == null && !focusedNotification) item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Principais" to false, "Mais recentes" to true).forEach { (label, value) ->
                                val chosen = newest == value
                                Surface(shape = RoundedCornerShape(8.dp),
                                    color = if (chosen) Color.White else Color(0xFF292929),
                                    modifier = Modifier.clickable { newest = value }) {
                                    Text(label, color = if (chosen) Color(0xFF111111) else Color.White,
                                        fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                                }
                            }
                        }
                    }
                    items(visibleComments.take(shownLimit), key = VideoComment::id) { item ->
                        if (item.id == highlight) Text("Comentário da notificação", color = Color(0xFFFFA665), fontSize = 12.sp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (focusedNotification && item.id == highlight) Color(0xFF302219) else Color.Transparent, RoundedCornerShape(10.dp))
                                .padding(
                                    start = if (thread != null && item.id != thread.id) 22.dp else 0.dp,
                                    top = 7.dp,
                                    bottom = 7.dp,
                                )
                                .drawBehind {
                                    if (thread != null && item.id != thread.id) {
                                        drawLine(Color(0xFF3C3C3C), Offset.Zero, Offset(0f, size.height), 1.dp.toPx())
                                    }
                                }
                                .padding(start = if (thread != null && item.id != thread.id) 8.dp else 0.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            ProfileFrameAvatar(
                                userId = item.userId,
                                avatarUrl = item.profile?.avatarUrl,
                                displayName = item.profile?.displayName,
                                modifier = Modifier.size(if (thread == null || item.id == thread.id) 32.dp else 26.dp),
                            )
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                if (item.pinned) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 5.dp)) {
                                        Icon(Icons.Default.PushPin, null, tint = Color(0xFFAAAAAA), modifier = Modifier.size(13.dp))
                                        Text("Fixado pelo criador", fontSize = 12.sp, color = Color(0xFFAAAAAA),
                                            modifier = Modifier.padding(start = 4.dp))
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        item.profile?.displayName ?: "Usuário AfiliShop",
                                        fontSize = 12.sp, color = Color(0xFFA8A8A8),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (item.profile?.isVerified == true) {
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = "Perfil verificado",
                                            tint = Color(0xFF1687FF),
                                            modifier = Modifier.padding(start = 4.dp).size(15.dp),
                                        )
                                    }
                                    Text(" · ${relativeTime(item.createdAt)}", fontSize = 12.sp, color = Color(0xFFA8A8A8), maxLines = 1)
                                }
                                if (item.userId == creatorId) Text("Criador do vídeo", fontSize = 11.sp, color = Color(0xFFFFAD70))
                                val parent = byId[item.parentId]
                                if (thread != null && parent != null && parent.id != thread.id) {
                                    Text("Respondendo a ${parent.profile?.displayName ?: "Usuário AfiliShop"}", fontSize = 12.sp, color = Color(0xFF9CCAFF))
                                }
                                Text(item.content, fontSize = 14.sp, lineHeight = 20.sp, color = Color.White)
                                if (item.editedAt != null) Text("Editado", fontSize = 12.sp)

                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = item.id !in state.pendingCommentIds) {
                                            if (state.user == null) onLogin() else viewModel.toggleVideoCommentLike(item.id)
                                        }.padding(horizontal = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Icon(if (item.liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                            if (item.liked) "Remover curtida" else "Curtir comentário",
                                            tint = Color.White, modifier = Modifier.size(18.dp))
                                        if (item.likesCount > 0) Text(compactCount(item.likesCount),
                                            color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(start = 5.dp))
                                    }
                                    if (item.extrasAvailable) IconButton(
                                        onClick = { if (state.user == null) onLogin() else viewModel.toggleVideoCommentDislike(item.id) },
                                        enabled = item.id !in state.pendingCommentIds,
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(if (item.disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                                            if (item.disliked) "Remover descurtida" else "Descurtir comentário",
                                            tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = {
                                        if (state.user == null) onLogin() else {
                                            if (editingComment != null) comment = ""
                                            editingComment = null
                                            threadId = rootById[item.id]
                                            replyingTo = item
                                            focusRequester.requestFocus()
                                            keyboardController?.show()
                                        }
                                    }, modifier = Modifier.size(44.dp)) {
                                        Icon(Icons.Default.ChatBubbleOutline, "Responder", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                    if (item.extrasAvailable && creatorId != null && state.user?.id == creatorId) {
                                        IconButton(
                                            onClick = { viewModel.toggleVideoCommentCreatorHeart(item.id) },
                                            enabled = state.pendingCommentIds.isEmpty(),
                                            modifier = Modifier.size(40.dp),
                                        ) {
                                            Icon(if (item.creatorHearted) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                if (item.creatorHearted) "Remover coração do criador" else "Dar coração do criador",
                                                tint = if (item.creatorHearted) Color(0xFFFF315C) else Color.White,
                                                modifier = Modifier.size(18.dp))
                                        }
                                    } else if (item.creatorHearted) {
                                        Icon(Icons.Default.Favorite, "Coração do criador", tint = Color(0xFFFF315C), modifier = Modifier.size(18.dp))
                                    }
                                }
                                val replyCount = discussions[item.id].orEmpty().size - 1
                                if (thread == null && replyCount > 0) {
                                    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { threadId = item.id }
                                        .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.width(17.dp).height(1.dp).background(Color(0xFF444444)))
                                        Text(if (replyCount == 1) "1 resposta" else "$replyCount respostas",
                                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White,
                                            modifier = Modifier.padding(start = 7.dp, end = 4.dp))
                                        Icon(Icons.Default.ChevronRight, "Ver respostas", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            if (state.user != null) {
                                Box {
                                    IconButton(onClick = { menuComment = item }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.MoreVert, "Ações do comentário")
                                    }
                                    androidx.compose.material3.DropdownMenu(
                                        expanded = menuComment?.id == item.id,
                                        onDismissRequest = { menuComment = null },
                                    ) {
                                        if (item.extrasAvailable && creatorId != null && state.user?.id == creatorId && item.parentId == null) {
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text(if (item.pinned) "Desafixar comentário" else "Fixar comentário") },
                                                leadingIcon = { Icon(Icons.Default.PushPin, null) },
                                                enabled = state.pendingCommentIds.isEmpty(),
                                                onClick = {
                                                    menuComment = null
                                                    viewModel.toggleVideoCommentPin(item.id)
                                                },
                                            )
                                        }
                                        if (state.user?.id == item.userId) {
                                            androidx.compose.material3.DropdownMenuItem(text = { Text("Editar") }, onClick = {
                                                menuComment = null
                                                replyingTo = null
                                                editingComment = item
                                                comment = item.content
                                                focusRequester.requestFocus()
                                            })
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Excluir") },
                                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                                onClick = {
                                                    menuComment = null
                                                    viewModel.deleteVideoComment(videoId, item.id)
                                                },
                                            )
                                        } else {
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Denunciar") },
                                                leadingIcon = { Icon(Icons.Default.Flag, null) },
                                                onClick = {
                                                    menuComment = null
                                                    reportComment = item
                                                },
                                            )
                                            androidx.compose.material3.DropdownMenuItem(
                                                text = { Text("Bloquear conta") },
                                                leadingIcon = { Icon(Icons.Default.Block, null) },
                                                onClick = {
                                                    menuComment = null
                                                    viewModel.blockCreator(item.userId)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (visibleComments.size > shownLimit) item {
                        TextButton(onClick = { shownLimit += 40 }, modifier = Modifier.fillMaxWidth()) {
                            Text("Ver mais comentários", color = Color.White)
                        }
                    }
                }
            }

            androidx.compose.material3.HorizontalDivider(color = Color(0xFF303030))
            state.videoActionMessage?.let { message ->
                Text(message, color = Color(0xFFFFAD70), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp))
            }
            if (state.user == null) {
                Button(
                    onClick = {
                        onDismiss()
                        onLogin()
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                ) { Text("Entrar para comentar") }
            } else {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                    editingComment?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Editando comentário", modifier = Modifier.weight(1f))
                            TextButton(onClick = { editingComment = null; comment = "" }) { Text("Cancelar") }
                        }
                    }
                    (replyingTo ?: thread.takeIf { editingComment == null })?.let { target ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Respondendo a ${target.profile?.displayName ?: "Usuário AfiliShop"}",
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { if (replyingTo == null || replyingTo?.id == thread?.id) threadId = null; replyingTo = null }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Close, "Cancelar resposta")
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProfileFrameAvatar(userId = state.user?.id, avatarUrl = state.profile?.avatarUrl,
                            displayName = state.profile?.displayName, modifier = Modifier.size(30.dp))
                        BasicTextField(
                            value = comment,
                            onValueChange = { comment = it.take(500) },
                            modifier = Modifier.weight(1f).focusRequester(focusRequester),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White, fontSize = 14.sp, lineHeight = 20.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                            singleLine = false, maxLines = 3,
                            decorationBox = { inner ->
                                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFF292929)).padding(horizontal = 13.dp, vertical = 12.dp)) {
                                    if (comment.isEmpty()) Text(if (thread == null) "Adicione um comentário…" else "Adicione uma resposta…",
                                        color = Color(0xFFAAAAAA), fontSize = 14.sp)
                                    inner()
                                }
                            },
                        )
                        if (comment.isNotBlank()) IconButton(
                            onClick = {
                                val text = comment.trim()
                                if (text.isNotEmpty()) {
                                    val editing = editingComment
                                    if (editing != null) {
                                        viewModel.editVideoComment(videoId, editing.id, text) { editingComment = null; comment = "" }
                                    } else viewModel.addVideoComment(videoId, text, replyingTo?.id ?: thread?.id) {
                                        onCommentSent()
                                        if (comment.trim() == text) {
                                            comment = ""
                                            replyingTo = null
                                        }
                                    }
                                }
                            },
                            enabled = comment.isNotBlank() && !state.isCommentSending,
                            modifier = Modifier.padding(start = 5.dp),
                        ) { Icon(Icons.Default.Send, "Enviar", tint = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportReasonDialog(
    title: String,
    onDismiss: () -> Unit,
    onReason: (String) -> Unit,
) {
    val reasons = listOf("Conta de menor de 13 anos", "Spam ou golpe", "Conteúdo impróprio", "Assédio", "Informação enganosa", "Outro")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                reasons.forEach { reason ->
                    TextButton(onClick = { onReason(reason) }, modifier = Modifier.fillMaxWidth()) {
                        Text(reason, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun ConfirmModerationDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun InfoDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Entendi") } },
    )
}

private class VideoPlaybackImpression(
    val id: String = UUID.randomUUID().toString(),
    val viewerId: String? = null,
    var engagementDurationMs: Long = 0L,
    var lastEngagementWatchMs: Long = -1L,
    var viewStarted: Boolean = false,
    var hadRealPlayback: Boolean = false,
    var engagedRecorded: Boolean = false,
    var watchTimeMs: Long = 0L,
    var durationMs: Long = 0L,
    var replayCount: Int = 0,
    var returnReplayPending: Boolean = false,
    var replaySignaled: Boolean = false,
    var completed: Boolean = false,
    var submitted: Boolean = false,
    val qualifiedView: QualifiedVideoPlayback = QualifiedVideoPlayback(),
)

private fun relativeTime(raw: String?): String {
    val instant = raw?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return "Agora"
    val duration = Duration.between(instant, Instant.now()).coerceAtLeast(Duration.ZERO)
    return when {
        duration.toDays() >= 1 -> "${duration.toDays()}d"
        duration.toHours() >= 1 -> "${duration.toHours()}h"
        duration.toMinutes() >= 1 -> "${duration.toMinutes()}min"
        else -> "Agora"
    }
}
