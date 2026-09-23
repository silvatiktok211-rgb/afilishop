package com.afilishop.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import kotlinx.coroutines.CancellationException

private val SettingsDarkColors = darkColorScheme(
    primary = Color(0xFFFF6A00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3A1900),
    onPrimaryContainer = Color(0xFFFFDDC9),
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Color(0xFF151515),
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB8B8B8),
    outline = Color(0xFF2B2B2B),
)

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
    val userId = state.user?.id
    val cachedSettings = remember(userId) { AccountSettingsRepository.cached(userId) }
    var settings by remember(userId) {
        mutableStateOf(cachedSettings ?: AccountSettingsSnapshot())
    }
    var loading by remember(userId) { mutableStateOf(cachedSettings == null && userId != null) }
    var refreshing by remember(userId) { mutableStateOf(false) }
    var preferencesAvailable by remember(userId) { mutableStateOf(cachedSettings != null) }
    var savingPreference by remember(userId) { mutableStateOf(false) }
    var editRevision by remember(userId) { mutableStateOf(0) }
    var reloadKey by remember(userId) { mutableStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var deleteConfirmText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }

    fun savePreference(next: AccountSettingsSnapshot, failureMessage: String, write: suspend () -> Boolean) {
        val previous = settings
        editRevision++
        settings = next
        savingPreference = true
        scope.launch {
            try {
                val saved = try { write() } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) { false }
                if (!saved) {
                    settings = previous
                    message = failureMessage
                }
            } finally { savingPreference = false }
        }
    }

    LaunchedEffect(userId, reloadKey) {
        if (userId != null) {
            val revision = editRevision
            refreshing = !AccountSettingsRepository.isFresh(userId) || reloadKey > 0
            try {
                val remembered = AccountSettingsRepository.cached(userId)
                    ?: repository.rememberedPreferences(userId)
                if (remembered != null && editRevision == revision) {
                    settings = remembered
                    preferencesAvailable = true
                    loading = false
                }
                val fresh = repository.load(forceRefresh = reloadKey > 0)
                if (editRevision == revision) settings = fresh
                preferencesAvailable = preferencesAvailable || AccountSettingsRepository.cached(userId) != null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "Não foi possível atualizar as preferências agora."
            } finally {
                loading = false
                refreshing = false
            }
        } else {
            loading = false
        }
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    MaterialTheme(colorScheme = SettingsDarkColors) {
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

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { if (!deleting) showDeleteDialog = false },
                title = { Text("Excluir conta definitivamente?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Esta ação remove sua conta e não pode ser desfeita. Digite EXCLUIR para confirmar.")
                        OutlinedTextField(
                            value = deleteConfirmText,
                            onValueChange = { deleteConfirmText = it },
                            label = { Text("Digite EXCLUIR") },
                            singleLine = true,
                            enabled = !deleting,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = deleteConfirmText.trim().equals("EXCLUIR", ignoreCase = true) && !deleting,
                        onClick = {
                            scope.launch {
                                deleting = true
                                repository.deleteAccount()
                                    .onSuccess {
                                        showDeleteDialog = false
                                        viewModel.signOut()
                                        onSignedOut()
                                    }
                                    .onFailure { message = it.message ?: "Não foi possível excluir a conta." }
                                deleting = false
                            }
                        },
                    ) { Text(if (deleting) "Excluindo…" else "Excluir conta") }
                },
                dismissButton = {
                    TextButton(enabled = !deleting, onClick = { showDeleteDialog = false }) { Text("Cancelar") }
                },
            )
        }

        Scaffold(
            modifier = Modifier.padding(padding),
            containerColor = Color.Black,
            topBar = {
                TopAppBar(
                    title = { Text("Configurações e privacidade") },
                    navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
                )
            },
        ) { inner ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(inner),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (loading || refreshing) {
                    item {
                        Text(
                            "Atualizando preferências em segundo plano…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                if (userId != null && AccountSettingsRepository.cached(userId) == null && !loading && !refreshing) {
                    item {
                        TextButton(onClick = { reloadKey++ }) { Text("Carregar preferências novamente") }
                    }
                }
                item { SectionTitle("Conta") }
                item {
                    SettingsCard {
                        SettingsNavigationRow(Icons.Default.Edit, "Editar perfil", "Foto, nome e biografia", onProfile)
                        SettingsNavigationRow(
                            Icons.Default.Security,
                            "Conta e segurança",
                            "Senha, acesso e exclusão da conta",
                            onClick = onSecurity,
                        )
                    }
                }

                item { SectionTitle("Privacidade") }
                item {
                    SettingsCard {
                        ListItem(
                            headlineContent = { Text("Status de atividade") },
                            supportingContent = { Text("Permitir que outras pessoas vejam quando você está ativo") },
                            leadingContent = { Icon(Icons.Default.Visibility, null) },
                            trailingContent = {
                                Switch(
                                    checked = settings.activityStatusEnabled,
                                    enabled = preferencesAvailable && !savingPreference,
                                    onCheckedChange = { enabled ->
                                        savePreference(
                                            settings.copy(activityStatusEnabled = enabled),
                                            "Não foi possível atualizar o status de atividade.",
                                        ) { repository.setActivityStatus(enabled) }
                                    },
                                )
                            },
                        )
                        if (settings.blockedAccounts.isEmpty()) {
                            ListItem(
                                headlineContent = { Text("Contas bloqueadas") },
                                supportingContent = {
                                    Text(
                                        when {
                                            refreshing && AccountSettingsRepository.cached(userId) == null -> "Atualizando contas bloqueadas…"
                                            AccountSettingsRepository.cached(userId) == null -> "Não foi possível consultar as contas bloqueadas."
                                            else -> "Nenhuma conta bloqueada"
                                        },
                                    )
                                },
                                leadingContent = { Icon(Icons.Default.Block, null) },
                            )
                        }
                    }
                }
                if (settings.blockedAccounts.isNotEmpty()) {
                    item { Text("Contas bloqueadas", style = MaterialTheme.typography.titleSmall) }
                    items(settings.blockedAccounts, key = { it.id }) { blocked ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            ListItem(
                                headlineContent = { Text(blocked.displayName) },
                                supportingContent = { Text("Usuário bloqueado") },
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

                item { SectionTitle("Preferências") }
                item {
                    SettingsCard {
                        ListItem(
                            headlineContent = { Text("Promoções") },
                            supportingContent = { Text("Receber novidades e campanhas da AfiliShop") },
                            leadingContent = { Icon(Icons.Default.Notifications, null) },
                            trailingContent = {
                                Switch(
                                    checked = settings.allowPromo,
                                    enabled = preferencesAvailable && !savingPreference,
                                    onCheckedChange = { enabled ->
                                        val next = settings.copy(allowPromo = enabled)
                                        savePreference(next, "Não foi possível atualizar as notificações.") {
                                            repository.setNotificationPreferences(next.allowPromo, next.allowPriceAlerts)
                                        }
                                    },
                                )
                            },
                        )
                        ListItem(
                            headlineContent = { Text("Alertas de preço") },
                            supportingContent = { Text("Avisar quando produtos acompanhados mudarem de preço") },
                            leadingContent = { Icon(Icons.Default.Notifications, null) },
                            trailingContent = {
                                Switch(
                                    checked = settings.allowPriceAlerts,
                                    enabled = preferencesAvailable && !savingPreference,
                                    onCheckedChange = { enabled ->
                                        val next = settings.copy(allowPriceAlerts = enabled)
                                        savePreference(next, "Não foi possível atualizar os alertas de preço.") {
                                            repository.setNotificationPreferences(next.allowPromo, next.allowPriceAlerts)
                                        }
                                    },
                                )
                            },
                        )
                        SettingsNavigationRow(
                            Icons.Default.Palette,
                            "Aparência",
                            "A Home e os produtos permanecem claros; as áreas imersivas permanecem escuras.",
                            onClick = { showAppearanceDialog = true },
                        )
                    }
                }

                item { PushRegistrationCard() }

                item { SectionTitle("Legal") }
                item {
                    SettingsCard {
                        SettingsNavigationRow(
                            Icons.Default.Gavel,
                            "Termos e Diretrizes da Comunidade",
                            "Regras da plataforma, comentários e moderação",
                            onTerms,
                        )
                        SettingsNavigationRow(
                            Icons.Default.Lock,
                            "Política de Privacidade",
                            "Dados, controles e exclusão da conta",
                            onClick = {
                                val uri = Uri.parse(
                                    "${BuildConfig.API_BASE_URL.trimEnd('/')}/privacidade",
                                )
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                }.onFailure {
                                    message = "Não foi possível abrir a Política de Privacidade."
                                }
                            },
                        )
                    }
                }

                item { SectionTitle("Recursos") }
                item {
                    SettingsCard {
                        SettingsNavigationRow(
                            Icons.Default.Notifications,
                            "Notificações",
                            "Avisos, curtidas, mensagens e novidades",
                            onNotifications,
                        )
                        SettingsNavigationRow(
                            Icons.Default.Forum,
                            "Comunidade",
                            "Conversas e solicitações de mensagem",
                            onCommunity,
                        )
                        SettingsNavigationRow(
                            Icons.Default.Favorite,
                            "Favoritos",
                            "Produtos que você salvou",
                            onFavorites,
                        )
                        SettingsNavigationRow(
                            Icons.Default.Stars,
                            "Pontos",
                            "Saldo, nível e histórico",
                            onPoints,
                        )
                        SettingsNavigationRow(
                            Icons.Default.LiveTv,
                            "Entrada nas lives",
                            "Animação ou vídeo de apresentação",
                            onLiveEntry,
                        )
                        SettingsNavigationRow(
                            Icons.Default.LiveTv,
                            "Lives",
                            "Entrar, transmitir e enviar presentes",
                            onLives,
                        )
                        if (state.isAdmin) {
                            SettingsNavigationRow(
                                Icons.Default.AdminPanelSettings,
                                "Administração",
                                "Painel protegido da AfiliShop",
                                onAdmin,
                            )
                        }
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
                state.authMessage?.let { value ->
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
                    item {
                        TextButton(
                            onClick = {
                                deleteConfirmText = ""
                                showDeleteDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.DeleteForever, null)
                            Text("Excluir conta", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
