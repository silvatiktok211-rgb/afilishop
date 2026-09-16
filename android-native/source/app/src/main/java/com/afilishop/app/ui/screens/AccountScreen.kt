package com.afilishop.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.VerificationBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    viewModel: AfiliShopViewModel, padding: PaddingValues,
    onLogin: () -> Unit, onProfile: () -> Unit, onNotifications: () -> Unit,
    onCommunity: () -> Unit, onLives: () -> Unit, onAdmin: () -> Unit,
    onFavorites: () -> Unit, onPoints: () -> Unit, onSettings: () -> Unit,
    onEditProfile: () -> Unit, onSubscription: () -> Unit, onProfessional: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmLogout by remember { mutableStateOf(false) }
    LaunchedEffect(state.user?.id) { if (state.user != null) viewModel.loadAccountData() }
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Sua conta", fontWeight = FontWeight.Bold) }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.user == null) {
                Card { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Sua conta AfiliShop", style = MaterialTheme.typography.titleLarge)
                    Text("Entre para salvar vídeos, seguir criadores e publicar.")
                    Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text("Entrar ou criar conta") }
                } }
            } else {
                Card { Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (state.profile?.avatarUrl != null) AsyncImage(model = state.profile?.avatarUrl, contentDescription = "Seu perfil", modifier = Modifier.size(64.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                    else Icon(Icons.Default.AccountCircle, null, modifier = Modifier.size(64.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(state.profile?.displayName ?: "Usuário AfiliShop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        VerificationBadge(state.profile?.verificationType, showText = true)
                        Text(state.user?.email.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                } }
                Text("Minha conta", fontWeight = FontWeight.Bold)
                Card {
                    AccountRow("Meu perfil", Icons.Default.Person, onProfile)
                    AccountRow("Editar perfil", Icons.Default.Edit, onEditProfile)
                    AccountRow("Notificações", Icons.Default.Notifications, onNotifications)
                    AccountRow("Configurações e privacidade", Icons.Default.Settings, onSettings)
                    AccountRow("Meu plano e assinatura", Icons.Default.WorkspacePremium, onSubscription)
                }
                AnalyticsEntryCard(
                    title = "Estatísticas e desempenho",
                    description = "Seu conteúdo e o seu negócio, cada um com seu próprio painel.",
                    onClick = onProfessional,
                )
                Text("Sua atividade", fontWeight = FontWeight.Bold)
                Card {
                    AccountRow("Favoritos e vídeos salvos", Icons.Default.BookmarkBorder, onFavorites)
                    AccountRow("Comunidade e mensagens", Icons.Default.ChatBubbleOutline, onCommunity)
                    AccountRow("Lives", Icons.Default.LiveTv, onLives)
                    AccountRow("Pontos e ranking", Icons.Default.StarOutline, onPoints)
                    if (state.isAdmin) AccountRow("Administração", Icons.Default.AdminPanelSettings, onAdmin)
                }
                TextButton(onClick = { confirmLogout = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Logout, null); Text("Sair da conta", Modifier.padding(start = 8.dp)) }
            }
        }
    }
    if (confirmLogout) AlertDialog(onDismissRequest = { confirmLogout = false }, title = { Text("Sair da conta?") }, confirmButton = { TextButton(onClick = { confirmLogout = false; viewModel.signOut() }) { Text("Sair") } }, dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancelar") } })
}

@Composable
private fun AccountRow(title: String, icon: ImageVector, action: () -> Unit, subtitle: String? = null) {
    ListItem(headlineContent = { Text(title) }, supportingContent = subtitle?.let { { Text(it) } }, leadingContent = { Icon(icon, null) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) }, modifier = Modifier.fillMaxWidth().clickable(onClick = action))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfessionalAreaScreen(padding: PaddingValues, onBack: () -> Unit, onCreator: () -> Unit, onCompany: () -> Unit) {
    Scaffold(modifier = Modifier.padding(padding), topBar = { TopAppBar(title = { Text("Área profissional") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } }) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Escolha o que acompanhar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("As estatísticas são privadas e mostram apenas os dados da sua conta.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            AnalyticsEntryCard("Meu desempenho", "Conta pessoal: vídeos, curtidas, comentários, compartilhamentos e seguidores.", onCreator)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                AccountRow("Painel da empresa", Icons.Default.BusinessCenter, onCompany,
                    "Negócio: catálogo, visualizações de produtos, cliques e taxa de cliques nos últimos 7 ou 30 dias")
            }
        }
    }
}

