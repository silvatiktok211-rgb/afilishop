package com.afilishop.app.ui.screens

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.model.ProfileSocialState
import com.afilishop.app.model.ProfileVisitor
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SocialOrange = Color(0xFFFF6A00)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileSocialActions(
    viewModel: AfiliShopViewModel,
    profileUserId: String?,
    isOwn: Boolean,
    onProfile: (String) -> Unit,
    visitorButtons: @Composable RowScope.() -> Unit = {},
) {
    val appState by viewModel.uiState.collectAsStateWithLifecycle()
    val viewerId = appState.user?.id ?: return
    val target = profileUserId ?: return
    val scope = rememberCoroutineScope()
    var social by remember(viewerId, target) { mutableStateOf<ProfileSocialState?>(null) }
    var error by remember(viewerId, target) { mutableStateOf<String?>(null) }
    var busy by remember(viewerId, target) { mutableStateOf(false) }
    var loadingSocial by remember(viewerId, target) { mutableStateOf(false) }
    var retry by remember(viewerId, target) { mutableStateOf(0) }
    var showVisits by remember(viewerId, target) { mutableStateOf(false) }
    var visitors by remember(viewerId, target) { mutableStateOf<List<ProfileVisitor>>(emptyList()) }
    var loadingVisits by remember(viewerId, target) { mutableStateOf(false) }
    var hasMore by remember(viewerId, target) { mutableStateOf(false) }
    var visitError by remember(viewerId, target) { mutableStateOf<String?>(null) }
    var visitsRevision by remember(viewerId, target) { mutableStateOf(0) }
    var visitsRequest by remember(viewerId, target) { mutableStateOf(0) }

    fun sameViewer() = viewModel.uiState.value.user?.id == viewerId
    fun loadVisits(append: Boolean) {
        if ((append && loadingVisits) || !sameViewer() || social?.historyEnabled != true) return
        val revision = visitsRevision
        val request = ++visitsRequest
        loadingVisits = true
        visitError = null
        scope.launch {
            try {
                val page = viewModel.profileVisitors(if (append) visitors.lastOrNull() else null)
                if (sameViewer() && social?.historyEnabled == true && revision == visitsRevision && request == visitsRequest) {
                    visitors = if (append) (visitors + page).distinctBy { it.userId } else page
                    hasMore = page.size == 30
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (sameViewer() && revision == visitsRevision && request == visitsRequest) visitError = "Não foi possível carregar as visitas."
            } finally {
                if (request == visitsRequest) loadingVisits = false
            }
        }
    }

    LaunchedEffect(viewerId, target, retry) {
        loadingSocial = true
        try {
            val fresh = viewModel.profileSocialState(target)
            if (sameViewer()) { social = fresh; error = null }
            if (!isOwn && fresh.historyEnabled && sameViewer()) {
                // This private history is separate from existing aggregate analytics.
                try { viewModel.recordIdentifiedProfileVisit(viewerId, target) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { /* A failed visit must never interrupt a profile. */ }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (sameViewer()) error = "Não foi possível carregar visitas e curtidas."
        } finally {
            loadingSocial = false
        }
    }
    LaunchedEffect(showVisits, social?.historyEnabled, visitsRevision) {
        if (showVisits && social?.historyEnabled == true) loadVisits(append = false)
    }

    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isOwn) {
                PremiumVisitButton(onClick = { showVisits = true })
                social?.let { value ->
                    Box(Modifier.width(1.dp).height(24.dp).background(Color.White.copy(alpha = .20f)))
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.FavoriteBorder, null, Modifier.size(17.dp), tint = SocialOrange)
                        Text("${value.likesCount} curtidas no perfil", Modifier.weight(1f).padding(start = 6.dp),
                            style = MaterialTheme.typography.bodySmall, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, color = Color(0xFFB8B8B8))
                    }
                }
            } else {
                visitorButtons()
                val shape = RoundedCornerShape(11.dp)
                val heart = Modifier.width(66.dp).height(48.dp)
                    .background(Color.White.copy(alpha = .06f), shape)
                    .border(1.dp, Color.White.copy(alpha = .31f), shape)
                if (social == null) Box(heart, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.FavoriteBorder, "Curtidas", tint = SocialOrange)
                }
                social?.let { value ->
                    TextButton(modifier = heart, shape = shape, contentPadding = PaddingValues(0.dp),
                        enabled = !busy && !loadingSocial && (value.canLike || value.likedByMe), onClick = {
                        if (!sameViewer()) return@TextButton
                        val previous = value
                        val desired = !value.likedByMe
                        social = value.copy(likedByMe = desired,
                            likesCount = (value.likesCount + if (desired) 1 else -1).coerceAtLeast(0))
                        busy = true
                        error = null
                        scope.launch {
                            try {
                                val saved = viewModel.setProfileLike(viewerId, target, desired)
                                if (sameViewer()) social = saved
                            } catch (cancelled: CancellationException) {
                                if (sameViewer()) social = previous
                                throw cancelled
                            } catch (_: Exception) {
                                if (sameViewer()) { social = previous; error = "Não foi possível atualizar a curtida." }
                            } finally { busy = false }
                        }
                    }) {
                        Icon(if (value.likedByMe) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            if (value.likedByMe) "Descurtir perfil" else "Curtir perfil",
                            Modifier.size(19.dp), tint = SocialOrange)
                        Text(value.likesCount.toString(), color = Color.White,
                            modifier = Modifier.padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        error?.let { message ->
            Text(message, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { retry++ }, enabled = !busy) { Text("Tentar novamente") }
        }
    }

    if (showVisits && isOwn) {
        ModalBottomSheet(onDismissRequest = { showVisits = false }, containerColor = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("Visitas ao perfil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Histórico de visitas", Modifier.weight(1f))
                    Switch(checked = social?.historyEnabled == true, enabled = !busy && !loadingSocial && social != null,
                        onCheckedChange = { enabled ->
                            if (!sameViewer()) return@Switch
                            busy = true
                            visitError = null
                            scope.launch {
                                try {
                                    val saved = viewModel.setProfileHistory(viewerId, enabled)
                                    if (sameViewer()) {
                                        social = saved
                                        if (!saved.historyEnabled) { visitors = emptyList(); hasMore = false }
                                        visitsRevision++
                                    }
                                } catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) {
                                    if (sameViewer()) visitError = "Não foi possível atualizar o histórico."
                                } finally { busy = false }
                            }
                        })
                }
                Text("Veja as visitas dos últimos 30 dias quando os dois ativarem esta opção. " +
                    "Seu nome também aparecerá nas visitas deles. Ao desativar, o histórico identificado é apagado.",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFFB8B8B8))
                visitError?.let { message ->
                    Text(message, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { loadVisits(append = false) }, enabled = !loadingVisits && !busy) { Text("Tentar novamente") }
                }
                if (social == null) {
                    TextButton(onClick = { retry++ }) { Text("Tentar carregar novamente") }
                } else if (social?.historyEnabled != true) {
                    Text("Ative o histórico para começar a registrar visitas.", Modifier.padding(vertical = 24.dp))
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(vertical = 12.dp)) {
                        items(visitors, key = { it.userId }) { visitor ->
                            Row(Modifier.fillMaxWidth().clickable { showVisits = false; onProfile(visitor.userId) }
                                .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                ProfileFrameAvatar(visitor.userId, visitor.avatarUrl, Modifier.size(42.dp), visitor.displayName)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(visitor.displayName?.takeIf { it.isNotBlank() } ?: "Usuário",
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(visitTime(visitor.lastVisitedAt), style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF999999))
                                }
                            }
                        }
                        if (loadingVisits) item { Text("Carregando visitas…", Modifier.padding(vertical = 18.dp)) }
                        else if (visitors.isEmpty() && visitError == null) item {
                            Text("Nenhuma visita identificada nos últimos 30 dias.", Modifier.padding(vertical = 18.dp))
                        }
                        if (hasMore && !loadingVisits) item {
                            TextButton(onClick = { loadVisits(append = true) }) { Text("Carregar mais") }
                        }
                    }
                }
            }
        }
    }
}

private fun visitTime(value: String): String = runCatching {
    OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm", Locale("pt", "BR")))
}.getOrDefault("Visita recente")

