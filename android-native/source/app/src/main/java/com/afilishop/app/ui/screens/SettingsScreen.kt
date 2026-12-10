package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.afilishop.app.BuildConfig
import com.afilishop.app.data.AccountSettingsRepository
import com.afilishop.app.data.AccountSettingsSnapshot
import com.afilishop.app.ui.AfiliShopViewModel
import com.afilishop.app.ui.components.PushRegistrationCard
import com.afilishop.app.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onProfile: () -> Unit,
    onSecurity: () -> Unit,
    onLiveEntry: () -> Unit,
    onLives: () -> Unit,
    onNotifications: () -> Unit = {},
    onCommunity: () -> Unit = {},
    onFavorites: () -> Unit = {},
    onPoints: () -> Unit = {},
    onAdmin: () -> Unit = {},
    onTerms: () -> Unit = {},
    onSignedOut: () -> Unit,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repository = remember { AccountSettingsRepository(context) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(AccountSettingsSnapshot()) }
    var loading by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }

    suspend fun reloadSettings() {
        loading = true
        try {
            settings = repository.load()
        } catch (_: Exception) {
            message = "Algumas configurações não puderam ser carregadas. Verifique sua conexão."
        } finally {
            loading = false
        }
    }

    LaunchedEffect(state.user?.id) {
        if (state.user != null) {
            viewModel.refreshAdminAccess(showMessage = false)
            reloadSettings()
        } else loading = false
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Sair da conta?") },
            text = { Text("Você poderá entrar novamente a qualquer momento.") },
            confirmButton = {
                TextButton(onClick = {
                    showLogoutDialog = false
                    viewModel.signOut()
                    onSignedOut()
                }) { Text("Sair") }
            },
            dismissButton = { TextButton(onClick = { showLogoutDialog = false }) { Text("Cancelar") } },
        )
    }

    if (showAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showAppearanceDialog = false },
            title = { Text("Aparência") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.SYSTEM -> "Usar tema do aparelho"
                            ThemeMode.LIGHT -> "Claro"
                            ThemeMode.DARK -> "Escuro"
                        }
                        ListItem(
                            headlineContent = { Text(label) },
                            trailingContent = {
                                RadioButton(
                                    selected = themeMode == mode,
                                    onClick = null,
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onThemeModeChange(mode)
                                    showAppearanceDialog = false
                                },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppearanceDialog = false }) {
                    Text("Fechar")
                }
            },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Configurações e privacidade") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        if (loading) {
            Column(
                modifier = Modifier.fillMaxSize().padding(inner),
                verticalArrangement = Arrangement.Center,
            ) { CircularProgressIndicator(modifier = Modifier.padding(24.dp)) }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item { SectionTitle("Conta") }
            item {
                SettingsCard {
                    SettingsNavigationRow(Icons.Default.Edit, "Editar perfil", "Foto, nome e biografia", onProfile)
                    SettingsNavigationRow(
                        Icons.Default.Security,
                        "Conta e segurança",
                        "Senha e exclusão da conta",
                        onClick = onSecurity,
                    )
                    ListItem(
                        headlineContent = { Text("Permissões da conta") },
                        supportingContent = { Text("Atualizar acesso diretamente do servidor") },
                        leadingContent = { Icon(Icons.Default.AdminPanelSettings, null) },
                        trailingContent = {
                            TextButton(
                                onClick = { viewModel.refreshAdminAccess() },
                                enabled = !state.adminAccessChecking,
                            ) {
                                if (state.adminAccessChecking) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Verificar")
                                }
                            }
                        },
                    )
                }
            }
            state.adminAccessMessage?.let { accessMessage ->
                item {
                    Text(
                        accessMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            if (state.isAdmin && state.user?.id == state.accountAccessUserId) {
                item {
                    SettingsCard {
                        SettingsNavigationRow(
                            Icons.Default.AdminPanelSettings,
                            "Painel administrativo",
                            "Vídeos, usuários e moderação",
                            onAdmin,
                        )
                    }
                }
            }

            item { SectionTitle("Privacidade") }
            item {
                SettingsCard {
                    ListItem(
                        headlineContent = { Text("Status de atividade") },
                        supportingContent = { Text("Mostrar quando você está online") },
                        leadingContent = { Icon(Icons.Default.Visibility, null) },
                        trailingContent = {
                            Switch(
                                checked = settings.activityStatusEnabled,
                                onCheckedChange = { enabled ->
                                    val previous = settings
                                    settings = settings.copy(activityStatusEnabled = enabled)
                                    scope.launch {
                                        if (!repository.setActivityStatus(enabled)) {
                                            settings = previous
                                            message = "Não foi possível atualizar o status de atividade."
                                        }
                                    }
                                },
                            )
                        },
                    )
                }
            }
            if (settings.blockedAccounts.isNotEmpty()) {
                item { SectionTitle("Contas bloqueadas") }
                items(settings.blockedAccounts, key = { it.id }) { blocked ->
                    SettingsCard {
                        ListItem(
                            headlineContent = { Text(blocked.displayName) },
                            supportingContent = { Text("Conta bloqueada") },
                            leadingContent = { Icon(Icons.Default.Block, null) },
                            trailingContent = {
                                TextButton(onClick = {
                                    scope.launch {
                                        if (repository.unblockUser(blocked.id)) {
                                            settings = settings.copy(
                                                blockedAccounts = settings.blockedAccounts.filterNot { it.id == blocked.id },
                                            )
                                            message = "Usuário desbloqueado."
                                        } else message = "Não foi possível desbloquear o usuário."
                                    }
                                }) { Text("Desbloquear") }
                            },
                        )
                    }
                }
            }

            item { SectionTitle("Notificações") }
            item {
                SettingsCard {
                    SettingsNavigationRow(
                        Icons.Default.Notifications,
                        "Central de notificações",
                        "Mensagens, curtidas e avisos",
                        onNotifications,
                    )
                    ListItem(
                        headlineContent = { Text("Promoções") },
                        supportingContent = { Text("Ofertas e campanhas da AfiliShop") },
                        leadingContent = { Icon(Icons.Default.Notifications, null) },
                        trailingContent = {
                            Switch(
                                checked = settings.allowPromo,
                                onCheckedChange = { enabled ->
                                    val previous = settings
                                    val next = settings.copy(allowPromo = enabled)
                                    settings = next
                                    scope.launch {
                                        if (!repository.setNotificationPreferences(next.allowPromo, next.allowPriceAlerts)) {
                                            settings = previous
                                            message = "Não foi possível atualizar as promoções."
                                        }
                                    }
                                },
                            )
                        },
                    )
                    ListItem(
                        headlineContent = { Text("Alertas de preço") },
                        supportingContent = { Text("Mudanças no preço dos produtos seguidos") },
                        leadingContent = { Icon(Icons.Default.Notifications, null) },
                        trailingContent = {
                            Switch(
                                checked = settings.allowPriceAlerts,
                                onCheckedChange = { enabled ->
                                    val previous = settings
                                    val next = settings.copy(allowPriceAlerts = enabled)
                                    settings = next
                                    scope.launch {
                                        if (!repository.setNotificationPreferences(next.allowPromo, next.allowPriceAlerts)) {
                                            settings = previous
                                            message = "Não foi possível atualizar os alertas de preço."
                                        }
                                    }
                                },
                            )
                        },
                    )
                }
            }
            item { PushRegistrationCard(compact = true) }

            item { SectionTitle("Preferências") }
            item {
                SettingsCard {
                    SettingsNavigationRow(
                        Icons.Default.Palette,
                        "Aparência",
                        when (themeMode) {
                            ThemeMode.SYSTEM -> "Automático pelo aparelho"
                            ThemeMode.LIGHT -> "Tema claro"
                            ThemeMode.DARK -> "Tema escuro"
                        },
                        onClick = { showAppearanceDialog = true },
                    )
                    SettingsNavigationRow(
                        Icons.Default.LiveTv,
                        "Entrada nas lives",
                        "Animação ou vídeo de apresentação",
                        onLiveEntry,
                    )
                }
            }

            item { SectionTitle("Informações legais") }
            item {
                SettingsCard {
                    SettingsNavigationRow(
                        Icons.Default.Gavel,
                        "Diretrizes da Comunidade",
                        "Regras de publicação e moderação",
                        onTerms,
                    )
                    SettingsNavigationRow(
                        Icons.Default.Lock,
                        "Política de Privacidade",
                        "Uso dos dados e seus direitos",
                        onClick = {
                            val uri = Uri.parse("${BuildConfig.API_BASE_URL.trimEnd('/')}/privacidade")
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                            }.onFailure {
                                message = "Não foi possível abrir a Política de Privacidade."
                            }
                        },
                    )
                }
            }

            message?.let { value ->
                item {
                    Text(
                        value,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                }
            }
            if (state.user != null) {
                item {
                    OutlinedButton(
                        onClick = { showLogoutDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Logout, null)
                        Text("Sair da conta", modifier = Modifier.padding(start = 8.dp))
                    }
                }

            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            Modifier.width(3.dp).height(20.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp)),
        )
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        content = { Column { content() } },
    )
}

@Composable
private fun SettingsNavigationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    showChevron: Boolean = true,
) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { if (showChevron) Icon(Icons.Default.ChevronRight, null) },
        modifier = if (showChevron) Modifier.fillMaxWidth().clickable(onClick = onClick) else Modifier.fillMaxWidth(),
    )
}
