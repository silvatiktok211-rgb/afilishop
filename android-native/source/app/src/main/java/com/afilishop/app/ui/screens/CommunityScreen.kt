package com.afilishop.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

private enum class CommunityTab { CONVERSATIONS, REQUESTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onConversation: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val repository = remember { CommunityRepository(context) }
    var loading by remember { mutableStateOf(true) }
    var conversations by remember { mutableStateOf<List<CommunityConversation>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableStateOf(CommunityTab.CONVERSATIONS) }
    var acceptingId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(repository) {
        onDispose { repository.close() }
    }

    LaunchedEffect(Unit) {
        repository.touchLastSeen()
        while (true) {
            conversations = repository.loadConversations()
            loading = false
            delay(5_000)
        }
    }

    val userId = state.user?.id
    val accepted = conversations.filter { it.status == "accepted" }
    val requests = conversations.filter {
        it.status == "pending" && it.requestedBy != null && it.requestedBy != userId
    }
    val source = if (selectedTab == CommunityTab.CONVERSATIONS) accepted else requests
    val filtered = source.filter { conversation ->
        val needle = query.trim().lowercase()
        needle.isBlank() ||
            conversation.otherProfile?.displayName.orEmpty().lowercase().contains(needle) ||
            conversation.lastMessagePreview.orEmpty().lowercase().contains(needle)
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Mensagens",
                            fontWeight = FontWeight.Black,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            "Converse com a comunidade AfiliShop",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(80) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                singleLine = true,
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                placeholder = { Text("Buscar conversas") },
                shape = RoundedCornerShape(18.dp),
            )

            TabRow(
                selectedTabIndex = if (selectedTab == CommunityTab.CONVERSATIONS) 0 else 1,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = {},
                indicator = { tabPositions ->
                    val index = if (selectedTab == CommunityTab.CONVERSATIONS) 0 else 1
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[index]),
                        height = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
            ) {
                Tab(
                    selected = selectedTab == CommunityTab.CONVERSATIONS,
                    onClick = { selectedTab = CommunityTab.CONVERSATIONS },
                    text = {
                        Text(
                            "Conversas ${if (accepted.isNotEmpty()) "(${accepted.size})" else ""}",
                            fontWeight = if (selectedTab == CommunityTab.CONVERSATIONS) FontWeight.Black else FontWeight.SemiBold,
                        )
                    },
                )
                Tab(
                    selected = selectedTab == CommunityTab.REQUESTS,
                    onClick = { selectedTab = CommunityTab.REQUESTS },
                    text = {
                        Text(
                            "Solicitações ${if (requests.isNotEmpty()) "(${requests.size})" else ""}",
                            fontWeight = if (selectedTab == CommunityTab.REQUESTS) FontWeight.Black else FontWeight.SemiBold,
                        )
                    },
                )
            }

            when {
                loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    CircularProgressIndicator(Modifier.padding(top = 44.dp))
                }

                filtered.isEmpty() -> CommunityEmptyState(
                    message = when {
                        query.isNotBlank() -> "Nenhuma conversa encontrada"
                        selectedTab == CommunityTab.REQUESTS -> "Nenhuma solicitação pendente"
                        else -> "Suas conversas aparecerão aqui"
                    },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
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
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                    if (repository.acceptConversation(conversation.id)) {
                                        conversations = repository.loadConversations()
                                        selectedTab = CommunityTab.CONVERSATIONS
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !requestMode) { onOpen() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (unread) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.size(54.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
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
                        Icon(
                            Icons.Default.ChatBubbleOutline,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (online) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22C55E)),
                    )
                }
            }

            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (conversation.pinned) {
                        Icon(
                            Icons.Default.PushPin,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        profile?.displayName ?: "Usuário AfiliShop",
                        fontWeight = if (unread) FontWeight.Black else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = if (conversation.pinned) 5.dp else 0.dp),
                    )
                    Text(
                        communityTimeAgo(conversation.lastMessageAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = if (unread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (unread) {
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (conversation.unread > 9) "9+" else conversation.unread.toString(),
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
}

@Composable
private fun CommunityEmptyState(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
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
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Inbox,
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
            }
            Text(
                message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
            )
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
            minutes < 10_080 -> "${minutes / 1_440}d"
            else -> DateTimeFormatter.ofPattern("dd/MM").withZone(ZoneId.systemDefault()).format(instant)
        }
    }.getOrDefault("")
}
