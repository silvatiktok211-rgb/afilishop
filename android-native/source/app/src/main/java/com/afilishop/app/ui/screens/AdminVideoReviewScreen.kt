package com.afilishop.app.ui.screens

import android.net.Uri
import android.media.MediaPlayer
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.model.AdminReviewItem
import com.afilishop.app.ui.AfiliShopViewModel

private const val REVIEW_CANDIDATE = "candidate"

private fun AdminReviewItem.alertIsGrave(): Boolean =
    candidate?.suggestTemporaryHide == true

private fun AdminReviewItem.isPriority(): Boolean =
    alertIsGrave() || candidate?.labels.orEmpty().any { it in setOf("dangerous_activity", "age_18", "sensitive_conflict") }

private fun reviewLabel(code: String): String = when (code) {
    "ai_generated" -> "Origem artificial sinalizada pela análise"
    "sensitive_conflict" -> "Possível conflito ou conteúdo sensível"
    "dangerous_activity" -> "Possível atividade perigosa"
    "age_18" -> "Possível conteúdo para maiores de 18 anos"
    else -> "Sinal: " + code.take(50)
}

private fun AdminReviewItem.humanStatus(): String = when (decision) {
    "approved" -> "Revisão aprovada"
    "rejected" -> "Vídeo restringido"
    "needs_more_info" -> "Investigação solicitada"
    else -> when (status) {
        REVIEW_CANDIDATE -> "Aguardando sua decisão"
        "pending" -> "Na fila de análise"
        "processing" -> "IA analisando"
        "manual_review" -> "Aguardando análise manual"
        else -> "Status: " + status.take(30)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminVideoReviewScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val userId = state.user?.id
    val authorized = userId != null && state.isAdmin && userId == state.accountAccessUserId
    val rows = state.adminData?.reviewQueue.orEmpty()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by rememberSaveable { mutableStateOf("pending") }
    var search by rememberSaveable { mutableStateOf("") }
    val selected = rows.firstOrNull { it.id == selectedId }

    LaunchedEffect(authorized, userId) {
        if (authorized) viewModel.loadAdminData()
        else if (userId != null) viewModel.refreshAdminAccess(showMessage = false)
    }
    // Keep the completed review visible until a successful response, then refresh
    // the queue. Never optimistically claim that a restriction was applied.
    LaunchedEffect(state.adminReviewMessage) {
        if (state.adminReviewMessage == "Decisão registrada com segurança.") {
            selectedId = null
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text(if (selectedId == null) "Revisão de vídeos" else "Analisar vídeo") },
                navigationIcon = {
                    IconButton(onClick = {
                        if (selectedId != null && !state.adminReviewSubmitting) {
                            selectedId = null
                            viewModel.clearAdminReviewMessage()
                        } else if (!state.adminReviewSubmitting) onBack()
                    }) {
                        Icon(Icons.Default.ArrowBack, "Voltar")
                    }
                },
                actions = {
                    if (selectedId == null && authorized) {
                        IconButton(onClick = viewModel::loadAdminData) {
                            Icon(Icons.Default.Refresh, "Atualizar análises")
                        }
                    }
                },
            )
        },
    ) { inner ->
        if (state.restoringSession || state.adminAccessChecking) {
            Box(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (!authorized) {
            Column(
                modifier = Modifier.fillMaxSize().padding(inner).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Default.Shield, contentDescription = null)
                Text("Acesso exclusivo da administração", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Esta área consulta o cargo registrado no servidor. Entre com a conta administradora autorizada.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.adminAccessMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(onClick = { viewModel.refreshAdminAccess() }) {
                    Text("Verificar acesso")
                }
            }
            return@Scaffold
        }

        if (selected != null) {
            VideoReviewDetails(
                review = selected,
                submitting = state.adminReviewSubmitting,
                decisionsReady = state.adminData?.reviewActionsReady == true,
                serverMessage = state.adminReviewMessage,
                modifier = Modifier.fillMaxSize().padding(inner),
                onDecide = { decision, origin, reason ->
                    viewModel.adminReviewVideo(selected.id, decision, origin, reason)
                },
            )
            return@Scaffold
        }
        val visibleRows = rows.filter { review ->
            val statusOk = when (selection) {
                "pending" -> review.decision in listOf(null, "needs_more_info") && review.status == REVIEW_CANDIDATE
                "priority" -> review.decision in listOf(null, "needs_more_info") && review.isPriority()
                "artificial" -> review.candidate?.labels.orEmpty().contains("ai_generated")
                "reviewed" -> review.decision == "approved" || review.decision == "rejected"
                else -> true
            }
            val needle = search.trim().lowercase()
            statusOk && (needle.isBlank() || listOf(review.authorName, review.description, review.videoId)
                .any { it.lowercase().contains(needle) })
        }
        val pending = rows.count { it.status == REVIEW_CANDIDATE && it.decision in listOf(null, "needs_more_info") }
        val priority = rows.count { it.decision in listOf(null, "needs_more_info") && it.isPriority() }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Central de revisão", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Assista aos vídeos, consulte os sinais da IA e registre sua decisão. A IA não aprova nem restringe sozinha.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReviewCountCard("$pending", "Aguardando decisão", Modifier.weight(1f))
                    ReviewCountCard("$priority", "Com alertas", Modifier.weight(1f))
                }
            }
            if (state.adminData == null) {
                item {
                    Card { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        CircularProgressIndicator()
                        Text("Carregando análises do servidor…")
                    } }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("pending" to "Pendentes", "priority" to "Alertas").forEach { (key, label) ->
                                FilterChip(selected = selection == key, onClick = { selection = key }, label = { Text(label) })
                            }
                            FilterChip(selected = selection == "artificial", onClick = { selection = "artificial" }, label = { Text("IA") })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("reviewed" to "Decididos", "all" to "Todos").forEach { (key, label) ->
                                FilterChip(selected = selection == key, onClick = { selection = key }, label = { Text(label) })
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it.take(120) },
                        label = { Text("Buscar usuário, descrição ou ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!state.adminData!!.reviewActionsReady) {
                    item {
                        Text(
                            "As decisões estão desativadas até a migração administrativa ser aplicada. Você ainda pode assistir e inspecionar os sinais.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (visibleRows.isEmpty()) {
                    item { Text("Nenhum vídeo nesta seleção.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(visibleRows, key = { it.id }) { review ->
                    ReviewQueueRow(review, onClick = {
                        viewModel.clearAdminReviewMessage()
                        selectedId = review.id
                    })
                }
                if (rows.size >= 40) {
                    item {
                        Text(
                            "Mostrando até 40 análises recentes. Outras análises podem existir fora desta lista.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCountCard(value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun ReviewQueueRow(review: AdminReviewItem, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!review.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = review.thumbnailUrl,
                    contentDescription = "Capa do vídeo a revisar",
                    modifier = Modifier.size(width = 82.dp, height = 114.dp),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(Modifier.size(width = 82.dp, height = 114.dp), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.VideoLibrary, null)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(review.authorName, fontWeight = FontWeight.SemiBold)
                Text(review.description.ifBlank { "Sem descrição" }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    review.humanStatus(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (review.alertIsGrave()) {
                    Text("ALERTA GRAVE DA IA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                } else if (review.isPriority()) {
                    Text("Conteúdo com sinais sensíveis", style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onClick) {
                    Icon(Icons.Default.PlayArrow, null)
                    Text("  Assistir e analisar")
                }
            }
        }
    }
}

@Composable
private fun VideoReviewDetails(
    review: AdminReviewItem,
    submitting: Boolean,
    decisionsReady: Boolean,
    serverMessage: String?,
    modifier: Modifier,
    onDecide: (String, String, String) -> Unit,
) {
    val context = LocalContext.current
    var aiOrigin by remember(review.id) { mutableStateOf(review.reviewerAssessment ?: "unknown") }
    var reason by remember(review.id) { mutableStateOf("") }
    var playbackError by remember(review.id) { mutableStateOf(false) }
    var playbackStarted by remember(review.id) { mutableStateOf(false) }
    var confirmRestriction by remember(review.id) { mutableStateOf(false) }
    val playableUrl = review.videoUrl?.takeIf {
        it.startsWith("https://", ignoreCase = true)
    }
    val player = remember(review.id, playableUrl) {
        if (playableUrl == null) null else VideoView(context).apply {
            setVideoURI(Uri.parse(playableUrl))
            setMediaController(MediaController(context))
            setOnErrorListener { _, _, _ ->
                playbackError = true
                playbackStarted = false
                true
            }
            setOnInfoListener { _, what, _ ->
                if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) playbackStarted = true
                false
            }
            setOnCompletionListener { playbackStarted = true }
        }
    }
    DisposableEffect(player) { onDispose { player?.stopPlayback() } }

    if (confirmRestriction) {
        AlertDialog(
            onDismissRequest = { if (!submitting) confirmRestriction = false },
            title = { Text("Restringir este vídeo?") },
            text = {
                Text(
                    "O vídeo ficará oculto do feed e a decisão será registrada para auditoria. Confirme somente após avaliar o conteúdo."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestriction = false
                    onDecide("rejected", aiOrigin, reason.trim())
                }, enabled = !submitting) { Text("Confirmar restrição", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestriction = false }, enabled = !submitting) { Text("Cancelar") }
            },
        )
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Vídeo original", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Autor: " + review.authorName, style = MaterialTheme.typography.bodySmall)
            Text(review.description.ifBlank { "Sem descrição" }, style = MaterialTheme.typography.bodySmall)
        }
        item {
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (player != null) {
                        AndroidView(
                            factory = { player },
                            modifier = Modifier.fillMaxWidth().height(310.dp),
                        )
                        OutlinedButton(
                            onClick = {
                                playbackError = false
                                runCatching {
                                    player.start()
                                }.onFailure { playbackError = true }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.PlayArrow, null)
                            Text("  Reproduzir com som")
                        }
                    } else {
                        Text("Vídeo sem URL HTTPS reproduzível.", color = MaterialTheme.colorScheme.error)
                    }
                    if (playbackError) {
                        Text(
                            "Erro ao reproduzir o arquivo. Não aprove o vídeo sem conseguir assisti-lo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
        item {
            Text("O que a IA identificou", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Card(shape = RoundedCornerShape(16.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (review.alertIsGrave()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.ReportProblem, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Text(
                                "ALERTA GRAVE: a análise sugeriu ocultação preventiva. Avalie com prioridade.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        Text(
                            "Nenhum sinal de ocultação preventiva foi registrado. Isso não comprova que o vídeo é seguro.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    review.candidate?.labels.orEmpty().forEach { code ->
                        Text("• " + reviewLabel(code), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (review.candidate?.labels.isNullOrEmpty()) {
                        Text("Sem rótulos específicos disponíveis nesta análise.", style = MaterialTheme.typography.bodySmall)
                    }
                    review.candidate?.frameObservations.orEmpty().forEach { observation ->
                        val scene = when (observation.category) {
                            "none" -> "nenhum risco visual específico identificado"
                            "sensitive_conflict" -> "possível conflito sensível"
                            "dangerous_activity" -> "possível atividade perigosa"
                            "mature_theme" -> "possível tema adulto"
                            "prohibited" -> "possível conteúdo proibido"
                            "uncertain" -> "análise inconclusiva"
                            else -> "quadro sem resultado utilizável"
                        }
                        val originNote = if (observation.syntheticSuspicion == true) {
                            " · suspeita visual de IA (não comprovada)"
                        } else ""
                        Text(
                            "Quadro ${observation.frame}: $scene$originNote",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "Fonte: sinais de quadros analisados. Este registro não inclui transcrição de áudio nem pontuação de confiança.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Situação: " + review.humanStatus(),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        item {
            Text("Sua avaliação sobre IA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Escolha uma avaliação separada da segurança. Aparência artificial não comprova a origem do vídeo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "unknown" to "Não é possível determinar",
                    "suspected_ai" to "Parece gerado por IA",
                    "no_indication" to "Não vejo indícios de IA",
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = aiOrigin == key,
                        onClick = { if (!submitting && review.decision in listOf(null, "needs_more_info")) aiOrigin = key },
                        label = { Text(label) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it.take(500) },
                label = { Text("Motivo e observações da sua decisão") },
                placeholder = { Text("Descreva o que foi verificado no vídeo") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 5,
                enabled = review.decision in listOf(null, "needs_more_info") && !submitting,
            )
        }
        item {
            if (review.decision == "approved" || review.decision == "rejected") {
                Card {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Icon(Icons.Default.CheckCircle, null)
                        Text("Decisão registrada: " + review.humanStatus())
                        review.reviewedAt?.let {
                            Text("Registrada em: " + it, style = MaterialTheme.typography.bodySmall)
                        }
                        review.reviewerReason?.let {
                            Text("Justificativa do administrador: " + it, style = MaterialTheme.typography.bodySmall)
                        }
                        review.reviewerAssessment?.let {
                            val assessment = when (it) {
                                "suspected_ai" -> "Parece produzido por IA"
                                "no_indication" -> "Não foram encontrados indícios de IA"
                                else -> "Origem indeterminada"
                            }
                            Text("Avaliação de origem: " + assessment, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Uma decisão registrada não prova automaticamente a origem do conteúdo.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else if (!decisionsReady) {
                Text(
                    "Decisões indisponíveis: migração de revisão administrativa ainda não aplicada. Reprodução e análise continuam disponíveis.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                val ready = !submitting && review.status == REVIEW_CANDIDATE && reason.trim().length >= 3
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (review.decision == "needs_more_info") {
                        Text(
                            "Investigação solicitada anteriormente. Você pode concluir agora com aprovação ou restrição.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        review.reviewerReason?.let {
                            Text("Motivo anterior: " + it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Button(
                        onClick = { onDecide("approved", aiOrigin, reason.trim()) },
                        enabled = ready && playbackStarted && !playbackError &&
                            playableUrl != null && review.isActive && !review.moderationDisabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Aprovar revisão do vídeo")
                    }
                    OutlinedButton(
                        onClick = { onDecide("needs_more_info", aiOrigin, reason.trim()) },
                        enabled = ready && review.decision == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Solicitar investigação") }
                    OutlinedButton(
                        onClick = { confirmRestriction = true },
                        enabled = ready,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Restringir vídeo", color = MaterialTheme.colorScheme.error)
                    }
                    if (!playbackStarted && playableUrl != null) {
                        Text(
                            "Inicie a reprodução para liberar a aprovação. Assista ao vídeo inteiro antes de decidir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            serverMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}
