package com.afilishop.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.BuildConfig
import com.afilishop.app.R
import com.afilishop.app.data.CommunityRepository
import com.afilishop.app.data.VideoMembershipException
import com.afilishop.app.data.BackendFailure
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.afilishop.app.data.conversationAccess
import com.afilishop.app.model.SocialUser
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import com.afilishop.app.util.sharePlainText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ShareOrange = Color(0xFFFF6A00)
private val ShareBg = Color(0xFF191A1E)
private val ShareMuted = Color(0xFFB9BBC1)
private val ShareSurface = Color(0xFF2B2D32)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoShareSheet(
    video: SocialVideo, viewerId: String?, viewModel: AfiliShopViewModel,
    saved: Boolean, savePending: Boolean, isOwner: Boolean,
    repostCount: Int? = null,
    onDismiss: () -> Unit, onLogin: () -> Unit, onShared: () -> Unit,
    onSave: () -> Unit, onNotInterested: () -> Unit, onReport: () -> Unit,
    onPromote: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context.applicationContext) { CommunityRepository(context.applicationContext) }
    DisposableEffect(repository) { onDispose { repository.close() } }
    val link = "${BuildConfig.API_BASE_URL.trimEnd('/')}/videos?v=${Uri.encode(video.id)}"
    var rows by remember(viewerId) { mutableStateOf<List<SocialUser>>(emptyList()) }
    var query by remember(viewerId) { mutableStateOf("") }
    var search by remember(viewerId) { mutableStateOf(false) }
    var loading by remember(viewerId) { mutableStateOf(viewerId != null) }
    var more by remember(viewerId) { mutableStateOf(false) }
    var offset by remember(viewerId) { mutableIntStateOf(0) }
    var retry by remember(viewerId) { mutableIntStateOf(0) }
    var listError by remember(viewerId) { mutableStateOf(false) }
    var selected by remember(viewerId, video.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var note by remember(video.id) { mutableStateOf("") }
    var sending by remember(viewerId, video.id) { mutableStateOf(false) }
    var notice by remember(viewerId, video.id) { mutableStateOf<String?>(null) }
    var reposted by remember(viewerId, video.id) { mutableStateOf<Boolean?>(null) }
    var repostBusy by remember(viewerId, video.id) { mutableStateOf(false) }
    LaunchedEffect(viewerId, video.id) {
        if (viewerId != null && !isOwner) {
            try { reposted = viewModel.isVideoReposted(viewerId, video.id) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { reposted = null }
        }
    }
    LaunchedEffect(viewerId, query, retry) {
        rows = emptyList(); offset = 0; more = false; listError = false
        if (viewerId == null) { loading = false; return@LaunchedEffect }
        loading = true
        try {
            if (query.isNotBlank()) delay(250)
            val page = viewModel.socialUsers(viewerId, false, query, 0)
            if (viewModel.uiState.value.user?.id == viewerId) {
                rows = page.filter { it.id != viewerId && it.following }.distinctBy { it.id }
                offset = page.size; more = page.size == 30
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { listError = true }
        finally { loading = false }
    }
    fun external(packageName: String? = null) {
        val opened = if (packageName == null) context.sharePlainText(link, "Compartilhar vídeo")
        else runCatching {
            context.startActivity(Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, link).setPackage(packageName))
            true
        }.getOrDefault(false)
        if (opened) { onShared(); onDismiss() }
        else notice = "Este aplicativo não está disponível para compartilhar links. Use Mais."
    }
    val maxPanelHeight = (LocalConfiguration.current.screenHeightDp * .60f).dp
    ModalBottomSheet(
        onDismissRequest = { if (!sending && !repostBusy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ShareBg, contentColor = Color.White,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = {
            Box(Modifier.padding(top = 8.dp, bottom = 4.dp).size(36.dp, 4.dp)
                .clip(CircleShape).background(Color(0xFF66686D)))
        },
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxPanelHeight)
                .verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.afilishop_live_astronaut), null, Modifier.size(28.dp))
                Text("AfiliShop", color = ShareOrange, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 4.dp, end = 9.dp))
                Text("Compartilhar vídeo", color = Color.White, fontWeight = FontWeight.Bold,
                    fontSize = 17.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss, enabled = !sending && !repostBusy, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close, "Fechar")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Enviar para", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                if (viewerId != null) TextButton(onClick = { search = !search }, enabled = !sending,
                    contentPadding = PaddingValues(4.dp)) {
                    Icon(Icons.Default.Search, null, Modifier.size(17.dp), tint = ShareMuted)
                    Text(if (search) " Fechar busca" else " Ver todos", color = ShareMuted, fontSize = 12.sp)
                }
            }
            if (search) OutlinedTextField(query, { query = it.take(80) }, Modifier.fillMaxWidth(),
                enabled = !sending, singleLine = true, placeholder = { Text("Buscar quem você segue") },
                shape = RoundedCornerShape(14.dp))
            when {
                viewerId == null -> TextButton(onClick = onLogin) { Text("Entre para enviar aos amigos", color = ShareOrange) }
                loading && rows.isEmpty() -> CircularProgressIndicator(Modifier.size(22.dp).align(Alignment.CenterHorizontally), color = ShareOrange)
                listError && rows.isEmpty() -> TextButton(onClick = { retry++ }) { Text("Falha ao carregar. Tentar novamente", color = ShareOrange) }
                rows.isEmpty() && !more -> Text("Nenhuma pessoa encontrada entre quem você segue.", color = ShareMuted, fontSize = 12.sp)
                else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    items(rows, key = { it.id }) { user ->
                        val chosen = user.id in selected
                        Column(Modifier.width(61.dp).clickable(enabled = !sending) {
                            selected = if (chosen) selected - user.id
                                else if (selected.size < 5) selected + (user.id to (user.displayName ?: "Usuário"))
                                else selected.also { notice = "Selecione até 5 pessoas por envio." }
                        }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                                ProfileFrameAvatar(userId = user.id, avatarUrl = user.avatarUrl,
                                    modifier = Modifier.size(48.dp).border(if (chosen) 2.dp else 0.dp,
                                        if (chosen) ShareOrange else Color.Transparent, CircleShape))
                                if (chosen) Box(Modifier.align(Alignment.BottomEnd).size(18.dp)
                                    .clip(CircleShape).background(ShareOrange), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Check, "Selecionado", Modifier.size(13.dp))
                                }
                            }
                            Text(user.displayName ?: "Usuário", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                        }
                    }
                    if (more) item {
                        TextButton(enabled = !loading && !sending, onClick = {
                            val q = query; val next = offset
                            loading = true
                            scope.launch {
                                try {
                                    val page = viewModel.socialUsers(requireNotNull(viewerId), false, q, next)
                                    if (query == q && viewModel.uiState.value.user?.id == viewerId) {
                                        rows = (rows + page.filter { it.id != viewerId && it.following }).distinctBy { it.id }
                                        offset = next + page.size; more = page.size == 30
                                    }
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) { notice = "Não foi possível carregar mais pessoas." }
                                finally { loading = false }
                            }
                        }) { Text("Mais", color = ShareOrange) }
                    }
                }
            }
            if (selected.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(40.dp, 54.dp).clip(RoundedCornerShape(6.dp)).background(ShareSurface),
                        contentAlignment = Alignment.Center) {
                        AsyncImage(model = video.thumbnailUrl?.takeIf { it.isNotBlank() }
                            ?: video.coverUrl?.takeIf { it.isNotBlank() } ?: video.videoUrl,
                            contentDescription = "Prévia da publicação", modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop)
                        Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text("Vídeo selecionado", fontSize = 12.sp, color = ShareMuted, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(note, { note = it.take(1000) }, Modifier.weight(1f),
                        singleLine = true, enabled = !sending, placeholder = { Text("Mensagem…", fontSize = 12.sp) },
                        shape = RoundedCornerShape(18.dp))
                    Button(enabled = !sending, colors = ButtonDefaults.buttonColors(containerColor = ShareOrange),
                        onClick = {
                            if (viewerId == null || !viewModel.requestAgeVerification("compartilhar vídeos")) return@Button
                            val recipients = selected.toMap()
                            val message = listOf(note.trim(), link).filter { it.isNotBlank() }.joinToString("\n")
                            sending = true; notice = null
                            scope.launch {
                                var sent = 0
                                try {
                                    for ((id, _) in recipients) {
                                        if (viewModel.uiState.value.user?.id != viewerId) break
                                        try {
                                            check(viewModel.feedFollowingStatus(viewerId, id))
                                            val conversationId = repository.startConversation(id).getOrThrow()
                                            val conversation = repository.loadConversation(conversationId, reportFailure = true)
                                                ?: error("Conversa indisponível")
                                            check(conversation.otherUserId(viewerId) == id)
                                            val messages = repository.loadMessages(conversationId, reportFailure = true)
                                            check(conversationAccess(viewerId, conversation.status, conversation.requestedBy,
                                                messages.any { it.senderId == viewerId }, false, conversation.moderationLocked).canSend)
                                            check(viewModel.uiState.value.user?.id == viewerId)
                                            repository.sendMessage(conversationId, message).getOrThrow()
                                            selected = selected - id
                                            sent++
                                            onShared()
                                        } catch (cancelled: CancellationException) { throw cancelled }
                                        catch (_: Exception) { /* Failed recipients remain selected; never silently claim success. */ }
                                    }
                                    notice = if (sent == recipients.size) "Enviado para $sent pessoa(s)."
                                        else "$sent enviado(s). Os demais não puderam receber. Confira as solicitações de conversa."
                                    if (sent == recipients.size) onDismiss()
                                } finally { sending = false }
                            }
                        }) { Text(if (sending) "Enviando…" else "Enviar (${selected.size})", fontSize = 12.sp) }
                }
            }
            notice?.let { Text(it, color = ShareMuted, fontSize = 12.sp) }
            HorizontalDivider(color = Color.White.copy(alpha = .12f))
            Text("Compartilhar em", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ShareOption(Icons.Default.Link, "Copiar link", enabled = !sending) {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                        .setPrimaryClip(ClipData.newPlainText("AfiliShop", link))
                    notice = "Link copiado."; onShared()
                }
                ShareOption(Icons.Default.Chat, "WhatsApp", Color(0xFF159C56), !sending) { external("com.whatsapp") }
                ShareOption(Icons.Default.CameraAlt, "Instagram", Color(0xFFC8347E), !sending) { external("com.instagram.android") }
                ShareOption(Icons.Default.Public, "Facebook", Color(0xFF1877F2), !sending) { external("com.facebook.katana") }
                ShareOption(Icons.Default.MoreHoriz, "Mais", enabled = !sending) { external() }
            }
            HorizontalDivider(color = Color.White.copy(alpha = .12f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mais ações", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                if (viewerId != null) Text(
                    when (repostCount) {
                        null -> "Republicações: —"
                        1 -> "1 republicação"
                        else -> "$repostCount republicações"
                    },
                    fontSize = 12.sp, color = ShareMuted,
                )
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isOwner) {
                    ShareOption(Icons.Default.Repeat,
                        if (reposted == true) "Remover republicação" else "Republicar",
                        tint = if (reposted == true) ShareOrange else ShareSurface,
                        enabled = !sending && !repostBusy) {
                        if (viewerId == null) { onLogin() }
                        else if (viewModel.requestAgeVerification("republicar vídeos")) {
                            repostBusy = true
                            scope.launch {
                                try {
                                    val previous = reposted ?: viewModel.isVideoReposted(viewerId, video.id)
                                    val confirmed = viewModel.setVideoRepost(viewerId, video.id, !previous)
                                    reposted = confirmed
                                    notice = if (confirmed) "Vídeo republicado no seu perfil." else "Republicação removida."
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (failure: VideoMembershipException) { notice = failure.message }
                                catch (failure: BackendFailure) { notice = failure.message }
                                catch (_: Exception) { notice = "Não foi possível atualizar a republicação. Tente novamente." }
                                finally { repostBusy = false }
                            }
                        }
                    }
                }
                if (isOwner && viewerId != null && viewerId == video.userId) {
                    ShareOption(Icons.Default.RocketLaunch, "Impulsionar", tint = ShareOrange,
                        enabled = !sending && !repostBusy, onClick = onPromote)
                }
                ShareOption(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    if (saved) "Remover salvo" else "Favoritos", enabled = !sending && !savePending, onClick = onSave)
                ShareOption(Icons.Default.VideoCall, "Dueto", enabled = false, comingSoon = true) {}
                ShareOption(Icons.Default.ContentCut, "Costura", enabled = false, comingSoon = true) {}
                if (!isOwner) {
                    ShareOption(Icons.Default.VisibilityOff, "Não tenho interesse", enabled = !sending, onClick = onNotInterested)
                    ShareOption(Icons.Default.Flag, "Denunciar", enabled = !sending, onClick = onReport)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ShareOption(
    icon: ImageVector, label: String, tint: Color = ShareSurface,
    enabled: Boolean = true, comingSoon: Boolean = false, onClick: () -> Unit,
) {
    Column(Modifier.width(64.dp).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(if (enabled) tint else ShareSurface),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White.copy(alpha = if (enabled) 1f else .40f), modifier = Modifier.size(22.dp))
        }
        Text(label, color = if (enabled) Color.White else ShareMuted, fontSize = 10.sp,
            maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        if (comingSoon) Text("Em breve", color = ShareMuted, fontSize = 9.sp)
    }
}
