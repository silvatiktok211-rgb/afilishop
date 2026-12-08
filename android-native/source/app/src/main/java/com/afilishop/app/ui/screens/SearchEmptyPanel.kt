package com.afilishop.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.afilishop.app.R

internal enum class SearchEmptyReason { NO_RESULTS, NO_VIDEOS, NO_CREATORS, OFFLINE, SERVER, SESSION, INVALID }

@Composable
internal fun SearchEmptyPanel(
    query: String,
    reason: SearchEmptyReason,
    onRetry: () -> Unit,
    onEdit: () -> Unit,
    onLogin: () -> Unit,
    alternativeTab: String? = null,
    onAlternative: () -> Unit = {},
) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < .4f
    val text = MaterialTheme.colorScheme.onSurface
    val muted = text.copy(alpha = .72f)
    val accent = if (dark) Color(0xFFFF7900) else Color(0xFFB84B00)
    val title = when (reason) {
        SearchEmptyReason.NO_RESULTS -> "Ops! Nada foi encontrado"
        SearchEmptyReason.NO_VIDEOS -> "Nenhum vídeo encontrado"
        SearchEmptyReason.NO_CREATORS -> "Nenhum criador encontrado"
        SearchEmptyReason.OFFLINE -> "Você está sem conexão"
        SearchEmptyReason.SERVER -> "Pesquisa indisponível agora"
        SearchEmptyReason.SESSION -> "Entre novamente"
        SearchEmptyReason.INVALID -> "Vamos ajustar sua pesquisa"
    }
    val description = when (reason) {
        SearchEmptyReason.NO_RESULTS -> "Não encontramos resultados para “$query”. Tente pesquisar de outro jeito."
        SearchEmptyReason.NO_VIDEOS -> "Não encontramos vídeos para “$query”. Experimente outro termo ou veja os criadores."
        SearchEmptyReason.NO_CREATORS -> "Não encontramos criadores para “$query”. Confira o nome ou pesquise por um assunto."
        SearchEmptyReason.OFFLINE -> "Verifique sua conexão com a internet e tente novamente."
        SearchEmptyReason.SERVER -> "Não foi possível concluir a pesquisa. Tente novamente."
        SearchEmptyReason.SESSION -> "Sua sessão precisa ser renovada para pesquisar."
        SearchEmptyReason.INVALID -> "Use uma palavra ou nome com pelo menos duas letras."
    }
    val canEdit = reason in setOf(SearchEmptyReason.NO_RESULTS, SearchEmptyReason.NO_VIDEOS, SearchEmptyReason.NO_CREATORS, SearchEmptyReason.INVALID)
    val shape = RoundedCornerShape(20.dp)
    val illustration = when (reason) {
        SearchEmptyReason.NO_RESULTS -> R.drawable.search_astronaut_empty
        SearchEmptyReason.NO_VIDEOS -> R.drawable.search_astronaut_video
        SearchEmptyReason.NO_CREATORS, SearchEmptyReason.INVALID -> R.drawable.search_astronaut_detective
        SearchEmptyReason.OFFLINE -> R.drawable.search_astronaut_offline
        SearchEmptyReason.SERVER, SearchEmptyReason.SESSION -> R.drawable.activity_astronaut
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val illustrationHeight = (maxHeight * .38f).coerceIn(108.dp, 224.dp)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(illustration),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth(.90f)
                    .height(illustrationHeight).clip(RoundedCornerShape(18.dp))
                    .testTag("search-illustration-${reason.name}"),
            )
            Text(title, color = text, fontSize = 23.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(description, color = muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            PremiumActionButton(
                label = when { reason == SearchEmptyReason.SESSION -> "Entrar"; canEdit -> "Pesquisar novamente"; else -> "Tentar novamente" },
                onClick = when { reason == SearchEmptyReason.SESSION -> onLogin; canEdit -> onEdit; else -> onRetry },
                modifier = Modifier.fillMaxWidth(), dark = dark, primary = true,
                icon = if (canEdit) Icons.Default.Search else Icons.Default.Refresh,
            )
            alternativeTab?.let { PremiumActionButton(it, onAlternative, Modifier.fillMaxWidth(), dark = dark) }
            if (canEdit) {
                Column(Modifier.fillMaxWidth().clip(shape)
                    .background(Brush.verticalGradient(if (dark) listOf(Color(0xFF242228), Color(0xFF15171D)) else listOf(Color.White, Color(0xFFF2F3F5))))
                    .border(1.dp, accent.copy(alpha = .38f), shape).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Lightbulb, null, tint = accent)
                        Text("Dicas de pesquisa", color = text, fontWeight = FontWeight.Bold)
                    }
                    val tips = listOf(Icons.Default.Search to "Confira a escrita do termo.",
                        Icons.Default.Tune to "Use palavras mais simples.", Icons.Default.Tag to "Tente hashtags ou nomes relacionados.")
                    tips.forEachIndexed { i, (icon, tip) ->
                        if (i != 0) HorizontalDivider(color = muted.copy(alpha = .18f))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(icon, null, Modifier.size(21.dp), tint = accent)
                            Text(tip, color = muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
    }

/** The active search is not an error or an empty result. Keep it clearly distinct. */
@Composable
internal fun SearchLoadingPanel(query: String) {
    val foreground = MaterialTheme.colorScheme.onSurface
    val accent = if (MaterialTheme.colorScheme.surface.luminance() < .4f)
        Color(0xFFFF7900) else Color(0xFFB84B00)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val imageHeight = (maxHeight * .36f).coerceIn(88.dp, 208.dp)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painterResource(R.drawable.search_astronaut_detective),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth(.9f).height(imageHeight)
                    .clip(RoundedCornerShape(18.dp)),
            )
            CircularProgressIndicator(color = accent, modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            Text("Procurando…", color = foreground, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("Buscando vídeos e criadores para “$query”.",
                color = foreground.copy(alpha = .72f), fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}
