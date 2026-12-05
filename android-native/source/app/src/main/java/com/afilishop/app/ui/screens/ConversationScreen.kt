package com.afilishop.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityModerationStatus
import com.afilishop.app.data.CommunityProfile
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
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
private val ConversationMenu = Color(0xFF1B1E24)
private val ConversationMuted = Color(0xFFA7ABB3)
private val ConversationLine = Color(0xFF31353D)

private val ChatEmojis = listOf("❤️", "😂", "🔥", "👍", "😮", "😢")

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
    var moderationNotice by remember(conversationId) { mutableStateOf<String?>(null) }
    LaunchedEffect(moderationNotice) {
        if (moderationNotice != null) {
            delay(7_000)
            moderationNotice = null
        }
    }
    var accepting by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var emojiExpanded by remember { mutableStateOf(false) }
    var searchMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var blocked by remember { mutableStateOf(false) }
    var moderationStatus by remember { mutableStateOf(CommunityModerationStatus()) }
    var moderationNow by remember { mutableStateOf(System.currentTimeMillis()) }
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

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }

    fun reloadMessages() {
        scope.launch {
            messages = repository.loadMessages(conversationId)
        }
    }

    val sendAttachment: (Uri, String, String, String) -> Unit = { uri, mime, type, ext ->
        val pauseActive = chatPauseSeconds(moderationStatus.ownCooldownUntil, System.currentTimeMillis()) > 0 ||
            chatPauseSeconds(moderationStatus.conversationPausedUntil, System.currentTimeMillis()) > 0
        if (!uploading && !pauseActive) {
            uploading = true
            scope.launch {
                repository.sendAttachment(
                    conversationId = conversationId,
                    contentUri = uri,
                    contentType = mime,
                    attachmentType = type,
                    extension = ext,
                ).onSuccess {
                    messages = repository.loadMessages(conversationId)
                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                }.onFailure {
                    snackbarHostState.showSnackbar(it.message ?: "Não foi possível enviar o arquivo.")
                }
                uploading = false
            }
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "image/jpeg" }
            val type = if (mime.startsWith("video/")) "video" else "image"
            val ext = extensionForMime(mime, if (type == "video") "mp4" else "jpg")
            sendAttachment(uri, mime, type, ext)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            sendAttachment(uri, "image/jpeg", "image", "jpg")
        }
    }

    fun launchCameraCapture() {
        val captures = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(captures, "chat-photo-" + System.currentTimeMillis() + ".jpg")
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        pendingCameraUri = uri
        cameraLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) launchCameraCapture()
        else scope.launch {
            snackbarHostState.showSnackbar("Permita a câmera para tirar uma foto no chat.")
        }
    }

    fun beginAudioRecording() {
        if (recording || uploading) return
        runCatching {
            val captures = File(context.cacheDir, "captures").apply { mkdirs() }
            val file = File(captures, "chat-audio-" + System.currentTimeMillis() + ".m4a")
            val activeRecorder = newChatRecorder(context, file)
            recordingFile = file
            recorder = activeRecorder
            recording = true
        }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("Não foi possível iniciar o microfone.")
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) beginAudioRecording()
        else scope.launch {
            snackbarHostState.showSnackbar("Permita o microfone para enviar áudio.")
        }
    }

    fun stopAudioAndSend() {
        if (!recording) return
        val active = recorder
        val file = recordingFile
        val stopped = runCatching {
            active?.stop()
            true
        }.getOrDefault(false)
        runCatching { active?.release() }
        recorder = null
        recordingFile = null
        recording = false

        if (!stopped || file == null || !file.exists() || file.length() <= 0L) {
            file?.delete()
            scope.launch { snackbarHostState.showSnackbar("Áudio descartado porque a gravação falhou.") }
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            file,
        )
        sendAttachment(uri, "audio/mp4", "audio", "m4a")
    }

    val sendText: () -> Unit = {
        val text = content.trim()
        val canSendNow = conversation?.status == "accepted" && !blocked &&
            chatPauseSeconds(moderationStatus.ownCooldownUntil, moderationNow) <= 0 &&
            chatPauseSeconds(moderationStatus.conversationPausedUntil, moderationNow) <= 0
        if (text.isNotBlank() && canSendNow && !sending && !uploading) {
            sending = true
            scope.launch {
                val result = repository.sendMessage(conversationId, text)
                moderationStatus = moderationStatus.copy(
                    ownCooldownUntil = result.cooldownUntil ?: moderationStatus.ownCooldownUntil,
                    conversationPausedUntil = result.conversationPausedUntil ?: moderationStatus.conversationPausedUntil,
                )
                moderationNow = System.currentTimeMillis()
                if (result.allowed) {
                    content = ""
                    messages = repository.loadMessages(conversationId)
                    if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
                } else if (result.error != null) {
                    sending = false
                    snackbarHostState.showSnackbar(result.notice)
                } else {
                    moderationNotice = result.notice.ifBlank { "Sua mensagem não foi entregue por violar as diretrizes da comunidade. Mantenha um diálogo saudável e respeitoso." }
                }
                sending = false
            }
        }
    }

    DisposableEffect(repository) {
        onDispose {
            if (recording) {
                runCatching { recorder?.stop() }
            }
            runCatching { recorder?.release() }
            repository.close()
        }
    }

    LaunchedEffect(conversationId) {
        currentUserId = repository.currentUserId()
        repository.touchLastSeen()
        while (true) {
            conversation = repository.loadConversation(conversationId)
            messages = repository.loadMessages(conversationId)
            moderationStatus = repository.loadModerationStatus(conversationId)
            moderationNow = System.currentTimeMillis()
            repository.markRead(conversationId)
            loading = false
            delay(3_000)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && searchQuery.isBlank()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    LaunchedEffect(moderationStatus) {
        while (chatPauseSeconds(moderationStatus.ownCooldownUntil, System.currentTimeMillis()) > 0 ||
            chatPauseSeconds(moderationStatus.conversationPausedUntil, System.currentTimeMillis()) > 0
        ) {
            moderationNow = System.currentTimeMillis()
            delay(1_000)
        }
        moderationNow = System.currentTimeMillis()
    }

    val userId = currentUserId
    val otherId = userId?.let { conversation?.otherUserId(it) }
    val other = conversation?.otherProfile
    val online = isChatOnline(other?.lastSeenAt)
    val incomingPending = conversation?.status == "pending" && conversation?.requestedBy != userId
    val pinned = conversation?.pinned == true
    val ownPauseSeconds = chatPauseSeconds(moderationStatus.ownCooldownUntil, moderationNow)
    val sharedPauseSeconds = chatPauseSeconds(moderationStatus.conversationPausedUntil, moderationNow)
    val sendingPaused = ownPauseSeconds > 0 || sharedPauseSeconds > 0
    val canSend = conversation?.status == "accepted" && !blocked && !sendingPaused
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
                        Icon(
                            Icons.Default.ArrowBack,
                            "Voltar",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(enabled = otherId != null) {
                            otherId?.let(onProfile)
                        },
                    ) {
                        ChatAvatar(profile = other, online = online, size = 48)
                        Column(Modifier.padding(start = 11.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    other?.displayName ?: "Conversa AfiliShop",
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 23.sp,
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
                                if (online) "online" else chatLastSeen(other?.lastSeenAt),
                                fontSize = 14.sp,
                                color = if (online) Color(0xFF20C77A) else ConversationMuted,
                            )
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                "Opções",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.width(275.dp),
                            offset = DpOffset((-4).dp, 2.dp),
                            containerColor = ConversationMenu,
                            shape = RoundedCornerShape(18.dp),
                            shadowElevation = 12.dp,
                        ) {
                            ChatMenuItem(Icons.Default.Person, "Ver perfil") {
                                menuExpanded = false
                                otherId?.let(onProfile)
                            }
                            ChatMenuItem(Icons.Default.Search, "Buscar na conversa") {
                                menuExpanded = false
                                searchMode = true
                            }
                            ChatMenuItem(
                                if (muted) Icons.Default.Notifications else Icons.Default.NotificationsOff,
                                if (muted) "Ativar notificações" else "Silenciar usuário",
                            ) {
                                menuExpanded = false
                                muted = !muted
                                chatPrefs.edit().putBoolean("chat-muted-$conversationId", muted).apply()
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (muted) "Notificações desta conversa silenciadas."
                                        else "Notificações desta conversa ativadas.",
                                    )
                                }
                            }
                            ChatMenuItem(
                                Icons.Default.PushPin,
                                if (pinned) "Desafixar conversa" else "Fixar conversa",
                            ) {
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
                            }
                            ChatMenuItem(
                                Icons.Default.Block,
                                if (blocked) "Desbloquear usuário" else "Bloquear usuário",
                            ) {
                                menuExpanded = false
                                if (blocked) {
                                    val target = otherId
                                    if (target != null) {
                                        scope.launch {
                                            if (repository.setUserBlocked(target, false)) {
                                                blocked = false
                                                snackbarHostState.showSnackbar("Usuário desbloqueado.")
                                            } else {
                                                snackbarHostState.showSnackbar("Não foi possível desbloquear o usuário.")
                                            }
                                        }
                                    }
                                } else {
                                    showBlockDialog = true
                                }
                            }
                            ChatMenuItem(Icons.Default.DeleteSweep, "Limpar conversa") {
                                menuExpanded = false
                                showClearDialog = true
                            }
                            ChatMenuItem(Icons.Default.Flag, "Denunciar") {
                                menuExpanded = false
                                showReportDialog = true
                            }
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
                        .padding(horizontal = 12.dp, vertical = 7.dp),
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
                        unfocusedBorderColor = ConversationLine,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = ConversationOrange,
                    ),
                )
            }

            if (blocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color(0xFF181A1F),
                ) {
                    Text(
                        "Você bloqueou este usuário. Desbloqueie pelo menu para voltar a conversar.",
                        color = ConversationMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }

            if (sendingPaused) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ConversationInput,
                ) {
                    Text(
                        if (sharedPauseSeconds > 0) {
                            "Conversa pausada por ${sharedPauseSeconds}s para ambos. Respirem e retomem com respeito."
                        } else {
                            "Envio pausado por ${ownPauseSeconds}s. Mantenha um diálogo saudável e respeitoso."
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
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
                            (other?.displayName ?: "Este usuário") + " quer conversar com você.",
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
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
                    .fillMaxWidth(),
            ) {
                ChatWallpaper(Modifier.fillMaxSize())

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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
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
                                if (showDate) DateChip(chatDateLabel(message.createdAt))
                                MessageBubble(
                                    message = message,
                                    own = own,
                                    sender = if (own) null else other,
                                    showAvatar = showAvatar,
                                    repository = repository,
                                    onProduct = onProduct,
                                )
                                if (!own && message.isFlagged) {
                                    ScamWarning(
                                        blocked = blocked,
                                        onBlock = { showBlockDialog = true },
                                        onReport = {
                                            reportReason = "Possível golpe: \"${(message.content ?: "").take(300)}\""
                                            showReportDialog = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            moderationNotice?.let { notice ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .background(Color(0xFFFFF4D6), RoundedCornerShape(12.dp))
                        .padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("⚠️ Aviso de Convivência AfiliShop", color = Color(0xFF5C3B00), fontWeight = FontWeight.Bold)
                        Text(notice, color = Color(0xFF5C3B00))
                    }
                    IconButton(onClick = { moderationNotice = null }) {
                        Icon(Icons.Default.Close, "Fechar aviso", tint = Color(0xFF5C3B00))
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it.take(2_000) },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        placeholder = {
                            Text(
                                when {
                                    blocked -> "Usuário bloqueado"
                                    sharedPauseSeconds > 0 -> "Conversa pausada: ${sharedPauseSeconds}s"
                                    ownPauseSeconds > 0 -> "Envio pausado: ${ownPauseSeconds}s"
                                    canSend -> "Mensagem..."
                                    else -> "Aceite a conversa para responder"
                                },
                                color = ConversationMuted,
                                fontSize = 17.sp,
                            )
                        },
                        leadingIcon = {
                            Box {
                                IconButton(
                                    onClick = { emojiExpanded = true },
                                    enabled = canSend && !sending && !uploading,
                                ) {
                                    Icon(Icons.Default.EmojiEmotions, "Emoji", tint = Color.White)
                                }
                                DropdownMenu(
                                    expanded = emojiExpanded,
                                    onDismissRequest = { emojiExpanded = false },
                                    containerColor = ConversationMenu,
                                    shape = RoundedCornerShape(16.dp),
                                ) {
                                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                                        ChatEmojis.forEach { emoji ->
                                            Text(
                                                emoji,
                                                fontSize = 24.sp,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        content = (content + emoji).take(2_000)
                                                        emojiExpanded = false
                                                    }
                                                    .padding(7.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        mediaPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    enabled = canSend && !sending && !uploading,
                                ) {
                                    Icon(Icons.Default.AttachFile, "Galeria", tint = Color.White)
                                }
                                IconButton(
                                    onClick = {
                                        if (
                                            ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.CAMERA,
                                            ) == PackageManager.PERMISSION_GRANTED
                                        ) {
                                            launchCameraCapture()
                                        } else {
                                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                        }
                                    },
                                    enabled = canSend && !sending && !uploading,
                                ) {
                                    Icon(Icons.Default.CameraAlt, "Câmera", tint = Color.White)
                                }
                            }
                        },
                        singleLine = true,
                        enabled = canSend && !sending && !uploading && !recording,
                        shape = RoundedCornerShape(28.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendText() }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ConversationInput,
                            unfocusedContainerColor = ConversationInput,
                            disabledContainerColor = ConversationInput,
                            focusedBorderColor = ConversationLine,
                            unfocusedBorderColor = ConversationLine,
                            disabledBorderColor = Color(0xFF272A31),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            disabledTextColor = ConversationMuted,
                            cursorColor = ConversationOrange,
                        ),
                    )

                    Surface(
                        modifier = Modifier.size(54.dp),
                        shape = CircleShape,
                        color = ConversationOrange,
                    ) {
                        IconButton(
                            onClick = {
                                when {
                                    uploading || sending -> Unit
                                    content.isNotBlank() -> sendText()
                                    recording -> stopAudioAndSend()
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO,
                                    ) == PackageManager.PERMISSION_GRANTED -> beginAudioRecording()
                                    else -> audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            enabled = canSend && !sending && !uploading,
                        ) {
                            when {
                                uploading || sending -> CircularProgressIndicator(
                                    modifier = Modifier.size(23.dp),
                                    color = Color.White,
                                    strokeWidth = 2.2.dp,
                                )
                                content.isNotBlank() -> Icon(Icons.Default.Send, "Enviar", tint = Color.White)
                                recording -> Icon(Icons.Default.Stop, "Parar e enviar áudio", tint = Color.White)
                                else -> Icon(Icons.Default.Mic, "Gravar áudio", tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            containerColor = ConversationMenu,
            title = { Text("Bloquear usuário?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Você deixará de receber novas mensagens deste usuário até desbloquear.",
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
                        val target = otherId
                        showBlockDialog = false
                        if (target != null) {
                            scope.launch {
                                if (repository.setUserBlocked(target, true)) {
                                    blocked = true
                                    snackbarHostState.showSnackbar("Usuário bloqueado.")
                                } else {
                                    snackbarHostState.showSnackbar("Não foi possível bloquear o usuário.")
                                }
                            }
                        }
                    },
                ) { Text("Bloquear") }
            },
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = ConversationMenu,
            title = { Text("Limpar conversa?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "As mensagens serão ocultadas somente para você neste aparelho. A outra pessoa continuará vendo a conversa.",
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
                        scope.launch { snackbarHostState.showSnackbar("Conversa limpa para você.") }
                    },
                ) { Text("Limpar") }
            },
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = {
                showReportDialog = false
                reportReason = ""
            },
            containerColor = ConversationMenu,
            title = { Text("Denunciar usuário", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Informe o motivo da denúncia.", color = ConversationMuted)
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
                            unfocusedBorderColor = ConversationLine,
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
                ) { Text("Cancelar", color = Color.White) }
            },
            confirmButton = {
                Button(
                    enabled = reportReason.isNotBlank() && otherId != null,
                    onClick = {
                        val target = otherId
                        val reason = reportReason.trim()
                        showReportDialog = false
                        reportReason = ""
                        if (target != null) {
                            scope.launch {
                                if (repository.reportUser(conversationId, target, reason)) {
                                    snackbarHostState.showSnackbar("Denúncia enviada para análise.")
                                } else {
                                    snackbarHostState.showSnackbar("Não foi possível enviar a denúncia.")
                                }
                            }
                        }
                    },
                ) { Text("Denunciar") }
            },
        )
    }
}

@Composable
private fun ChatMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            )
        },
        leadingIcon = {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(25.dp))
        },
        onClick = onClick,
        modifier = Modifier.height(54.dp),
    )
}

@Composable
private fun ChatWallpaper(modifier: Modifier = Modifier) {
    Canvas(modifier.background(ConversationBlack)) {
        val ink = Color.White.copy(alpha = 0.035f)
        val stroke = Stroke(width = 1.15.dp.toPx())
        val cellW = 120.dp.toPx()
        val cellH = 130.dp.toPx()
        var row = 0
        var y = 30.dp.toPx()
        while (y < size.height + cellH) {
            var col = 0
            var x = if (row % 2 == 0) 26.dp.toPx() else 78.dp.toPx()
            while (x < size.width + cellW) {
                when ((row + col) % 4) {
                    0 -> {
                        drawRoundRect(
                            color = ink,
                            topLeft = Offset(x, y),
                            size = Size(34.dp.toPx(), 38.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()),
                            style = stroke,
                        )
                        drawLine(
                            ink,
                            Offset(x + 9.dp.toPx(), y),
                            Offset(x + 13.dp.toPx(), y - 8.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                        drawLine(
                            ink,
                            Offset(x + 25.dp.toPx(), y),
                            Offset(x + 21.dp.toPx(), y - 8.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                    }
                    1 -> {
                        drawCircle(
                            color = ink,
                            radius = 18.dp.toPx(),
                            center = Offset(x + 18.dp.toPx(), y + 18.dp.toPx()),
                            style = stroke,
                        )
                        drawCircle(
                            color = ink,
                            radius = 4.dp.toPx(),
                            center = Offset(x + 13.dp.toPx(), y + 15.dp.toPx()),
                            style = stroke,
                        )
                        drawCircle(
                            color = ink,
                            radius = 4.dp.toPx(),
                            center = Offset(x + 24.dp.toPx(), y + 15.dp.toPx()),
                            style = stroke,
                        )
                    }
                    2 -> {
                        drawLine(
                            ink,
                            Offset(x, y + 23.dp.toPx()),
                            Offset(x + 34.dp.toPx(), y + 23.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                        drawLine(
                            ink,
                            Offset(x + 4.dp.toPx(), y + 23.dp.toPx()),
                            Offset(x + 9.dp.toPx(), y + 4.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                        drawLine(
                            ink,
                            Offset(x + 9.dp.toPx(), y + 4.dp.toPx()),
                            Offset(x + 17.dp.toPx(), y + 15.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                        drawLine(
                            ink,
                            Offset(x + 17.dp.toPx(), y + 15.dp.toPx()),
                            Offset(x + 26.dp.toPx(), y + 4.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                        drawLine(
                            ink,
                            Offset(x + 26.dp.toPx(), y + 4.dp.toPx()),
                            Offset(x + 31.dp.toPx(), y + 23.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                    }
                    else -> {
                        drawRoundRect(
                            color = ink,
                            topLeft = Offset(x, y),
                            size = Size(38.dp.toPx(), 28.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()),
                            style = stroke,
                        )
                        drawLine(
                            ink,
                            Offset(x + 9.dp.toPx(), y + 28.dp.toPx()),
                            Offset(x + 4.dp.toPx(), y + 35.dp.toPx()),
                            strokeWidth = 1.15.dp.toPx(),
                        )
                    }
                }
                x += cellW
                col++
            }
            y += cellH
            row++
        }
    }
}

@Composable
private fun ChatAvatar(profile: CommunityProfile?, online: Boolean, size: Int) {
    Box(modifier = Modifier.size(size.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(ConversationIncoming),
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
    repository: CommunityRepository,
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
                    ChatAvatar(profile = sender, online = false, size = 34)
                } else {
                    Spacer(modifier = Modifier.size(34.dp))
                }
                Spacer(modifier = Modifier.width(7.dp))
            }

            Card(
                modifier = Modifier.widthIn(max = 315.dp),
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (own) 18.dp else 5.dp,
                    bottomEnd = if (own) 5.dp else 18.dp,
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (own) ConversationOrange else ConversationIncoming,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    if (!message.attachmentType.isNullOrBlank()) {
                        ChatAttachmentPreview(
                            repository = repository,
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
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            chatTime(message.createdAt),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        if (own) {
                            Text(
                                when {
                                    message.readAt != null -> "  ✓✓"
                                    message.deliveredAt != null -> "  ✓"
                                    else -> "  •"
                                },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.92f),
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
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = ConversationInput.copy(alpha = 0.96f),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text(
                label,
                color = ConversationMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun ChatAttachmentPreview(
    repository: CommunityRepository,
    type: String?,
    value: String?,
    own: Boolean,
    onProduct: (String) -> Unit,
) {
    val context = LocalContext.current

    if (type == "product") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (own) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.20f))
                .clickable(enabled = !value.isNullOrBlank()) {
                    value?.let(onProduct)
                }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ShoppingBag, null, tint = Color.White, modifier = Modifier.size(20.dp))
            Text(
                "Produto compartilhado",
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 7.dp),
            )
        }
        return
    }

    var signedUrl by remember(value) { mutableStateOf<String?>(null) }
    LaunchedEffect(value) {
        signedUrl = value?.let { repository.signedMediaUrl(it) }
    }

    when (type) {
        "image" -> {
            Box(
                modifier = Modifier
                    .widthIn(max = 250.dp)
                    .height(180.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(enabled = signedUrl != null) {
                        signedUrl?.let { openChatMedia(context, it, "image/*") }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (signedUrl == null) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    AsyncImage(
                        model = signedUrl,
                        contentDescription = "Imagem enviada",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }

        "video" -> {
            Box(
                modifier = Modifier
                    .widthIn(max = 250.dp)
                    .height(170.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .clickable(enabled = signedUrl != null) {
                        signedUrl?.let { openChatMedia(context, it, "video/*") }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (signedUrl != null) {
                    AsyncImage(
                        model = signedUrl,
                        contentDescription = "Vídeo enviado",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            "Reproduzir vídeo",
                            tint = Color.White,
                            modifier = Modifier.padding(10.dp).size(28.dp),
                        )
                    }
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                }
            }
        }

        "audio" -> AudioMessagePlayer(url = signedUrl, own = own)

        else -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (own) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.20f))
                    .clickable(enabled = signedUrl != null) {
                        signedUrl?.let { openChatMedia(context, it, "*/*") }
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.AttachFile, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text(
                    "Abrir anexo",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 7.dp),
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(Icons.Default.OpenInNew, null, tint = Color.White, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun AudioMessagePlayer(url: String?, own: Boolean) {
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(url) { mutableStateOf(false) }
    var playing by remember(url) { mutableStateOf(false) }

    LaunchedEffect(url) {
        runCatching { player?.release() }
        player = null
        prepared = false
        playing = false

        if (!url.isNullOrBlank()) {
            runCatching {
                val mediaPlayer = MediaPlayer()
                mediaPlayer.setDataSource(url)
                mediaPlayer.setOnPreparedListener {
                    prepared = true
                }
                mediaPlayer.setOnCompletionListener {
                    playing = false
                }
                mediaPlayer.prepareAsync()
                player = mediaPlayer
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    Row(
        modifier = Modifier
            .widthIn(min = 190.dp, max = 250.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (own) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.22f))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                val p = player ?: return@IconButton
                if (!prepared) return@IconButton
                if (p.isPlaying) {
                    p.pause()
                    playing = false
                } else {
                    p.start()
                    playing = true
                }
            },
            enabled = prepared,
        ) {
            if (!prepared) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    if (playing) "Pausar áudio" else "Reproduzir áudio",
                    tint = Color.White,
                )
            }
        }
        Column {
            Text("Áudio", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                if (playing) "Reproduzindo..." else "Toque para ouvir",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 11.sp,
            )
        }
    }
}

private fun openChatMedia(context: Context, url: String, mime: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), mime)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}

@Suppress("DEPRECATION")
private fun newChatRecorder(context: Context, file: File): MediaRecorder {
    val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
    } else {
        MediaRecorder()
    }
    recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
    recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
    recorder.setAudioEncodingBitRate(96_000)
    recorder.setAudioSamplingRate(44_100)
    recorder.setOutputFile(file.absolutePath)
    recorder.prepare()
    recorder.start()
    return recorder
}

private fun extensionForMime(mime: String, fallback: String): String {
    return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        ?.lowercase()
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: fallback
}

private fun chatPauseSeconds(value: String?, now: Long): Long {
    val until = messageEpochMillis(value)
    return if (until > now) ((until - now + 999L) / 1000L) else 0L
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
            minutes < 60 -> "visto há " + minutes + "m"
            minutes < 1_440 -> "visto há " + (minutes / 60) + "h"
            else -> "visto há " + (minutes / 1_440) + "d"
        }
    }.getOrDefault("")
}


@Composable
private fun ScamWarning(blocked: Boolean, onBlock: () -> Unit, onReport: () -> Unit) {
    Card(
        modifier = Modifier.padding(start = 41.dp, top = 6.dp, end = 24.dp).widthIn(max = 315.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF3A2E05)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("⚠️ Aviso de segurança AfiliShop", color = Color(0xFFFFD54F), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(
                "Esta mensagem parece suspeita (possível golpe ou spam).",
                color = Color.White, fontSize = 14.sp,
            )
            Text(
                "• Não faça PIX ou pagamento por fora da plataforma\n• Nunca passe senhas ou códigos\n• Desconfie de links e convites para o WhatsApp",
                color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, lineHeight = 18.sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!blocked) TextButton(onClick = onBlock) { Text("Bloquear usuário", color = Color(0xFFFFD54F)) }
                TextButton(onClick = onReport) { Text("Denunciar", color = Color(0xFFFFD54F)) }
            }
        }
    }
}
