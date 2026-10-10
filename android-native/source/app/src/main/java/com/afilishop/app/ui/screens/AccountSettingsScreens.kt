package com.afilishop.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.AlertDialog
import com.afilishop.app.ui.components.AfiliButton as Button
import com.afilishop.app.ui.components.AfiliCard as Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.afilishop.app.ui.components.AfiliOutlinedButton as OutlinedButton
import com.afilishop.app.ui.components.AfiliTextField as OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.afilishop.app.data.AccountSettingsRepository
import com.afilishop.app.data.AccountSettingsSnapshot
import com.afilishop.app.ui.AfiliShopViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileSettingsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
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
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var displayName by remember(userId) { mutableStateOf(cachedSettings?.displayName.orEmpty()) }
    var bio by remember(userId) { mutableStateOf(cachedSettings?.bio.orEmpty()) }
    var phone by remember(userId) { mutableStateOf(cachedSettings?.phone.orEmpty()) }

    LaunchedEffect(userId) {
        if (userId == null) {
            loading = false
            return@LaunchedEffect
        }
        AccountSettingsRepository.cached(userId)?.let { cached ->
            settings = cached
            displayName = cached.displayName
            bio = cached.bio
            phone = cached.phone
            loading = false
        }
        val fresh = repository.load()
        settings = fresh
        displayName = fresh.displayName
        bio = fresh.bio
        phone = fresh.phone
        loading = false
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            viewModel.uploadProfileAvatar(uri, context.contentResolver.getType(uri) ?: "image/jpeg")
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Editar perfil") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (loading) {
                item {
                    Text(
                        "Atualizando seus dados em segundo plano…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        AsyncImage(
                            model = state.profile?.avatarUrl ?: settings.avatarUrl,
                            contentDescription = "Foto de perfil",
                            modifier = Modifier
                                .size(104.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentScale = ContentScale.Crop,
                        )
                        IconButton(
                            onClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                            enabled = !state.isUploading,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(28.dp).clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Default.CameraAlt, "Trocar foto", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurface) }
                        }
                    }
                    Text("Toque na câmera para trocar sua foto", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
            }
            item {
                OutlinedTextField(
                    value = state.user?.email.orEmpty(),
                    onValueChange = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("E-mail conectado") },
                    leadingIcon = { Icon(Icons.Default.Email, null) },
                )
            }
            item {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it.take(50) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nome de exibição") },
                    enabled = !loading,
                    singleLine = true,
                )
            }
            item {
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(160) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Bio") },
                    enabled = !loading,
                    supportingText = { Text("${bio.length}/160") },
                    minLines = 3,
                    maxLines = 5,
                )
            }
            item {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.filter { char -> char.isDigit() || char in "+ ()-" }.take(24) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Telefone") },
                    supportingText = { Text("Seu telefone não aparece no perfil público.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    enabled = !loading,
                    singleLine = true,
                )
            }
            item {
                Button(
                    onClick = {
                        scope.launch {
                            saving = true
                            val ok = repository.saveProfile(displayName, bio, phone)
                            message = if (ok) "Perfil atualizado." else "Não foi possível atualizar o perfil."
                            if (ok) viewModel.loadAccountData()
                            saving = false
                        }
                    },
                    enabled = !loading && displayName.trim().length >= 2 && !saving && !state.isUploading,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    if (saving || state.isUploading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text("Salvar alterações", fontWeight = FontWeight.Bold)
                }
            }
            item {
                (message ?: state.accountMessage)?.let {
                    Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountSecurityScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repository = remember { AccountSettingsRepository(context) }
    val scope = rememberCoroutineScope()
    var showDelete by remember { mutableStateOf(false) }
    var confirmText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    DisposableEffect(repository) { onDispose { repository.close() } }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDelete = false },
            title = { Text("Excluir sua conta?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Esta ação é permanente. Digite EXCLUIR para confirmar.")
                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it.take(16) },
                        label = { Text("EXCLUIR") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = confirmText.equals("EXCLUIR", ignoreCase = true) && !deleting,
                    onClick = {
                        scope.launch {
                            deleting = true
                            repository.deleteAccount()
                                .onSuccess {
                                    viewModel.signOut()
                                    showDelete = false
                                    onDeleted()
                                }
                                .onFailure { message = "Não foi possível excluir a conta agora. Tente novamente." }
                            deleting = false
                        }
                    },
                ) { Text(if (deleting) "Excluindo…" else "Excluir definitivamente") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("Cancelar") } },
        )
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Conta e segurança") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = ColorSuccess, modifier = Modifier.size(34.dp))
                        Text("E-mail conectado", style = MaterialTheme.typography.labelMedium)
                        Text(state.user?.email.orEmpty(), fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = {
                                state.user?.email?.let(viewModel::requestPasswordReset)
                                message = "Enviamos um link seguro de redefinição para seu e-mail."
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.Key, null)
                            Text("Redefinir senha por e-mail", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Gerenciar conta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("A exclusão remove a conta e os dados vinculados e não pode ser desfeita.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(
                            onClick = {
                                confirmText = ""
                                showDelete = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.DeleteForever, null)
                            Text("Excluir conta", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
            item { (message ?: state.authMessage)?.let { Text(it, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveEntrySettingsScreen(
    viewModel: AfiliShopViewModel,
    padding: PaddingValues,
    onBack: () -> Unit,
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
    var selected by remember(userId) { mutableStateOf(cachedSettings?.welcomeType ?: "animation") }
    var videoUrl by remember(userId) { mutableStateOf(cachedSettings?.welcomeVideoUrl) }
    var message by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userId) {
        if (userId == null) {
            loading = false
            return@LaunchedEffect
        }
        AccountSettingsRepository.cached(userId)?.let { cached ->
            settings = cached
            selected = cached.welcomeType
            videoUrl = cached.welcomeVideoUrl
            loading = false
        }
        val fresh = repository.load()
        settings = fresh
        selected = fresh.welcomeType
        videoUrl = fresh.welcomeVideoUrl
        loading = false
    }
    DisposableEffect(repository) { onDispose { repository.close() } }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val contentType = context.contentResolver.getType(uri) ?: "video/mp4"
            val size = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull() ?: -1L
            when {
                contentType !in setOf("video/mp4", "video/webm", "video/quicktime") -> {
                    message = "Envie um vídeo MP4, WebM ou MOV."
                }
                size > 15L * 1024 * 1024 -> message = "O vídeo deve ter no máximo 15 MB."
                else -> {
                    selected = "video"
                    videoUrl = uri.toString()
                    viewModel.uploadWelcomeVideo(uri, contentType)
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.padding(padding),
        topBar = {
            TopAppBar(
                title = { Text("Entrada nas lives") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Voltar") } },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (loading) {
                item {
                    Text(
                        "Atualizando preferências da live em segundo plano…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Text("Escolha o que aparece quando você entra em uma live.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    listOf(
                        "off" to "Sem apresentação",
                        "animation" to "Animação AfiliShop",
                        "video" to "Meu vídeo",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = selected == value,
                            enabled = !loading,
                            onClick = {
                                if (value == "video" && videoUrl.isNullOrBlank()) {
                                    message = "Envie um vídeo antes de ativar essa opção."
                                } else {
                                    val previous = selected
                                    selected = value
                                    scope.launch {
                                        if (!repository.setWelcomeType(value)) {
                                            selected = previous
                                            message = "Não foi possível atualizar a entrada nas lives."
                                        } else message = "Entrada nas lives atualizada."
                                    }
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!videoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = videoUrl,
                                contentDescription = "Prévia do vídeo de entrada",
                                modifier = Modifier.size(width = 126.dp, height = 190.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentScale = ContentScale.Crop,
                            )
                        } else {
                            Box(
                                Modifier.size(width = 126.dp, height = 190.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Default.Movie, null, modifier = Modifier.size(44.dp)) }
                        }
                        Button(
                            onClick = {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            },
                            enabled = !loading && !state.isUploading,
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                        ) {
                            if (state.isUploading) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Default.CameraAlt, null)
                                Text(if (videoUrl == null) "Enviar vídeo" else "Trocar vídeo", modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
            item { (message ?: state.accountMessage)?.let { Text(it, color = MaterialTheme.colorScheme.primary) } }
        }
    }
}

private val ColorSuccess = androidx.compose.ui.graphics.Color(0xFF16A34A)

