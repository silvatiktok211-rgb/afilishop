package com.afilishop.app.ui.screens

import android.content.Context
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.util.Locale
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
    val snackbarHostState = remember { SnackbarHostState() }
    val chatPrefs = remember {
        context.getSharedPreferences("afilishop_chat_preferences", Context.MODE_PRIVATE)
    }
    var currentUserId by remember { mutableStateOf<String?>(null) }
    var conversation by remember { mutableStateOf<CommunityConversation?>(null) }
    var messages by remember { mutableStateOf<List<CommunityMessage>>(emptyList()) }
    var content by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }
    var accepting by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var blocked by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }
    var muted by remember(conversationId) {
        mutableStateOf(chatPrefs.getBoolean("chat-muted-$conversationId", false))
    }
    var clearedAt by remember(conversationId) {
        mutableStateOf(chatPrefs.getLong("chat-cleared-$conversationId", 0L))
    }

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
    val pinned = conversation?.pinned == true
    val canSend = conversation?.status == "accepted" && !blocked
    val clearedMessages = if (clearedAt <= 0L) {
        messages
    } else {
        messages.filter { messageEpochMillis(it.createdAt) > clearedAt }
    }
    val visibleMessages = if (searchQuery.isBlank()) {
        clearedMessages
    } else {
        clearedMessages.filter { it.content.orEmpty().contains(searchQuery.trim(), ignoreCase = true) }
    }

    LaunchedEffect(otherId) {
        blocked = otherId?.let { repository.isUserBlocked(it) } ?: false
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = ConversationBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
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
                actions = {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Default.MoreVert, "Opções", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = ConversationInput,
                            shape = RoundedCornerShape(18.dp),
                        ) {
                            DropdownMenuItem(
                                text = { Text("Ver perfil", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Person, null, tint = Color.White) },
                                onClick = {
                                    menuExpanded = false
                                    otherId?.let(onProfile)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Buscar na conversa", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.White) },
                                onClick = {
                                    menuExpanded = false
                                    searchMode = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (muted) "Ativar notificações" else "Silenciar usuário",
                                        color = Color.White,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (muted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                                        null,
                                        tint = Color.White,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    muted = !muted
                                    chatPrefs.edit()
                                        .putBoolean("chat-muted-$conversationId", muted)
                                        .apply()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (muted) "Notificações desta conversa silenciadas."
                                            else "Notificações desta conversa ativadas.",
                                        )
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (pinned) "Desafixar conversa" else "Fixar conversa",
                                        color = Color.White,
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.PushPin, null, tint = Color.White) },
                                onClick = {
                                    menuExpanded = false
                                    scope.launch {
                                        val next = !pinned
                                        if (repository.setConversationPinned(conversationId, next)) {
                                            conversation = conversation?.copy(pinned = next)
                                            snackbarHostState.showSnackbar(
                                                if (next) "Conversa fixada." else "Conversa desafixada.",
                                            )
                                        } else {
                                            snackbarHostState.showSnackbar("Não foi possível atualizar a conversa.")
                                        }
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (blocked) "Desbloquear usuário" else "Bloquear usuário",
                                        color = Color.White,
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Block, null, tint = Color.White) },
                                onClick = {
                                    menuExpanded = false
                                    if (blocked) {
                                        val target = otherId ?: return@DropdownMenuItem
                                        scope.launch {
                                            if (repository.setUserBlocked(target, false)) {
                                                blocked = false
                                                snackbarHostState.showSnackbar("Usuário desbloqueado.")
                                            } else {
                                                snackbarHostState.showSnackbar("Não foi possível desbloquear o usuário.")
                                            }
                                        }
                                    } else {
                                        showBlockDialog = true
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Limpar conversa", color = Color.White) },
                                leadingIcon = { Icon(Icons.Default.DeleteSweep, null, tint = Color.White) },
                                onClick = {
                                    menuExpanded = false
                                    showClearDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Denunciar", color = Color(0xFFFF6B6B)) },
                                leadingIcon = { Icon(Icons.Default.Flag, null, tint = Color(0xFFFF6B6B)) },
                                onClick = {
                                    menuExpanded = false
                                    showReportDialog = true
                                },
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
            if (searchMode) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(120) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    placeholder = { Text("Buscar na conversa...", color = ConversationMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = ConversationMuted) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                searchMode = false
                            },
                        ) {
                            Icon(Icons.Default.Close, "Fechar busca", tint = ConversationMuted)
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ConversationInput,
                        unfocusedContainerColor = ConversationInput,
                        focusedBorderColor = ConversationOrange,
                        unfocusedBorderColor = Color(0xFF30343C),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = ConversationOrange,
                    ),
                )
            }

            if (blocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF1B1D22),
                ) {
                    Text(
                        "Você bloqueou este usuário. Desbloqueie pelo menu para voltar a enviar mensagens.",
                        color = ConversationMuted,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
            }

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

                    visibleMessages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (searchQuery.isBlank()) "Comece a conversa por aqui." else "Nenhuma mensagem encontrada.",
                            color = ConversationMuted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        itemsIndexed(visibleMessages, key = { _, item -> item.id }) { index, message ->
                            val previous = visibleMessages.getOrNull(index - 1)
                            val own = message.senderId == userId
                            val showDate = previous == null ||
                                chatDateKey(previous.createdAt) != chatDateKey(message.createdAt)
                            val showAvatar = !own && (
                                previous == null ||
                                    previous.senderId != message.senderId ||
                                    showDate
                                )

                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (showDate) {
                                    DateChip(chatDateLabel(message.createdAt))
                                }
                                MessageBubble(
                                    message = message,
                                    own = own,
                                    sender = if (own) null else other,
                                    showAvatar = showAvatar,
                                    onProduct = onProduct,
                                )
                            }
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
                                when {
                                    blocked -> "Usuário bloqueado"
                                    canSend -> "Mensagem..."
                                    else -> "Aceite a conversa para responder"
                                },
                                color = ConversationMuted,
                            )
                        },
                        leadingIcon = {
                            IconButton(
                                onClick = { if (canSend) content = (content + "🙂").take(2_000) },
                                enabled = canSend && !sending,
                            ) {
                                Icon(Icons.Default.EmojiEmotions, "Emoji", tint = ConversationMuted)
                            }
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Envio de anexos será conectado ao seletor de arquivos.")
                                        }
                                    },
                                    enabled = canSend && !sending,
                                ) {
                                    Icon(Icons.Default.AttachFile, "Anexar", tint = ConversationMuted)
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Câmera do chat será conectada ao envio de mídia.")
                                        }
                                    },
                                    enabled = canSend && !sending,
                                ) {
                                    Icon(Icons.Default.CameraAlt, "Câmera", tint = ConversationMuted)
                                }
                            }
                        },
                        maxLines = 4,
                        enabled = canSend && !sending,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ConversationInput,
                            unfocusedContainerColor = ConversationInput,
                            disabledContainerColor = ConversationInput,
                            focusedBorderColor = Color(0xFF343842),
                            unfocusedBorderColor = Color(0xFF343842),
                            disabledBorderColor = Color(0xFF272A31),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = ConversationMuted,
                            cursorColor = ConversationOrange,
                        ),
                    )
                    Surface(
                        modifier = Modifier.size(50.dp),
                        shape = CircleShape,
                        color = ConversationOrange,
                    ) {
                        IconButton(
                            onClick = {
                                if (content.isBlank()) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Gravação de áudio ainda não está conectada ao backend do chat.")
                                    }
                                    return@IconButton
                                }
                                val text = content.trim()
                                if (!canSend || sending) return@IconButton
                                sending = true
                                scope.launch {
                                    if (repository.sendMessage(conversationId, text)) {
                                        content = ""
                                        messages = repository.loadMessages(conversationId)
                                    } else {
                                        snackbarHostState.showSnackbar("Não foi possível enviar a mensagem.")
                                    }
                                    sending = false
                                }
                            },
                            enabled = canSend && !sending,
                        ) {
                            Icon(
                                if (content.isBlank()) Icons.Default.Mic else Icons.Default.Send,
                                if (content.isBlank()) "Áudio" else "Enviar",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            containerColor = ConversationInput,
            title = { Text("Bloquear usuário?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Você não receberá novas mensagens deste usuário até desbloquear.",
                    color = ConversationMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancelar", color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = otherId ?: return@Button
                        showBlockDialog = false
                        scope.launch {
                            if (repository.setUserBlocked(target, true)) {
                                blocked = true
                                snackbarHostState.showSnackbar("Usuário bloqueado.")
                            } else {
                                snackbarHostState.showSnackbar("Não foi possível bloquear o usuário.")
                            }
                        }
                    },
                ) {
                    Text("Bloquear")
                }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = ConversationInput,
            title = { Text("Limpar conversa?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "As mensagens serão ocultadas apenas para você neste aparelho. A outra pessoa continuará vendo a conversa.",
                    color = ConversationMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar", color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val now = System.currentTimeMillis()
                        clearedAt = now
                        chatPrefs.edit().putLong("chat-cleared-$conversationId", now).apply()
                        showClearDialog = false
                        scope.launch { snackbarHostState.showSnackbar("Conversa limpa neste aparelho.") }
                    },
                ) {
                    Text("Limpar")
                }
            },
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = {
                showReportDialog = false
                reportReason = ""
            },
            containerColor = ConversationInput,
            title = { Text("Denunciar usuário", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Explique rapidamente o motivo da denúncia.",
                        color = ConversationMuted,
                    )
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it.take(500) },
                        placeholder = { Text("Ex.: spam, golpe, assédio...", color = ConversationMuted) },
                        minLines = 3,
                        maxLines = 5,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ConversationBlack,
                            unfocusedContainerColor = ConversationBlack,
                            focusedBorderColor = ConversationOrange,
                            unfocusedBorderColor = Color(0xFF343842),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = ConversationOrange,
                        ),
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showReportDialog = false
                        reportReason = ""
                    },
                ) {
                    Text("Cancelar", color = Color.White)
                }
            },
            confirmButton = {
                Button(
                    enabled = reportReason.isNotBlank() && otherId != null,
                    onClick = {
                        val target = otherId ?: return@Button
                        val reason = reportReason.trim()
                        showReportDialog = false
                        reportReason = ""
                        scope.launch {
                            if (repository.reportUser(conversationId, target, reason)) {
                                snackbarHostState.showSnackbar("Denúncia enviada para análise.")
                            } else {
                                snackbarHostState.showSnackbar("Não foi possível enviar a denúncia.")
                            }
                        }
                    },
                ) {
                    Text("Denunciar")
                }
            },
        )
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
    showAvatar: Boolean,
    onProduct: (String) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (own) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (own) Arrangement.End else Arrangement.Start,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (!own) {
                if (showAvatar) {
                    ChatAvatar(profile = sender, online = false, size = 30)
                } else {
                    Spacer(modifier = Modifier.size(30.dp))
                }
                Spacer(modifier = Modifier.size(7.dp))
            }

            Card(
                modifier = Modifier.widthIn(max = 330.dp),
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
private fun DateChip(label: String) {
    if (label.isBlank()) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = ConversationInput,
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                label,
                color = ConversationMuted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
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

private fun messageEpochMillis(value: String?): Long {
    if (value.isNullOrBlank()) return 0L
    return runCatching { OffsetDateTime.parse(value).toInstant().toEpochMilli() }.getOrDefault(0L)
}

private fun chatDateKey(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching {
        DateTimeFormatter.ofPattern("yyyy-MM-dd")
            .withZone(ZoneId.systemDefault())
            .format(OffsetDateTime.parse(value).toInstant())
    }.getOrDefault("")
}

private fun chatDateLabel(value: String?): String {
    if (value.isNullOrBlank()) return ""
    return runCatching {
        DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("pt", "BR"))
            .withZone(ZoneId.systemDefault())
            .format(OffsetDateTime.parse(value).toInstant())
    }.getOrDefault("")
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
