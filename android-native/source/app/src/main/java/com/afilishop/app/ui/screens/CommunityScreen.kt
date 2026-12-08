package com.afilishop.app.ui.screens

import com.afilishop.app.ui.components.ProfileFrameAvatar
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.afilishop.app.data.AccountSettingsRepository
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.model.NotificationItem
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import android.net.Uri
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

private val ChatOrange = Color(0xFFFF7A1A)
private val ChatBlack = InboxTokens.Background
private val ChatSurface = InboxTokens.Chip
private val ChatSurfaceSoft = ChatSurface
private val ChatMuted = InboxTokens.Secondary
private val ChatBorder = Color(0xFF2A2A32)
private val ChatPinned = Color(0xFF3A241A)
private val ChatGradient = Brush.horizontalGradient(listOf(Color(0xFFFF8A00), Color(0xFFFF6A00)))
private val ChatCardShape = RoundedCornerShape(20.dp)

internal enum class CommunityTab { ALL, UNREAD, REQUESTS, STARRED }

/** Render the inbox chrome before authorization, without revealing any private conversation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityAccessScreen(
    padding: PaddingValues,
    checking: Boolean,
    message: String?,
    onRetry: () -> Unit,
) {
    MessagingScaffold(
        padding = padding,
        containerColor = ChatBlack,
        topBar = {
            TopAppBar(
                modifier = Modifier.background(ChatBlack),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = { Text("Mensagens", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 34.sp)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(ChatSurfaceSoft).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = ChatMuted)
                Text("Pesquisar conversas...", Modifier.padding(start = 10.dp), color = ChatMuted)
            }
            Spacer(Modifier.height(12.dp))
            if (checking) {
                repeat(5) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(CircleShape).background(ChatSurfaceSoft))
                        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth(.46f).height(11.dp).clip(RoundedCornerShape(6.dp)).background(ChatSurfaceSoft))
                            Box(Modifier.fillMaxWidth(.78f).height(9.dp).clip(RoundedCornerShape(6.dp)).background(ChatSurfaceSoft))
                        }
                    }
                }
            } else {
                Text(message ?: "Confirme seu acesso para continuar.", color = ChatMuted, modifier = Modifier.padding(top = 16.dp))
                TextButton(onClick = onRetry) { Text("Continuar", color = ChatOrange) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onConversation: (String) -> Unit,
    refreshRequest: Int = 0,
    onActivityVideo: (String) -> Unit,
) {
    var showNewMessage by remember { mutableStateOf(false) }
    if (showNewMessage) {
        NewMessageScreen(
            padding = padding,
            onBack = { showNewMessage = false },
            onConversation = { conversationId ->
                showNewMessage = false
                onConversation(conversationId)
            },
        )
        return
    }

    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userId = state.user?.id
    var history by rememberSaveable(userId) { mutableStateOf(false) }
    var systemHistory by rememberSaveable(userId) { mutableStateOf(false) }
    val systemEvents = state.notifications.filter { userId != null && (it.userId == userId || it.isBroadcast) && it.type !in activityTypes && it.type !in setOf("message", "new_message") }.sortedByDescending { it.createdAt }
    val activity = state.notifications.filter { userId != null && it.userId == userId && it.type in activityTypes }
        .sortedByDescending { it.createdAt }
    val covers = remember(state.profileVideos, state.videos) {
        (state.videos + state.profileVideos).associate { it.id to it.thumbnailUrl }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, userId, refreshRequest) {
        if (userId == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refreshNotifications()
                delay(30_000L)
            }
        }
    }
    val fetchedCovers = remember(userId) { androidx.compose.runtime.mutableStateMapOf<String, String?>() }
    val feed = remember(context) { com.afilishop.app.data.VideoFeedRepository(context) }
    DisposableEffect(feed) { onDispose { feed.close() } }
    val visibleEvents = if (history) activity else activity.take(1)
    LaunchedEffect(userId, visibleEvents, covers, refreshRequest) {
        for (id in visibleEvents.mapNotNull { it.activityVideoId() }.distinct()) {
            if (covers[id] != null || fetchedCovers.containsKey(id)) continue
            try {
                fetchedCovers[id] = feed.loadVideoById(id, userId)?.thumbnailUrl
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Leave transient failures eligible for the next refresh.
            }
        }
    }
    if (systemHistory) {
        BackHandler { systemHistory = false }
        MessagingScaffold(padding = padding, containerColor = ChatBlack, topBar = {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { systemHistory = false }) { Text("Voltar") }
                Text("Notificações do sistema", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }) { inner ->
            if (systemEvents.isEmpty()) CommunityEmptyState("Nenhuma notificação do sistema")
            else LazyColumn(Modifier.fillMaxSize().padding(inner)) {
                items(systemEvents, key = { it.id }) { event ->
                    var expanded by remember(event.id) { mutableStateOf(false) }
                    InboxFixedRow(event.title, event.body.orEmpty(), event.createdAt, if (event.isRead) 0 else 1, InboxFixedKind.SYSTEM) {
                        viewModel.markNotificationRead(event.id)
                        expanded = true
                    }
                    if (expanded) AlertDialog(onDismissRequest = { expanded = false }, title = { Text(event.title) }, text = { Text(event.body.orEmpty()) },
                        confirmButton = { TextButton(onClick = { expanded = false }) { Text("Fechar") } })
                }
            }
        }
        return
    }
    if (history) {
        BackHandler { history = false }
        MessagingScaffold(padding = padding, containerColor = ChatBlack, topBar = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { history = false }) { Text("Voltar") }
                Text("Atividades AfiliShop", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }) { inner ->
            if (activity.isEmpty()) {
                ActivityEmptyState(Modifier.fillMaxSize().padding(inner))
            } else LazyColumn(Modifier.fillMaxSize().padding(inner)) {
                items(activity, key = { it.id }) { event ->
                    ActivityInboxRow(event.title, event.body.orEmpty(), event.createdAt, if (event.isRead) 0 else 1, event.activityVideoId()?.let { covers[it] ?: fetchedCovers[it] }) {
                        viewModel.markNotificationRead(event.id)
                        event.activityVideoId()?.let { id ->
                            val link = Uri.parse(event.link.orEmpty())
                            val comment = link.getQueryParameter("commentId") ?: link.getQueryParameter("comment_id") ?: link.getQueryParameter("comment") ?: ""
                            val suffix = if (event.type == "video_like") "" else "?activityComment=" + Uri.encode(comment.ifEmpty { "open" })
                            onActivityVideo("videos/" + Uri.encode(id) + suffix)
                        }
                    }
                }
            }
        }
        return
    }
    val repository = remember { CommunityRepository(context) }
    val scope = rememberCoroutineScope()
    val cachedConversations = remember(userId) {
        CommunityRepository.cachedConversations(userId)
    }
    var loading by remember(userId) { mutableStateOf(cachedConversations.isEmpty()) }
    var conversations by remember(userId) { mutableStateOf(cachedConversations) }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(CommunityTab.ALL) }
    var acceptingId by remember { mutableStateOf<String?>(null) }
    var deleteCandidate by remember { mutableStateOf<CommunityConversation?>(null) }
    var deletingId by remember { mutableStateOf<String?>(null) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val prefs = remember(context) { context.getSharedPreferences("afilishop_chat_preferences", android.content.Context.MODE_PRIVATE) }
    var favorites by remember(userId) { mutableStateOf(prefs.getStringSet("inbox-favorites-$userId", emptySet()).orEmpty().toSet()) }
    var actionTarget by remember { mutableStateOf<CommunityConversation?>(null) }
    var quickActions by remember { mutableStateOf(false) }
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    var showStatus by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val settings = remember(context) { AccountSettingsRepository(context) }
    var activityStatus by remember(userId) { mutableStateOf<Boolean?>(AccountSettingsRepository.cached(userId)?.activityStatusEnabled) }
    DisposableEffect(settings) { onDispose { settings.close() } }
    LaunchedEffect(userId) {
        if (userId != null) {
            runCatching { settings.load() }.onSuccess { activityStatus = it.activityStatusEnabled }
        }
    }
    BackHandler(showSearch) { showSearch = false; query = "" }

    DisposableEffect(repository) { onDispose { repository.close() } }

    LaunchedEffect(lifecycleOwner, userId, refreshRequest) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { repository.touchLastSeen() }

            // The account-scoped cache can become available while navigation is opening.
            val warmed = CommunityRepository.cachedConversations(userId)
            if (warmed.isNotEmpty()) {
                conversations = warmed
                loading = false
            }
            try {
                conversations = repository.loadConversations()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Do not replace a visible inbox with an empty list on transient failures.
            } finally {
                loading = false
            }

            launch {
                repository.observeConversationChanges()
                    .retryWhen { _, attempt ->
                        val waitMs = when (attempt) {
                            0L -> 1_000L
                            1L -> 2_000L
                            2L -> 5_000L
                            else -> 10_000L
                        }
                        delay(waitMs)
                        true
                    }
                    .catch { /* fallback periódico abaixo mantém a lista consistente */ }
                    .collect {
                        val refreshed = repository.loadConversations()
                        conversations = refreshed
                    }
            }

            while (true) {
                delay(30_000)
                val refreshed = repository.loadConversations()
                conversations = refreshed
            }
        }
    }

    val inboxConversations = conversations.filter {
        it.status == "accepted" || (it.status == "pending" && it.requestedBy == userId)
    }
    val requests = conversations.filter {
        it.status == "pending" && it.requestedBy != null && it.requestedBy != userId
    }
    val unreadConversations = inboxConversations.filter {
        it.unread > 0
    }
    val starredConversations = inboxConversations.filter { it.pinned || it.id in favorites }
    val source = when (selectedTab) {
        CommunityTab.ALL -> inboxConversations
        CommunityTab.UNREAD -> unreadConversations
        CommunityTab.REQUESTS -> requests
        CommunityTab.STARRED -> starredConversations
    }
    val filtered = source.filter { conversation ->
        val needle = query.trim().lowercase()
        needle.isBlank() ||
            conversation.otherProfile?.displayName.orEmpty().lowercase().contains(needle) ||
            conversation.lastMessagePreview.orEmpty().lowercase().contains(needle)
    }.sortedWith(compareByDescending<CommunityConversation> { it.pinned || it.id in favorites }.thenByDescending { it.lastMessageAt.orEmpty() })

    actionTarget?.let { target ->
        val isMuted = prefs.getBoolean("chat-muted-${target.id}", false)
        AlertDialog(
            onDismissRequest = { actionTarget = null },
            title = { Text(target.otherProfile?.displayName ?: "Conversa") },
            text = {
                Column {
                    if (!quickActions) {
                        TextButton(onClick = {
                            actionTarget = null
                            scope.launch {
                                if (repository.setConversationPinned(target.id, !target.pinned)) {
                                    conversations = conversations.map { if (it.id == target.id) it.copy(pinned = !target.pinned) else it }
                                } else snackbar.showSnackbar("Não foi possível alterar a conversa fixada.")
                            }
                        }) { Text(if (target.pinned) "Desafixar" else "Fixar") }
                        TextButton(onClick = {
                            val next = if (target.id in favorites) favorites - target.id else favorites + target.id
                            favorites = next
                            prefs.edit().putStringSet("inbox-favorites-$userId", next).apply()
                            actionTarget = null
                        }) { Text(if (target.id in favorites) "Remover dos favoritos" else "Favoritar") }
                    }
                    TextButton(onClick = {
                        prefs.edit().putBoolean("chat-muted-${target.id}", !isMuted).apply()
                        actionTarget = null
                    }) { Text(if (isMuted) "Ativar notificações" else "Silenciar") }
                    TextButton(onClick = { actionTarget = null; deleteError = null; deleteCandidate = target }) { Text("Excluir", color = InboxTokens.Badge) }
                }
            },
            confirmButton = { TextButton(onClick = { actionTarget = null }) { Text("Cancelar") } },
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = {
                if (deletingId == null) {
                    deleteCandidate = null
                    deleteError = null
                }
            },
            containerColor = ChatSurfaceSoft,
            titleContentColor = Color.White,
            textContentColor = ChatMuted,
            title = { Text("Excluir conversa?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "A conversa sai da sua lista. Se chegar uma nova mensagem, ela pode aparecer novamente.",
                    )
                    Text(
                        "Registros necessários para segurança, denúncias e moderação podem ser preservados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    deleteError?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = deletingId == null,
                    onClick = {
                        deletingId = target.id
                        deleteError = null
                        scope.launch {
                            if (repository.hideConversation(target.id)) {
                                conversations = conversations.filterNot { it.id == target.id }
                                deleteCandidate = null
                            } else {
                                deleteError = "Não foi possível excluir a conversa agora. Tente novamente."
                            }
                            deletingId = null
                        }
                    },
                ) {
                    Text(if (deletingId == target.id) "Excluindo…" else "Excluir", color = ChatOrange)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = deletingId == null,
                    onClick = {
                        deleteCandidate = null
                        deleteError = null
                    },
                ) {
                    Text("Cancelar", color = Color.White)
                }
            },
        )
    }

    MessagingScaffold(
        padding = padding,
        containerColor = ChatBlack,
        topBar = {
            InboxHeader(
                activityStatus = activityStatus,
                onAdd = { showNewMessage = true },
                onSearch = { showSearch = !showSearch; if (!showSearch) query = "" },
                onStatus = { showStatus = true },
                onOptions = { showOptions = true },
                statusMenu = {
                    DropdownMenu(expanded = showStatus, onDismissRequest = { showStatus = false }) {
                        listOf(true to "Ativo", false to "Ocultar status").forEach { (enabled, label) ->
                            DropdownMenuItem(text = { Text(label + if (activityStatus == enabled) " ✓" else "") }, onClick = {
                                showStatus = false
                                scope.launch {
                                    if (settings.setActivityStatus(enabled)) activityStatus = enabled
                                    else snackbar.showSnackbar("Não foi possível alterar seu status.")
                                }
                            })
                        }
                    }
                },
                optionsMenu = {
                    DropdownMenu(expanded = showOptions, onDismissRequest = { showOptions = false }) {
                        DropdownMenuItem(text = { Text("Marcar tudo como lido") }, onClick = {
                            showOptions = false
                            scope.launch {
                                val confirmed = mutableSetOf<String>()
                                for (target in unreadConversations) if (repository.markRead(target.id)) confirmed.add(target.id)
                                conversations = conversations.map { if (it.id in confirmed) it.copy(unread = 0) else it }
                                viewModel.markAllNotificationsRead()
                            }
                        })
                        DropdownMenuItem(text = { Text("Configurações de mensagens") }, onClick = { showOptions = false; onActivityVideo("settings") })
                    }
                },
            )
        },
    ) { inner ->
        Column(Modifier.fillMaxSize().background(ChatBlack).padding(inner).consumeWindowInsets(inner)) {
            if (showSearch) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(80) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    singleLine = true, leadingIcon = { Icon(Icons.Default.Search, null, tint = ChatMuted) },
                    placeholder = { Text("Pesquisar conversas...", color = ChatMuted) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = ChatSurface, unfocusedContainerColor = ChatSurface,
                        focusedBorderColor = InboxTokens.SelectedText, unfocusedBorderColor = ChatSurface,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = InboxTokens.SelectedText),
                )
            }
            CommunityFilters(selectedTab, inboxConversations.size, unreadConversations.size, requests.size) { selectedTab = it }
            val unreadActivity = activity.count { !it.isRead }
            val unreadSystem = systemEvents.count { !it.isRead }
            val showActivity = query.isBlank() && (selectedTab == CommunityTab.ALL || selectedTab == CommunityTab.UNREAD && unreadActivity > 0)
            val showSystem = query.isBlank() && (selectedTab == CommunityTab.ALL || selectedTab == CommunityTab.UNREAD && unreadSystem > 0)
            val showSupport = query.isBlank() && selectedTab == CommunityTab.ALL
            val starred = filtered.filter { it.pinned || it.id in favorites }
            val others = filtered.filterNot { it.pinned || it.id in favorites }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    if (!refreshing) {
                        refreshing = true
                        scope.launch {
                            try {
                                conversations = repository.loadConversations()
                                viewModel.refreshNotifications()
                            } finally { refreshing = false }
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                if (loading) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        repeat(5) {
                            Row(Modifier.fillMaxWidth().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(ChatSurface))
                                Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.fillMaxWidth(.46f).height(11.dp).clip(RoundedCornerShape(6.dp)).background(ChatSurface))
                                    Box(Modifier.fillMaxWidth(.78f).height(9.dp).clip(RoundedCornerShape(6.dp)).background(ChatSurface))
                                }
                            }
                        }
                    }
                } else {
                    val empty = filtered.isEmpty() && !showActivity && !showSystem && !showSupport
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 4.dp)) {
                        if (showActivity) item(key = "activity") {
                            val latest = activity.firstOrNull()
                            InboxFixedRow("Atividade e novos seguidores", latest?.let { listOfNotNull(it.title, it.body).joinToString(" · ") }
                                ?: "Curtidas, comentários e novos seguidores", latest?.createdAt, unreadActivity, InboxFixedKind.ACTIVITY) { history = true }
                        }
                        fun androidx.compose.foundation.lazy.LazyListScope.conversationItems(rows: List<CommunityConversation>) {
                            items(rows, key = { it.id }) { conversation ->
                                ConversationRow(
                                    conversation = conversation, currentUserId = userId,
                                    requestMode = selectedTab == CommunityTab.REQUESTS, accepting = acceptingId == conversation.id,
                                    onOpen = {
                                        conversations = conversations.map { if (it.id == conversation.id) it.copy(unread = 0) else it }
                                        repository.markOpened(userId, conversation.id)
                                        onConversation(conversation.id)
                                    },
                                    onAccept = {
                                        acceptingId = conversation.id
                                        scope.launch {
                                            try {
                                                if (repository.acceptConversation(conversation.id)) {
                                                    conversations = repository.loadConversations()
                                                    selectedTab = CommunityTab.ALL
                                                }
                                            } finally { acceptingId = null }
                                        }
                                    },
                                    onLongPress = { quickActions = false; actionTarget = conversation },
                                    favorite = conversation.id in favorites,
                                    onSwipe = { quickActions = true; actionTarget = conversation },
                                )
                            }
                        }
                        conversationItems(starred)
                        if (showSystem) item(key = "system") {
                            val latest = systemEvents.firstOrNull()
                            InboxFixedRow("Notificações do sistema", latest?.body?.takeIf { it.isNotBlank() } ?: latest?.title ?: "Novidades e atualizações do AfiliShop",
                                latest?.createdAt, unreadSystem, InboxFixedKind.SYSTEM) { systemHistory = true }
                        }
                        if (showSupport) item(key = "support") {
                            InboxFixedRow("Suporte AfiliShop", "Ajuda e configurações da conta", null, 0, InboxFixedKind.SUPPORT) { onActivityVideo("settings") }
                        }
                        conversationItems(others)
                        if (empty) item(key = "empty") {
                            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                Text(when {
                                    query.isNotBlank() -> "Nenhuma conversa encontrada"
                                    selectedTab == CommunityTab.UNREAD -> "Você leu todas as mensagens"
                                    selectedTab == CommunityTab.REQUESTS -> "Nenhuma solicitação pendente"
                                    selectedTab == CommunityTab.STARRED -> "Nenhuma conversa com estrela"
                                    else -> "Nenhuma mensagem ainda"
                                }, color = ChatMuted)
                            }
                        }
                    }
                }
            }
            SnackbarHost(snackbar)
        }
    }
}

@Composable
private fun ChatFilterChip(text: String, count: Int, selected: Boolean, onClick: () -> Unit, chevron: Boolean = false) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(if (selected) InboxTokens.SelectedBackground else InboxTokens.Chip)
            .clickable(onClick = onClick).height(36.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(if (count > 0) "$text $count" else text, color = if (selected) InboxTokens.SelectedText else Color.White,
            fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1)
        if (chevron) Icon(Icons.Default.ChevronRight, null, tint = if (selected) InboxTokens.SelectedText else InboxTokens.Secondary, modifier = Modifier.size(19.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(
    conversation: CommunityConversation,
    currentUserId: String?,
    requestMode: Boolean,
    accepting: Boolean,
    onOpen: () -> Unit,
    onAccept: () -> Unit,
    onLongPress: () -> Unit = {},
    favorite: Boolean = false,
    onSwipe: () -> Unit = onLongPress,
) {
    val profile = conversation.otherProfile
    val meSentLast = currentUserId != null && conversation.lastMessageSender == currentUserId
    val unread = conversation.unread > 0
    val time = communityTimeAgo(conversation.lastMessageAt)
    val starred = conversation.pinned || favorite
    val preview = when {
        requestMode -> "Quer conversar com você"
        meSentLast && time.isNotBlank() -> "Enviado há $time"
        meSentLast -> "Mensagem enviada"
        else -> inboxPreview(conversation.lastMessagePreview)
    }
    Box(Modifier.fillMaxWidth()
        .testTag("conversation-row-" + conversation.id)
        .pointerInput(conversation.id) {
            var drag = 0f
            detectHorizontalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { if (kotlin.math.abs(drag) > 64.dp.toPx()) onSwipe() },
            ) { change, amount -> change.consume(); drag += amount }
        }
        .combinedClickable(onClick = { if (requestMode) onAccept() else onOpen() }, onLongClick = onLongPress)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(52.dp)) {
                ProfileFrameAvatar(userId = profile?.id, avatarUrl = profile?.avatarUrl, displayName = profile?.displayName, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(profile?.displayName ?: "Usuário AfiliShop", color = Color.White,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal, fontSize = 17.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("conversation-name-" + conversation.id))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(preview, color = if (unread) Color.White else ChatMuted,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!meSentLast && time.isNotBlank()) Text(" · $time", color = ChatMuted, fontSize = 14.sp,
                        fontWeight = FontWeight.Normal, maxLines = 1, modifier = Modifier.testTag("conversation-time-" + conversation.id))
                }
                if (requestMode) TextButton(onClick = onAccept, enabled = !accepting) { Text(if (accepting) "Aceitando…" else "Aceitar", color = InboxTokens.SelectedText) }
            }
            if (unread) InboxUnreadBadge(conversation.unread)
            else Spacer(Modifier.width(22.dp))
        }
        if (starred) Icon(Icons.Default.Star, "Com estrela", tint = InboxTokens.Star,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 1.dp).size(13.dp))
    }
}

@Composable
private fun CommunityEmptyState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize().background(ChatBlack),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 72.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(ChatSurface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Inbox, null, tint = ChatOrange, modifier = Modifier.size(34.dp))
            }
            Text(message, color = ChatMuted, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun isCommunityOnline(lastSeen: String?): Boolean {
    if (lastSeen.isNullOrBlank()) return false
    return runCatching {
        val instant = OffsetDateTime.parse(lastSeen).toInstant()
        ChronoUnit.SECONDS.between(instant, Instant.now()) in 0..90
    }.getOrDefault(false)
}

private fun communityTimeAgo(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(value).toInstant()
        val minutes = ChronoUnit.MINUTES.between(instant, Instant.now()).coerceAtLeast(0)
        when {
            minutes < 1 -> "agora"
            minutes < 60 -> "${minutes}m"
            minutes < 1_440 -> "${minutes / 60}h"
            minutes < 2_880 -> "1 dia"
            minutes < 10_080 -> "${minutes / 1_440} dias"
            else -> DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault()).format(instant)
        }
    }.getOrDefault("")
}


@Composable
internal fun CommunityFilters(
    selectedTab: CommunityTab, acceptedUnreadCount: Int, unreadCount: Int, requestsCount: Int,
    onTab: (CommunityTab) -> Unit,
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChatFilterChip("Principal", acceptedUnreadCount, selectedTab == CommunityTab.ALL, { onTab(CommunityTab.ALL) })
        ChatFilterChip("Solicitações", requestsCount, selectedTab == CommunityTab.REQUESTS, { onTab(CommunityTab.REQUESTS) }, chevron = true)
        ChatFilterChip("Não lidas", unreadCount, selectedTab == CommunityTab.UNREAD, { onTab(CommunityTab.UNREAD) })
        ChatFilterChip("Com estrela", 0, selectedTab == CommunityTab.STARRED, { onTab(CommunityTab.STARRED) })
    }
}

private val activityTypes = setOf("video_like", "video_comment", "video_reply", "follow", "new_follower", "follower", "video_save", "profile_like")

private fun NotificationItem.activityVideoId(): String? {
    val uri = Uri.parse(link ?: return null)
    if (!uri.isHierarchical) return null
    return uri.getQueryParameter("v") ?: uri.getQueryParameter("videoId") ?: uri.getQueryParameter("video_id")
        ?: uri.pathSegments.takeIf { it.firstOrNull() in setOf("videos", "video") }?.getOrNull(1)
}

/** The approved mascot is packaged locally, requiring no network request. */
@Composable
private fun ActivityEmptyState(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val mascot = remember(context) {
        runCatching {
            val encoded = context.assets.open("activity_mascot.webp.b64").bufferedReader().use { it.readText() }
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    val background = Color(0xFF0E0D0F)
    BoxWithConstraints(
        modifier = modifier.background(background),
        contentAlignment = Alignment.Center,
    ) {
        val artworkWidth = minOf(maxWidth * .78f, maxHeight * .54f, 310.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            mascot?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.width(artworkWidth).aspectRatio(260f / 233f)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    0f to Color.Transparent, .09f to Color.White,
                                    .91f to Color.White, 1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0f to Color.Transparent, .08f to Color.White,
                                    .92f to Color.White, 1f to Color.Transparent,
                                ),
                                blendMode = BlendMode.DstIn,
                            )
                        },
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = "Ainda não há atividades\npor aqui",
                color = Color(0xFFF7F5F6),
                fontSize = 24.sp,
                lineHeight = 29.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(13.dp))
            Canvas(Modifier.width(68.dp).height(10.dp)) {
                val curve = Path().apply {
                    moveTo(0f, size.height * .80f)
                    quadraticTo(size.width * .55f, -size.height * .18f, size.width, size.height * .27f)
                }
                drawPath(curve, color = ChatOrange, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            Spacer(Modifier.height(15.dp))
            Text(
                text = "Quando alguém curtir ou comentar seus vídeos, tudo vai aparecer aqui.",
                color = Color(0xFFB9B9C1),
                fontSize = 16.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ActivityInboxRow(title: String, preview: String, time: String?, unread: Int, cover: String?, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 3.dp)
        .clip(ChatCardShape).background(ChatSurface).clickable(onClick = open).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(ChatGradient), contentAlignment = Alignment.Center) {
            AsyncImage(com.afilishop.app.R.drawable.activity_astronaut, null,
                Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(preview, color = ChatMuted, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!time.isNullOrBlank() || unread > 0) Column(horizontalAlignment = Alignment.End) {
            Text(communityTimeAgo(time), color = ChatMuted, style = MaterialTheme.typography.labelSmall)
            if (unread > 0) Text(unread.toString(), Modifier.background(ChatOrange, CircleShape).padding(horizontal = 6.dp), color = Color.Black)
        }
        if (!cover.isNullOrBlank()) AsyncImage(cover, "Capa do vídeo", Modifier.size(38.dp, 48.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
    }
}
