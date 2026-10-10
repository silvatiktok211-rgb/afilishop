package com.afilishop.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.model.Profile
import com.afilishop.app.model.SocialUser
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import com.afilishop.app.ui.theme.profileTypography
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

private val SocialSheetBackground = Color(0xFF191A1E)
private val SocialSheetInput = Color(0xFF222328)
private val SocialSheetMuted = Color(0xFFB0B2B8)
private val SocialSheetBorder = Color(0xFF3B3D43)
private val SocialSheetOrange = Color(0xFFFF6A00)

@Composable
fun SocialUsersSheet(
    viewModel: AfiliShopViewModel, userId: String, initialFollowers: Boolean,
    viewerId: String?, onDismiss: () -> Unit, onProfile: (String) -> Unit,
) {
    var followers by remember(userId) { mutableStateOf(initialFollowers) }
    var query by remember(userId) { mutableStateOf("") }
    var rows by remember(userId) { mutableStateOf<List<SocialUser>>(emptyList()) }
    var offset by remember(userId) { mutableIntStateOf(0) }
    var more by remember(userId) { mutableStateOf(false) }
    var loading by remember(userId) { mutableStateOf(true) }
    var revision by remember(userId) { mutableIntStateOf(0) }
    var error by remember(userId) { mutableStateOf<String?>(null) }
    var pending by remember(userId) { mutableStateOf<Set<String>>(emptySet()) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(userId, followers, query, viewerId, revision) {
        loading = true
        error = null
        rows = emptyList()
        offset = 0
        try {
            delay(250)
            val page = viewModel.socialUsers(userId, followers, query, 0)
            rows = page
            offset = page.size
            more = page.size == 30
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (_: Exception) { error = "Não foi possível carregar a lista. Tente novamente."
        } finally { loading = false }
    }

    LaunchedEffect(userId, followers, query, viewerId, revision, listState) {
        snapshotFlow {
            val nearEnd = (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= rows.size - 6
            if (rows.isNotEmpty() && nearEnd && more && !loading && error == null) offset else -1
        }.distinctUntilChanged().filter { it >= 0 }.collect { pageOffset ->
            loading = true
            try {
                val page = viewModel.socialUsers(userId, followers, query, pageOffset)
                rows = (rows + page).distinctBy { it.id }
                offset = pageOffset + page.size
                more = page.size == 30
            } catch (cancelled: CancellationException) { throw cancelled
            } catch (_: Exception) { error = "Não foi possível carregar mais usuários."
            } finally { loading = false }
        }
    }

    SocialUsersPanel(
        followers = followers, query = query, rows = rows, viewerId = viewerId,
        loading = loading, more = more, error = error, pending = pending, listState = listState,
        onDismiss = onDismiss, onTab = { followers = it }, onQuery = { query = it.take(80) },
        onRetry = { revision++ }, onProfile = { onDismiss(); onProfile(it) },
        onFollow = { user ->
            pending = pending + user.id
            val target = !user.following
            val tabAtStart = followers
            val queryAtStart = query
            rows = rows.map { if (it.id == user.id) it.copy(following = target) else it }
            scope.launch {
                try {
                    viewModel.setSocialFollowing(user.id, target)
                    if (userId == viewerId && !tabAtStart && followers == tabAtStart && query == queryAtStart) revision++
                } catch (cancelled: CancellationException) { throw cancelled
                } catch (_: Exception) {
                    rows = rows.map { if (it.id == user.id) user else it }
                    error = "Não foi possível atualizar este perfil."
                } finally { pending = pending - user.id }
            }
        },
    )
}

/** The real sheet renderer, separated from requests so Android UI tests use the same layout. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SocialUsersPanel(
    followers: Boolean, query: String, rows: List<SocialUser>, viewerId: String?,
    loading: Boolean, more: Boolean, error: String?, pending: Set<String>,
    listState: LazyListState = rememberLazyListState(),
    onDismiss: () -> Unit, onTab: (Boolean) -> Unit, onQuery: (String) -> Unit,
    onRetry: () -> Unit, onProfile: (String) -> Unit, onFollow: (SocialUser) -> Unit,
) {
    val compact = LocalConfiguration.current.screenWidthDp <= 360
    MaterialTheme(typography = profileTypography(compact = compact, wide = false)) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            modifier = Modifier.testTag("social-users-sheet"),
            containerColor = SocialSheetBackground,
            contentColor = Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFCBCDD2)) },
        ) {
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(0.9f)
                    .navigationBarsPadding().imePadding().padding(horizontal = 14.dp),
            ) {
                Row(Modifier.fillMaxWidth()) {
                    SocialUsersTab("Seguidores", followers, Modifier.weight(1f)) { onTab(true) }
                    SocialUsersTab("Seguindo", !followers, Modifier.weight(1f)) { onTab(false) }
                }
                HorizontalDivider(thickness = 0.5.dp, color = SocialSheetBorder)
                OutlinedTextField(
                    value = query, onValueChange = onQuery, singleLine = true,
                    placeholder = { Text("Buscar usuário", color = Color(0xFF858890)) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, null, tint = SocialSheetMuted, modifier = Modifier.size(22.dp))
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SocialSheetInput,
                        unfocusedContainerColor = SocialSheetInput,
                        focusedBorderColor = SocialSheetOrange,
                        unfocusedBorderColor = SocialSheetBorder,
                        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        cursorColor = SocialSheetOrange,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp)
                        .testTag("social-users-search"),
                )
                error?.let { message ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(message, color = SocialSheetMuted, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f))
                        TextButton(onClick = onRetry) { Text("Tentar novamente", color = SocialSheetOrange) }
                    }
                }
                if (rows.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            loading -> CircularProgressIndicator(color = SocialSheetOrange, modifier = Modifier.size(26.dp).testTag("social-users-loading"))
                            error == null -> Text("Nenhum usuário encontrado.", color = SocialSheetMuted)
                        }
                    }
                } else {
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth().testTag("social-users-list"), state = listState,
                        contentPadding = PaddingValues(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(rows, key = { it.id }) { user ->
                            SocialUserRow(
                                user = user, showFollow = viewerId != null && user.id != viewerId,
                                pending = user.id in pending, onProfile = { onProfile(user.id) },
                                onFollow = { onFollow(user) },
                            )
                        }
                        if (more && loading) item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = SocialSheetOrange, modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SocialUsersTab(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
        .testTag(if (label == "Seguidores") "social-tab-followers" else "social-tab-following"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = if (selected) Color.White else SocialSheetMuted,
            fontSize = 16.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(vertical = 12.dp))
        HorizontalDivider(thickness = 3.dp, color = if (selected) SocialSheetOrange else Color.Transparent)
    }
}

@Composable
private fun SocialUserRow(
    user: SocialUser, showFollow: Boolean, pending: Boolean, onProfile: () -> Unit, onFollow: () -> Unit,
) {
    val largeText = LocalDensity.current.fontScale > 1.4f
    val buttonWidth = (80f * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).dp
    val followButton: @Composable () -> Unit = {
        // Keep a 48dp touch target while the visible button stays compact.
        Box(
            Modifier.width(buttonWidth).heightIn(min = 48.dp)
                .clickable(enabled = !pending, role = Role.Button, onClick = onFollow)
                .testTag("social-follow-" + user.id),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp),
                shape = RoundedCornerShape(8.dp),
                color = if (user.following) SocialSheetBackground else SocialSheetOrange,
                contentColor = if (user.following) Color(0xFFD0D2D7) else Color.White,
                border = if (user.following) BorderStroke(0.8.dp, SocialSheetBorder) else null,
            ) {
                Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center) {
                    if (pending) CircularProgressIndicator(Modifier.size(16.dp),
                        color = if (user.following) SocialSheetMuted else Color.White, strokeWidth = 2.dp)
                    else Text(if (user.following) "Seguindo" else "Seguir", fontSize = 13.sp,
                        lineHeight = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(onClick = onProfile).testTag("social-profile-" + user.id),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProfileFrameAvatar(userId = user.id, avatarUrl = user.avatarUrl,
                    displayName = user.displayName, modifier = Modifier.size(48.dp))
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(user.displayName ?: "Usuário AfiliShop", color = Color.White,
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        // Use the app's existing verification contract, never a generic non-null flag.
                        if (Profile(id = user.id, verificationType = user.verificationType).isVerified) {
                            Icon(Icons.Default.Verified, "Conta verificada",
                                tint = SocialSheetOrange, modifier = Modifier.padding(start = 4.dp).size(15.dp))
                        }
                    }
                    if (user.mutual) Text("Amigos", color = SocialSheetMuted,
                        style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    user.bio?.takeIf { it.isNotBlank() }?.let {
                        Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, color = SocialSheetMuted,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (showFollow && !largeText) {
                Spacer(Modifier.width(10.dp))
                followButton()
            }
        }
        if (showFollow && largeText) {
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) {
                followButton()
            }
        }
    }
}

