package com.afilishop.app.ui.screens

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import android.os.SystemClock
import com.afilishop.app.notifications.TrackVisibleConversation
import com.afilishop.app.notifications.ConversationSounds
import com.afilishop.app.ui.components.ProfileFrameAvatar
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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import com.afilishop.app.BuildConfig
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityConversation
import com.afilishop.app.data.CommunityMessage
import com.afilishop.app.data.CommunityProfile
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.data.VideoFeedRepository
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.data.conversationAccess
import com.afilishop.app.data.SocialModerationRejected
import com.afilishop.app.data.backendFailureMessage
import com.afilishop.app.ui.theme.conversationTypography
import com.afilishop.app.ui.AfiliShopViewModel
import java.io.File
import kotlin.math.roundToInt
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.async
import java.util.UUID
import com.afilishop.app.data.BackendFailure
import com.afilishop.app.data.BackendFailureKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

private const val ChatFontSizeKey = "chat-font-size-sp"
private const val DefaultChatFontSize = 17
private val ChatFontSizes = 14..22

private val ConversationOrange = Color(0xFFFF6A00)
private val ConversationDark: Boolean
    @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f
private val ConversationBlack: Color
    @Composable get() = if (ConversationDark) Color(0xFF111113) else Color.White
private val ConversationIncoming: Color
    @Composable get() = if (ConversationDark) Color(0xFF2A2A2D) else Color(0xFFF1F2F4)
private val ConversationInput: Color
    @Composable get() = if (ConversationDark) Color(0xFF242326) else Color(0xFFF4F5F6)
private val ConversationMenu: Color
    @Composable get() = MaterialTheme.colorScheme.surface
private val ConversationMuted: Color
    @Composable get() = if (ConversationDark) Color(0xFFA7ABB3) else Color(0xFF737780)
private val ConversationLine: Color
    @Composable get() = MaterialTheme.colorScheme.outline
private val ConversationText: Color
    @Composable get() = MaterialTheme.colorScheme.onBackground

/** Keep confirmed receipts when a concurrent refresh returns an older snapshot. */
private fun mergeReceiptSnapshot(previous: List<CommunityMessage>, fresh: List<CommunityMessage>): List<CommunityMessage> {
    val byId = previous.associateBy { it.id }
    return fresh.map { message ->
        val old = byId[message.id]
        message.copy(readAt = message.readAt ?: old?.readAt, deliveredAt = message.deliveredAt ?: old?.deliveredAt)
    }
}

// Resolve colors against the actual opaque bubble, never the wallpaper image.
private fun chatContrast(a: Color, b: Color): Float {
    val first = a.luminance()
    val second = b.luminance()
    return (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
}

private fun chatContrastColor(preferred: Color, background: Color, minimum: Float): Color {
    if (chatContrast(preferred, background) >= minimum) return preferred
    val endpoint = if (chatContrast(Color.White, background) >= chatContrast(Color.Black, background)) Color.White else Color.Black
    var low = 0f
    var high = 1f
    repeat(14) {
        val middle = (low + high) / 2f
        if (chatContrast(androidx.compose.ui.graphics.lerp(preferred, endpoint, middle), background) >= minimum) high = middle
        else low = middle
    }
    return androidx.compose.ui.graphics.lerp(preferred, endpoint, high)
}

private fun chatReadColor(background: Color): Color {
    // Blue remains the read-state convention, even on a blue-themed bubble.
    val preferred = Color(0xFF35C8FF)
    val alternative = Color(0xFF0060CF)
    if (chatContrast(preferred, background) >= 3.2f) return preferred
    if (chatContrast(alternative, background) >= 3.2f) return alternative
    return chatContrastColor(preferred, background, 3.2f)
}

private val ChatEmojis = listOf("❤️", "😂", "🔥", "👍", "😮", "😢")

private fun mergeChatMessageFast(
    existing: List<CommunityMessage>,
    incoming: CommunityMessage,
): List<CommunityMessage> {
    val sameIndex = existing.indexOfFirst { it.id == incoming.id }
    if (sameIndex >= 0) {
        val previous = existing[sameIndex]
        val confirmed = incoming.copy(
            readAt = incoming.readAt ?: previous.readAt,
            deliveredAt = incoming.deliveredAt ?: previous.deliveredAt,
        )
        if (previous == confirmed) return existing
        val copy = existing.toMutableList()
        copy[sameIndex] = confirmed
        val previousTime = copy.getOrNull(sameIndex - 1)?.createdAt.orEmpty()
        val currentTime = incoming.createdAt.orEmpty()
        val nextTime = copy.getOrNull(sameIndex + 1)?.createdAt.orEmpty()
        return if (
            (sameIndex == 0 || previousTime <= currentTime) &&
            (sameIndex == copy.lastIndex || currentTime <= nextTime)
        ) copy else copy.sortedBy { it.createdAt.orEmpty() }
    }

    val last = existing.lastOrNull()
    return if (last == null || last.createdAt.orEmpty() <= incoming.createdAt.orEmpty()) {
        existing + incoming
    } else {
        (existing + incoming).sortedBy { it.createdAt.orEmpty() }
    }
}

@Composable
fun ConversationScreen(
    viewModel: AfiliShopViewModel,
    conversationId: String,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProfile: (String) -> Unit = {},
    onProduct: (String) -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
) {
    MaterialTheme(typography = conversationTypography()) {
        ConversationContent(viewModel, conversationId, padding, onBack, onProfile, onProduct, onOpenVideo)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConversationContent(
    viewModel: AfiliShopViewModel,
    conversationId: String,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProfile: (String) -> Unit = {},
    onProduct: (String) -> Unit = {},
    onOpenVideo: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val appState by viewModel.uiState.collectAsStateWithLifecycle()
    val viewerId = appState.user?.id
    TrackVisibleConversation(conversationId, viewerId)
    val repository = remember { CommunityRepository(context) }
    val sharedVideoRepository = remember(context, viewerId) { VideoFeedRepository(context) }
    DisposableEffect(sharedVideoRepository) { onDispose { sharedVideoRepository.close() } }
    val chatSounds = remember(context, conversationId) { runCatching { ConversationSounds(context, conversationId) }.getOrNull() }
    DisposableEffect(chatSounds) { onDispose { chatSounds?.close() } }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val chatPrefs = remember {
        context.getSharedPreferences("afilishop_chat_preferences", Context.MODE_PRIVATE)
    }
    var chatFontSize by remember(chatPrefs) {
        mutableIntStateOf(chatPrefs.getInt(ChatFontSizeKey, DefaultChatFontSize)
            .takeIf { it in ChatFontSizes } ?: DefaultChatFontSize)
    }
    var showFontSizePicker by rememberSaveable { mutableStateOf(false) }
    val initialConversation = remember(viewerId, conversationId) {
        CommunityRepository.cachedConversation(viewerId, conversationId)
    }
    val initialMessages = remember(viewerId, conversationId) {
        CommunityRepository.cachedMessages(viewerId, conversationId)
    }

    var currentUserId by remember(viewerId) { mutableStateOf(viewerId) }
    var appearance by remember(currentUserId, conversationId) {
        mutableStateOf(currentUserId?.let { ConversationAppearance.read(context, it, conversationId) } ?: ConversationAppearance())
    }
    var showThemePicker by remember(currentUserId, conversationId) { mutableStateOf(false) }
    var conversation by remember(viewerId, conversationId) { mutableStateOf(initialConversation) }
    var messages by remember(viewerId, conversationId) { mutableStateOf(initialMessages) }
    var content by rememberSaveable(viewerId, conversationId) { mutableStateOf("") }
    var lastTypingEdit by remember(viewerId, conversationId) { mutableStateOf(0L) }
    var remoteTyping by remember(viewerId, conversationId) { mutableStateOf(false) }
    LaunchedEffect(lastTypingEdit) {
        if (lastTypingEdit != 0L) {
            delay(2_800L)
            lastTypingEdit = 0L
        }
    }
    var conversationLoadFailed by remember(viewerId, conversationId) { mutableStateOf(false) }
    var messagesLoadFailed by remember(viewerId, conversationId) { mutableStateOf(false) }
    var conversationLoadError by remember(viewerId, conversationId) { mutableStateOf<String?>(null) }
    var messagesLoadError by remember(viewerId, conversationId) { mutableStateOf<String?>(null) }
    var pendingTextContent by rememberSaveable(viewerId, conversationId) { mutableStateOf<String?>(null) }
    var pendingTextRequestId by rememberSaveable(viewerId, conversationId) { mutableStateOf<String?>(null) }
    var conversationRetry by remember(viewerId, conversationId) { mutableIntStateOf(0) }
    var loading by remember(viewerId, conversationId) { mutableStateOf(initialMessages.isEmpty()) }
    var accepting by remember { mutableStateOf(false) }
    var moderationNotice by rememberSaveable(viewerId, conversationId) { mutableStateOf<String?>(null) }
    var pausedUntil by rememberSaveable(viewerId, conversationId) { mutableStateOf(0L) }
    var remaining by remember { mutableStateOf(0L) }
    LaunchedEffect(moderationNotice) {
        if (moderationNotice != null) { delay(7_000L); moderationNotice = null }
    }
    LaunchedEffect(lifecycleOwner, viewerId, conversationId) {
        if (viewerId == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                repository.chatPauseUntil(conversationId).onSuccess { serverUntil ->
                    pausedUntil = serverUntil
                }
                delay(5_000L)
            }
        }
    }
    LaunchedEffect(pausedUntil) {
        do {
            remaining = ((pausedUntil - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            if (remaining > 0) delay(1000)
        } while (remaining > 0)
    }
    var uploading by remember { mutableStateOf(false) }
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

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }
    var showSharePosts by remember { mutableStateOf(false) }

    fun reloadMessages() {
        scope.launch {
            messages = repository.loadMessages(conversationId)
        }
    }

    fun sendAttachment(
        uri: Uri,
        mime: String,
        type: String,
        ext: String,
        cleanup: () -> Unit = {},
    ) {
        if (pausedUntil > System.currentTimeMillis() || uploading || conversation?.moderationLocked == true || blocked) {
            cleanup()
            scope.launch { snackbarHostState.showSnackbar(if (pausedUntil > System.currentTimeMillis()) "Aguarde o contador da conversa terminar." else "O envio não está disponível nesta conversa.") }
            return
        }
        uploading = true
        scope.launch {
            try {
                repository.sendAttachment(
                    conversationId = conversationId,
                    contentUri = uri,
                    contentType = mime,
                    attachmentType = type,
                    extension = ext,
                ).onSuccess { sentMessage ->
                    messages = mergeChatMessageFast(messages, sentMessage)
                    chatSounds?.sent(sentMessage.id)
                }.onFailure { failure ->
                    if (failure is com.afilishop.app.data.ChatModerationPause) {
                        pausedUntil = failure.until
                        moderationNotice = failure.message
                        return@onFailure
                    }
                    if ((failure as? SocialModerationRejected)?.receipt?.conversationLocked == true) {
                        conversation = conversation?.copy(moderationLocked = true)
                        messages = emptyList()
                    }
                    scope.launch { snackbarHostState.showSnackbar(if (failure is com.afilishop.app.data.ChatAttachmentFailure) failure.message.orEmpty() else backendFailureMessage(failure, "anexo")) }
                }
            } finally {
                cleanup()
                uploading = false
            }
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().ifBlank { "image/jpeg" }
            val type = if (mime.startsWith("video/")) "video" else "image"
            val ext = extensionForMime(mime, if (type == "video") "mp4" else "jpg")
            sendAttachment(uri, mime, type, ext)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUri
        val file = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && uri != null && file != null) {
            sendAttachment(uri, "image/jpeg", "image", "jpg") {
                runCatching { file.delete() }
            }
        } else {
            runCatching { file?.delete() }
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
        pendingCameraFile = file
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
            val activeRecorder = try { newChatRecorder(context, file) }
            catch (failure: Exception) { file.delete(); throw failure }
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
            requireNotNull(active).stop()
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
        sendAttachment(uri, "audio/mp4", "audio", "m4a") {
            runCatching { file.delete() }
        }
    }

    fun cancelAudioRecording() {
        if (!recording) return
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        recordingFile?.delete()
        recordingFile = null
        recording = false
    }

    LaunchedEffect(recording) {
        if (recording) {
            delay(60_000L)
            stopAudioAndSend()
        }
    }

    val sendText: (String?) -> Unit = { explicitText ->
        val text = (explicitText ?: content).trim()
        val senderId = currentUserId
        val canSendNow = conversationAccess(senderId, conversation?.status, conversation?.requestedBy,
            messages.any { it.senderId == senderId }, blocked, conversation?.moderationLocked == true).canSend
        if (text.isNotBlank() && senderId != null && canSendNow && pausedUntil <= System.currentTimeMillis() && !uploading) {
            val requestId = if (pendingTextContent == text) pendingTextRequestId ?: UUID.randomUUID().toString()
                else UUID.randomUUID().toString()
            pendingTextContent = text
            pendingTextRequestId = requestId
            val localId = "local-$requestId"
            val optimisticMessage = CommunityMessage(
                id = localId, conversationId = conversationId, senderId = senderId,
                content = text, createdAt = Instant.now().toString(),
            )
            lastTypingEdit = 0L
            if (explicitText == null) content = ""
            uploading = true
            messages = mergeChatMessageFast(messages, optimisticMessage)
            scope.launch {
                try {
                    repository.sendMessage(conversationId, text, requestId)
                        .onSuccess { sentMessage ->
                            messages = mergeChatMessageFast(messages.filterNot { it.id == localId }, sentMessage)
                            chatSounds?.sent(sentMessage.id)
                            pendingTextContent = null
                            pendingTextRequestId = null
                        }
                        .onFailure { failure ->
                            messages = messages.filterNot { it.id == localId }
                            if (failure is com.afilishop.app.data.ChatModerationPause) {
                                pausedUntil = failure.until
                                moderationNotice = failure.message
                                pendingTextContent = null
                                pendingTextRequestId = null
                                return@onFailure
                            }
                            if (failure is com.afilishop.app.data.ChatSendRejected) {
                                moderationNotice = failure.message
                                pendingTextContent = null
                                pendingTextRequestId = null
                                return@onFailure
                            }
                            val rejected = failure as? SocialModerationRejected
                            if (rejected?.receipt?.conversationLocked == true) {
                                conversation = conversation?.copy(moderationLocked = true)
                                messages = emptyList()
                            }
                            // Keep the same UUID for a lost-response retry; do not
                            // reinsert rejected text or replace a newly typed draft.
                            if (rejected == null && content.isBlank()) content = text
                            if (rejected != null) {
                                pendingTextContent = null
                                pendingTextRequestId = null
                            }
                            snackbarHostState.showSnackbar(backendFailureMessage(failure, "mensagem"))
                        }
                } finally {
                    uploading = false
                }
            }
        }
    }

    DisposableEffect(repository) {
        onDispose {
            if (recording) {
                runCatching { recorder?.stop() }
            }
            runCatching { recorder?.release() }
            runCatching { recordingFile?.delete() }
            runCatching { pendingCameraFile?.delete() }
            repository.close()
        }
    }

    LaunchedEffect(conversationId, lifecycleOwner, viewerId, conversationRetry) {
        val activeViewerId = viewerId ?: repository.currentUserId()
        currentUserId = activeViewerId

        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Presence must never block the chat's first frame.
            launch { repository.touchLastSeen() }
 
            messagesLoadFailed = false
            messagesLoadError = null
            loading = messages.isEmpty()
            launch {
                conversationLoadFailed = false
                conversationLoadError = null
                val result = runCatching { repository.loadConversation(conversationId, reportFailure = true) }
                    .onFailure { if (it is CancellationException) throw it }
                result.onFailure { failure ->
                    conversationLoadFailed = true
                    conversationLoadError = backendFailureMessage(failure, "conversa")
                    if (failure is BackendFailure && failure.kind in setOf(
                        BackendFailureKind.AUTHENTICATION, BackendFailureKind.PERMISSION,
                    )) conversation = null
                }
                val loaded = result.getOrNull()
                if (loaded != null) conversation = loaded
                if (loaded == null && conversation == null && result.isSuccess) {
                    conversationLoadFailed = true
                    conversationLoadError = "Esta conversa não está disponível para sua conta."
                }
                if (loaded != null) {
                    runCatching { repository.loadConversationProfile(loaded) }
                        .onFailure { if (it is CancellationException) throw it }
                        .getOrNull()?.let { profile ->
                            // Display metadata must not undo a newer safety state.
                            conversation = conversation?.copy(otherProfile = profile)
                        }
                }
            }
            val messagesRequest = async {
                runCatching { repository.loadMessages(conversationId, reportFailure = true) }
                    .onFailure { if (it is CancellationException) throw it }
            }

            // Messages are painted as soon as they arrive; the header profile can
            // finish independently. Cached content remains visible during refresh.
            val loadedMessages = messagesRequest.await()
            messagesLoadFailed = loadedMessages.isFailure
            messagesLoadError = loadedMessages.exceptionOrNull()?.let { backendFailureMessage(it, "mensagens") }
            loadedMessages.onSuccess { loaded ->
                val localPending = messages.filter { it.id.startsWith("local-") }
                messages = mergeReceiptSnapshot(messages, (loaded + localPending).distinctBy { it.id }).sortedBy { it.createdAt.orEmpty() }
            }
            loading = false



            // Realtime entrega novas mensagens assim que o Supabase confirmar o INSERT.
            // O fallback de 30 s existe só para autocorreção após perda/reconexão de rede.
            launch {
                repository.observeMessages(conversationId)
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
                    .catch { /* fallback abaixo mantém a conversa consistente */ }
                    .collect { incoming ->
                        if (incoming.senderId != activeViewerId) {
                            val isNew = messages.none { it.id == incoming.id }
                            remoteTyping = false
                            val age = System.currentTimeMillis() - messageEpochMillis(incoming.createdAt)
                            if (activeViewerId != null && isNew && incoming.readAt == null && incoming.deletedAt == null &&
                                !blocked && conversation?.moderationLocked != true && age in -5_000L..30_000L) {
                                chatSounds?.received(incoming.id)
                            }
                        }
                        val withoutMatchingOptimistic = if (incoming.senderId == activeViewerId) {
                            val optimistic = messages.firstOrNull { message ->
                                message.id.startsWith("local-") &&
                                    message.senderId == incoming.senderId &&
                                    message.content == incoming.content
                            }
                            if (optimistic != null) {
                                messages.filterNot { it.id == optimistic.id }
                            } else {
                                messages
                            }
                        } else {
                            messages
                        }

                        messages = if (incoming.deletedAt != null) {
                            withoutMatchingOptimistic.filterNot { it.id == incoming.id }
                        } else {
                            mergeChatMessageFast(withoutMatchingOptimistic, incoming)
                        }


                    }
            }

            launch {
                repository.observeConversationState(conversationId)
                    .retryWhen { _, _ -> delay(5_000); true }
                    .collect { updated ->
                        val wasLocked = conversation?.moderationLocked == true
                        conversation = updated.copy(otherProfile = updated.otherProfile ?: conversation?.otherProfile)
                        conversationLoadFailed = false
                        if (updated.moderationLocked) messages = emptyList()
                        else if (wasLocked) messages = repository.loadMessages(conversationId)
                    }
            }

            while (true) {
                delay(30_000)

                val freshResult = runCatching { repository.loadMessages(conversationId, reportFailure = true) }
                    .onFailure { if (it is CancellationException) throw it }
                messagesLoadFailed = freshResult.isFailure
                messagesLoadError = freshResult.exceptionOrNull()?.let { backendFailureMessage(it, "mensagens") }
                val freshMessages = freshResult.getOrElse { messages.filterNot { it.id.startsWith("local-") } }
                val pendingLocal = messages.filter { it.id.startsWith("local-") }
                val mergedMessages = mergeReceiptSnapshot(messages, (freshMessages + pendingLocal).distinctBy { it.id })
                    .sortedBy { it.createdAt.orEmpty() }
                if (mergedMessages != messages) {
                    messages = mergedMessages

                }

                repository.loadConversation(conversationId)?.let { conversation = it }
            }
        }
    }

    if (showThemePicker) {
        val owner = currentUserId
        if (owner != null) {
            ConversationThemeDialog(
                current = appearance,
                onDismiss = { showThemePicker = false },
                onApply = { selected ->
                    if (currentUserId == owner) {
                        selected.save(context, owner, conversationId)
                        appearance = selected
                    }
                    showThemePicker = false
                },
            )
        }
    }

    val userId = currentUserId
    val otherId = userId?.let { conversation?.otherUserId(it) }
    val other = conversation?.otherProfile
    val online = isChatOnline(other?.lastSeenAt)
    val incomingPending = conversation?.status == "pending" && conversation?.requestedBy != userId
    val outgoingPending = conversation?.status == "pending" && conversation?.requestedBy == userId
    val requestMessageAlreadySent = outgoingPending && messages.any { it.senderId == userId }
    val waitingForRequestAcceptance = outgoingPending && requestMessageAlreadySent
    val pinned = conversation?.pinned == true
    val safetyLocked = conversation?.moderationLocked == true
    val access = conversationAccess(userId, conversation?.status, conversation?.requestedBy,
        messages.any { it.senderId == userId }, blocked, safetyLocked)
    val canSend = access.canSend && remaining == 0L
    LaunchedEffect(canSend) { if (!canSend && recording) cancelAudioRecording() }
    val typingAllowed = canSend && conversation?.status == "accepted" && otherId != null
    val localTyping = typingAllowed && !uploading && !recording && content.isNotBlank() && lastTypingEdit != 0L
    val latestLocalTyping by rememberUpdatedState(localTyping)

    // Lifecycle-scoped, throttled heartbeat; expiry also covers disconnects and app termination.
    LaunchedEffect(viewerId, conversationId, typingAllowed, lifecycleOwner) {
        if (!typingAllowed) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var published = false
            snapshotFlow { latestLocalTyping }.collectLatest { active ->
                if (active) {
                    published = true
                    do {
                        repository.setChatTyping(conversationId, true)
                        delay(1_800L)
                    } while (latestLocalTyping)
                } else if (published) {
                    repository.setChatTyping(conversationId, false)
                    published = false
                }
            }
        }
    }
    LaunchedEffect(viewerId, conversationId, otherId, typingAllowed, lifecycleOwner) {
        remoteTyping = false
        val peer = otherId ?: return@LaunchedEffect
        if (!typingAllowed) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                repository.observeChatTyping(conversationId, peer)
                    .retryWhen { _, attempt -> remoteTyping = false; delay(if (attempt < 3) 5_000L else 30_000L); true }
                    .collectLatest { signal ->
                        val left = runCatching {
                            Instant.parse(signal.typingUntil).toEpochMilli() - System.currentTimeMillis()
                        }.getOrDefault(0L).coerceIn(0L, 5_000L)
                        remoteTyping = left > 0
                        if (left > 0) delay(left)
                        remoteTyping = false
                    }
            } finally { remoteTyping = false }
        }
    }
    val clearedMessages = remember(messages, safetyLocked, clearedAt) {
        if (safetyLocked) {
            emptyList()
        } else if (clearedAt <= 0L) {
            messages
        } else {
            messages.filter { messageEpochMillis(it.createdAt) > clearedAt }
        }
    }
    val visibleMessages = remember(clearedMessages, searchQuery) {
        if (searchQuery.isBlank()) {
            clearedMessages
        } else {
            clearedMessages.filter { it.content.orEmpty().contains(searchQuery.trim(), ignoreCase = true) }
        }
    }

    val avatarRows = remember(visibleMessages) {
        visibleMessages.mapIndexedNotNull { index, message ->
            message.id.takeIf { visibleMessages.getOrNull(index + 1)?.senderId != message.senderId }
        }.toSet()
    }

    LaunchedEffect(otherId) {
        blocked = otherId?.let { repository.isUserBlocked(it) } ?: false
    }

    // Delivery requires the recipient's client to receive the record. Reading
    // requires the message to be visible while this conversation is foregrounded.
    val receiptAllowed = userId != null && conversation != null && !blocked && !safetyLocked && !loading && !messagesLoadFailed
    val latestReceiptMessages by rememberUpdatedState(clearedMessages)
    val latestSearchMode by rememberUpdatedState(searchMode || searchQuery.isNotBlank())
    LaunchedEffect(viewerId, conversationId, receiptAllowed, lifecycleOwner) {
        if (!receiptAllowed) return@LaunchedEffect
        val recipient = userId ?: return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val deliveryRetry = mutableMapOf<String, Long>()
            val readRetry = mutableMapOf<String, Long>()
            var openedConfirmed = false
            var nextReadAttempt = 0L
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val received = latestReceiptMessages.filter { it.senderId != recipient && it.deletedAt == null && !it.id.startsWith("local-") }
                // A loaded, foreground conversation is opened by this recipient.
                if (!latestSearchMode && now >= nextReadAttempt &&
                    (!openedConfirmed || received.any { it.readAt == null })) {
                    nextReadAttempt = now + 3_000L
                    if (repository.markRead(conversationId)) {
                        openedConfirmed = true
                        val refreshed = repository.loadMessages(conversationId)
                        messages = mergeReceiptSnapshot(messages, (refreshed + messages.filter { it.id.startsWith("local-") }).distinctBy { it.id })
                            .sortedBy { it.createdAt.orEmpty() }
                        conversation = conversation?.copy(unread = 0)
                    }
                }
                val deliverIds = received.filter {
                    it.deliveredAt == null && it.readAt == null && now >= (deliveryRetry[it.id] ?: 0L)
                }.map { it.id }
                if (deliverIds.isNotEmpty()) {
                    deliverIds.forEach { deliveryRetry[it] = now + 3_000L }
                    repository.acknowledgeChatMessages(conversationId, deliverIds, false).forEach { receipt ->
                        messages = mergeChatMessageFast(messages, receipt)
                    }
                }
                if (!latestSearchMode) {
                    val layout = listState.layoutInfo
                    val visible = layout.visibleItemsInfo.filter { item ->
                        val shown = minOf(item.offset + item.size, layout.viewportEndOffset) -
                            maxOf(item.offset, layout.viewportStartOffset)
                        shown > 0 && shown >= minOf(item.size, layout.viewportEndOffset - layout.viewportStartOffset) * .55f
                    }.mapNotNull { it.key as? String }.toSet()
                    val readIds = latestReceiptMessages.filter {
                        it.id in visible && it.senderId != recipient && it.deletedAt == null &&
                            it.readAt == null && now >= (readRetry[it.id] ?: 0L)
                    }.map { it.id }
                    if (readIds.isNotEmpty()) {
                        readIds.forEach { readRetry[it] = now + 3_000L }
                        repository.acknowledgeChatMessages(conversationId, readIds, true).forEach { receipt ->
                            messages = mergeChatMessageFast(messages, receipt)
                        }
                    }
                }
                delay(400L)
            }
        }
    }

    LaunchedEffect(safetyLocked) {
        if (safetyLocked) {
            messages = emptyList()
            content = ""
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            recordingFile?.delete()
            recordingFile = null
            recording = false
            snackbarHostState.showSnackbar("Conversa indisponível por segurança. O caso será revisado.")
        }
    }

    MessagingScaffold(
        padding = padding,
        containerColor = ConversationBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = ConversationBlack),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ArrowBack,
                            "Voltar",
                            tint = ConversationText,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                title = {
                    ConversationIdentity(other, otherId, online, onProfile)
                },
                actions = {
                    IconButton(onClick = { showReportDialog = true }, enabled = otherId != null) {
                        Icon(Icons.Default.Flag, "Denunciar", tint = ConversationText, modifier = Modifier.size(20.dp))
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Default.MoreVert,
                                "Opções",
                                tint = ConversationText,
                                modifier = Modifier.size(22.dp),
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
                            if (currentUserId != null) {
                                ChatMenuItem(Icons.Default.Image, "Tema da conversa") {
                                    menuExpanded = false
                                    showThemePicker = true
                                }
                            }
                            ChatMenuItem(Icons.Default.TextFields, "Tamanho da fonte") {
                                menuExpanded = false
                                showFontSizePicker = true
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
                .padding(inner)
                .consumeWindowInsets(inner),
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
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ConversationInput,
                        unfocusedContainerColor = ConversationInput,
                        focusedBorderColor = ConversationOrange,
                        unfocusedBorderColor = ConversationLine,
                        focusedTextColor = ConversationText,
                        unfocusedTextColor = ConversationText,
                        cursorColor = ConversationOrange,
                    ),
                )
            }

            if (blocked) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = ConversationInput,
                ) {
                    Text(
                        "Você bloqueou este usuário. Desbloqueie pelo menu para voltar a conversar.",
                        color = ConversationMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }

            if (incomingPending && !safetyLocked) {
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
                            color = ConversationText,
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp,
                        )
                        Button(
                            onClick = {
                                accepting = true
                                scope.launch {
                                    if (repository.acceptConversation(conversationId)) {
                                        // An acknowledged acceptance enables replies immediately;
                                        // a slower refresh must not reset the conversation to null.
                                        conversation = conversation?.copy(status = "accepted")
                                        repository.loadConversation(conversationId)?.let { conversation = it }
                                    } else {
                                        snackbarHostState.showSnackbar("Não foi possível aceitar a conversa. Tente novamente.")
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
                if (appearance.wallpaperId != "original" || appearance.photoUri != null) ThemeWallpaper(appearance, Modifier.fillMaxSize())
                when {
                    loading && visibleMessages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ConversationOrange)
                    }

                    messagesLoadFailed && visibleMessages.isEmpty() -> Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(messagesLoadError ?: "Não foi possível mostrar as mensagens.",
                            color = ConversationMuted, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp))
                        TextButton(onClick = { conversationRetry++ }) { Text("Tentar novamente", color = ConversationOrange) }
                    }

                    visibleMessages.isEmpty() && (other == null || safetyLocked || searchQuery.isNotBlank()) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (safetyLocked) "Conversa indisponível por segurança."
                            else if (searchQuery.isBlank()) "Comece a conversa por aqui." else "Nenhuma mensagem encontrada.",
                            color = ConversationMuted,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    else -> ConversationTimeline(
                        messages = visibleMessages,
                        currentUserId = userId,
                        listState = listState,
                        modifier = Modifier.fillMaxSize(),
                        followLatest = searchQuery.isBlank(),
                        profileHeader = if (searchQuery.isBlank() && other != null) ({ ConversationProfileIntro(other, otherId, online, onProfile) }) else null,
                        showVoiceNotice = recording,
                        typingProfile = other.takeIf { typingAllowed && searchQuery.isBlank() },
                        isRemoteTyping = remoteTyping && typingAllowed && searchQuery.isBlank(),
                        typingAccent = if (appearance.bubbleId == "original" && appearance.wallpaperId == "original") Color(0xFFFF8A28)
                            else chatPreset(if (appearance.bubbleId != "original") appearance.bubbleId else appearance.wallpaperId).accent,
                        typingBackground = if (appearance.bubbleId == "original" && appearance.wallpaperId == "original") ConversationIncoming
                            else androidx.compose.ui.graphics.lerp(ConversationIncoming,
                                chatPreset(if (appearance.bubbleId != "original") appearance.bubbleId else appearance.wallpaperId).bubble, .12f),
                    ) { message, own ->
                        if (!own && message.isFlagged) {
                            MessageSafetyNotice()
                        }
                        MessageBubble(
                            fontSizeSp = chatFontSize,
                            videoRepository = sharedVideoRepository,
                            onOpenVideo = onOpenVideo,
                            outgoingColor = if (appearance.bubbleId == "original") Color(0xFFA84A15) else appearance.bubbleColor,
                            incomingProfile = other,
                            showIncomingAvatar = message.id in avatarRows,
                            message = message,
                            own = own,
                            repository = repository,
                            onUpdate = { updated ->
                                messages = messages.map { if (it.id == updated.id) updated else it }
                            },
                            onDeleted = { deletedId ->
                                messages = messages.filterNot { it.id == deletedId }
                            },
                            onProduct = onProduct,
                        )
                    }
                }
            }

            if (conversation == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (conversationLoadFailed) (conversationLoadError ?: "Não foi possível abrir esta conversa.") + " Seu rascunho será mantido."
                        else "Carregando a conversa. Você já pode escrever sua mensagem.",
                        modifier = Modifier.weight(1f),
                        color = ConversationMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (conversationLoadFailed) TextButton(onClick = { conversationRetry++ }) {
                        Text("Tentar novamente", color = ConversationOrange)
                    }
                }
            }
            if (moderationNotice != null || remaining > 0) {
                val time = "%d:%02d".format(remaining / 60, remaining % 60)
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF29231F),
                    border = BorderStroke(1.dp, Color(0xFF634936)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Shield, null, Modifier.size(20.dp), tint = Color(0xFFFFB679))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(if (moderationNotice != null) "Aviso de convivência" else "Envio pausado",
                                color = Color(0xFFFFD5B3), style = MaterialTheme.typography.labelLarge)
                            moderationNotice?.let { notice -> Text(notice, color = Color(0xFFF0E3D9), style = MaterialTheme.typography.bodySmall) }
                            if (remaining > 0) HorizontalDivider(color = Color(0xFF634936), modifier = Modifier.padding(vertical = 4.dp))
                            if (remaining > 0) Text("Você pode enviar em $time",
                                color = Color(0xFFE5B894), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            ChatComposer(
                fontSizeSp = chatFontSize,
                content = content, onContentChange = { next ->
                    if (next != content) lastTypingEdit = if (next.isBlank()) 0L else SystemClock.elapsedRealtime()
                    content = next
                },
                canSend = canSend,
                canCompose = access.canCompose && remaining == 0L,
                moderationPaused = remaining > 0,
                conversationPending = conversation == null,
                blocked = blocked || safetyLocked,
                waitingForRequestAcceptance = waitingForRequestAcceptance,
                uploading = uploading,
                recording = recording,
                readRecordingAmplitude = { recorder?.maxAmplitude ?: 0 },
                onSend = { sendText(null) },
                onQuickReaction = { sendText(it) },
                onSharePost = { showSharePosts = true },
                onCancelAudio = ::cancelAudioRecording,
                onAudioAction = {
                    when {
                        recording -> stopAudioAndSend()
                        !canSend || uploading -> Unit
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED -> beginAudioRecording()
                        else -> audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onPickMedia = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onCamera = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED) launchCameraCapture()
                    else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                },
            )
        }
    }

    if (showSharePosts && viewerId != null) {
        var ownVideos by remember(viewerId) { mutableStateOf<List<com.afilishop.app.model.SocialVideo>>(emptyList()) }
        var loadingOwn by remember(viewerId) { mutableStateOf(true) }
        var ownError by remember(viewerId) { mutableStateOf(false) }
        var ownRetry by remember(viewerId) { mutableIntStateOf(0) }
        LaunchedEffect(viewerId, ownRetry) {
            loadingOwn = true
            ownError = false
            ownVideos = emptyList()
            try {
                ownVideos = viewModel.ownSharePublications(viewerId)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { ownError = true }
            finally { loadingOwn = false }
        }
        SharePublicationScreen(
            videos = ownVideos.filter { it.isActive && it.userId == viewerId },
            loading = loadingOwn,
            loadError = ownError,
            onRetry = { ownRetry++ },
            recipient = other?.displayName ?: "Conversa",
            dark = ConversationDark,
            canSend = canSend && !uploading && !recording,
            onBack = { showSharePosts = false },
            onSend = { video ->
                if (video.userId == viewerId && video.isActive && viewModel.uiState.value.user?.id == viewerId) {
                    showSharePosts = false
                    sendText("${BuildConfig.API_BASE_URL.trimEnd('/')}/videos?v=${Uri.encode(video.id)}")
                }
            },
        )
    }

    if (showFontSizePicker) {
        ChatFontSizeDialog(
            currentSize = chatFontSize,
            onDismiss = { showFontSizePicker = false },
            onApply = { size ->
                chatFontSize = size
                chatPrefs.edit().putInt(ChatFontSizeKey, size).apply()
                showFontSizePicker = false
            },
        )
    }

    if (showBlockDialog) {
        AlertDialog(
            onDismissRequest = { showBlockDialog = false },
            containerColor = ConversationMenu,
            title = { Text("Bloquear usuário?", color = ConversationText, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Você deixará de receber novas mensagens deste usuário até desbloquear.",
                    color = ConversationMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text("Cancelar", color = ConversationText)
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
            title = { Text("Limpar conversa?", color = ConversationText, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "As mensagens serão ocultadas somente para você neste aparelho. A outra pessoa continuará vendo a conversa.",
                    color = ConversationMuted,
                )
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancelar", color = ConversationText)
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
        PremiumReportDialog(
            reason = reportReason,
            onReasonChange = { reportReason = it.take(500) },
            dark = ConversationDark,
            canReport = otherId != null,
            onDismiss = {
                showReportDialog = false
                reportReason = ""
            },
            onSubmit = {
                val target = otherId
                val reason = reportReason.trim()
                if (target != null && reason.isNotBlank()) {
                    showReportDialog = false
                    reportReason = ""
                    scope.launch {
                        if (repository.reportUser(conversationId, target, reason)) {
                            snackbarHostState.showSnackbar("Denúncia enviada para análise.")
                        } else {
                            snackbarHostState.showSnackbar("Não foi possível enviar a denúncia.")
                        }
                    }
                }
            },
        )
    }
}

@Composable
private fun ChatFontSizeDialog(
    currentSize: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    var selectedSize by rememberSaveable(currentSize) { mutableIntStateOf(currentSize) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ConversationMenu,
        title = { Text("Tamanho da fonte", color = ConversationText, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Vale para todas as conversas neste aparelho.", color = ConversationMuted)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tamanho do texto", color = ConversationText)
                    Text("${selectedSize}", color = ConversationMuted)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("A", color = ConversationText, fontSize = 14.sp)
                    Slider(
                        value = selectedSize.toFloat(),
                        onValueChange = { selectedSize = it.roundToInt().coerceIn(ChatFontSizes.first, ChatFontSizes.last) },
                        valueRange = ChatFontSizes.first.toFloat()..ChatFontSizes.last.toFloat(),
                        steps = ChatFontSizes.last - ChatFontSizes.first - 1,
                        modifier = Modifier.weight(1f).semantics { contentDescription = "Tamanho da fonte das mensagens" },
                        colors = SliderDefaults.colors(
                            thumbColor = ConversationOrange,
                            activeTrackColor = ConversationOrange,
                        ),
                    )
                    Text("A", color = ConversationText, fontSize = 26.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Menor", color = ConversationMuted, fontSize = 12.sp)
                    TextButton(onClick = { selectedSize = DefaultChatFontSize }) {
                        Text("Restaurar padrão", color = ConversationOrange)
                    }
                    Text("Maior", color = ConversationMuted, fontSize = 12.sp)
                }
                Surface(shape = RoundedCornerShape(16.dp), color = ConversationIncoming) {
                    Text(
                        "Olá! Tudo bem com você?",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        color = ConversationText,
                        fontSize = selectedSize.sp,
                        lineHeight = (selectedSize + 7).sp,
                    )
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = ConversationText) } },
        confirmButton = { TextButton(onClick = { onApply(selectedSize) }) { Text("Aplicar", color = ConversationOrange) } },
    )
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
                color = ConversationText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        },
        leadingIcon = {
            Icon(icon, null, tint = ConversationText, modifier = Modifier.size(22.dp))
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
    )
}

@Composable
private fun ChatAvatar(profile: CommunityProfile?, online: Boolean, size: Int) {
    Box(modifier = Modifier.size(size.dp)) {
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
internal fun MessageBubble(
    message: CommunityMessage,
    own: Boolean,
    repository: CommunityRepository,
    onProduct: (String) -> Unit,
    onUpdate: (CommunityMessage) -> Unit,
    onDeleted: (String) -> Unit,
    outgoingColor: Color = Color(0xFFA84A15),
    incomingProfile: CommunityProfile? = null,
    showIncomingAvatar: Boolean = false,
    fontSizeSp: Int = DefaultChatFontSize,
    videoRepository: VideoFeedRepository? = null,
    onOpenVideo: (String) -> Unit = {},
) {
    val shared = remember(message.content, message.attachmentType) {
        if (message.attachmentType.isNullOrBlank()) parseSharedChatVideo(message.content) else null
    }
    var publication by remember(shared?.id, message.isFlagged, videoRepository) { mutableStateOf<SocialVideo?>(null) }
    var previewLoading by remember(shared?.id, message.isFlagged) { mutableStateOf(shared != null && !message.isFlagged) }
    var previewFailed by remember(shared?.id, message.isFlagged) { mutableStateOf(false) }
    var previewRetry by remember(shared?.id) { mutableIntStateOf(0) }
    LaunchedEffect(shared?.id, message.isFlagged, videoRepository, previewRetry) {
        if (shared == null || message.isFlagged || videoRepository == null) {
            previewLoading = false
            return@LaunchedEffect
        }
        previewLoading = true
        previewFailed = false
        try {
            publication = videoRepository.loadSharedVideoById(shared.id)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { previewFailed = true }
        finally { previewLoading = false }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("chat-message-" + message.id), contentAlignment = if (own) Alignment.CenterEnd else Alignment.CenterStart) {
        val maxWidth = (this.maxWidth * 0.78f).coerceAtMost(440.dp)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (!own && incomingProfile != null) {
                if (showIncomingAvatar) ChatAvatar(incomingProfile, false, 30)
                else Spacer(Modifier.width(30.dp))
            }
        Column(Modifier.widthIn(max = maxWidth), horizontalAlignment = if (own) Alignment.End else Alignment.Start) {
            MessageInteractions(
                message = message,
                own = own,
                repository = repository,
                onUpdate = onUpdate,
                onDeleted = onDeleted,
                allowEdit = shared == null,
                onOpen = if (shared != null && publication != null && !message.isFlagged) ({ onOpenVideo(shared.id) }) else null,
            ) { interactionModifier ->
                if (shared != null) {
                    // Shared videos are standalone media cards, not tinted text
                    // bubbles. Keep the existing long press and tap behavior.
                    Column(interactionModifier.widthIn(max = maxWidth),
                        horizontalAlignment = if (own) Alignment.End else Alignment.Start) {
                        SharedChatVideoCard(publication, previewLoading, previewFailed,
                            onRetry = { previewRetry++ })
                        if (shared.note.isNotBlank()) {
                            Surface(
                                modifier = Modifier.padding(top = 4.dp),
                                shape = RoundedCornerShape(12.dp),
                                color = if (own) outgoingColor else ConversationIncoming,
                                contentColor = if (own) Color(0xFFFFF4E9) else ConversationText,
                            ) {
                                Text(shared.note, style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 7).sp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                            }
                        }
                        MessageMetadata(message, own, Modifier.align(Alignment.End).padding(top = 4.dp),
                            bubbleColor = ConversationBlack)
                    }
                } else Surface(
                    modifier = interactionModifier.widthIn(max = maxWidth),
                    shape = RoundedCornerShape(
                        topStart = 17.dp, topEnd = 17.dp,
                        bottomStart = if (own) 17.dp else 4.dp,
                        bottomEnd = if (own) 4.dp else 17.dp,
                    ),
                    color = if (own) outgoingColor else ConversationIncoming,
                    contentColor = if (own) Color(0xFFFFF4E9) else ConversationText,
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        if (!message.attachmentType.isNullOrBlank()) {
                            ChatAttachmentPreview(repository, message.attachmentType, message.attachmentUrl, own, onProduct)
                            if (!message.content.isNullOrBlank()) {
                                Text(message.content, style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 7).sp),
                                    modifier = Modifier.padding(top = 6.dp))
                            }
                            MessageMetadata(message, own, Modifier.align(Alignment.End).padding(top = 4.dp), bubbleColor = if (own) outgoingColor else ConversationIncoming)
                        } else {
                            ChatTextWithMetadata(message, own, if (own) outgoingColor else ConversationIncoming, fontSizeSp)
                        }
                    }
                }
            }
        }
        }
    }
}

private data class SharedChatVideo(val id: String, val note: String)

// Only the exact first-party publication URL on the last line becomes a card.
// Keep the original moderated message wire format for compatibility with Lovable.
private fun parseSharedChatVideo(content: String?): SharedChatVideo? {
    val value = content.orEmpty().trim()
    val lastLine = value.substringAfterLast('\n').trim()
    val expected = Uri.parse(BuildConfig.API_BASE_URL.trimEnd('/'))
    val address = runCatching { Uri.parse(lastLine) }.getOrNull() ?: return null
    if (!address.isHierarchical || address.scheme != expected.scheme ||
        !address.host.equals(expected.host, ignoreCase = true) || address.port != expected.port ||
        address.userInfo != null || address.path?.trimEnd('/') != "${expected.path.orEmpty().trimEnd('/')}/videos") return null
    val id = runCatching { address.getQueryParameters("v").singleOrNull() }.getOrNull() ?: return null
    if (!Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}").matches(id)) return null
    val note = if (value.contains('\n')) value.substringBeforeLast('\n').trim() else ""
    return SharedChatVideo(id, note)
}

@Composable
private fun SharedChatVideoCard(
    video: SocialVideo?,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    Column(Modifier.width(180.dp)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xFF202124)),
            contentAlignment = Alignment.Center,
        ) {
            // The app already registers Coil's VideoFrameDecoder.
            val sources = remember(video?.id, video?.thumbnailUrl, video?.coverUrl, video?.videoUrl) {
                listOfNotNull(video?.thumbnailUrl, video?.coverUrl, video?.videoUrl)
                    .filter { it.startsWith("https://", ignoreCase = true) }.distinct()
            }
            var sourceIndex by remember(sources) { mutableIntStateOf(0) }
            val cover = sources.getOrNull(sourceIndex)
            if (cover != null) {
                AsyncImage(model = cover, contentDescription = "Prévia do vídeo compartilhado",
                    modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    onError = { if (sourceIndex < sources.size) sourceIndex++ })
            }
            when {
                loading -> CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                video != null -> Box(Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, "Abrir vídeo no feed", tint = Color.White, modifier = Modifier.size(32.dp))
                }
                else -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(10.dp)) {
                    Icon(Icons.Default.Videocam, null, tint = Color.White.copy(alpha = .75f))
                    Text(if (failed) "Não foi possível carregar" else "Vídeo indisponível",
                        color = Color.White, textAlign = TextAlign.Center, fontSize = 13.sp)
                    if (failed) TextButton(onClick = onRetry) { Text("Tentar novamente", color = Color.White) }
                }
            }
        }
        if (video != null) {
            val author = video.profile?.displayName?.takeIf { it.isNotBlank() }
                ?: video.profile?.username?.takeIf { it.isNotBlank() }
                ?: "Vídeo compartilhado"
            Text(author, color = ConversationText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
            video.caption?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = ConversationMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ChatTextWithMetadata(message: CommunityMessage, own: Boolean, bubbleColor: Color, fontSizeSp: Int) {
    val text = message.content.orEmpty()
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 7).sp)
    // A larger accessibility font or edited receipt gets its own metadata row.
    // Reserve inline timestamps for very short messages so the body stays readable.
    if (text.length <= 12 && !text.contains('\n') && message.editedAt == null &&
        LocalDensity.current.fontScale * fontSizeSp / DefaultChatFontSize <= 1.15f) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(text, style = style, modifier = Modifier.weight(1f, fill = false))
            MessageMetadata(message, own, bubbleColor = bubbleColor)
        }
    } else {
        Column(horizontalAlignment = if (own) Alignment.End else Alignment.Start) {
            Text(text, style = style)
            MessageMetadata(message, own, Modifier.align(Alignment.End).padding(top = 2.dp), bubbleColor = bubbleColor)
        }
    }
}

@Composable
private fun MessageMetadata(message: CommunityMessage, own: Boolean, modifier: Modifier = Modifier, bubbleColor: Color) {
    val timeColor = remember(bubbleColor, own, ConversationDark) {
        val neutral = if (own) androidx.compose.ui.graphics.lerp(Color.White, bubbleColor, .12f)
            else if (bubbleColor.luminance() < .5f) Color(0xFFA7ABB3) else Color(0xFF737780)
        chatContrastColor(neutral, bubbleColor, 4.5f)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        if (message.editedAt != null) Text("Editado", style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp), color = timeColor)
        Text(chatTime(message.createdAt), style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp), color = timeColor)
        if (own) AnimatedMessageReceipt(message, bubbleColor, timeColor)
    }
}

/** A one-shot animation for actual status changes, never a timed simulation of reading. */
@Composable
private fun AnimatedMessageReceipt(message: CommunityMessage, bubbleColor: Color, neutralColor: Color) {
    val readColor = remember(bubbleColor) { chatReadColor(bubbleColor) }
    val stage = when {
        message.readAt != null -> 3
        message.deliveredAt != null -> 2
        !message.id.startsWith("local-") -> 1
        else -> 0
    }
    var previousStage by remember(message.id) { mutableIntStateOf(stage) }
    val progress = remember(message.id) { Animatable(1f) }
    LaunchedEffect(stage) {
        if (stage != previousStage) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
            previousStage = stage
        }
    }
    val description = when (stage) {
        3 -> "Visualizada"
        2 -> "Entregue, não visualizada"
        1 -> "Enviada, aguardando entrega"
        else -> "Enviando"
    }
    Canvas(Modifier.size(width = 19.dp, height = 13.dp).semantics { contentDescription = description }) {
        val p = progress.value
        val white = neutralColor
        val blue = readColor
        val oldColor = if (previousStage == 3) blue else white
        val tint = androidx.compose.ui.graphics.lerp(oldColor, if (stage == 3) blue else white, p)
        val stroke = 1.65.dp.toPx()
        val pulse = if (stage == 3 && previousStage != 3) kotlin.math.sin(Math.PI * p).toFloat() else 0f
        fun check(x: Float, alpha: Float) {
            val start = Offset(size.width * x, size.height * .53f)
            val middle = Offset(size.width * (x + .17f), size.height * .79f)
            val end = Offset(size.width * (x + .48f), size.height * .25f)
            val c = tint.copy(alpha = alpha)
            if (pulse > 0f) {
                drawLine(blue.copy(alpha = .17f * pulse), start, middle, stroke * 2.7f, StrokeCap.Round)
                drawLine(blue.copy(alpha = .17f * pulse), middle, end, stroke * 2.7f, StrokeCap.Round)
            }
            drawLine(c, start, middle, stroke, StrokeCap.Round)
            drawLine(c, middle, end, stroke, StrokeCap.Round)
        }
        when {
            stage >= 2 -> {
                check(.08f, if (previousStage == 0) p else 1f)
                check(.47f, if (previousStage < 2) p else 1f)
            }
            stage == 1 -> check(.42f, if (previousStage == 0) p else 1f)
            else -> drawCircle(white.copy(alpha = .7f), radius = 1.8.dp.toPx(), center = Offset(size.width * .78f, size.height * .55f))
        }
    }
}

@Composable
private fun DateChip(label: String) {
    if (label.isBlank()) return
    Box(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp), contentAlignment = Alignment.Center) {
        Text(label, color = ConversationMuted.copy(alpha = .95f), fontSize = 12.sp)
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
                .background(ConversationLine.copy(alpha = 0.4f))
                .clickable(enabled = !value.isNullOrBlank()) {
                    value?.let(onProduct)
                }
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.ShoppingBag, null, tint = ConversationText, modifier = Modifier.size(20.dp))
            Text(
                "Produto compartilhado",
                color = ConversationText,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 7.dp),
            )
        }
        return
    }

    var signedUrl by remember(value) { mutableStateOf<String?>(null) }
    var mediaLoading by remember(value) { mutableStateOf(true) }
    var mediaRetry by remember(value) { mutableIntStateOf(0) }
    LaunchedEffect(value, mediaRetry) {
        mediaLoading = true
        try { signedUrl = value?.let { repository.signedMediaUrl(it) } }
        finally { mediaLoading = false }
    }
    if (!mediaLoading && signedUrl == null) {
        Column(Modifier.widthIn(max = 215.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Anexo indisponível", fontSize = 13.sp)
            TextButton(onClick = { mediaRetry++ }) { Text("Tentar novamente") }
        }
        return
    }

    when (type) {
        "image" -> {
            Box(
                modifier = Modifier
                    .widthIn(max = 250.dp)
                    .fillMaxWidth()
                    .aspectRatio(250f / 180f)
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
                    .fillMaxWidth()
                    .aspectRatio(250f / 170f)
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
                    .background(ConversationLine.copy(alpha = 0.4f))
                    .clickable(enabled = signedUrl != null) {
                        signedUrl?.let { openChatMedia(context, it, "*/*") }
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.AttachFile, null, tint = ConversationText, modifier = Modifier.size(20.dp))
                Text(
                    "Abrir anexo",
                    color = ConversationText,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 7.dp),
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(Icons.Default.OpenInNew, null, tint = ConversationText, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun AudioMessagePlayer(url: String?, own: Boolean) {
    var player by remember(url) { mutableStateOf<MediaPlayer?>(null) }
    var prepared by remember(url) { mutableStateOf(false) }
    var playing by remember(url) { mutableStateOf(false) }
    var duration by remember(url) { mutableIntStateOf(0) }
    var position by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        if (!url.isNullOrBlank()) {
            try {
                val media = MediaPlayer()
                player = media
                media.setDataSource(url)
                media.setOnPreparedListener { prepared = true; duration = it.duration.coerceAtLeast(0) }
                media.setOnCompletionListener { playing = false; position = duration }
                media.setOnErrorListener { _, _, _ -> failed = true; playing = false; true }
                media.prepareAsync()
            } catch (_: Exception) { failed = true }
        }
    }
    DisposableEffect(url) {
        onDispose { runCatching { player?.release() } }
    }
    LaunchedEffect(playing) {
        while (playing) {
            position = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
            delay(100)
        }
    }
    val tint = if (own) Color.White else ConversationText
    val width = (95 + (duration / 1000).coerceIn(0, 60) * 2).dp
    Row(Modifier.widthIn(max = 215.dp).width(width), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(tint).clickable(enabled = prepared && !failed) {
            val media = player
            if (media != null) runCatching {
                if (playing) { media.pause(); playing = false }
                else { if (position >= duration) { media.seekTo(0); position = 0 }; media.start(); playing = true }
            }
        }, contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (playing) "Pausar áudio" else "Reproduzir áudio",
                tint = if (own) Color(0xFFA84A15) else ConversationBlack, modifier = Modifier.size(19.dp))
        }
        Canvas(Modifier.weight(1f).height(20.dp).semantics { contentDescription = "Progresso do áudio" }) {
            val fraction = if (duration > 0) position.toFloat() / duration else 0f
            // Decorative waveform; playback progress and duration are real.
            val count = (size.width / 4.dp.toPx()).toInt().coerceIn(6, 50)
            repeat(count) { i ->
                val x = size.width * (i + .5f) / count
                val h = size.height * (.22f + ((i * 13 + 7) % 17) / 24f)
                drawLine(tint.copy(alpha = if (i.toFloat() / count <= fraction) 1f else .65f),
                    Offset(x, (size.height-h)/2), Offset(x, (size.height+h)/2), 1.5.dp.toPx(), StrokeCap.Round)
            }
        }
        val seconds = (if (playing) position else duration) / 1000
        Text(if (failed) "Falha" else if (!prepared) "–:––" else "%d:%02d".format(seconds/60, seconds%60),
            color = tint, fontSize = 10.sp, maxLines = 1)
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
    try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioEncodingBitRate(96_000)
        recorder.setAudioSamplingRate(44_100)
        recorder.setOutputFile(file.absolutePath)
        recorder.prepare()
        recorder.start()
        return recorder
    } catch (failure: Exception) {
        runCatching { recorder.release() }
        throw failure
    }
}

private fun extensionForMime(mime: String, fallback: String): String {
    return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        ?.lowercase()
        ?.takeIf { it.matches(Regex("[a-z0-9]{2,5}")) }
        ?: fallback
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
        val day = OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate()
        val today = java.time.LocalDate.now()
        when (day) {
            today -> "Hoje"
            today.minusDays(1) -> "Ontem"
            else -> day.format(DateTimeFormatter.ofPattern("d 'de' MMMM", Locale("pt", "BR")))
        }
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

private fun chatLastSeen(lastSeen: String?, now: Instant = Instant.now()): String {
    if (lastSeen.isNullOrBlank()) return ""
    return runCatching {
        val zone = ZoneId.systemDefault()
        val seen = OffsetDateTime.parse(lastSeen).toInstant().atZone(zone)
        val today = now.atZone(zone).toLocalDate()
        val time = seen.format(DateTimeFormatter.ofPattern("HH:mm"))
        when (seen.toLocalDate()) {
            today -> "Visto por último hoje às $time"
            today.minusDays(1) -> "Visto por último ontem às $time"
            else -> "Visto por último em ${seen.format(DateTimeFormatter.ofPattern("dd/MM/yy"))} às $time"
        }
    }.getOrDefault("")
}


// The same composer is used by the real conversation and keyboard/layout regressions.
@Composable
internal fun ChatComposer(
    content: String,
    onContentChange: (String) -> Unit,
    canSend: Boolean,
    blocked: Boolean,
    waitingForRequestAcceptance: Boolean = false,
    uploading: Boolean,
    recording: Boolean,
    onSend: () -> Unit,
    onAudioAction: () -> Unit,
    onPickMedia: () -> Unit,
    onCamera: () -> Unit,
    canCompose: Boolean = !blocked,
    conversationPending: Boolean = false,
    moderationPaused: Boolean = false,
    onQuickReaction: ((String) -> Unit)? = null,
    onSharePost: (() -> Unit)? = null,
    onCancelAudio: () -> Unit = {},
    readRecordingAmplitude: () -> Int = { 0 },
    fontSizeSp: Int = DefaultChatFontSize,
) {
    var emojiExpanded by remember { mutableStateOf(false) }
    var locked by remember { mutableStateOf(false) }
    var elapsed by remember(recording) { mutableIntStateOf(0) }
    LaunchedEffect(recording) {
        if (!recording) locked = false
        if (recording) while (elapsed < 60) { delay(1000); elapsed++ }
    }
    val latestRecording by rememberUpdatedState(recording)
    val latestLocked by rememberUpdatedState(locked)
    val latestAudio by rememberUpdatedState(onAudioAction)
    val latestCancel by rememberUpdatedState(onCancelAudio)
    val active = canSend && !uploading
    Surface(modifier = Modifier.testTag("chat-composer"), color = ConversationBlack, tonalElevation = 0.dp) {
        Column {
            if (recording) {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (locked) "Gravação travada. Toque no microfone para enviar."
                        else "Você pode gravar até 1 minuto. Solte para enviar, deslize para cancelar.",
                        color = ConversationMuted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    Column(Modifier.clip(RoundedCornerShape(18.dp)).background(ConversationInput)
                        .clickable { locked = !locked }.padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, if (locked) "Destravar gravação" else "Travar gravação", tint = ConversationText, modifier = Modifier.size(15.dp))
                        Icon(Icons.Default.KeyboardArrowUp, null, tint = ConversationMuted, modifier = Modifier.size(13.dp))
                    }
                }
            } else if (onQuickReaction != null || onSharePost != null) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 9.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf("❤️", "😂", "👍", "👋").forEach { emoji ->
                        if (onQuickReaction != null) Row(
                            Modifier.clip(CircleShape).background(ConversationInput)
                                .clickable(enabled = active) { onQuickReaction(emoji) }.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(emoji, fontSize = 17.sp)
                            if (emoji == "👋") Text(" Acenar", fontSize = 13.sp, color = ConversationText)
                        }
                    }
                    if (onSharePost != null) Row(
                        Modifier.clip(CircleShape).background(ConversationInput)
                            .clickable(enabled = active) { onSharePost() }.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Share, null, tint = ConversationText, modifier = Modifier.size(13.dp))
                        Text("Compartilhar publicação", color = ConversationText, fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (recording) {
                    IconButton(onClick = onCancelAudio, modifier = Modifier.size(36.dp).clip(CircleShape).background(Color(0xFFD93C32))) {
                        Icon(Icons.Default.Delete, "Cancelar gravação", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    Row(Modifier.weight(1f).height(40.dp).clip(CircleShape).background(ConversationInput).padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Color.Red))
                        Text("%d:%02d".format(elapsed/60, elapsed%60), color = ConversationText, fontSize = 12.sp)
                        LiveRecordingWaveform(
                            readAmplitude = readRecordingAmplitude,
                            color = ConversationOrange,
                            modifier = Modifier.weight(1f).height(28.dp),
                        )
                    }
                } else {
                    IconButton(onClick = onCamera, enabled = active,
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(ConversationOrange)) {
                        Icon(Icons.Default.CameraAlt, "Câmera", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                        .background(ConversationInput).padding(start = 11.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(
                            value = content, onValueChange = { onContentChange(it.take(2_000)) },
                            modifier = Modifier.weight(1f).testTag("chat-input").padding(vertical = 9.dp),
                            enabled = canCompose, maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ConversationText, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 7).sp),
                            cursorBrush = SolidColor(ConversationOrange),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { onSend() }),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (content.isEmpty()) Text(when {
                                        blocked -> "Usuário bloqueado"
                                        waitingForRequestAcceptance -> "Aguardando aceite"
                                        conversationPending -> "Escreva sua mensagem..."
                                        else -> "Enviar mensagem..."
                                    }, color = ConversationMuted, fontSize = fontSizeSp.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    inner()
                                }
                            },
                        )
                        Box {
                            IconButton(onClick = { emojiExpanded = true }, enabled = active, modifier = Modifier.size(31.dp)) {
                                Icon(Icons.Default.EmojiEmotions, "Emoji e figurinhas", tint = ConversationText, modifier = Modifier.size(20.dp))
                            }
                            DropdownMenu(expanded = emojiExpanded, onDismissRequest = { emojiExpanded = false }, containerColor = ConversationMenu) {
                                Row(Modifier.padding(6.dp)) {
                                    ChatEmojis.forEach { emoji -> Text(emoji, fontSize = 23.sp, modifier = Modifier.clickable {
                                        onContentChange((content + emoji).take(2_000)); emojiExpanded = false
                                    }.padding(6.dp)) }
                                }
                            }
                        }
                        IconButton(onClick = onPickMedia, enabled = active, modifier = Modifier.size(31.dp)) {
                            Icon(Icons.Default.Image, "Fotos e vídeos", tint = ConversationText, modifier = Modifier.size(20.dp))
                        }
                    }
                }
                // The same mic node remains composed while recording starts, keeping the hold gesture alive.
                Box(
                    Modifier.size(48.dp).clip(CircleShape)
                        .background(if (recording || content.isNotBlank()) ConversationOrange else ConversationInput)
                        .semantics {
                            role = Role.Button
                            contentDescription = if (recording) "Enviar áudio" else if (content.isNotBlank()) "Enviar" else "Gravar áudio"
                            onClick {
                                if (active) { if (content.isNotBlank() && !recording) onSend() else onAudioAction() }
                                active
                            }
                        }
                        .then(if (!active) Modifier else if (!recording && content.isNotBlank()) Modifier.clickable { onSend() }
                        else Modifier.pointerInput(active, content.isBlank()) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val wasRecording = latestRecording
                                val wasLocked = latestLocked
                                if (!wasRecording) latestAudio()
                                var canceled = false
                                var latched = wasLocked
                                var endTime = down.uptimeMillis
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    endTime = change.uptimeMillis
                                    val delta = change.position - down.position
                                    if (!latched && delta.x < -64.dp.toPx() && !canceled) {
                                        latestCancel(); canceled = true
                                    } else if (!latched && delta.y < -48.dp.toPx() && !canceled) {
                                        locked = true; latched = true
                                    }
                                    change.consume()
                                    if (!change.pressed) break
                                }
                                if (!canceled && latestRecording &&
                                    (wasRecording && wasLocked || !latched && (wasRecording || endTime-down.uptimeMillis >= 300))) {
                                    latestAudio()
                                }
                            }
                        }),
                    contentAlignment = Alignment.Center,
                ) {
                    if (uploading) CircularProgressIndicator(Modifier.size(19.dp), strokeWidth = 2.dp, color = ConversationOrange)
                    else Icon(if (recording || content.isNotBlank()) Icons.Default.Send else Icons.Default.Mic,
                        null, tint = if (recording || content.isNotBlank()) Color.White else ConversationText, modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

// The root app Scaffold already reserves the system bars (and the bottom tabs).
// Consume that reservation before applying only the remaining keyboard inset.
@Composable
internal fun MessagingScaffold(
    padding: PaddingValues,
    containerColor: Color,
    topBar: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = containerColor,
        topBar = topBar,
        snackbarHost = snackbarHost,
        content = content,
    )
}

@Composable
internal fun ConversationTimeline(
    messages: List<CommunityMessage>,
    currentUserId: String?,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    followLatest: Boolean = true,
    profileHeader: (@Composable () -> Unit)? = null,
    showVoiceNotice: Boolean = false,
    typingProfile: CommunityProfile? = null,
    isRemoteTyping: Boolean = false,
    typingAccent: Color = Color(0xFFFF8A28),
    typingBackground: Color? = null,
    messageContent: @Composable (CommunityMessage, Boolean) -> Unit,
) {
    var viewportHeight by remember { mutableIntStateOf(0) }
    val keyboardBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    val firstAudioIndex = remember(messages) { messages.indexOfFirst { it.attachmentType == "audio" } }
    val voiceNoticeAtEnd = showVoiceNotice && firstAudioIndex < 0
    val typingVisible = isRemoteTyping && typingProfile != null
    LaunchedEffect(messages.lastOrNull()?.id, messages.size, keyboardBottom, viewportHeight, followLatest, profileHeader != null, voiceNoticeAtEnd) {
        if (messages.isNotEmpty() && followLatest) {
            // Scaffold subcomposes its content during measurement. Wait for the
            // next frame before a scroll that can request a synchronous remeasure.
            withFrameNanos { }
            val lastIndex = messages.lastIndex + (if (profileHeader != null) 1 else 0) + (if (voiceNoticeAtEnd) 1 else 0)
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull { it.index == lastIndex }
            // Short histories stay directly below the profile instead of leaving a huge void above.
            if (last == null || last.offset + last.size > layout.viewportEndOffset) {
                listState.scrollToItem(lastIndex)
                val finalItem = listState.layoutInfo.visibleItemsInfo.lastOrNull { it.index == lastIndex }
                if (finalItem != null) listState.scrollBy(finalItem.size.toFloat())
            }
        }
    }
    LaunchedEffect(typingVisible) {
        if (typingVisible && followLatest) {
            withFrameNanos { }
            val lastMessageIndex = messages.lastIndex + if (profileHeader != null) 1 else 0
            val layout = listState.layoutInfo
            val historyEndVisible = messages.isEmpty() || layout.visibleItemsInfo.any { it.index == lastMessageIndex }
            if (historyEndVisible) {
                val index = lastMessageIndex + 1 + if (voiceNoticeAtEnd) 1 else 0
                val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
                if (item == null || item.offset + item.size > layout.viewportEndOffset) {
                    listState.animateScrollToItem(index)
                }
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.drawBehind {
            val orbit = Color(0xFF958773).copy(alpha = 0.14f)
            drawOval(orbit, Offset(-size.width * 0.95f, size.height * 0.12f),
                Size(size.width * 1.3f, size.height * 0.76f), style = Stroke(0.7.dp.toPx()))
            drawOval(orbit, Offset(size.width * 0.66f, size.height * 0.42f),
                Size(size.width, size.height * 0.51f), style = Stroke(0.7.dp.toPx()))
            for (index in 1..12) {
                val x = size.width * ((index * 37) % 97) / 97f
                val y = size.height * ((index * 61) % 101) / 101f
                drawCircle(Color(0xFFC79063).copy(alpha = 0.3f), 1.dp.toPx(), Offset(x, y))
            }
        }.testTag("chat-timeline").onSizeChanged { viewportHeight = it.height },
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Top,
    ) {
        if (profileHeader != null) item(key = "chat-profile-intro") { profileHeader() }
        itemsIndexed(messages, key = { _, item -> item.id }) { index, message ->
            val previous = messages.getOrNull(index - 1)
            val showDate = previous == null ||
                chatDateKey(previous.createdAt) != chatDateKey(message.createdAt)
            val gap = if (!showDate && previous?.senderId == message.senderId) 3.dp else 5.dp
            Column(modifier = Modifier.fillMaxWidth().padding(top = gap)) {
                if (showDate && profileHeader == null) DateChip(chatDateLabel(message.createdAt))
                if (index == firstAudioIndex) VoiceSafetyText()
                messageContent(message, message.senderId == currentUserId)
            }
        }
        if (voiceNoticeAtEnd) item(key = "voice-safety") { VoiceSafetyText() }
        if (typingProfile != null) item(key = "chat-typing-indicator") {
            AnimatedVisibility(visible = typingVisible, enter = fadeIn(tween(150)), exit = fadeOut(tween(150))) {
                ChatTypingIndicator(typingProfile, typingAccent, typingBackground ?: ConversationIncoming)
            }
        }
    }
}

/** Lightweight native animation: real peer avatar, three sequential theme-colored pulses. */
@Composable
private fun ChatTypingIndicator(profile: CommunityProfile, accent: Color, background: Color) {
    val activeDot = remember(accent, background) { chatContrastColor(accent, background, 3.2f) }
    val idleDot = remember(activeDot, background) {
        chatContrastColor(androidx.compose.ui.graphics.lerp(activeDot, background, .52f), background, 3f)
    }
    val transition = rememberInfiniteTransition(label = "typing-pulse")
    val phase by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "typing-sequence",
    )
    Row(
        Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 5.dp)
            .testTag("chat-typing-indicator")
            .semantics { contentDescription = "${profile.displayName.orEmpty().ifBlank { "Contato" }} está digitando" },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        ChatAvatar(profile = profile, online = false, size = 27)
        Surface(
            color = background,
            shape = RoundedCornerShape(topStart = 17.dp, topEnd = 17.dp, bottomStart = 4.dp, bottomEnd = 17.dp),
        ) {
            Canvas(Modifier.size(width = 68.dp, height = 32.dp)) {
                val orange = activeDot
                val muted = idleDot
                val radius = 3.6.dp.toPx()
                repeat(3) { i ->
                    val p = ((phase - i * .20f) + 1f) % 1f
                    val pulse = if (p < .50f) kotlin.math.sin((p / .50f) * Math.PI).toFloat().coerceIn(0f, 1f) else 0f
                    val center = Offset(size.width * (.27f + i * .23f), size.height / 2 - 1.1.dp.toPx() * pulse)
                    drawCircle(orange.copy(alpha = .09f * pulse), radius * (1.9f + pulse * .3f), center)
                    drawCircle(orange.copy(alpha = .16f * pulse), radius * 1.45f, center)
                    drawCircle(androidx.compose.ui.graphics.lerp(muted, orange, pulse), radius * (1f + .12f * pulse), center)
                }
            }
        }
    }
}

@Composable
private fun VoiceSafetyText() {
    Text("Envie mensagens de voz apenas para amigos de confiança. Seja gentil e respeitoso para manter nossa comunidade segura.",
        color = ConversationMuted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp))
}

@Composable
private fun ConversationProfileIntro(other: CommunityProfile, otherId: String?, online: Boolean, onProfile: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp)
        .clickable(enabled = otherId != null) { otherId?.let(onProfile) },
        horizontalAlignment = Alignment.CenterHorizontally) {
        ChatAvatar(other, false, 84)
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(other.displayName.orEmpty().ifBlank { "Usuário AfiliShop" }, color = ConversationText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (other.isVerified) Icon(Icons.Default.Verified, "Conta verificada", tint = ConversationOrange, modifier = Modifier.size(15.dp))
        }
        Text(if (online) "online" else chatLastSeen(other.lastSeenAt), color = ConversationMuted, fontSize = 11.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun ConversationIdentity(
    other: CommunityProfile?, otherId: String?, online: Boolean, onProfile: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = otherId != null) {
                otherId?.let(onProfile)
            },
    ) {
        ChatAvatar(profile = other, online = online, size = 40)
        Column(
            modifier = Modifier
                .padding(start = 9.dp)
                .weight(1f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val displayName = other?.displayName?.trim().orEmpty()
                if (displayName.isNotBlank()) {
                    Text(
                        displayName,
                        color = ConversationText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (other?.isVerified == true) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Conta verificada",
                        tint = ConversationOrange,
                        modifier = Modifier.padding(start = 5.dp).size(16.dp),
                    )
                }
            }
        }
    }
}



@Composable
private fun MessageSafetyNotice() {
    Surface(
        modifier = Modifier.padding(vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF29241D),
        border = BorderStroke(1.dp, Color(0xFF594832)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null,
                modifier = Modifier.size(18.dp), tint = Color(0xFFFFCC80))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Atenção a esta mensagem", color = Color(0xFFFFD79B),
                    style = MaterialTheme.typography.labelLarge)
                Text("Se alguém pedir um Pix ou um código, confirme por outro canal antes de responder.",
                    color = Color(0xFFE6DED2), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
