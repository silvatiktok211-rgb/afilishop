package com.afilishop.app.ui.screens

import com.afilishop.app.ui.components.ProfileFrameAvatar
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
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

private val ChatOrange = Color(0xFFFF6A00)
private val ChatBlack = Color(0xFF100F10)
private val ChatSurface = Color(0xFF111318)
private val ChatSurfaceSoft = Color(0xFF242123)
private val ChatMuted = Color(0xFFA7ABB3)

internal enum class CommunityTab { ALL, UNREAD, REQUESTS }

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
    if (history) {
        BackHandler { history = false }
        MessagingScaffold(padding = padding, containerColor = ChatBlack, topBar = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { history = false }) { Text("Voltar") }
                Text("Atividades AfiliShop", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }) { inner ->
            LazyColumn(Modifier.fillMaxSize().padding(inner)) {
                if (activity.isEmpty()) item { Text("As curtidas e os comentários nos seus vídeos aparecem aqui.", Modifier.padding(16.dp), color = ChatMuted) }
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

    DisposableEffect(repository) { onDispose { repository.close() } }

    LaunchedEffect(lifecycleOwner, userId, refreshRequest) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { repository.touchLastSeen() }

            val initial = repository.loadConversations()
            conversations = initial
            loading = false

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
        it.unread > 0 && it.lastMessageSender != userId
    }
    val source = when (selectedTab) {
        CommunityTab.ALL -> inboxConversations
        CommunityTab.UNREAD -> unreadConversations
        CommunityTab.REQUESTS -> requests
    }
    val filtered = source.filter { conversation ->
        val needle = query.trim().lowercase()
        needle.isBlank() ||
            conversation.otherProfile?.displayName.orEmpty().lowercase().contains(needle) ||
            conversation.lastMessagePreview.orEmpty().lowercase().contains(needle)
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
            TopAppBar(
                modifier = Modifier.background(Brush.horizontalGradient(listOf(Color(0xFF472B1C), ChatBlack, Color(0xFF211916)))),
                windowInsets = WindowInsets(0, 0, 0, 0),
                title = {
                    Text(
                        "Mensagens",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    Surface(
                        onClick = { showNewMessage = true },
                        shape = RoundedCornerShape(13.dp),
                        color = ChatSurfaceSoft,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(42.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Nova mensagem",
                                tint = ChatOrange,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatBlack)
                .padding(inner)
                .consumeWindowInsets(inner),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(80) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, null, tint = ChatMuted) },
                placeholder = { Text("Pesquisar conversas...", color = ChatMuted) },
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ChatSurfaceSoft,
                    unfocusedContainerColor = ChatSurfaceSoft,
                    focusedBorderColor = ChatOrange,
                    unfocusedBorderColor = Color(0xFF30343C),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = ChatOrange,
                ),
            )

            CommunityFilters(
                selectedTab = selectedTab,
                acceptedUnreadCount = inboxConversations.sumOf { if (it.lastMessageSender != userId) it.unread else 0 },
                unreadCount = unreadConversations.size, requestsCount = requests.size,
                onTab = { selectedTab = it },
            )

            val unreadActivity = activity.count { !it.isRead }
            if ((selectedTab == CommunityTab.ALL || selectedTab == CommunityTab.UNREAD && unreadActivity > 0) &&
                "Atividades AfiliShop".contains(query.trim(), ignoreCase = true)) {
                val latest = activity.firstOrNull()
                ActivityInboxRow("Atividades AfiliShop", latest?.let { listOfNotNull(it.title, it.body).joinToString(" · ") }
                    ?: "Curtidas e comentários nos seus vídeos", latest?.createdAt, unreadActivity,
                    latest?.activityVideoId()?.let { covers[it] ?: fetchedCovers[it] }) { history = true }
            }
            Spacer(Modifier.height(4.dp))

            when {
                loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(top = 48.dp),
                        color = ChatOrange,
                    )
                }

                filtered.isEmpty() -> CommunityEmptyState(
                    message = when {
                        query.isNotBlank() -> "Nenhuma conversa encontrada"
                        selectedTab == CommunityTab.UNREAD -> "Você leu todas as mensagens"
                        selectedTab == CommunityTab.REQUESTS -> "Nenhuma solicitação pendente"
                        else -> "Suas conversas aparecerão aqui"
                    },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    items(filtered, key = { it.id }) { conversation ->
                        ConversationRow(
                            conversation = conversation,
                            currentUserId = userId,
                            requestMode = selectedTab == CommunityTab.REQUESTS,
                            accepting = acceptingId == conversation.id,
                            onOpen = {
                                conversations = conversations.map { if (it.id == conversation.id) it.copy(unread = 0) else it }
                                repository.markOpened(userId, conversation.id)
                                onConversation(conversation.id)
                            },
                            onAccept = {
                                acceptingId = conversation.id
                                scope.launch {
                                    if (repository.acceptConversation(conversation.id)) {
                                        conversations = repository.loadConversations()
                                        selectedTab = CommunityTab.ALL
                                    }
                                    acceptingId = null
                                }
                            },
                            onLongPress = {
                                deleteError = null
                                deleteCandidate = conversation
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatFilterChip(
    text: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color(0xFF944417) else ChatSurfaceSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
        )
        if (count > 0) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) Color.White else ChatOrange),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (count > 99) "99" else count.toString(),
                    color = if (selected) ChatOrange else Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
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
) {
    val profile = conversation.otherProfile
    val online = isCommunityOnline(profile?.lastSeenAt)
    val meSentLast = conversation.lastMessageSender == currentUserId
    val unread = conversation.unread > 0 && !meSentLast

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .then(if (conversation.pinned) Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF392A24), Color(0xFF211A18))))
                .border(1.dp, Color(0xFF70503B), RoundedCornerShape(16.dp)) else Modifier)
            .testTag("conversation-row-" + conversation.id)
            .combinedClickable(
                onClick = { if (!requestMode) onOpen() },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.size(54.dp)) {
            ProfileFrameAvatar(
                userId = profile?.id,
                avatarUrl = profile?.avatarUrl,
                displayName = profile?.displayName,
                modifier = Modifier.fillMaxSize(),
            )
            if (online) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .semantics { contentDescription = "Online" }
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(ChatBlack)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF16C784)),
                )
            }
        }

        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (conversation.pinned) {
                    Icon(
                        Icons.Default.PushPin,
                        null,
                        tint = ChatOrange,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    profile?.displayName ?: "Usuário AfiliShop",
                    color = Color.White,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = if (conversation.pinned) 5.dp else 0.dp)
                        .testTag("conversation-name-" + conversation.id),
                )
                if (profile?.isVerified == true) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Conta verificada",
                        tint = ChatOrange,
                        modifier = Modifier.padding(start = 5.dp).size(17.dp),
                    )
                }
                Text(
                    communityTimeAgo(conversation.lastMessageAt),
                    modifier = Modifier.padding(start = 8.dp).testTag("conversation-time-" + conversation.id),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unread) ChatOrange else ChatMuted,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Normal,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = if (requestMode) {
                        "Quer conversar com você"
                    } else if (meSentLast) {
                        "Você: ${conversation.lastMessagePreview ?: "…"}"
                    } else {
                        conversation.lastMessagePreview ?: "Toque para abrir"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (unread) Color.White else ChatMuted,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(23.dp)
                            .clip(CircleShape)
                            .background(ChatOrange),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (conversation.unread > 99) "99" else conversation.unread.toString(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            if (requestMode) {
                Button(
                    onClick = onAccept,
                    enabled = !accepting,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(if (accepting) "Aceitando…" else "Aceitar conversa")
                }
            }
        }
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
            minutes < 1_440 -> DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(instant)
            minutes < 10_080 -> "${minutes / 1_440}d"
            else -> DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault()).format(instant)
        }
    }.getOrDefault("")
}


@Composable
internal fun CommunityFilters(
    selectedTab: CommunityTab, acceptedUnreadCount: Int, unreadCount: Int, requestsCount: Int,
    onTab: (CommunityTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ChatFilterChip(
            text = "Todas",
            count = acceptedUnreadCount,
            selected = selectedTab == CommunityTab.ALL,
            onClick = { onTab(CommunityTab.ALL) },
        )
        ChatFilterChip(
            text = "Não lidas",
            count = unreadCount,
            selected = selectedTab == CommunityTab.UNREAD,
            onClick = { onTab(CommunityTab.UNREAD) },
        )
        ChatFilterChip(
            text = "Solicitações",
            count = requestsCount,
            selected = selectedTab == CommunityTab.REQUESTS,
            onClick = { onTab(CommunityTab.REQUESTS) },
        )
    }
}

private val activityTypes = setOf("video_like", "video_comment", "video_reply")

private fun NotificationItem.activityVideoId(): String? {
    val uri = Uri.parse(link ?: return null)
    if (!uri.isHierarchical) return null
    return uri.getQueryParameter("v") ?: uri.getQueryParameter("videoId") ?: uri.getQueryParameter("video_id")
        ?: uri.pathSegments.takeIf { it.firstOrNull() in setOf("videos", "video") }?.getOrNull(1)
}

@Composable
private fun ActivityInboxRow(title: String, preview: String, time: String?, unread: Int, cover: String?, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(com.afilishop.app.R.drawable.activity_astronaut, null, Modifier.size(46.dp).clip(CircleShape))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(preview, color = ChatMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(communityTimeAgo(time), color = ChatMuted, style = MaterialTheme.typography.labelSmall)
            if (unread > 0) Text(unread.toString(), Modifier.background(ChatOrange, CircleShape).padding(horizontal = 6.dp), color = Color.Black)
        }
        if (!cover.isNullOrBlank()) AsyncImage(cover, "Capa do vídeo", Modifier.size(38.dp, 48.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Crop)
    }
}
