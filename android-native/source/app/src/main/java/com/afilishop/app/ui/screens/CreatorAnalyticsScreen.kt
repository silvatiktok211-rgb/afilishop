package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.ui.AfiliShopViewModel
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorAnalyticsScreen(viewModel: AfiliShopViewModel, padding: PaddingValues, onBack: () -> Unit, onVideo: (String, String) -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userId = state.user?.id
    LaunchedEffect(userId) { viewModel.loadProfessionalOverview() }
    val overview = state.professionalOverview?.takeIf { it.ownerId == userId }
    if (overview == null) {
        ProfessionalLoading(padding, state.professionalLoading, state.professionalError, onBack, viewModel::loadProfessionalOverview)
        return
    }
    val videos = overview.videos
    val views = videos.sumOf { it.viewsCount.toLong() }
    val likes = videos.sumOf { (it.likesCount ?: 0).toLong() }
    val comments = videos.sumOf { (it.commentsCount ?: 0).toLong() }
    val shares = videos.sumOf { it.sharesCount.toLong() }
    val saves = videos.sumOf { (it.savesCount ?: 0).toLong() }
    val ranked = videos.sortedByDescending { it.viewsCount }
    Scaffold(modifier = Modifier.padding(padding), topBar = {
        TopAppBar(title = { Text("Meu desempenho", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } })
    }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnalyticsHero(
                eyebrow = "CONTA PESSOAL • TOTAL ACUMULADO",
                title = "Visualizações dos seus vídeos",
                value = analyticsNumber(views),
                description = "Acompanhe suas publicações, interações e comunidade. Dados dos seus vídeos ativos.",
            )
            if (state.professionalLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.professionalError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = viewModel::loadProfessionalOverview) { Text("Atualizar desempenho") }
            AnalyticsMetricGrid(listOf(
                "Curtidas" to analyticsNumber(likes),
                "Comentários" to analyticsNumber(comments),
                "Compartilhamentos" to analyticsNumber(shares),
                "Salvamentos" to analyticsNumber(saves),
                "Seguidores" to (overview.profile?.followersCount?.toLong()?.let(::analyticsNumber) ?: "—"),
                "Vídeos ativos" to analyticsNumber(videos.size.toLong()),
            ))
            AnalyticsBars(
                title = "Como as pessoas interagem",
                description = "Comparação dos totais de cada interação nos seus vídeos.",
                values = listOf("Curtidas" to likes, "Comentários" to comments,
                    "Compartilhamentos" to shares, "Salvamentos" to saves),
            )
            Card { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Engajamento", fontWeight = FontWeight.Bold)
                Text(if (views > 0) String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", (likes + comments + shares + saves) * 100.0 / views) else "—", style = MaterialTheme.typography.headlineMedium)
                Text("Curtidas + comentários + compartilhamentos + salvamentos, divididos pelas visualizações. Uma pessoa pode gerar mais de uma interação.", style = MaterialTheme.typography.bodySmall)
            } }
            Text("Vídeo de destaque", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (ranked.isEmpty()) Text("Publique seu primeiro vídeo para começar a acompanhar o desempenho.")
            else {
                val first = ranked.first()
                Card(Modifier.fillMaxWidth().clickable { onVideo(overview.ownerId, first.id) }) { Column(Modifier.padding(16.dp)) { Text(first.caption ?: "Seu vídeo mais assistido", fontWeight = FontWeight.Bold); Text("${first.viewsCount} visualizações") } }
                Text("Ranking por visualizações", fontWeight = FontWeight.Bold)
                ranked.forEachIndexed { index, video ->
                    ListItem(headlineContent = { Text("${index + 1}. ${video.caption ?: "Vídeo"}", maxLines = 2) }, supportingContent = { Text("${video.viewsCount} views • ${video.likesCount ?: 0} curtidas • ${video.commentsCount ?: 0} comentários • ${video.sharesCount} compartilhamentos • ${video.savesCount ?: 0} salvos") }, modifier = Modifier.clickable { onVideo(overview.ownerId, video.id) })
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfessionalLoading(padding: PaddingValues, loading: Boolean, error: String?, onBack: () -> Unit, retry: () -> Unit) {
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Área profissional") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (loading || error == null) CircularProgressIndicator()
            Text(error ?: "Carregando seus dados…")
            if (error != null) Button(onClick = retry) { Text("Tentar novamente") }
        }
    }
}

