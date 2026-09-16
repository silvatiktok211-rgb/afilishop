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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityProfile
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.ui.AfiliShopViewModel
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ConversationOrange = Color(0xFFFF6A00)
private val ConversationBlack = Color(0xFF050505)
private val ConversationIncoming = Color(0xFF22252C)
private val ConversationInput = Color(0xFF171A20)
private val ConversationMuted = Color(0xFFA7ABB3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    viewModel: AfiliShopViewModel,
    conversationId: String,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProfile: (String) -> Unit = {},
    onProduct: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val repository = remember { CommunityRepository(context) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var currentUserId by remember { mutableStateOf<String?>(null) }
    var conversation by remember { mutableStateOf<CommunityConversation?>(null) }
    var messages by remember { mutableStateOf<List<CommunityMessage>>(emptyList()) }
    var content by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var accepting by remember { mutableStateOf(false) }

    DisposableEffect(repository) { onDispose { repository.close() } }

    LaunchedEffect(conversationId) {
        currentUserId = repository.currentUserId()
        repository.touchLastSeen()
        while (true) {
            conversation = repository.loadConversation(conversationId)
            messages = repository.loadMessages(conversationId)
            repository.markRead(conversationId)
            loading = false
            delay(3_000)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    val userId = currentUserId
    val otherId = userId?.let { conversation?.otherUserId(it) }
    val other = conversation?.otherProfile
    val online = isChatOnline(other?.lastSeenAt)
    val incomingPending = conversation?.status == "pending" && conversation?.requestedBy != userId
    val canSend = conversation?.status == "accepted"

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = ConversationBlack,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ConversationBlack),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(enabled = otherId != null) {
                            otherId?.let(onProfile)
                        },
                    ) {
                        ChatAvatar(profile = other, online = online, size = 42)
                        Column(Modifier.padding(start = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    other?.displayName ?: "Conversa AfiliShop",
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.Black,
                                )
                                if (other?.isVerified == true) {
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Conta verificada",
                                        tint = ConversationOrange,
                                        modifier = Modifier.padding(start = 5.dp).size(18.dp),
                                    )
                                }
                            }
                            Text(
                                if (online) "Online agora" else chatLastSeen(other?.lastSeenAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (online) Color(0xFF16C784) else ConversationMuted,
                            )
                        }
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ConversationBlack)
                .padding(inner),
        ) {
            if (incomingPending) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = ConversationOrange.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${other?.displayName ?: "Este usuário"} quer conversar com você.",
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Button(
                            onClick = {
                                accepting = true
                                scope.launch {
                                    if (repository.acceptConversation(conversationId)) {
                                        conversation = repository.loadConversation(conversationId)
                                    }
                                    accepting = false
                                }
                            },
                            enabled = !accepting,
                        ) { Text(if (accepting) "…" else "Aceitar") }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(ConversationBlack),
            ) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ConversationOrange)
                    }

                    messages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "Comece a conversa por aqui.",
                            color = ConversationMuted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(messages.size, key = { messages[it].id }) { index ->
                            val message = messages[index]
                            MessageBubble(
                                message = message,
                                own = message.senderId == userId,
                                sender = if (message.senderId == userId) null else other,
                                onProduct = onProduct,
                            )
                        }
                    }
                }
            }

            Surface(
                color = ConversationBlack,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it.take(2_000) },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                if (canSend) "Mensagem..." else "Aceite a conversa para responder",
                                color = ConversationMuted,
                            )
                        },
                        maxLines = 4,
                        enabled = canSend && !sending,
                        shape = RoundedCornerShape(26.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ConversationInput,
                            unfocusedContainerColor = ConversationInput,
                            disabledContainerColor = ConversationInput,
                            focusedBorderColor = ConversationOrange,
                            unfocusedBorderColor = Color(0xFF30343C),
                            disabledBorderColor = Color(0xFF30343C),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = ConversationMuted,
                            cursorColor = ConversationOrange,
                        ),
                    )
                    Surface(
                        modifier = Modifier.size(49.dp),
                        shape = CircleShape,
                        color = if (canSend && content.isNotBlank() && !sending) {
                            ConversationOrange
                        } else ConversationInput,
                    ) {
                        IconButton(
                            onClick = {
                                val text = content.trim()
                                if (text.isBlank() || !canSend || sending) return@IconButton
                                sending = true
                                scope.launch {
                                    if (repository.sendMessage(conversationId, text)) {
                                        content = ""
                                        messages = repository.loadMessages(conversationId)
                                    }
                                    sending = false
                                }
                            },
                            enabled = canSend && content.isNotBlank() && !sending,
                        ) {
                            Icon(
                                Icons.Default.Send,
                                "Enviar",
                                tint = if (canSend && content.isNotBlank() && !sending) Color.White else ConversationMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAvatar(profile: CommunityProfile?, online: Boolean, size: Int) {
    Box(modifier = Modifier.size(size.dp)) {
        Box(
            modifier = Modifier.fillMaxSize().clip(CircleShape).background(ConversationIncoming),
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
                Text(
                    profile?.displayName?.take(1)?.uppercase() ?: "A",
                    color = ConversationOrange,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        if (online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(ConversationBlack)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16C784)),
            )
        }
    }
}

@Composable
private fun MessageBubble(
    message: CommunityMessage,
    own: Boolean,
    sender: CommunityProfile?,
    onProduct: (String) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (own) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            horizontalAlignment = if (own) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 330.dp),
        ) {
            if (!own && sender != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 9.dp, bottom = 4.dp),
                ) {
                    Text(
                        sender.displayName ?: "Usuário AfiliShop",
                        color = ConversationMuted,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    if (sender.isVerified) {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Conta verificada",
                            tint = ConversationOrange,
                            modifier = Modifier.padding(start = 4.dp).size(14.dp),
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (own) 20.dp else 6.dp,
                    bottomEnd = if (own) 6.dp else 20.dp,
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (own) ConversationOrange else ConversationIncoming,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                    if (!message.attachmentType.isNullOrBlank()) {
                        AttachmentPreview(
                            type = message.attachmentType,
                            value = message.attachmentUrl,
                            own = own,
                            onProduct = onProduct,
                        )
                    }

                    if (!message.content.isNullOrBlank()) {
                        Text(
                            message.content,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End).padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            chatTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        if (own) {
                            Text(
                                when {
                                    message.readAt != null -> "  ✓✓"
                                    message.deliveredAt != null -> "  ✓"
                                    else -> "  •"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.90f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentPreview(
    type: String?,
    value: String?,
    own: Boolean,
    onProduct: (String) -> Unit,
) {
    val icon = when (type) {
        "image" -> Icons.Default.Image
        "video" -> Icons.Default.Videocam
        "product" -> Icons.Default.ShoppingBag
        else -> Icons.Default.AttachFile
    }
    val label = when (type) {
        "image" -> "Imagem anexada"
        "video" -> "Vídeo anexado"
        "product" -> "Produto compartilhado"
        else -> "Anexo"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (own) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.20f))
            .clickable(enabled = type == "product" && !value.isNullOrBlank()) {
                if (type == "product") value?.let(onProduct)
            }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            label,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 7.dp),
        )
    }
}

private fun chatTime(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(value).toInstant()
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(instant)
    }.getOrDefault("")
}

private fun isChatOnline(lastSeen: String?): Boolean {
    if (lastSeen.isNullOrBlank()) return false
    return runCatching {
        val instant = OffsetDateTime.parse(lastSeen).toInstant()
        ChronoUnit.SECONDS.between(instant, Instant.now()) in 0..90
    }.getOrDefault(false)
}

private fun chatLastSeen(lastSeen: String?): String {
    if (lastSeen.isNullOrBlank()) return ""
    return runCatching {
        val instant = OffsetDateTime.parse(lastSeen).toInstant()
        val minutes = ChronoUnit.MINUTES.between(instant, Instant.now()).coerceAtLeast(0)
        when {
            minutes < 1 -> "visto agora"
            minutes < 60 -> "visto há ${minutes}m"
            minutes < 1_440 -> "visto há ${minutes / 60}h"
            else -> "visto há ${minutes / 1_440}d"
        }
    }.getOrDefault("")
}
