package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.afilishop.app.model.SocialUser
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.ProfileFrameAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3Api::class)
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f).navigationBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            TabRow(selectedTabIndex = if (followers) 0 else 1) {
                Tab(selected = followers, onClick = { followers = true }, text = { Text("Seguidores") })
                Tab(selected = !followers, onClick = { followers = false }, text = { Text("Seguindo") })
            }
            OutlinedTextField(value = query, onValueChange = { query = it.take(80) }, singleLine = true,
                placeholder = { Text("Buscar usuário") }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            error?.let { message ->
                Text(message)
                TextButton(onClick = { revision++ }) { Text("Tentar novamente") }
            }
            if (loading && rows.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            if (!loading && rows.isEmpty() && error == null) Text("Nenhum usuário encontrado.")
            LazyColumn(Modifier.weight(1f), state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rows, key = { it.id }) { user ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickable { onDismiss(); onProfile(user.id) }, verticalAlignment = Alignment.CenterVertically) {
                            ProfileFrameAvatar(userId = user.id, avatarUrl = user.avatarUrl, displayName = user.displayName, modifier = Modifier.size(48.dp))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(user.displayName ?: "Usuário AfiliShop", maxLines = 1)
                                if (user.mutual) Text("Amigos", style = MaterialTheme.typography.labelSmall)
                                user.bio?.takeIf { it.isNotBlank() }?.let { Text(it, maxLines = 1, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        if (viewerId != null && user.id != viewerId) {
                            OutlinedButton(enabled = user.id !in pending, onClick = {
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
                            }) { Text(if (user.following) "Seguindo" else "Seguir") }
                        }
                    }
                }
                if (more) item {
                    if (loading) Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}
