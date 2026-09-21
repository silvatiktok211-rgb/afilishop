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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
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
import coil3.compose.AsyncImage
import com.afilishop.app.data.CommunityProfile
import com.afilishop.app.data.CommunityRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val NewChatOrange = Color(0xFFFF6A00)
private val NewChatBlack = Color(0xFF050505)
private val NewChatSurface = Color(0xFF171A20)
private val NewChatMuted = Color(0xFFA7ABB3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewMessageScreen(
    padding: PaddingValues,
    onBack: () -> Unit,
    onConversation: (String) -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { CommunityRepository(context) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    val cachedProfiles = remember { CommunityRepository.cachedProfiles(limit = 30) }
    var profiles by remember { mutableStateOf(cachedProfiles) }
    var loading by remember { mutableStateOf(cachedProfiles.isEmpty()) }
    var startingId by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(repository) { onDispose { repository.close() } }

    LaunchedEffect(query) {
        val keepCurrentResults = profiles.isNotEmpty()
        loading = !keepCurrentResults
        if (query.isNotBlank()) delay(180)
        val fresh = repository.searchProfiles(query)
        if (fresh.isNotEmpty() || !keepCurrentResults) {
            profiles = fresh
        }
        loading = false
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        containerColor = NewChatBlack,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
                    }
                },
                title = {
                    Text(
                        "Nova mensagem",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = NewChatBlack),
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(NewChatBlack)
                .padding(inner),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it.take(60)
                    error = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                leadingIcon = { Icon(Icons.Default.Search, null, tint = NewChatMuted) },
                placeholder = { Text("Pesquisar pessoas...", color = NewChatMuted) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = NewChatSurface,
                    unfocusedContainerColor = NewChatSurface,
                    focusedBorderColor = NewChatOrange,
                    unfocusedBorderColor = Color(0xFF30343C),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = NewChatOrange,
                ),
            )

            Text(
                if (query.isBlank()) "Sugestões para conversar" else "Resultados",
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, bottom = 6.dp),
            )

            error?.let {
                Text(
                    it,
                    color = Color(0xFFFF6B6B),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }

            when {
                profiles.isEmpty() && loading -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        "Buscando pessoas…",
                        color = NewChatMuted,
                        modifier = Modifier.padding(top = 40.dp),
                    )
                }

                profiles.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Text(
                        if (query.isBlank()) "Nenhuma sugestão disponível" else "Nenhuma pessoa encontrada",
                        color = NewChatMuted,
                        modifier = Modifier.padding(top = 40.dp),
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(profiles, key = CommunityProfile::id) { profile ->
                        NewMessageProfileRow(
                            profile = profile,
                            loading = startingId == profile.id,
                            onClick = {
                                if (startingId != null) return@NewMessageProfileRow
                                startingId = profile.id
                                error = null
                                scope.launch {
                                    repository.startConversation(profile.id)
                                        .onSuccess(onConversation)
                                        .onFailure { error = it.message ?: "Não foi possível iniciar a conversa." }
                                    startingId = null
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
private fun NewMessageProfileRow(
    profile: CommunityProfile,
    loading: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !loading, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(NewChatSurface),
            contentAlignment = Alignment.Center,
        ) {
            if (!profile.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = profile.avatarUrl,
                    contentDescription = profile.displayName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Text(
                    profile.displayName?.take(1)?.uppercase() ?: "A",
                    color = NewChatOrange,
                    fontWeight = FontWeight.Black,
                )
            }
        }

        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.displayName ?: "Usuário AfiliShop",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (profile.isVerified) {
                    Icon(
                        Icons.Default.Verified,
                        contentDescription = "Conta verificada",
                        tint = NewChatOrange,
                        modifier = Modifier.padding(start = 5.dp).size(17.dp),
                    )
                }
            }
            profile.bio?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    color = NewChatMuted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Transparent)
                .clickable(enabled = !loading, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                CircularProgressIndicator(
                    color = NewChatOrange,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text("Conversar", color = NewChatOrange, fontWeight = FontWeight.Bold)
            }
        }
    }
}
