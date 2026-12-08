package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.ui.AfiliShopViewModel
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ChatOrange = Color(0xFFFF6A00)
private val ChatBlack = Color(0xFF050505)
private val ChatSurface = Color(0xFF111317)
private val ChatSurfaceSoft = Color(0xFF171A20)
private val ChatMuted = Color(0xFFA7ABB3)

private enum class CommunityTab { ALL, UNREAD, REQUESTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onConversation: (String) -> Unit,
    onActivities: (() -> Unit)? = null,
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
    val repository = remember { CommunityRepository(context) }
    val scope = rememberCoroutineScope()
    val userId = state.user?.id
    val cached = remember(userId) { userId?.let(viewModel::cachedCommunityConversations) }
    var loading by remember(userId) { mutableStateOf(cached == null) }
    var refreshFailed by remember(userId) { mutableStateOf(false) }
    var conversations by remember(userId) { mutableStateOf(cached.orEmpty()) }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(CommunityTab.ALL) }
    var acceptingId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(repository) { onDispose { repository.close() } }

    LaunchedEffect(userId) {
        val owner = userId ?: return@LaunchedEffect
        launch { repository.touchLastSeen() }
        while (true) {
            val updated = repository.loadConversationsOrNull(owner)
            if (updated != null) {
                conversations = updated
                viewModel.cacheCommunityConversations(owner, updated)
            }
            refreshFailed = updated == null
            loading = false
            delay(5_000)
        }
    }

    val accepted = conversations.filter { it.status == "accepted" }
    val requests = conversations.filter {
        it.status == "pending" && it.requestedBy != null && it.requestedBy != userId
    }
    val unreadConversations = accepted.filter {
        it.unread > 0 && it.lastMessageSender != userId
    }
    val source = when (selectedTab) {
        CommunityTab.ALL -> accepted
        CommunityTab.UNREAD -> unreadConversations
        CommunityTab.REQUESTS -> requests
    }
    val filtered = source.filter { conversation ->
        val needle = query.trim().lowercase()
        needle.isBlank() ||
            conversation.otherProfile?.displayName.orEmpty().lowercase().contains(needle) ||
            conversation.lastMessagePreview.orEmpty().lowercase().contains(needle)
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = ChatBlack,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Mensagens",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                actions = {
                    IconButton(onClick = { showNewMessage = true }) {
                        Icon(
                            Icons.Default.AddComment,
                            contentDescription = "Nova mensagem",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ChatBlack),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ChatBlack)
                .padding(inner),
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
                shape = RoundedCornerShape(16.dp),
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

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChatFilterChip(
                    text = "Todas",
                    count = accepted.sumOf { if (it.lastMessageSender != userId) it.unread else 0 },
                    selected = selectedTab == CommunityTab.ALL,
                    onClick = { selectedTab = CommunityTab.ALL },
                )
                ChatFilterChip(
                    text = "Não lidas",
                    count = unreadConversations.size,
                    selected = selectedTab == CommunityTab.UNREAD,
                    onClick = { selectedTab = CommunityTab.UNREAD },
                )
                ChatFilterChip(
                    text = "Solicitações",
                    count = requests.size,
                    selected = selectedTab == CommunityTab.REQUESTS,
                    onClick = { selectedTab = CommunityTab.REQUESTS },
                )
            }

            Spacer(Modifier.height(4.dp))

            if (onActivities != null && selectedTab == CommunityTab.ALL && query.isBlank()) {
                val activities = state.notifications.filter { it.type in AfiliShopActivityTypes }
                val unreadActivities = activities.count { !it.isRead }
                val latest = activities.firstOrNull()
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onActivities() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.size(50.dp).background(ChatOrange, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Inbox, contentDescription = null, tint = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Atividades AfiliShop", color = Color.White, fontWeight = FontWeight.Bold)
                            Icon(Icons.Default.Verified, contentDescription = "Conta oficial",
                                tint = ChatOrange, modifier = Modifier.padding(start = 4.dp).size(16.dp))
                        }
                        Text(latest?.body ?: latest?.title ?: "Curtidas, comentários e seguidores",
                            color = ChatMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (unreadActivities > 0) {
                        Text(if (unreadActivities > 99) "99+" else unreadActivities.toString(),
                            color = Color.White, modifier = Modifier.background(ChatOrange, CircleShape).padding(7.dp))
                    }
                }
            }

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
                        refreshFailed && conversations.isEmpty() -> "Reconectando às suas conversas…"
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
                            onOpen = { onConversation(conversation.id) },
                            onAccept = {
                                acceptingId = conversation.id
                                scope.launch {
                                    if (repository.acceptConversation(conversation.id)) {
                                        userId?.let { owner ->
                                            repository.loadConversationsOrNull(owner)?.let { updated ->
                                                conversations = updated
                                                viewModel.cacheCommunityConversations(owner, updated)
                                            }
                                        }
                                        selectedTab = CommunityTab.ALL
                                    }
                                    acceptingId = null
                                }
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
            .background(if (selected) ChatOrange else ChatSurface)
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
                    fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: CommunityConversation,
    currentUserId: String?,
    requestMode: Boolean,
    accepting: Boolean,
    onOpen: () -> Unit,
    onAccept: () -> Unit,
) {
    val profile = conversation.otherProfile
    val online = isCommunityOnline(profile?.lastSeenAt)
    val meSentLast = conversation.lastMessageSender == currentUserId
    val unread = conversation.unread > 0 && !meSentLast

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !requestMode) { onOpen() }
            .padding(horizontal = 10.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.size(54.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(ChatSurfaceSoft),
                contentAlignment = Alignment.Center,
            ) {
                if (!profile?.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = profile?.avatarUrl,
                        contentDescription = profile?.displayName,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Icon(Icons.Default.ChatBubbleOutline, null, tint = ChatOrange)
                }
            }
            if (online) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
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
                    fontWeight = if (unread) FontWeight.Black else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = if (conversation.pinned) 5.dp else 0.dp),
                )
                if (profile?.isVerified == true) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Conta verificada",
                        tint = ChatOrange,
                        modifier = Modifier.padding(start = 5.dp).size(17.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    communityTimeAgo(conversation.lastMessageAt),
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
                            fontWeight = FontWeight.Black,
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
