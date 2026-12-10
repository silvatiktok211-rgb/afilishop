package com.afilishop.app.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.afilishop.app.model.SocialVideo
import com.afilishop.app.ui.AfiliShopViewModel

/**
 * Preview segura da central dedicada do Unificado código 45.
 * Lista vídeos de moderação que já são acessíveis ao admin pelo Supabase.
 * A decisão humana e a análise secundária permanecem indisponíveis até
 * a integração autorizada no backend; nunca inventar alertas de IA.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminVideoReviewScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val authorized = state.user != null &&
        state.isAdmin && state.adminAccessOwner == state.user?.id && !state.adminCheckFailed
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val videos = state.adminData?.moderationVideos.orEmpty()
    val selected = videos.find { it.id == selectedId }

    LaunchedEffect(authorized) {
        if (authorized && state.adminData == null) viewModel.loadAdminData()
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text(if (selectedId == null) "Revisão de vídeos" else "Conferir vídeo") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedId != null) selectedId = null else onBack()
                    }) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
                actions = {
                    if (authorized && selectedId == null) {
                        IconButton(onClick = viewModel::loadAdminData) {
                            Icon(Icons.Default.Refresh, "Atualizar")
                        }
                    }
                },
            )
        },
    ) { inner ->
        if (!authorized) {
            Column(
                Modifier.fillMaxSize().padding(inner).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.Security, null)
                Text("Acesso exclusivo do administrador", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (state.adminCheckFailed) "Falha ao consultar suas permissões. Tente atualizar sua conta."
                    else "Acesse com a mesma conta administradora cadastrada no servidor.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { viewModel.loadAccountData(force = true) }) {
                    Text("Verificar acesso novamente")
                }
            }
            return@Scaffold
        }

        if (selected != null) {
            AdminVideoReviewDetails(
                video = selected,
                modifier = Modifier.fillMaxSize().padding(inner),
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Central de Revisão", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Prévia de revisão: assista aos vídeos do painel existente. Resultados da IA e decisões serão habilitados após a integração segura com o servidor.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Card(shape = RoundedCornerShape(14.dp)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text("Vídeos acessíveis: ${videos.size}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Esta é a lista de moderação do Unificado, não a fila completa da IA.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state.adminData == null) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text("Carregando vídeos disponíveis...")
                    }
                }
            } else if (videos.isEmpty()) {
                item { Text("Nenhum vídeo retornado para esta conta.") }
            } else {
                items(videos, key = { it.id }) { video ->
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!video.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = video.thumbnailUrl,
                                    contentDescription = "Capa do vídeo",
                                    modifier = Modifier.height(110.dp).weight(0.32f),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(Icons.Default.VideoLibrary, null)
                            }
                            Column(Modifier.weight(0.68f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    video.caption?.takeIf { it.isNotBlank() } ?: "Vídeo sem descrição",
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (video.isActive) "Publicado" else "Inativo",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                OutlinedButton(onClick = { selectedId = video.id }) {
                                    Icon(Icons.Default.PlayArrow, null)
                                    Text("  Assistir e conferir")
                                }
                            }
                        }
                    }
                }
                if (videos.size >= 100) {
                    item {
                        Text(
                            "Exibindo até 100 vídeos recentes. Esta prévia ainda não inclui paginação.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminVideoReviewDetails(
    video: SocialVideo,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var playbackError by remember(video.id) { mutableStateOf(false) }
    val videoUrl = video.videoUrl.takeIf { it.startsWith("https://", ignoreCase = true) }
    val player = remember(video.id, videoUrl) {
        if (videoUrl == null) null
        else VideoView(context).apply {
            setVideoURI(Uri.parse(videoUrl))
            setMediaController(MediaController(context))
            setOnErrorListener { _, _, _ ->
                playbackError = true
                true
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.stopPlayback() } }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Vídeo original", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(video.caption ?: "Sem descrição", style = MaterialTheme.typography.bodySmall)
        }
        item {
            Card {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    if (player != null) {
                        AndroidView(
                            factory = { player },
                            modifier = Modifier.fillMaxWidth().height(330.dp),
                        )
                        OutlinedButton(
                            onClick = {
                                playbackError = false
                                runCatching { player.start() }.onFailure { playbackError = true }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text("  Reproduzir com som")
                        }
                    } else {
                        Text("Arquivo de mídia indisponível para reprodução.")
                    }
                    if (playbackError) {
                        Text(
                            "Não foi possível reproduzir o vídeo nesta sessão.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        item {
            Text("O que a IA identificou", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Card {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("Resultado secundário ainda não disponível nesta versão do servidor.")
                    Text(
                        "Nenhuma classificação foi inventada ou considerada uma aprovação automática.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            Text("Avaliação de conteúdo grave", style = MaterialTheme.typography.titleMedium)
            Text("Pendente de verificação humana com o relatório da IA disponível.")
        }
        item {
            Text("Origem artificial", style = MaterialTheme.typography.titleMedium)
            Text("Não determinado. Um indício visual não comprova que o vídeo foi gerado por IA.")
        }
        item {
            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Aprovar revisão — indisponível")
            }
            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                Text("Investigar ou restringir — indisponível")
            }
            Text(
                "Decisões bloqueadas até o backend oferecer a análise autenticada e auditoria. Nenhum vídeo é alterado por esta tela de teste.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
